package com.example.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

data class QuickSymbolItem(
    val id: String,
    val label: String,
    val insertText: String,
    val cursorOffsetFromInsertStart: Int,
    val wrapClosingText: String? = null,
    val contentDescription: String
)

object CEditorHelper {

    const val INDENT_SPACES = "    "

    val quickSymbols: List<QuickSymbolItem> = listOf(
        QuickSymbolItem(
            id = "tab",
            label = "Tab",
            insertText = INDENT_SPACES,
            cursorOffsetFromInsertStart = 4,
            contentDescription = "Insert 4 spaces indent"
        ),
        QuickSymbolItem(
            id = "braces",
            label = "{ }",
            insertText = "{}",
            cursorOffsetFromInsertStart = 1,
            wrapClosingText = "}",
            contentDescription = "Insert curly braces"
        ),
        QuickSymbolItem(
            id = "parens",
            label = "( )",
            insertText = "()",
            cursorOffsetFromInsertStart = 1,
            wrapClosingText = ")",
            contentDescription = "Insert parentheses"
        ),
        QuickSymbolItem(
            id = "brackets",
            label = "[ ]",
            insertText = "[]",
            cursorOffsetFromInsertStart = 1,
            wrapClosingText = "]",
            contentDescription = "Insert square brackets"
        ),
        QuickSymbolItem(
            id = "semicolon",
            label = ";",
            insertText = ";",
            cursorOffsetFromInsertStart = 1,
            contentDescription = "Insert semicolon"
        ),
        QuickSymbolItem(
            id = "hash",
            label = "#",
            insertText = "#",
            cursorOffsetFromInsertStart = 1,
            contentDescription = "Insert hash for preprocessor"
        ),
        QuickSymbolItem(
            id = "angle_brackets",
            label = "< >",
            insertText = "<>",
            cursorOffsetFromInsertStart = 1,
            wrapClosingText = ">",
            contentDescription = "Insert angle brackets"
        ),
        QuickSymbolItem(
            id = "quote",
            label = "\"",
            insertText = "\"\"",
            cursorOffsetFromInsertStart = 1,
            wrapClosingText = "\"",
            contentDescription = "Insert double quotes"
        ),
        QuickSymbolItem(
            id = "ampersand",
            label = "&",
            insertText = "&",
            cursorOffsetFromInsertStart = 1,
            contentDescription = "Insert ampersand address-of operator"
        ),
        QuickSymbolItem(
            id = "asterisk",
            label = "*",
            insertText = "*",
            cursorOffsetFromInsertStart = 1,
            contentDescription = "Insert asterisk pointer or multiply"
        ),
        QuickSymbolItem(
            id = "newline_escape",
            label = "\\n",
            insertText = "\\n",
            cursorOffsetFromInsertStart = 2,
            contentDescription = "Insert newline escape sequence"
        ),
        QuickSymbolItem(
            id = "percent",
            label = "%",
            insertText = "%",
            cursorOffsetFromInsertStart = 1,
            contentDescription = "Insert percent format or modulo operator"
        ),
        QuickSymbolItem(
            id = "arrow",
            label = "->",
            insertText = "->",
            cursorOffsetFromInsertStart = 2,
            contentDescription = "Insert pointer arrow operator"
        ),
        QuickSymbolItem(
            id = "equals",
            label = "=",
            insertText = "=",
            cursorOffsetFromInsertStart = 1,
            contentDescription = "Insert equals sign"
        )
    )

    /**
     * Applies smart C auto-indentation whenever the user inserts a single newline via Enter key.
     * - Preserves leading indentation of the current line.
     * - Adds 4 spaces after lines ending with '{'.
     * - Splits '{}' into an indented block when Enter is pressed right between '{' and '}'.
     */
    fun applySmartEdit(previous: TextFieldValue, updated: TextFieldValue): TextFieldValue {
        val oldText = previous.text
        val newText = updated.text

        // Detect single newline insertion
        if (newText.length == oldText.length + 1) {
            val cursor = updated.selection.start
            if (updated.selection.collapsed && cursor > 0 && newText[cursor - 1] == '\n') {
                val newlineIndex = cursor - 1
                val prevLineStart = newText.lastIndexOf('\n', newlineIndex - 1) + 1
                val prevLine = newText.substring(prevLineStart, newlineIndex)
                val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
                val trimmedPrev = prevLine.trimEnd()

                val charAfterNewline = newText.getOrNull(cursor)
                val opensBlock = trimmedPrev.endsWith("{")

                if (opensBlock && charAfterNewline == '}') {
                    // Expand "{|}" -> "{\n    |\n}"
                    val insertion = "$baseIndent$INDENT_SPACES\n$baseIndent"
                    val resultText = buildString(newText.length + insertion.length) {
                        append(newText, 0, cursor)
                        append(insertion)
                        append(newText, cursor, newText.length)
                    }
                    val targetCursor = cursor + baseIndent.length + INDENT_SPACES.length
                    return updated.copy(
                        text = resultText,
                        selection = TextRange(targetCursor)
                    )
                }

                val extraIndent = if (opensBlock) INDENT_SPACES else ""
                val indentToInsert = baseIndent + extraIndent
                if (indentToInsert.isNotEmpty()) {
                    val resultText = buildString(newText.length + indentToInsert.length) {
                        append(newText, 0, cursor)
                        append(indentToInsert)
                        append(newText, cursor, newText.length)
                    }
                    val targetCursor = cursor + indentToInsert.length
                    return updated.copy(
                        text = resultText,
                        selection = TextRange(targetCursor)
                    )
                }
            }
        }

        return updated
    }

    /**
     * Inserts a quick symbol at the active cursor position or wraps the selected text for paired symbols.
     */
    fun insertSymbol(current: TextFieldValue, symbol: QuickSymbolItem): TextFieldValue {
        val text = current.text
        val selStart = current.selection.min.coerceIn(0, text.length)
        val selEnd = current.selection.max.coerceIn(0, text.length)

        // Wrap non-empty selection if this is a paired symbol like { }, ( ), [ ], < >, "
        if (selStart != selEnd && symbol.wrapClosingText != null) {
            val openChar = symbol.insertText.substring(0, symbol.cursorOffsetFromInsertStart)
            val closeChar = symbol.wrapClosingText
            val selected = text.substring(selStart, selEnd)
            val newText = buildString {
                append(text, 0, selStart)
                append(openChar)
                append(selected)
                append(closeChar)
                append(text, selEnd, text.length)
            }
            return TextFieldValue(
                text = newText,
                selection = TextRange(
                    selStart + openChar.length,
                    selStart + openChar.length + selected.length
                )
            )
        }

        val newText = buildString {
            append(text, 0, selStart)
            append(symbol.insertText)
            append(text, selEnd, text.length)
        }
        val newCursor = (selStart + symbol.cursorOffsetFromInsertStart).coerceIn(0, newText.length)
        return TextFieldValue(
            text = newText,
            selection = TextRange(newCursor)
        )
    }

    /**
     * Computes 1-based (line, column) for the current cursor offset.
     */
    fun computeLineAndColumn(text: String, cursorOffset: Int): Pair<Int, Int> {
        val safeOffset = cursorOffset.coerceIn(0, text.length)
        var line = 1
        var lastNewlineIndex = -1
        for (i in 0 until safeOffset) {
            if (text[i] == '\n') {
                line++
                lastNewlineIndex = i
            }
        }
        val column = safeOffset - lastNewlineIndex
        return line to column
    }

    /**
     * Finds the starting character offset of a 1-based line number (for jumping to compiler errors).
     */
    fun offsetForLine(text: String, targetLine: Int): Int {
        if (targetLine <= 1 || text.isEmpty()) return 0
        var currentLine = 1
        for (i in text.indices) {
            if (text[i] == '\n') {
                currentLine++
                if (currentLine == targetLine) {
                    return (i + 1).coerceAtMost(text.length)
                }
            }
        }
        return text.length
    }

    private val BLOCK_COMMENT_REGEX = Regex("""/\*[\s\S]*?\*/""")
    private val LINE_COMMENT_REGEX = Regex("""//[^\n]*""")
    private val STRING_LITERAL_REGEX = Regex(""""(?:\\.|[^"\\])*"""")
    private val STDIN_CALL_REGEX = Regex("""\b(scanf|scanf_s|vscanf|getchar|gets)\s*\(|\b(fgets|getc|fscanf)\s*\([^;]*\bstdin\b""")
    private val PRINTF_PROMPT_REGEX = Regex("""\bprintf\s*\(\s*"((?:\\.|[^"\\])*)"\s*\)""")

    /**
     * Returns true if the C code calls scanf(), getchar(), fgets(..., stdin), etc.
     * Ignores comments and string literals so commented-out scanf() won't trigger prompts.
     */
    fun usesStandardInput(code: String): Boolean {
        val withoutComments = LINE_COMMENT_REGEX.replace(
            BLOCK_COMMENT_REGEX.replace(code, " "),
            " "
        )
        val withoutStrings = STRING_LITERAL_REGEX.replace(withoutComments, "\"\"")
        return STDIN_CALL_REGEX.containsMatchIn(withoutStrings)
    }

    /**
     * Extracts human-readable prompt strings (e.g. "Enter a number: ") from printf() calls
     * that precede input calls so the interactive Output console can display them cleanly.
     */
    fun extractInputPrompts(code: String): List<String> {
        val withoutComments = LINE_COMMENT_REGEX.replace(
            BLOCK_COMMENT_REGEX.replace(code, " "),
            " "
        )
        val inputMatch = STDIN_CALL_REGEX.find(withoutComments) ?: return emptyList()
        val beforeLastInput = withoutComments.substring(0, withoutComments.lastIndexOf("scanf").let { idx ->
            if (idx > inputMatch.range.first) idx else inputMatch.range.first
        }.coerceAtLeast(inputMatch.range.first))

        return PRINTF_PROMPT_REGEX.findAll(beforeLastInput)
            .map { match ->
                match.groupValues[1]
                    .replace("\\n", "\n")
                    .replace("\\t", "    ")
                    .replace("\\\"", "\"")
                    .trim()
            }
            .filter { it.isNotBlank() && !it.contains('%') }
            .distinct()
            .take(4)
            .toList()
    }
}
