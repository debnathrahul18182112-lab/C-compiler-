package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Obsidian Blue (Default Dark Theme)
val ObsidianBackground = Color(0xFF07090F)
val ObsidianSurface = Color(0xFF101420)
val ObsidianSurfaceVariant = Color(0xFF171D2E)
val ObsidianSurfaceHigh = Color(0xFF1E263B)
val ObsidianOutline = Color(0xFF26304A)
val ObsidianPrimary = Color(0xFF3B82F6)
val ObsidianOnPrimary = Color(0xFFFFFFFF)
val ObsidianPrimaryContainer = Color(0xFF172554)
val ObsidianOnPrimaryContainer = Color(0xFFDBEAFE)
val ObsidianSecondary = Color(0xFF60A5FA)
val ObsidianOnBackground = Color(0xFFF1F5F9)
val ObsidianOnSurfaceVariant = Color(0xFF94A3B8)
val ObsidianTextMuted = Color(0xFF64748B)
val ObsidianActiveLine = Color(0xFF141B2D)

// AMOLED Ghost (Pure OLED Black Theme)
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF111111)
val AmoledSurfaceVariant = Color(0xFF1A1A1A)
val AmoledSurfaceHigh = Color(0xFF222222)
val AmoledOutline = Color(0xFF2A2A2A)
val AmoledPrimary = Color(0xFFFFFFFF)
val AmoledOnPrimary = Color(0xFF000000)
val AmoledPrimaryContainer = Color(0xFF262626)
val AmoledOnPrimaryContainer = Color(0xFFFFFFFF)
val AmoledSecondary = Color(0xFFD4D4D8)
val AmoledOnBackground = Color(0xFFFAFAFA)
val AmoledOnSurfaceVariant = Color(0xFF8E8E93)
val AmoledTextMuted = Color(0xFF636366)
val AmoledActiveLine = Color(0xFF141414)

// Semantic Status & Scrim Tokens
val RunSuccess = Color(0xFF22C55E)
val RunSuccessOn = Color(0xFF052E16)
val RunSuccessContainer = Color(0xFF0F2D1D)
val WarningAmber = Color(0xFFFBBF24)
val WarningAmberContainer = Color(0xFF2D220A)
val DiagnosticError = Color(0xFFF87171)
val DiagnosticErrorContainer = Color(0xFF2A1419)
val DiagnosticOnError = Color(0xFF450A0A)
val DiagnosticOnErrorContainer = Color(0xFFFECACA)
val ModalScrimColor = Color(0xA6000000)

// Crisp C Syntax Highlighting Palette (high-contrast on #07090F and #000000)
object CSyntaxColors {
    val DefaultText = Color(0xFFF1F5F9)
    val Keyword = Color(0xFF60A5FA)        // int, char, void, struct, const, static
    val ControlKeyword = Color(0xFF60A5FA) // if, else, for, while, return, switch, break
    val Preprocessor = Color(0xFF93C5FD)   // #include, #define, #ifdef
    val HeaderInclude = Color(0xFF34D399)  // <stdio.h>, "myheader.h"
    val TypeName = Color(0xFF38BDF8)       // size_t, FILE, bool, NULL, custom_t
    val StringLiteral = Color(0xFF34D399)  // "Hello, World!"
    val FormatSpecifier = Color(0xFFFBBF24)// %d, %s, \n, \t inside strings
    val NumberLiteral = Color(0xFFFBBF24)  // 42, 3.14, 0xFF
    val Comment = Color(0xFF64748B)        // // comment, /* block */
    val FunctionCall = Color(0xFFA78BFA)   // printf, scanf, main
    val Operator = Color(0xFFCBD5E1)
    val BracketMatchBg = Color(0x4D3B82F6)
    val BracketMatchFg = Color(0xFF93C5FD)
    val BracketErrorBg = Color(0x55F87171)
    val BracketErrorFg = Color(0xFFFCA5A5)
}
