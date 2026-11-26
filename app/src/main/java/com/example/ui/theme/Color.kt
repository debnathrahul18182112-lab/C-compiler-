package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core VS Code Dark+ & Obsidian Surface Hierarchy
val ObsidianBase = Color(0xFF12151C)
val EditorSurface = Color(0xFF181B22)
val GutterSurface = Color(0xFF14171E)
val ElevatedChrome = Color(0xFF1E222C)
val SurfaceContainerHigh = Color(0xFF252A36)
val TerminalSurface = Color(0xFF0E1117)
val HairlineBorder = Color(0xFF2D3342)
val ActiveLineHighlight = Color(0xFF222836)

// Brand & Semantic Accents
val ElectricCyan = Color(0xFF38BDF8)
val ElectricCyanMuted = Color(0xFF0C4A6E)
val TealAccent = Color(0xFF2DD4BF)
val RunEmerald = Color(0xFF22C55E)
val RunEmeraldDark = Color(0xFF052E16)
val ErrorCrimson = Color(0xFFF87171)
val ErrorCrimsonBg = Color(0xFF3B151A)
val WarningAmber = Color(0xFFFBBF24)
val WarningAmberBg = Color(0xFF33260F)

// Text Hierarchy
val TextPrimary = Color(0xFFE6EDF3)
val TextSecondary = Color(0xFF9BA7B8)
val TextMuted = Color(0xFF6B7688)

// VS Code Dark+ C Syntax Highlighting Palette
object CSyntaxColors {
    val DefaultText = Color(0xFFD4D4D4)
    val Keyword = Color(0xFF569CD6)        // int, char, void, struct, const, static
    val ControlKeyword = Color(0xFFC586C0) // if, else, for, while, return, switch, break
    val Preprocessor = Color(0xFFC586C0)   // #include, #define, #ifdef
    val HeaderInclude = Color(0xFFCE9178)  // <stdio.h>, "myheader.h"
    val TypeName = Color(0xFF4EC9B0)       // size_t, FILE, bool, NULL, custom_t
    val StringLiteral = Color(0xFFCE9178)  // "Hello, World!"
    val FormatSpecifier = Color(0xFFD7BA7D)// %d, %s, \n, \t inside strings
    val NumberLiteral = Color(0xFFB5CEA8)  // 42, 3.14, 0xFF
    val Comment = Color(0xFF6A9955)        // // comment, /* block */
    val FunctionCall = Color(0xFFDCDCAA)   // printf, scanf, main
    val Operator = Color(0xFFD4D4D4)
    val BracketMatchBg = Color(0x4D38BDF8)
    val BracketMatchFg = Color(0xFF7DD3FC)
    val BracketErrorBg = Color(0x55F87171)
    val BracketErrorFg = Color(0xFFFCA5A5)
}
