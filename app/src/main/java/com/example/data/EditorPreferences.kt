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
    val lastFileName: String = "main.c"
)

class EditorPreferences(private val context: Context) {
    private object Keys {
        val FONT_SIZE_SP = floatPreferencesKey("editor_font_size_sp")
        val LAST_FILE_NAME = stringPreferencesKey("last_file_name")
    }

    val prefsFlow: Flow<SavedEditorPrefs> = context.cStudioDataStore.data.map { prefs ->
        SavedEditorPrefs(
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 14f).coerceIn(10f, 24f),
            lastFileName = prefs[Keys.LAST_FILE_NAME] ?: "main.c"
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
}
