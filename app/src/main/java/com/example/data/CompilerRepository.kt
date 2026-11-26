package com.example.data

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
    private val apiService: PistonApiService = PistonApiService.create()
) {
    private val preferredVersion = "10.2.0"

    suspend fun compileAndRun(
        code: String,
        stdin: String,
        fileName: String
    ): CompilerResult = withContext(Dispatchers.IO) {
        if (code.isBlank()) {
            return@withContext CompilerResult.ValidationError(
                "Editor is empty. Write some C code or select a starter template before running."
            )
        }

        val safeFileName = if (fileName.endsWith(".c", ignoreCase = true)) {
            fileName
        } else {
            "$fileName.c"
        }

        val startTimeNs = System.nanoTime()

        try {
            var response = apiService.executeCode(
                PistonExecuteRequest(
                    language = "c",
                    version = preferredVersion,
                    files = listOf(PistonFile(name = safeFileName, content = code)),
                    stdin = stdin
                )
            )

            // If Piston reports version 10.2.0 is unavailable, retry with wildcard latest GCC
            if (!response.isSuccessful && response.code() == 400) {
                val errBody = response.errorBody()?.string().orEmpty()
                if (errBody.contains("runtime", ignoreCase = true) || errBody.contains("version", ignoreCase = true)) {
                    val latestVersion = resolveLatestCVersion() ?: "*"
                    response = apiService.executeCode(
                        PistonExecuteRequest(
                            language = "c",
                            version = latestVersion,
                            files = listOf(PistonFile(name = safeFileName, content = code)),
                            stdin = stdin
                        )
                    )
                }
            }

            val elapsedMs = max(1L, (System.nanoTime() - startTimeNs) / 1_000_000L)

            if (!response.isSuccessful) {
                val errorText = response.errorBody()?.string().orEmpty()
                return@withContext when (response.code()) {
                    429 -> CompilerResult.NetworkError(
                        title = "Rate Limit Reached",
                        message = "The public Piston compiler API is busy right now (HTTP 429). Wait a couple of seconds and tap Run again."
                    )
                    in 500..599 -> CompilerResult.NetworkError(
                        title = "Compiler Server Unavailable",
                        message = "The remote GCC compiler service returned HTTP ${response.code()}. Please try again in a moment."
                    )
                    else -> CompilerResult.NetworkError(
                        title = "Compiler Request Error (HTTP ${response.code()})",
                        message = errorText.ifBlank { "Unable to execute code on the remote compiler service." }
                    )
                }
            }

            val body = response.body()
            if (body == null) {
                return@withContext CompilerResult.NetworkError(
                    title = "Empty Server Response",
                    message = "The compiler server returned an empty payload. Please try running again."
                )
            }

            if (!body.message.isNullOrBlank() && body.compile == null && body.run == null) {
                return@withContext CompilerResult.NetworkError(
                    title = "Compiler Notice",
                    message = body.message
                )
            }

            val gccVersion = "GCC ${body.version ?: preferredVersion}"

            // 1. Check Compilation Stage
            val compileStage = body.compile
            val compileStderr = compileStage?.stderr.orEmpty().trim()
            val compileDiagnostics = parseGccDiagnostics(compileStderr)

            if (compileStage != null && (compileStage.code ?: 0) != 0) {
                val rawError = compileStderr.ifBlank {
                    compileStage.output.orEmpty().trim().ifBlank {
                        "Compilation failed with exit code ${compileStage.code}."
                    }
                }
                return@withContext CompilerResult.CompileError(
                    rawStderr = rawError,
                    diagnostics = compileDiagnostics,
                    executionTimeMs = elapsedMs,
                    gccVersion = gccVersion
                )
            }

            // 2. Check Runtime Stage
            val runStage = body.run
            if (runStage == null) {
                return@withContext CompilerResult.NetworkError(
                    title = "Missing Execution Output",
                    message = "Compilation completed, but no execution output was returned."
                )
            }

            val stdout = runStage.stdout.orEmpty()
            val stderr = runStage.stderr.orEmpty()
            val exitCode = runStage.code ?: 0
            val signal = runStage.signal

            if (signal != null || exitCode != 0) {
                val hint = explainSignalOrExit(signal, exitCode)
                return@withContext CompilerResult.RuntimeError(
                    stdout = stdout,
                    stderr = stderr,
                    exitCode = exitCode,
                    signal = signal,
                    friendlyHint = hint,
                    executionTimeMs = elapsedMs,
                    gccVersion = gccVersion
                )
            }

            CompilerResult.Success(
                stdout = stdout,
                stderr = stderr,
                compileWarnings = compileDiagnostics,
                exitCode = exitCode,
                executionTimeMs = elapsedMs,
                gccVersion = gccVersion
            )
        } catch (_: SocketTimeoutException) {
            CompilerResult.NetworkError(
                title = "Execution Timed Out",
                message = "The compiler or program took too long to respond. Check for infinite loops or missing values in Input (stdin) for scanf().",
                isTimeout = true
            )
        } catch (_: UnknownHostException) {
            CompilerResult.NetworkError(
                title = "No Internet Connection",
                message = "Cannot reach emkc.org to compile C code. Connect to Wi-Fi or mobile data and try again."
            )
        } catch (e: IOException) {
            CompilerResult.NetworkError(
                title = "Network Error",
                message = "Connection failed while contacting the compiler engine: ${e.localizedMessage ?: "Network unavailable"}."
            )
        } catch (e: Exception) {
            CompilerResult.NetworkError(
                title = "Unexpected Error",
                message = e.localizedMessage ?: "An unexpected error occurred during compilation."
            )
        }
    }

    private suspend fun resolveLatestCVersion(): String? {
        return try {
            val res = apiService.getRuntimes()
            if (res.isSuccessful) {
                res.body()?.firstOrNull { it.language.equals("c", ignoreCase = true) }?.version
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val GCC_DIAGNOSTIC_REGEX = Regex(
            pattern = """^[^:\n]+:(\d+):(?:(\d+):)?\s*(fatal error|error|warning|note):\s*(.+)$""",
            options = setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE)
        )

        fun parseGccDiagnostics(stderr: String): List<CompilerDiagnostic> {
            if (stderr.isBlank()) return emptyList()
            return GCC_DIAGNOSTIC_REGEX.findAll(stderr).mapNotNull { match ->
                val line = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val col = match.groupValues[2].toIntOrNull()
                val levelRaw = match.groupValues[3].lowercase()
                val severity = when {
                    levelRaw.contains("error") -> DiagnosticSeverity.ERROR
                    levelRaw.contains("warning") -> DiagnosticSeverity.WARNING
                    else -> DiagnosticSeverity.NOTE
                }
                val message = match.groupValues[4].trim()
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
                "SIGSEGV" -> "Segmentation Fault (SIGSEGV): Invalid memory access. Check array bounds, uninitialized pointers, or missing '&' in scanf()."
                "SIGFPE" -> "Arithmetic Exception (SIGFPE): Division or modulo by zero."
                "SIGKILL" -> "Process Killed (SIGKILL): Execution exceeded time or memory limits (possible infinite loop)."
                "SIGABRT" -> "Program Aborted (SIGABRT): Assertion failed or heap memory corruption."
                else -> if (exitCode != 0) "Program exited with non-zero status ($exitCode)." else null
            }
        }
    }
}
