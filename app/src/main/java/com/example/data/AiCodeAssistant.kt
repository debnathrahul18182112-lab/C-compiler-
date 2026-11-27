package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiCodeAssistant"

enum class AiExplanationLanguage(val displayLabel: String, val promptInstruction: String) {
    ENGLISH("English", "simple, beginner-friendly English"),
    BENGALI("বাংলা", "simple, beginner-friendly Bengali (বাংলা) with C code terms kept in English")
}

data class AiNextLineSuggestion(
    val completion: String,
    val description: String
)

data class AiErrorFixResult(
    val lineNumber: Int,
    val explanation: String,
    val fixedLine: String,
    val fixedCode: String,
    val isOfflineFix: Boolean = false
)

sealed interface AiFixUiState {
    data object Idle : AiFixUiState
    data object Loading : AiFixUiState
    data class Success(val fix: AiErrorFixResult) : AiFixUiState
    data class Error(val message: String) : AiFixUiState
}

/**
 * Gemini AI assistant powered by Firebase AI Logic (App Check attested — no API key required).
 * Uses ultra-fast gemini-3.5-flash-lite with a 30s timeout for quick mobile IDE responses.
 */
class AiCodeAssistant {

    private val completionSchema = Schema.obj(
        properties = mapOf(
            "completion" to Schema.string(
                description = "A single concise next line of valid C code to insert at the cursor, without markdown fences."
            ),
            "description" to Schema.string(
                description = "A very short 3 to 6 word summary of what the suggested C line does."
            )
        )
    )

    private val errorFixSchema = Schema.obj(
        properties = mapOf(
            "lineNumber" to Schema.integer(
                description = "The exact 1-based line number in the user's C code where the main error occurred."
            ),
            "explanation" to Schema.string(
                description = "A short, beginner-friendly explanation of what is wrong and how to fix it."
            ),
            "fixedLine" to Schema.string(
                description = "The exact corrected version of the buggy line(s) for quick preview."
            ),
            "fixedCode" to Schema.string(
                description = "The complete, fully corrected C source file that compiles cleanly with GCC."
            )
        )
    )

    private val completionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
                responseSchema = completionSchema
            }
        )
    }

    private val errorFixerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.15f
                responseMimeType = "application/json"
                responseSchema = errorFixSchema
            }
        )
    }

    /**
     * Requests a fast, context-aware next-line C completion after the user pauses typing (~1.5s).
     */
    suspend fun suggestNextLine(code: String, cursorOffset: Int): Result<AiNextLineSuggestion?> {
        if (code.trim().length < 10) return Result.success(null)
        val safeCursor = cursorOffset.coerceIn(0, code.length)
        val beforeCursor = code.substring(0, safeCursor).takeLast(1400)
        val afterCursor = code.substring(safeCursor).take(500)

        val prompt = """
            C11 IDE autocomplete. Predict the single best next line of C code at <CURSOR>.
            Return raw C code only in `completion` (no markdown fences). Short 3-5 word `description`.
            Before:
            $beforeCursor<CURSOR>
            After:
            $afterCursor
        """.trimIndent()

        return try {
            val response = withTimeout(30_000L) {
                completionModel.generateContent(prompt)
            }
            val rawJson = response.text ?: return Result.success(null)
            val json = JSONObject(rawJson)
            val completion = json.optString("completion", "").trim()
            val description = json.optString("description", "AI next-line suggestion").trim()
            if (completion.isBlank()) {
                Result.success(null)
            } else {
                Result.success(
                    AiNextLineSuggestion(
                        completion = completion,
                        description = description.ifBlank { "AI context completion" }
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI autocomplete timed out", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI autocomplete failed", e)
            Result.failure(e)
        }
    }

    /**
     * Sends the user's C code + GCC error output to Gemini and parses the structured JSON fix.
     */
    suspend fun explainAndFixError(
        code: String,
        gccErrorOutput: String,
        focusLine: Int?,
        language: AiExplanationLanguage
    ): Result<AiErrorFixResult> {
        val numberedCode = code.lines()
            .mapIndexed { idx, line -> "${idx + 1}: $line" }
            .joinToString("\n")

        val focusHint = if (focusLine != null && focusLine > 0) {
            "Focus on line $focusLine and fix all GCC errors."
        } else {
            "Identify the primary error line and fix all GCC errors."
        }

        val prompt = """
            C programming debugger. $focusHint
            Write `explanation` in 2 short sentences in ${language.promptInstruction}.
            Return raw C code (no line numbers, no markdown fences) in `fixedLine` and `fixedCode`.

            Code:
            $numberedCode

            GCC Error:
            ${gccErrorOutput.take(1500)}
        """.trimIndent()

        return try {
            val response = withTimeout(30_000L) {
                errorFixerModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("Gemini returned an empty response."))

            val json = JSONObject(rawJson)
            val parsedLine = json.optInt("lineNumber", focusLine ?: 1).coerceAtLeast(1)
            val explanation = json.optString("explanation", "").trim()
            val fixedLine = json.optString("fixedLine", "").trimEnd()
            val fixedCode = json.optString("fixedCode", "").trimEnd()

            if (explanation.isBlank() || fixedCode.isBlank()) {
                Result.failure(IllegalStateException("AI response was missing fix details. Please retry."))
            } else {
                Result.success(
                    AiErrorFixResult(
                        lineNumber = parsedLine,
                        explanation = explanation,
                        fixedLine = fixedLine.ifBlank { fixedCode.lines().getOrNull(parsedLine - 1).orEmpty() },
                        fixedCode = fixedCode,
                        isOfflineFix = false
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI error fix timed out", e)
            Result.failure(
                IllegalStateException("Gemini AI timed out after 30 seconds. Check your internet and try again.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI error fix failed", e)
            val rawMsg = e.localizedMessage ?: "Could not reach Gemini AI right now."
            val userMsg = if (rawMsg.contains("App Check", ignoreCase = true)) {
                "$rawMsg\n\nTip: Sideloaded Debug APKs need a Release build or a registered App Check debug token in Firebase Console. Common C syntax errors are fixed automatically offline."
            } else {
                rawMsg
            }
            Result.failure(IllegalStateException(userMsg))
        }
    }
}
