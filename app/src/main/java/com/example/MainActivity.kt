package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.remote.EclipseRemoteManager
import com.example.ui.CStudioScreen
import com.example.ui.theme.CStudioTheme

class MainActivity : ComponentActivity() {

    private lateinit var eclipseRemoteManager: EclipseRemoteManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        eclipseRemoteManager = EclipseRemoteManager.getInstance(applicationContext)
        eclipseRemoteManager.refreshInBackground(lifecycleScope)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            CStudioTheme {
                CStudioScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        eclipseRemoteManager.refreshInBackground(lifecycleScope)
    }
}
