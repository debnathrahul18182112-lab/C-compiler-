package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cStudioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "c_studio_prefs"
)

data class SavedEditorPrefs(
    val fontSizeSp: Float = 14f,
    val lastFileName: String = "main.c",
    val geminiApiKey: String = "",
    val geminiModel: String = AiCodeAssistant.DEFAULT_MODEL
)

class EditorPreferences(private val context: Context) {
    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("editor_font_size_sp")
        val LAST_FILE_NAME = stringPreferencesKey("last_file_name")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
    }

    val prefsFlow: Flow<SavedEditorPrefs> = context.cStudioDataStore.data.map { prefs ->
        SavedEditorPrefs(
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 14f).coerceIn(10f, 24f),
            lastFileName = prefs[Keys.LAST_FILE_NAME] ?: "main.c",
            geminiApiKey = prefs[Keys.GEMINI_API_KEY]?.trim().orEmpty(),
            geminiModel = AiCodeAssistant.normalizeModelId(prefs[Keys.GEMINI_MODEL])
        )
    }

    suspend fun saveFontSize(fontSizeSp: Float) {
        context.cStudioDataStore.edit { prefs ->
            prefs[Keys.FONT_SIZE_SP] = fontSizeSp.coerceIn(10f, 24f)
        }
    }

    suspend fun saveFileName(fileName: String) {
        context.cStudioDataStore.edit { prefs ->
            prefs[Keys.LAST_FILE_NAME] = fileName
        }
    }

    suspend fun saveGeminiApiKey(apiKey: String) {
        val sanitized = apiKey.trim()
        context.cStudioDataStore.edit { prefs ->
            if (sanitized.isEmpty()) {
                prefs.remove(Keys.GEMINI_API_KEY)
            } else {
                prefs[Keys.GEMINI_API_KEY] = sanitized
            }
        }
    }

    suspend fun saveGeminiModel(modelId: String) {
        val normalized = AiCodeAssistant.normalizeModelId(modelId)
        context.cStudioDataStore.edit { prefs ->
            prefs[Keys.GEMINI_MODEL] = normalized
        }
    }
}
