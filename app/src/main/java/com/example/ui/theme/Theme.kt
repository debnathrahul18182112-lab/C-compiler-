package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class CStudioExtendedColors(
    val themeMode: AppThemeMode,
    val editorBackground: Color,
    val gutterBackground: Color,
    val terminalBackground: Color,
    val activeLineHighlight: Color,
    val elevatedSurface: Color,
    val textMuted: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val diagnosticError: Color,
    val diagnosticErrorContainer: Color,
    val modalScrim: Color,
    val accentHighlight: Color
)

private val ObsidianBlueColorScheme = darkColorScheme(
    primary = ObsidianPrimary,
    onPrimary = ObsidianOnPrimary,
    primaryContainer = ObsidianPrimaryContainer,
    onPrimaryContainer = ObsidianOnPrimaryContainer,
    secondary = ObsidianSecondary,
    onSecondary = Color(0xFF071A38),
    secondaryContainer = Color(0xFF172554),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = RunSuccess,
    onTertiary = RunSuccessOn,
    tertiaryContainer = RunSuccessContainer,
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = ObsidianBackground,
    onBackground = ObsidianOnBackground,
    surface = ObsidianSurface,
    onSurface = ObsidianOnBackground,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianOutline,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1C2438),
    error = DiagnosticError,
    onError = DiagnosticOnError,
    errorContainer = DiagnosticErrorContainer,
    onErrorContainer = DiagnosticOnErrorContainer,
    scrim = ModalScrimColor
)

private val AmoledGhostColorScheme = darkColorScheme(
    primary = AmoledPrimary,
    onPrimary = AmoledOnPrimary,
    primaryContainer = AmoledPrimaryContainer,
    onPrimaryContainer = AmoledOnPrimaryContainer,
    secondary = AmoledSecondary,
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF1F1F1F),
    onSecondaryContainer = Color(0xFFFAFAFA),
    tertiary = RunSuccess,
    onTertiary = RunSuccessOn,
    tertiaryContainer = RunSuccessContainer,
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = AmoledBackground,
    onBackground = AmoledOnBackground,
    surface = AmoledSurface,
    onSurface = AmoledOnBackground,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = AmoledOnSurfaceVariant,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurfaceVariant,
    surfaceContainerHigh = AmoledSurfaceHigh,
    surfaceContainerHighest = AmoledOutline,
    outline = AmoledOutline,
    outlineVariant = Color(0xFF1E1E1E),
    error = DiagnosticError,
    onError = DiagnosticOnError,
    errorContainer = DiagnosticErrorContainer,
    onErrorContainer = DiagnosticOnErrorContainer,
    scrim = ModalScrimColor
)

private val ObsidianBlueExtended = CStudioExtendedColors(
    themeMode = AppThemeMode.OBSIDIAN_BLUE,
    editorBackground = ObsidianBackground,
    gutterBackground = ObsidianSurface,
    terminalBackground = ObsidianBackground,
    activeLineHighlight = ObsidianActiveLine,
    elevatedSurface = ObsidianSurfaceHigh,
    textMuted = ObsidianTextMuted,
    success = RunSuccess,
    onSuccess = RunSuccessOn,
    successContainer = RunSuccessContainer,
    warning = WarningAmber,
    warningContainer = WarningAmberContainer,
    diagnosticError = DiagnosticError,
    diagnosticErrorContainer = DiagnosticErrorContainer,
    modalScrim = ModalScrimColor,
    accentHighlight = Color(0xFFA78BFA)
)

private val AmoledGhostExtended = CStudioExtendedColors(
    themeMode = AppThemeMode.AMOLED_GHOST,
    editorBackground = AmoledBackground,
    gutterBackground = AmoledSurface,
    terminalBackground = AmoledBackground,
    activeLineHighlight = AmoledActiveLine,
    elevatedSurface = AmoledSurfaceHigh,
    textMuted = AmoledTextMuted,
    success = RunSuccess,
    onSuccess = RunSuccessOn,
    successContainer = RunSuccessContainer,
    warning = WarningAmber,
    warningContainer = WarningAmberContainer,
    diagnosticError = DiagnosticError,
    diagnosticErrorContainer = DiagnosticErrorContainer,
    modalScrim = ModalScrimColor,
    accentHighlight = Color(0xFFE4E4E7)
)

val LocalCStudioColors = staticCompositionLocalOf { ObsidianBlueExtended }

@Composable
private fun animateThemeColor(target: Color, label: String): Color {
    return animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 260),
        label = label
    ).value
}

@Composable
private fun animatedColorSchemeFor(mode: AppThemeMode): ColorScheme {
    val target = when (mode) {
        AppThemeMode.OBSIDIAN_BLUE -> ObsidianBlueColorScheme
        AppThemeMode.AMOLED_GHOST -> AmoledGhostColorScheme
    }
    return target.copy(
        primary = animateThemeColor(target.primary, "primary"),
        onPrimary = animateThemeColor(target.onPrimary, "onPrimary"),
        primaryContainer = animateThemeColor(target.primaryContainer, "primaryContainer"),
        onPrimaryContainer = animateThemeColor(target.onPrimaryContainer, "onPrimaryContainer"),
        secondary = animateThemeColor(target.secondary, "secondary"),
        onSecondary = animateThemeColor(target.onSecondary, "onSecondary"),
        secondaryContainer = animateThemeColor(target.secondaryContainer, "secondaryContainer"),
        onSecondaryContainer = animateThemeColor(target.onSecondaryContainer, "onSecondaryContainer"),
        background = animateThemeColor(target.background, "background"),
        onBackground = animateThemeColor(target.onBackground, "onBackground"),
        surface = animateThemeColor(target.surface, "surface"),
        onSurface = animateThemeColor(target.onSurface, "onSurface"),
        surfaceVariant = animateThemeColor(target.surfaceVariant, "surfaceVariant"),
        onSurfaceVariant = animateThemeColor(target.onSurfaceVariant, "onSurfaceVariant"),
        surfaceContainerLowest = animateThemeColor(target.surfaceContainerLowest, "surfaceContainerLowest"),
        surfaceContainerLow = animateThemeColor(target.surfaceContainerLow, "surfaceContainerLow"),
        surfaceContainer = animateThemeColor(target.surfaceContainer, "surfaceContainer"),
        surfaceContainerHigh = animateThemeColor(target.surfaceContainerHigh, "surfaceContainerHigh"),
        surfaceContainerHighest = animateThemeColor(target.surfaceContainerHighest, "surfaceContainerHighest"),
        outline = animateThemeColor(target.outline, "outline"),
        outlineVariant = animateThemeColor(target.outlineVariant, "outlineVariant")
    )
}

@Composable
private fun animatedExtendedColorsFor(mode: AppThemeMode): CStudioExtendedColors {
    val target = when (mode) {
        AppThemeMode.OBSIDIAN_BLUE -> ObsidianBlueExtended
        AppThemeMode.AMOLED_GHOST -> AmoledGhostExtended
    }
    return target.copy(
        editorBackground = animateThemeColor(target.editorBackground, "editorBg"),
        gutterBackground = animateThemeColor(target.gutterBackground, "gutterBg"),
        terminalBackground = animateThemeColor(target.terminalBackground, "terminalBg"),
        activeLineHighlight = animateThemeColor(target.activeLineHighlight, "activeLine"),
        elevatedSurface = animateThemeColor(target.elevatedSurface, "elevatedSurface"),
        textMuted = animateThemeColor(target.textMuted, "textMuted"),
        accentHighlight = animateThemeColor(target.accentHighlight, "accentHighlight")
    )
}

@Composable
fun CStudioTheme(
    themeMode: AppThemeMode = AppThemeMode.OBSIDIAN_BLUE,
    content: @Composable () -> Unit
) {
    val colorScheme = animatedColorSchemeFor(themeMode)
    val extendedColors = animatedExtendedColorsFor(themeMode)

    CompositionLocalProvider(LocalCStudioColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CStudioTypography,
            content = content
        )
    }
}
