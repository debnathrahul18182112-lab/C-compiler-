package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * 100% Offline Pure-Kotlin C99/C11 Interpreter.
 * Creates a fresh isolated parser, memory heap, symbol table, and stdin reader on every Run
 * so there is zero stale state and zero network dependency.
 */
object OfflineCInterpreter {

    const val ENGINE_LABEL = "Offline C Engine"
    const val DEFAULT_MAX_STEPS = 500_000L
    const val DEFAULT_TIMEOUT_MS = 5_000L

    suspend fun execute(
        code: String,
        stdin: String,
        fileName: String = "main.c",
        maxSteps: Long = DEFAULT_MAX_STEPS,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS
    ): CompilerResult = withContext(Dispatchers.Default) {
        if (code.isBlank()) {
            return@withContext CompilerResult.ValidationError(
                "Editor is empty. Write some C code or select a starter template before running."
            )
        }

        val safeMaxSteps = maxSteps.coerceIn(10_000L, 10_000_000L)
        val safeTimeoutMs = timeoutMs.coerceIn(500L, 60_000L)
        val startNs = System.nanoTime()
        var activeEngine: CInterpreterEngine? = null

        try {
            // 1. Line-preserving C preprocessor
            val preprocessed = CPreprocessor.preprocess(code)

            // 2. Lexer with exact 1-based line & column numbers
            val tokens = CLexer.tokenize(preprocessed)

            // 3. Structural brace / paren balance quick-check & Recursive-Descent C99/C11 Parser
            val parser = CParser(tokens)
            val program = parser.parseProgram()

            // 4. Fresh isolated execution session
            val engine = CInterpreterEngine(
                program = program,
                rawStdin = stdin,
                maxSteps = safeMaxSteps,
                timeoutMs = safeTimeoutMs
            )
            activeEngine = engine
            val exitCode = engine.run()
            val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)

            val stdoutText = engine.stdout.toString()
            val stderrText = buildString {
                append(engine.stderr)
                if (engine.stdinWasExhausted) {
                    if (isNotEmpty()) append('\n')
                    append("Hint: Your program read past the end of stdin. Add values in the Input (stdin) tab before tapping Run.")
                }
            }

            if (exitCode != 0) {
                val hint = if (engine.stdinWasExhausted) {
                    "Program exited with code $exitCode because Input (stdin) ran out. Enter the required values in the Input (stdin) tab and run again."
                } else {
                    "Program exited with non-zero status ($exitCode)."
                }
                return@withContext CompilerResult.RuntimeError(
                    stdout = stdoutText,
                    stderr = stderrText,
                    exitCode = exitCode,
                    signal = null,
                    friendlyHint = hint,
                    executionTimeMs = elapsedMs,
                    gccVersion = ENGINE_LABEL
                )
            }

            CompilerResult.Success(
                stdout = stdoutText,
                stderr = stderrText,
                compileWarnings = emptyList(),
                exitCode = 0,
                executionTimeMs = elapsedMs,
                gccVersion = ENGINE_LABEL
            )
        } catch (err: CCompileException) {
            val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
            val safeFile = fileName.ifBlank { "main.c" }
            val formatted = "$safeFile:${err.line}:${err.column}: error: ${err.message}"
            val diag = CompilerDiagnostic(
                line = err.line.coerceAtLeast(1),
                column = err.column.coerceAtLeast(1),
                severity = DiagnosticSeverity.ERROR,
                message = err.message
            )
            CompilerResult.CompileError(
                rawStderr = formatted,
                diagnostics = listOf(diag),
                executionTimeMs = elapsedMs,
                gccVersion = ENGINE_LABEL
            )
        } catch (err: CRuntimeException) {
            val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
            CompilerResult.RuntimeError(
                stdout = activeEngine?.stdout?.toString().orEmpty(),
                stderr = "Line ${err.line}: ${err.message}",
                exitCode = 1,
                signal = err.signal,
                friendlyHint = err.message,
                executionTimeMs = elapsedMs,
                gccVersion = ENGINE_LABEL
            )
        } catch (err: StackOverflowError) {
            val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
            CompilerResult.RuntimeError(
                stdout = activeEngine?.stdout?.toString().orEmpty(),
                stderr = "Stack overflow during recursive execution.",
                exitCode = 139,
                signal = "SIGSEGV",
                friendlyHint = "Stack overflow: check that your recursive function has a valid base case.",
                executionTimeMs = elapsedMs,
                gccVersion = ENGINE_LABEL
            )
        } catch (err: Exception) {
            val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
            val msg = err.localizedMessage ?: "Unexpected execution error"
            CompilerResult.RuntimeError(
                stdout = activeEngine?.stdout?.toString().orEmpty(),
                stderr = msg,
                exitCode = 1,
                signal = null,
                friendlyHint = msg,
                executionTimeMs = elapsedMs,
                gccVersion = ENGINE_LABEL
            )
        }
    }
}
