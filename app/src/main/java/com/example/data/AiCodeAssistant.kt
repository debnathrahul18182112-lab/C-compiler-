package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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
    val isOfflineFix: Boolean = false,
    val fallbackNote: String? = null
)

sealed interface AiFixUiState {
    data object Idle : AiFixUiState
    data object Loading : AiFixUiState
    data class Success(val fix: AiErrorFixResult) : AiFixUiState
    data class Error(val message: String) : AiFixUiState
}

/**
 * Direct Gemini REST API client (no Firebase App Check dependency).
 * Uses current Gemini Flash models (gemini-3.5-flash-lite primary) with automatic
 * model fallback & /v1beta/models discovery so new API keys never hit deprecated-model errors.
 */
class AiCodeAssistant(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    @Volatile
    private var cachedWorkingModel: String = DEFAULT_MODEL_CANDIDATES.first()

    /**
     * Requests a fast, context-aware next-line C completion after the user pauses typing.
     * Silently returns null when no Gemini API key is configured.
     */
    suspend fun suggestNextLine(
        code: String,
        cursorOffset: Int,
        apiKey: String
    ): Result<AiNextLineSuggestion?> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank() || code.trim().length < 10) return Result.success(null)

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

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("completion", JSONObject().put("type", "STRING"))
                    put("description", JSONObject().put("type", "STRING"))
                }
            )
            put("required", JSONArray().put("completion").put("description"))
        }

        return try {
            val rawJson = callGeminiWithAutoFallback(
                apiKey = cleanKey,
                prompt = prompt,
                temperature = 0.2,
                responseSchema = schema
            )
            val json = parseJsonPayload(rawJson) ?: return Result.success(null)
            val completion = stripCodeFences(json.optString("completion", "")).trim()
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
            Log.w(TAG, "AI autocomplete timed out")
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI autocomplete failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Sends the user's C code + GCC error output to the Gemini REST API
     * and parses the structured JSON fix.
     */
    suspend fun explainAndFixError(
        code: String,
        gccErrorOutput: String,
        focusLine: Int?,
        language: AiExplanationLanguage,
        apiKey: String
    ): Result<AiErrorFixResult> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return Result.failure(
                IllegalStateException("No Gemini API key configured in Settings.")
            )
        }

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

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("lineNumber", JSONObject().put("type", "INTEGER"))
                    put("explanation", JSONObject().put("type", "STRING"))
                    put("fixedLine", JSONObject().put("type", "STRING"))
                    put("fixedCode", JSONObject().put("type", "STRING"))
                }
            )
            put(
                "required",
                JSONArray()
                    .put("lineNumber")
                    .put("explanation")
                    .put("fixedLine")
                    .put("fixedCode")
            )
        }

        return try {
            val rawJson = callGeminiWithAutoFallback(
                apiKey = cleanKey,
                prompt = prompt,
                temperature = 0.15,
                responseSchema = schema
            )
            val json = parseJsonPayload(rawJson)
                ?: return Result.failure(IllegalStateException("Gemini returned unreadable JSON."))

            val parsedLine = json.optInt("lineNumber", focusLine ?: 1).coerceAtLeast(1)
            val explanation = json.optString("explanation", "").trim()
            val fixedLine = stripCodeFences(json.optString("fixedLine", "")).trimEnd()
            val fixedCode = stripCodeFences(json.optString("fixedCode", "")).trimEnd()

            if (explanation.isBlank() || fixedCode.isBlank()) {
                Result.failure(IllegalStateException("AI response was missing fix details."))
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
            Log.w(TAG, "Gemini REST API timed out")
            Result.failure(IllegalStateException("Gemini API timed out."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini REST API failed: ${e.message}")
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gemini API request failed."))
        }
    }

    private suspend fun callGeminiWithAutoFallback(
        apiKey: String,
        prompt: String,
        temperature: Double,
        responseSchema: JSONObject
    ): String = withTimeout(30_000L) {
        withContext(Dispatchers.IO) {
            val tried = LinkedHashSet<String>()
            val queue = ArrayDeque<String>()

            // Start with last known working model, then ordered active defaults
            queue.add(cachedWorkingModel)
            DEFAULT_MODEL_CANDIDATES.forEach { if (it != cachedWorkingModel) queue.add(it) }

            var discoveredFromApi = false
            var lastError: Exception? = null

            while (queue.isNotEmpty()) {
                val modelId = queue.removeFirst()
                if (!tried.add(modelId)) continue

                try {
                    val text = executeGenerateContent(
                        apiKey = apiKey,
                        modelId = modelId,
                        prompt = prompt,
                        temperature = temperature,
                        responseSchema = responseSchema
                    )
                    cachedWorkingModel = modelId
                    return@withContext text
                } catch (e: ModelUnavailableException) {
                    lastError = e
                    Log.w(TAG, "Model $modelId unavailable: ${e.message}")
                    if (!discoveredFromApi) {
                        discoveredFromApi = true
                        discoverAvailableModels(apiKey)
                            .filterNot { tried.contains(it) }
                            .forEach { queue.addLast(it) }
                    }
                }
            }

            throw lastError ?: IllegalStateException("No available Gemini model responded.")
        }
    }

    private fun executeGenerateContent(
        apiKey: String,
        modelId: String,
        prompt: String,
        temperature: Double,
        responseSchema: JSONObject
    ): String {
        val requestPayload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", temperature)
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema)
                }
            )
        }

        val url = "$GEMINI_API_BASE/models/$modelId:generateContent"
        val requestBody = requestPayload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Accept", "application/json")
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMessage = extractApiErrorMessage(bodyStr)
                    ?: "Gemini API returned HTTP ${response.code}"
                if (isModelUnavailableError(response.code, apiMessage)) {
                    throw ModelUnavailableException(apiMessage)
                }
                throw IllegalStateException(apiMessage)
            }
            return extractCandidateText(bodyStr)
                ?: throw IllegalStateException("Gemini returned an empty response.")
        }
    }

    private fun discoverAvailableModels(apiKey: String): List<String> {
        return runCatching {
            val request = Request.Builder()
                .url("$GEMINI_API_BASE/models")
                .header("x-goog-api-key", apiKey)
                .header("Accept", "application/json")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                parseDiscoveredFlashModels(body)
            }
        }.getOrDefault(emptyList())
    }

    private class ModelUnavailableException(message: String) : IllegalStateException(message)

    companion object {
        const val GEMINI_API_KEY_URL = "https://aistudio.google.com/apikey"
        const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"

        val DEFAULT_MODEL_CANDIDATES = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-3.8-flash",
            "gemini-flash-latest"
        )

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun isModelUnavailableError(httpCode: Int, message: String): Boolean {
            if (httpCode == 404) return true
            val lower = message.lowercase()
            return lower.contains("no longer available") ||
                lower.contains("not found") ||
                lower.contains("deprecated") ||
                lower.contains("is not supported for generatecontent")
        }

        internal fun parseDiscoveredFlashModels(responseBody: String): List<String> {
            if (responseBody.isBlank()) return emptyList()
            val root = JSONObject(responseBody)
            val models = root.optJSONArray("models") ?: return emptyList()
            val flashCandidates = mutableListOf<String>()
            val otherGemini = mutableListOf<String>()

            for (i in 0 until models.length()) {
                val obj = models.optJSONObject(i) ?: continue
                val rawName = obj.optString("name", "").removePrefix("models/").trim()
                if (!rawName.startsWith("gemini-", ignoreCase = true)) continue
                val lower = rawName.lowercase()
                if (lower.contains("embedding") ||
                    lower.contains("imagen") ||
                    lower.contains("veo") ||
                    lower.contains("tts") ||
                    lower.contains("audio") ||
                    lower.contains("image") ||
                    lower.contains("robotics")
                ) continue

                val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                var supportsGenerate = false
                for (m in 0 until methods.length()) {
                    if (methods.optString(m) == "generateContent") {
                        supportsGenerate = true
                        break
                    }
                }
                if (!supportsGenerate) continue

                if (lower.contains("flash")) {
                    flashCandidates.add(rawName)
                } else {
                    otherGemini.add(rawName)
                }
            }

            // Prefer newest flash models first, then other gemini generateContent models
            return (flashCandidates.sortedDescending() + otherGemini.sortedDescending()).take(6)
        }

        internal fun extractCandidateText(responseBody: String): String? {
            if (responseBody.isBlank()) return null
            val root = JSONObject(responseBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val first = candidates.optJSONObject(0) ?: return null
            val content = first.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            for (i in 0 until parts.length()) {
                val text = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                if (text.isNotBlank()) return text
            }
            return null
        }

        internal fun extractApiErrorMessage(responseBody: String): String? {
            if (responseBody.isBlank()) return null
            return runCatching {
                JSONObject(responseBody)
                    .optJSONObject("error")
                    ?.optString("message", "")
                    ?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

        internal fun parseJsonPayload(raw: String): JSONObject? {
            val cleaned = stripCodeFences(raw).trim()
            if (cleaned.isBlank()) return null
            return runCatching { JSONObject(cleaned) }.getOrElse {
                val start = cleaned.indexOf('{')
                val end = cleaned.lastIndexOf('}')
                if (start >= 0 && end > start) {
                    runCatching { JSONObject(cleaned.substring(start, end + 1)) }.getOrNull()
                } else {
                    null
                }
            }
        }

        private fun stripCodeFences(text: String): String {
            var result = text.trim()
            if (result.startsWith("```")) {
                val firstNewline = result.indexOf('\n')
                if (firstNewline >= 0) {
                    result = result.substring(firstNewline + 1)
                }
            }
            if (result.endsWith("```")) {
                result = result.removeSuffix("```")
            }
            return result.trim()
        }
    }
}
