package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.remote.EclipseRemoteManager
import com.example.ui.CStudioScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.CStudioTheme
import com.example.ui.theme.ThemeManager

class MainActivity : ComponentActivity() {

    private lateinit var eclipseRemoteManager: EclipseRemoteManager
    private lateinit var themeManager: ThemeManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        eclipseRemoteManager = EclipseRemoteManager.getInstance(applicationContext)
        themeManager = ThemeManager.getInstance(applicationContext)
        eclipseRemoteManager.refreshInBackground(lifecycleScope)

        val initialTheme = themeManager.resolveEffectiveTheme(eclipseRemoteManager.config.value)
        applySystemBarsForTheme(initialTheme)

        setContent {
            val remoteConfig by eclipseRemoteManager.config.collectAsStateWithLifecycle()
            val userSelectedTheme by themeManager.userSelectedTheme.collectAsStateWithLifecycle()
            val activeTheme = userSelectedTheme ?: themeManager.resolveEffectiveTheme(remoteConfig)

            SideEffect {
                applySystemBarsForTheme(activeTheme)
            }

            CStudioTheme(themeMode = activeTheme) {
                CStudioScreen(
                    activeThemeMode = activeTheme,
                    onSelectThemeMode = { selected ->
                        themeManager.setTheme(selected)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        eclipseRemoteManager.refreshInBackground(lifecycleScope)
    }

    private fun applySystemBarsForTheme(mode: AppThemeMode) {
        val barColor = when (mode) {
            AppThemeMode.OBSIDIAN_BLUE -> 0xFF07090F.toInt()
            AppThemeMode.AMOLED_GHOST -> Color.BLACK
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(barColor),
            navigationBarStyle = SystemBarStyle.dark(barColor)
        )
    }
}
