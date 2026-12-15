package com.example.ui.theme

import android.content.Context
import android.content.SharedPreferences
import com.example.remote.EclipseRemoteConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(
    val prefKey: String,
    val displayName: String,
    val subtitle: String
) {
    OBSIDIAN_BLUE(
        prefKey = "obsidian_blue",
        displayName = "Obsidian Blue",
        subtitle = "Midnight navy surfaces with electric blue accents"
    ),
    AMOLED_GHOST(
        prefKey = "amoled_ghost",
        displayName = "AMOLED Ghost",
        subtitle = "Pure OLED black with high-contrast white accents"
    );

    companion object {
        fun fromKey(raw: String?): AppThemeMode? {
            return when (raw?.trim()?.lowercase()) {
                "obsidian_blue", "obsidian", "blue" -> OBSIDIAN_BLUE
                "amoled_ghost", "amoled", "ghost", "black" -> AMOLED_GHOST
                else -> null
            }
        }
    }
}

class ThemeManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _userSelectedTheme = MutableStateFlow(loadSavedTheme())
    val userSelectedTheme: StateFlow<AppThemeMode?> = _userSelectedTheme.asStateFlow()

    fun setTheme(mode: AppThemeMode) {
        prefs.edit().putString(KEY_SELECTED_THEME, mode.prefKey).apply()
        _userSelectedTheme.value = mode
    }

    fun resolveEffectiveTheme(remoteConfig: EclipseRemoteConfig): AppThemeMode {
        _userSelectedTheme.value?.let { return it }
        val obsidianEnabled = remoteConfig.isFlagEnabled("obsidian_theme_enabled", true)
        if (!obsidianEnabled) {
            return AppThemeMode.AMOLED_GHOST
        }
        val remoteDefault = remoteConfig.getVar("default_theme", AppThemeMode.OBSIDIAN_BLUE.prefKey)
        return AppThemeMode.fromKey(remoteDefault) ?: AppThemeMode.OBSIDIAN_BLUE
    }

    private fun loadSavedTheme(): AppThemeMode? {
        return AppThemeMode.fromKey(prefs.getString(KEY_SELECTED_THEME, null))
    }

    companion object {
        private const val PREFS_NAME = "cstudio_theme_prefs"
        private const val KEY_SELECTED_THEME = "selected_theme"

        @Volatile
        private var instance: ThemeManager? = null

        fun getInstance(context: Context): ThemeManager {
            return instance ?: synchronized(this) {
                instance ?: ThemeManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
