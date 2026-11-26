package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CStudioDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF042233),
    primaryContainer = ElectricCyanMuted,
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = TealAccent,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = RunEmerald,
    onTertiary = RunEmeraldDark,
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = ObsidianBase,
    onBackground = TextPrimary,
    surface = EditorSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedChrome,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = TerminalSurface,
    surfaceContainerLow = GutterSurface,
    surfaceContainer = ElevatedChrome,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF2D3342),
    outline = HairlineBorder,
    outlineVariant = Color(0xFF232834),
    error = ErrorCrimson,
    onError = Color(0xFF450A0A),
    errorContainer = ErrorCrimsonBg,
    onErrorContainer = Color(0xFFFECACA)
)

@Composable
fun CStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CStudioDarkColorScheme,
        typography = CStudioTypography,
        content = content
    )
}
