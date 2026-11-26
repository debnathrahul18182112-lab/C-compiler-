package com.example.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.theme.CSyntaxColors

private val C_TYPE_KEYWORDS = setOf(
    "auto", "char", "const", "double", "enum", "extern", "float", "inline",
    "int", "long", "register", "restrict", "short", "signed", "sizeof",
    "static", "struct", "typedef", "union", "unsigned", "void", "volatile",
    "_Bool", "_Complex", "_Imaginary"
)

private val C_CONTROL_KEYWORDS = setOf(
    "break", "case", "continue", "default", "do", "else", "for", "goto",
    "if", "return", "switch", "while"
)

private val C_STD_TYPES = setOf(
    "size_t", "ssize_t", "ptrdiff_t", "int8_t", "int16_t", "int32_t", "int64_t",
    "uint8_t", "uint16_t", "uint32_t", "uint64_t", "FILE", "NULL", "EOF",
    "bool", "true", "false", "stdin", "stdout", "stderr", "EXIT_SUCCESS", "EXIT_FAILURE"
)

private data class BracketMatchResult(
    val primaryIndex: Int,
    val matchedIndex: Int?
)

/**
 * High-performance single-pass C99/C11 lexer VisualTransformation with VS Code Dark+ styling
 * and live bracket-pair highlighting based on the active cursor position.
 */
class CSyntaxVisualTransformation(
    private val cursorOffset: Int
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = highlightCCode(text.text, cursorOffset)
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CSyntaxVisualTransformation) return false
        return cursorOffset == other.cursorOffset
    }

    override fun hashCode(): Int = cursorOffset

    companion object {
        fun highlightCCode(code: String, cursorOffset: Int): AnnotatedString {
            if (code.isEmpty()) return AnnotatedString("")

            // Track non-code spans (comments/strings) so bracket matcher ignores them
            val ignoredMask = BooleanArray(code.length)

            val annotated = buildAnnotatedString {
                append(code)
                addStyle(SpanStyle(color = CSyntaxColors.DefaultText), 0, code.length)

                val n = code.length
                var i = 0

                while (i < n) {
                    val ch = code[i]

                    // 1. Single-line comment // ...
                    if (ch == '/' && i + 1 < n && code[i + 1] == '/') {
                        val start = i
                        i += 2
                        while (i < n && code[i] != '\n') i++
                        markIgnored(ignoredMask, start, i)
                        addStyle(
                            SpanStyle(color = CSyntaxColors.Comment, fontStyle = FontStyle.Italic),
                            start,
                            i
                        )
                        continue
                    }

                    // 2. Multi-line block comment /* ... */
                    if (ch == '/' && i + 1 < n && code[i + 1] == '*') {
                        val start = i
                        i += 2
                        while (i < n) {
                            if (code[i] == '*' && i + 1 < n && code[i + 1] == '/') {
                                i += 2
                                break
                            }
                            i++
                        }
                        markIgnored(ignoredMask, start, i)
                        addStyle(
                            SpanStyle(color = CSyntaxColors.Comment, fontStyle = FontStyle.Italic),
                            start,
                            i
                        )
                        continue
                    }

                    // 3. String literal "..." with escape & printf format specifier highlights
                    if (ch == '"') {
                        val start = i
                        i++
                        while (i < n) {
                            if (code[i] == '\\' && i + 1 < n) {
                                i += 2
                                continue
                            }
                            if (code[i] == '"' || code[i] == '\n') {
                                if (code[i] == '"') i++
                                break
                            }
                            i++
                        }
                        markIgnored(ignoredMask, start, i)
                        addStyle(SpanStyle(color = CSyntaxColors.StringLiteral), start, i)
                        highlightStringEscapesAndFormats(code, start + 1, (i - 1).coerceAtLeast(start + 1))
                        continue
                    }

                    // 4. Char literal '...'
                    if (ch == '\'') {
                        val start = i
                        i++
                        while (i < n) {
                            if (code[i] == '\\' && i + 1 < n) {
                                i += 2
                                continue
                            }
                            if (code[i] == '\'' || code[i] == '\n') {
                                if (code[i] == '\'') i++
                                break
                            }
                            i++
                        }
                        markIgnored(ignoredMask, start, i)
                        addStyle(SpanStyle(color = CSyntaxColors.StringLiteral), start, i)
                        continue
                    }

                    // 5. Preprocessor directive (#include, #define, etc.)
                    if (ch == '#') {
                        val start = i
                        i++
                        while (i < n && (code[i] == ' ' || code[i] == '\t')) i++
                        val dirStart = i
                        while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                        val directive = code.substring(dirStart, i)
                        addStyle(SpanStyle(color = CSyntaxColors.Preprocessor), start, i)

                        // Highlight <header.h> after #include
                        if (directive == "include") {
                            while (i < n && (code[i] == ' ' || code[i] == '\t')) i++
                            if (i < n && code[i] == '<') {
                                val headerStart = i
                                i++
                                while (i < n && code[i] != '>' && code[i] != '\n') i++
                                if (i < n && code[i] == '>') i++
                                markIgnored(ignoredMask, headerStart, i)
                                addStyle(
                                    SpanStyle(color = CSyntaxColors.HeaderInclude),
                                    headerStart,
                                    i
                                )
                            }
                        }
                        continue
                    }

                    // 6. Numbers (decimal, hex 0x..., float)
                    if (ch.isDigit() || (ch == '.' && i + 1 < n && code[i + 1].isDigit())) {
                        val start = i
                        if (ch == '0' && i + 1 < n && (code[i + 1] == 'x' || code[i + 1] == 'X')) {
                            i += 2
                            while (i < n && (code[i].isDigit() || code[i] in 'a'..'f' || code[i] in 'A'..'F')) {
                                i++
                            }
                        } else {
                            while (i < n && (code[i].isDigit() || code[i] == '.')) i++
                            if (i < n && (code[i] == 'e' || code[i] == 'E')) {
                                i++
                                if (i < n && (code[i] == '+' || code[i] == '-')) i++
                                while (i < n && code[i].isDigit()) i++
                            }
                        }
                        while (i < n && code[i] in setOf('u', 'U', 'l', 'L', 'f', 'F')) i++
                        addStyle(SpanStyle(color = CSyntaxColors.NumberLiteral), start, i)
                        continue
                    }

                    // 7. Identifiers, Keywords, Standard Types, and Function Calls
                    if (ch.isLetter() || ch == '_') {
                        val start = i
                        while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                        val word = code.substring(start, i)

                        when {
                            word in C_CONTROL_KEYWORDS -> {
                                addStyle(
                                    SpanStyle(
                                        color = CSyntaxColors.ControlKeyword,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    start,
                                    i
                                )
                            }
                            word in C_TYPE_KEYWORDS -> {
                                addStyle(
                                    SpanStyle(
                                        color = CSyntaxColors.Keyword,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    start,
                                    i
                                )
                            }
                            word in C_STD_TYPES -> {
                                addStyle(SpanStyle(color = CSyntaxColors.TypeName), start, i)
                            }
                            else -> {
                                // Look ahead past optional whitespace for '(' -> function call/definition
                                var lookAhead = i
                                while (lookAhead < n && (code[lookAhead] == ' ' || code[lookAhead] == '\t')) {
                                    lookAhead++
                                }
                                if (lookAhead < n && code[lookAhead] == '(') {
                                    addStyle(SpanStyle(color = CSyntaxColors.FunctionCall), start, i)
                                }
                            }
                        }
                        continue
                    }

                    i++
                }

                // 8. Live Bracket Matching around cursor
                val bracketMatch = findMatchingBracket(code, cursorOffset, ignoredMask)
                if (bracketMatch != null) {
                    val primary = bracketMatch.primaryIndex
                    val partner = bracketMatch.matchedIndex
                    if (partner != null) {
                        val style = SpanStyle(
                            color = CSyntaxColors.BracketMatchFg,
                            background = CSyntaxColors.BracketMatchBg,
                            fontWeight = FontWeight.Bold
                        )
                        addStyle(style, primary, primary + 1)
                        addStyle(style, partner, partner + 1)
                    } else {
                        val errorStyle = SpanStyle(
                            color = CSyntaxColors.BracketErrorFg,
                            background = CSyntaxColors.BracketErrorBg,
                            fontWeight = FontWeight.Bold
                        )
                        addStyle(errorStyle, primary, primary + 1)
                    }
                }
            }

            return annotated
        }

        private fun AnnotatedString.Builder.highlightStringEscapesAndFormats(
            code: String,
            start: Int,
            end: Int
        ) {
            var j = start
            while (j < end) {
                val c = code[j]
                if (c == '\\' && j + 1 < end) {
                    addStyle(SpanStyle(color = CSyntaxColors.FormatSpecifier), j, j + 2)
                    j += 2
                    continue
                }
                if (c == '%' && j + 1 < end) {
                    var k = j + 1
                    if (code[k] == '%') {
                        addStyle(SpanStyle(color = CSyntaxColors.FormatSpecifier), j, j + 2)
                        j += 2
                        continue
                    }
                    // Flags, width, precision, length modifiers
                    while (k < end && code[k] in "-+ #0123456789.*hlLzjt") {
                        k++
                    }
                    if (k < end && code[k] in "diuoxXfFeEgGaAcspn") {
                        addStyle(SpanStyle(color = CSyntaxColors.FormatSpecifier), j, k + 1)
                        j = k + 1
                        continue
                    }
                }
                j++
            }
        }

        private fun markIgnored(mask: BooleanArray, start: Int, end: Int) {
            for (idx in start until end.coerceAtMost(mask.size)) {
                mask[idx] = true
            }
        }

        private fun findMatchingBracket(
            code: String,
            cursor: Int,
            ignoredMask: BooleanArray
        ): BracketMatchResult? {
            if (code.isEmpty()) return null
            val openBrackets = mapOf('(' to ')', '{' to '}', '[' to ']')
            val closeBrackets = mapOf(')' to '(', '}' to '{', ']' to '[')

            // Prefer bracket immediately before cursor, else immediately at cursor
            val candidates = listOf(cursor - 1, cursor).filter { it in code.indices && !ignoredMask[it] }
            val primaryIdx = candidates.firstOrNull { code[it] in openBrackets || code[it] in closeBrackets }
                ?: return null

            val ch = code[primaryIdx]
            if (ch in openBrackets) {
                val target = openBrackets.getValue(ch)
                var depth = 0
                for (i in primaryIdx until code.length) {
                    if (ignoredMask[i]) continue
                    if (code[i] == ch) depth++
                    else if (code[i] == target) {
                        depth--
                        if (depth == 0) return BracketMatchResult(primaryIdx, i)
                    }
                }
                return BracketMatchResult(primaryIdx, null)
            } else {
                val target = closeBrackets.getValue(ch)
                var depth = 0
                for (i in primaryIdx downTo 0) {
                    if (ignoredMask[i]) continue
                    if (code[i] == ch) depth++
                    else if (code[i] == target) {
                        depth--
                        if (depth == 0) return BracketMatchResult(primaryIdx, i)
                    }
                }
                return BracketMatchResult(primaryIdx, null)
            }
        }
    }
}
