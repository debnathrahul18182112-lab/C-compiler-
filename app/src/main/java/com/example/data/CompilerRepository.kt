package com.example.data

import com.example.editor.CInteractiveShim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.math.max

enum class DiagnosticSeverity {
    ERROR,
    WARNING,
    NOTE
}

data class CompilerDiagnostic(
    val line: Int,
    val column: Int?,
    val severity: DiagnosticSeverity,
    val message: String
)

sealed interface CompilerResult {
    data class WaitingForInput(
        val transcriptSoFar: String,
        val executionTimeMs: Long,
        val gccVersion: String
    ) : CompilerResult

    data class Success(
        val stdout: String,
        val stderr: String,
        val compileWarnings: List<CompilerDiagnostic>,
        val exitCode: Int,
        val executionTimeMs: Long,
        val gccVersion: String
    ) : CompilerResult

    data class CompileError(
        val rawStderr: String,
        val diagnostics: List<CompilerDiagnostic>,
        val executionTimeMs: Long,
        val gccVersion: String
    ) : CompilerResult

    data class RuntimeError(
        val stdout: String,
        val stderr: String,
        val exitCode: Int?,
        val signal: String?,
        val friendlyHint: String?,
        val executionTimeMs: Long,
        val gccVersion: String
    ) : CompilerResult

    data class NetworkError(
        val title: String,
        val message: String,
        val isTimeout: Boolean = false
    ) : CompilerResult

    data class ValidationError(
        val message: String
    ) : CompilerResult
}

class CompilerRepository(
    private val wandboxApi: WandboxApiService = CloudCompilerClientFactory.createWandbox(),
    private val godboltApi: GodboltApiService = CloudCompilerClientFactory.createGodbolt()
) {
    @Volatile
    private var cachedWandboxCompiler: String = "gcc-head-c"

    suspend fun compileAndRun(
        code: String,
        stdin: String,
        fileName: String,
        interactiveSessionSeed: Long? = null,
        submittedTurns: List<String> = emptyList(),
        offlineMaxSteps: Long = OfflineCInterpreter.DEFAULT_MAX_STEPS,
        offlineTimeoutMs: Long = OfflineCInterpreter.DEFAULT_TIMEOUT_MS,
        allowOnlineFallback: Boolean = false
    ): CompilerResult {
        if (code.isBlank()) {
            return CompilerResult.ValidationError(
                "Editor is empty. Write some C code or select a starter template before running."
            )
        }

        // Default: 100% offline Pure-Kotlin C99/C11 engine (zero network calls, runs on Dispatchers.Default)
        if (!allowOnlineFallback) {
            return OfflineCInterpreter.execute(
                code = code,
                stdin = stdin,
                fileName = fileName,
                maxSteps = offlineMaxSteps,
                timeoutMs = offlineTimeoutMs
            )
        }

        // Optional online GCC fallback (only when Eclipse Core flag online_gcc_fallback is explicitly enabled)
        return withContext(Dispatchers.IO) {
            val startTimeNs = System.nanoTime()
            val effectiveCode = CInteractiveShim.wrapCode(
                code = code,
                interactiveSessionSeed = interactiveSessionSeed
            )

            val rawResult = executeAcrossEngines(effectiveCode, stdin, startTimeNs)

            if (rawResult is CompilerResult.CompileError &&
                rawResult.rawStderr.contains("<cstudio_shim>")
            ) {
                return@withContext executeAcrossEngines(code, stdin, startTimeNs)
            }

            if (rawResult is CompilerResult.NetworkError) {
                return@withContext OfflineCInterpreter.execute(
                    code = code,
                    stdin = stdin,
                    fileName = fileName,
                    maxSteps = offlineMaxSteps,
                    timeoutMs = offlineTimeoutMs
                )
            }

            if (interactiveSessionSeed != null) {
                when (rawResult) {
                    is CompilerResult.Success -> {
                        val parsed = CInteractiveShim.parseInteractiveOutput(
                            rawStdout = rawResult.stdout,
                            submittedTurns = submittedTurns
                        )
                        if (parsed.isWaitingForInput) {
                            return@withContext CompilerResult.WaitingForInput(
                                transcriptSoFar = parsed.displayTranscript,
                                executionTimeMs = rawResult.executionTimeMs,
                                gccVersion = rawResult.gccVersion
                            )
                        }
                        return@withContext rawResult.copy(stdout = parsed.displayTranscript)
                    }
                    is CompilerResult.RuntimeError -> {
                        val parsed = CInteractiveShim.parseInteractiveOutput(
                            rawStdout = rawResult.stdout,
                            submittedTurns = submittedTurns
                        )
                        return@withContext rawResult.copy(stdout = parsed.displayTranscript)
                    }
                    else -> return@withContext rawResult
                }
            }

            rawResult
        }
    }

    private suspend fun executeAcrossEngines(
        code: String,
        stdin: String,
        startTimeNs: Long
    ): CompilerResult {
        // Primary Engine: Wandbox Public GCC C API (free, keyless)
        val wandboxResult = runViaWandbox(code, stdin, startTimeNs)
        if (wandboxResult != null && wandboxResult !is CompilerResult.NetworkError) {
            return wandboxResult
        }

        // Automatic Failover Engine: Godbolt Compiler Explorer GCC C API (free, keyless)
        val godboltResult = runViaGodbolt(code, stdin, startTimeNs)
        if (godboltResult != null && godboltResult !is CompilerResult.NetworkError) {
            return godboltResult
        }

        return godboltResult ?: wandboxResult ?: CompilerResult.NetworkError(
            title = "Compiler Service Unreachable",
            message = "Could not reach the online GCC compiler servers. Check your internet connection and try again."
        )
    }

    private suspend fun runViaWandbox(
        code: String,
        stdin: String,
        startTimeNs: Long
    ): CompilerResult? {
        return try {
            var compilerId = cachedWandboxCompiler
            var response = wandboxApi.compile(
                WandboxCompileRequest(
                    code = code,
                    compiler = compilerId,
                    options = "",
                    compilerOptionRaw = "-std=gnu17\n-lm\n-fcommon",
                    stdin = stdin
                )
            )

            if (!response.isSuccessful && response.code() == 400) {
                val discovered = discoverWandboxCCompiler() ?: compilerId
                cachedWandboxCompiler = discovered
                compilerId = discovered
                response = wandboxApi.compile(
                    WandboxCompileRequest(
                        code = code,
                        compiler = compilerId,
                        options = "",
                        compilerOptionRaw = "-lm",
                        stdin = stdin
                    )
                )
            }

            if (!response.isSuccessful) {
                return CompilerResult.NetworkError(
                    title = "Compiler Server Busy (HTTP ${response.code()})",
                    message = "The GCC compiler server returned HTTP ${response.code()}. Trying backup or retry in a moment."
                )
            }

            val body = response.body() ?: return null
            val elapsedMs = max(1L, (System.nanoTime() - startTimeNs) / 1_000_000L)
            val gccLabel = formatWandboxLabel(compilerId)

            val compilerErr = stripAnsi(body.compilerError.orEmpty().ifBlank { body.compilerMessage.orEmpty() }).trim()
            val diagnostics = parseGccDiagnostics(compilerErr)
            val programOut = stripAnsi(body.programOutput.orEmpty())
            val programErr = stripAnsi(body.programError.orEmpty())
            val exitCode = body.status?.toIntOrNull()
            val signal = body.signal?.takeIf { it.isNotBlank() }

            val hasCompileErrors = diagnostics.any { it.severity == DiagnosticSeverity.ERROR } ||
                (compilerErr.isNotBlank() && programOut.isEmpty() && programErr.isEmpty() && (exitCode ?: 0) != 0)

            if (hasCompileErrors) {
                return CompilerResult.CompileError(
                    rawStderr = compilerErr.ifBlank { "Compilation failed." },
                    diagnostics = diagnostics,
                    executionTimeMs = elapsedMs,
                    gccVersion = gccLabel
                )
            }

            if (signal != null || (exitCode != null && exitCode != 0)) {
                return CompilerResult.RuntimeError(
                    stdout = programOut,
                    stderr = programErr,
                    exitCode = exitCode,
                    signal = signal,
                    friendlyHint = explainSignalOrExit(signal, exitCode ?: -1),
                    executionTimeMs = elapsedMs,
                    gccVersion = gccLabel
                )
            }

            CompilerResult.Success(
                stdout = programOut,
                stderr = programErr,
                compileWarnings = diagnostics,
                exitCode = exitCode ?: 0,
                executionTimeMs = elapsedMs,
                gccVersion = gccLabel
            )
        } catch (_: SocketTimeoutException) {
            CompilerResult.NetworkError(
                title = "Execution Timed Out",
                message = "The compiler or program took too long to respond. Check for infinite loops or missing stdin values.",
                isTimeout = true
            )
        } catch (_: UnknownHostException) {
            CompilerResult.NetworkError(
                title = "No Internet Connection",
                message = "Cannot reach the online GCC compiler. Connect to Wi-Fi or mobile data and try again."
            )
        } catch (e: IOException) {
            CompilerResult.NetworkError(
                title = "Network Error",
                message = "Connection failed while contacting the compiler engine: ${e.localizedMessage ?: "Network unavailable"}."
            )
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun discoverWandboxCCompiler(): String? {
        return try {
            val res = wandboxApi.listCompilers()
            if (!res.isSuccessful) return null
            val list = res.body().orEmpty()
            list.firstOrNull {
                it.language.equals("C", ignoreCase = true) && it.name.startsWith("gcc-", ignoreCase = true)
            }?.name ?: list.firstOrNull {
                it.language.equals("C", ignoreCase = true)
            }?.name
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun runViaGodbolt(
        code: String,
        stdin: String,
        startTimeNs: Long
    ): CompilerResult? {
        val compilerIds = listOf("cg142", "cg132", "cclang1810")
        var lastNetworkError: CompilerResult.NetworkError? = null

        for (compilerId in compilerIds) {
            try {
                val response = godboltApi.compile(
                    compilerId = compilerId,
                    request = GodboltCompileRequest(
                        source = code,
                        lang = "c",
                        options = GodboltOptions(
                            userArguments = "-std=gnu17 -lm -fcommon",
                            executeParameters = GodboltExecuteParameters(
                                args = emptyList(),
                                stdin = stdin
                            ),
                            filters = GodboltFilters(execute = true)
                        )
                    )
                )

                if (!response.isSuccessful) {
                    lastNetworkError = CompilerResult.NetworkError(
                        title = "Compiler Server Unavailable (HTTP ${response.code()})",
                        message = "Backup GCC compiler returned HTTP ${response.code()}. Please try again in a moment."
                    )
                    continue
                }

                val body = response.body() ?: continue
                val elapsedMs = max(1L, (System.nanoTime() - startTimeNs) / 1_000_000L)
                val gccLabel = when (compilerId) {
                    "cg142" -> "GCC 14.2"
                    "cg132" -> "GCC 13.2"
                    else -> "Clang C"
                }

                val execResult = body.execResult
                val buildStderr = stripAnsi(
                    (execResult?.buildResult?.stderr ?: body.stderr)
                        .orEmpty()
                        .joinToString("\n") { it.text }
                ).trim()
                val buildCode = execResult?.buildResult?.code ?: body.code ?: 0
                val diagnostics = parseGccDiagnostics(buildStderr)

                if (buildCode != 0 || execResult?.didExecute == false) {
                    return CompilerResult.CompileError(
                        rawStderr = buildStderr.ifBlank { "Compilation failed with exit code $buildCode." },
                        diagnostics = diagnostics,
                        executionTimeMs = elapsedMs,
                        gccVersion = gccLabel
                    )
                }

                val stdout = stripAnsi(
                    execResult?.stdout.orEmpty().joinToString("\n") { it.text }
                )
                val stderr = stripAnsi(
                    execResult?.stderr.orEmpty().joinToString("\n") { it.text }
                )
                val runCode = execResult?.code ?: 0

                if (runCode != 0) {
                    return CompilerResult.RuntimeError(
                        stdout = stdout,
                        stderr = stderr,
                        exitCode = runCode,
                        signal = null,
                        friendlyHint = explainSignalOrExit(null, runCode),
                        executionTimeMs = elapsedMs,
                        gccVersion = gccLabel
                    )
                }

                return CompilerResult.Success(
                    stdout = stdout,
                    stderr = stderr,
                    compileWarnings = diagnostics,
                    exitCode = 0,
                    executionTimeMs = elapsedMs,
                    gccVersion = gccLabel
                )
            } catch (_: SocketTimeoutException) {
                return CompilerResult.NetworkError(
                    title = "Execution Timed Out",
                    message = "The compiler or program took too long to respond. Check for infinite loops or missing stdin values.",
                    isTimeout = true
                )
            } catch (_: UnknownHostException) {
                return CompilerResult.NetworkError(
                    title = "No Internet Connection",
                    message = "Cannot reach the online GCC compiler. Connect to Wi-Fi or mobile data and try again."
                )
            } catch (e: IOException) {
                lastNetworkError = CompilerResult.NetworkError(
                    title = "Network Error",
                    message = "Connection failed while contacting the compiler engine: ${e.localizedMessage ?: "Network unavailable"}."
                )
            } catch (_: Exception) {
                continue
            }
        }

        return lastNetworkError
    }

    private fun formatWandboxLabel(compilerId: String): String {
        return when {
            compilerId.equals("gcc-head-c", ignoreCase = true) -> "GCC C (Latest)"
            compilerId.startsWith("gcc-", ignoreCase = true) -> {
                val ver = compilerId.removePrefix("gcc-").removeSuffix("-c")
                "GCC $ver"
            }
            else -> compilerId.uppercase()
        }
    }

    companion object {
        private val ANSI_REGEX = Regex("""\u001B\[[0-9;]*[a-zA-Z]""")

        private val GCC_DIAGNOSTIC_REGEX = Regex(
            pattern = """^([^:\n]+):(\d+):(?:(\d+):)?\s*(fatal error|error|warning|note):\s*(.+)$""",
            options = setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE)
        )

        fun stripAnsi(input: String): String = ANSI_REGEX.replace(input, "")

        fun parseGccDiagnostics(stderr: String): List<CompilerDiagnostic> {
            val clean = stripAnsi(stderr)
            if (clean.isBlank()) return emptyList()
            return GCC_DIAGNOSTIC_REGEX.findAll(clean).mapNotNull { match ->
                val file = match.groupValues[1]
                if (file.contains("<cstudio_shim>")) return@mapNotNull null
                val line = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                val col = match.groupValues[3].toIntOrNull()
                val levelRaw = match.groupValues[4].lowercase()
                val severity = when {
                    levelRaw.contains("error") -> DiagnosticSeverity.ERROR
                    levelRaw.contains("warning") -> DiagnosticSeverity.WARNING
                    else -> DiagnosticSeverity.NOTE
                }
                val message = match.groupValues[5].trim()
                CompilerDiagnostic(
                    line = line,
                    column = col,
                    severity = severity,
                    message = message
                )
            }.distinctBy { Triple(it.line, it.severity, it.message) }.toList()
        }

        private fun explainSignalOrExit(signal: String?, exitCode: Int): String? {
            return when (signal?.uppercase()) {
                "SIGSEGV", "SEGMENTATION FAULT" -> "Segmentation Fault (SIGSEGV): Invalid memory access. Check array bounds, uninitialized pointers, or missing '&' in scanf()."
                "SIGFPE", "FLOATING POINT EXCEPTION" -> "Arithmetic Exception (SIGFPE): Division or modulo by zero."
                "SIGKILL", "KILLED" -> "Process Killed (SIGKILL): Execution exceeded time or memory limits (possible infinite loop)."
                "SIGABRT", "ABORTED" -> "Program Aborted (SIGABRT): Assertion failed or heap memory corruption."
                else -> if (exitCode != 0) "Program exited with non-zero status ($exitCode)." else null
            }
        }
    }
}
