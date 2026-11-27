package com.example.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

enum class SuggestionKind(val badge: String) {
    SNIPPET("SNIP"),
    FUNCTION("FUNC"),
    KEYWORD("KW"),
    PREPROCESSOR("HDR"),
    VARIABLE("VAR"),
    AI("AI")
}

data class AutocompleteSuggestion(
    val id: String,
    val label: String,
    val detail: String,
    val insertText: String,
    val cursorOffsetInInsert: Int,
    val kind: SuggestionKind,
    val isNextLineAi: Boolean = false
)

data class PrefixToken(
    val token: String,
    val startOffset: Int,
    val endOffset: Int
)

/**
 * Fast, zero-lag local C autocomplete engine for C-Studio.
 * Combines built-in C snippets, standard library functions, keywords, headers,
 * and dynamically extracted variable/function/macro symbols from the current file.
 */
object CAutocompleteEngine {

    private val cKeywordsSet = setOf(
        "auto", "break", "case", "char", "const", "continue", "default", "do",
        "double", "else", "enum", "extern", "float", "for", "goto", "if",
        "inline", "int", "long", "register", "restrict", "return", "short",
        "signed", "sizeof", "static", "struct", "switch", "typedef", "union",
        "unsigned", "void", "volatile", "while", "bool", "true", "false", "NULL",
        "size_t", "FILE"
    )

    private val builtInSuggestions: List<AutocompleteSuggestion> = listOf(
        // Core I/O & Common Snippets
        AutocompleteSuggestion(
            id = "snip_printf",
            label = "printf",
            detail = "printf(\"|\");",
            insertText = "printf(\"\");",
            cursorOffsetInInsert = 8, // inside ""
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_printf_nl",
            label = "printfn",
            detail = "printf(\"|\\n\");",
            insertText = "printf(\"\\n\");",
            cursorOffsetInInsert = 8,
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_scanf",
            label = "scanf",
            detail = "scanf(\"%d\", &|);",
            insertText = "scanf(\"%d\", &);",
            cursorOffsetInInsert = 13, // right after &
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_puts",
            label = "puts",
            detail = "puts(\"|\");",
            insertText = "puts(\"\");",
            cursorOffsetInInsert = 6,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "snip_fgets",
            label = "fgets",
            detail = "fgets(buf, sizeof(buf), stdin);",
            insertText = "fgets(, sizeof(), stdin);",
            cursorOffsetInInsert = 6,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "snip_getchar",
            label = "getchar",
            detail = "getchar()",
            insertText = "getchar()",
            cursorOffsetInInsert = 9,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "snip_putchar",
            label = "putchar",
            detail = "putchar(|);",
            insertText = "putchar();",
            cursorOffsetInInsert = 8,
            kind = SuggestionKind.FUNCTION
        ),

        // Control Flow Snippets
        AutocompleteSuggestion(
            id = "snip_for",
            label = "for",
            detail = "for (int i = 0; i < n; i++) { ... }",
            insertText = "for (int i = 0; i < ; i++) {\n    \n}",
            cursorOffsetInInsert = 20, // right after i < 
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_while",
            label = "while",
            detail = "while (cond) { ... }",
            insertText = "while () {\n    \n}",
            cursorOffsetInInsert = 7, // inside ()
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_do",
            label = "do",
            detail = "do { ... } while (cond);",
            insertText = "do {\n    \n} while ();",
            cursorOffsetInInsert = 9, // inside body
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_if",
            label = "if",
            detail = "if (cond) { ... }",
            insertText = "if () {\n    \n}",
            cursorOffsetInInsert = 4, // inside ()
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_ifelse",
            label = "ifelse",
            detail = "if (cond) { ... } else { ... }",
            insertText = "if () {\n    \n} else {\n    \n}",
            cursorOffsetInInsert = 4,
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_else",
            label = "else",
            detail = "else { ... }",
            insertText = "else {\n    \n}",
            cursorOffsetInInsert = 11,
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_elseif",
            label = "else if",
            detail = "else if (cond) { ... }",
            insertText = "else if () {\n    \n}",
            cursorOffsetInInsert = 9,
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_switch",
            label = "switch",
            detail = "switch (expr) { case ... }",
            insertText = "switch () {\n    case 1:\n        break;\n    default:\n        break;\n}",
            cursorOffsetInInsert = 8,
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_return",
            label = "return",
            detail = "return 0;",
            insertText = "return 0;",
            cursorOffsetInInsert = 9,
            kind = SuggestionKind.SNIPPET
        ),
        AutocompleteSuggestion(
            id = "snip_main",
            label = "main",
            detail = "int main(void) { ... }",
            insertText = "int main(void) {\n    \n    return 0;\n}",
            cursorOffsetInInsert = 21,
            kind = SuggestionKind.SNIPPET
        ),

        // Preprocessor & Standard Headers
        AutocompleteSuggestion(
            id = "hdr_stdio",
            label = "#include <stdio.h>",
            detail = "Standard I/O header",
            insertText = "#include <stdio.h>",
            cursorOffsetInInsert = 18,
            kind = SuggestionKind.PREPROCESSOR
        ),
        AutocompleteSuggestion(
            id = "hdr_stdlib",
            label = "#include <stdlib.h>",
            detail = "malloc, rand, exit",
            insertText = "#include <stdlib.h>",
            cursorOffsetInInsert = 19,
            kind = SuggestionKind.PREPROCESSOR
        ),
        AutocompleteSuggestion(
            id = "hdr_string",
            label = "#include <string.h>",
            detail = "strlen, strcpy, strcmp",
            insertText = "#include <string.h>",
            cursorOffsetInInsert = 19,
            kind = SuggestionKind.PREPROCESSOR
        ),
        AutocompleteSuggestion(
            id = "hdr_math",
            label = "#include <math.h>",
            detail = "sqrt, pow, sin, cos",
            insertText = "#include <math.h>",
            cursorOffsetInInsert = 17,
            kind = SuggestionKind.PREPROCESSOR
        ),
        AutocompleteSuggestion(
            id = "hdr_stdbool",
            label = "#include <stdbool.h>",
            detail = "bool, true, false",
            insertText = "#include <stdbool.h>",
            cursorOffsetInInsert = 20,
            kind = SuggestionKind.PREPROCESSOR
        ),
        AutocompleteSuggestion(
            id = "hdr_time",
            label = "#include <time.h>",
            detail = "time(), clock()",
            insertText = "#include <time.h>",
            cursorOffsetInInsert = 17,
            kind = SuggestionKind.PREPROCESSOR
        ),
        AutocompleteSuggestion(
            id = "hdr_ctype",
            label = "#include <ctype.h>",
            detail = "isalpha, isdigit, toupper",
            insertText = "#include <ctype.h>",
            cursorOffsetInInsert = 18,
            kind = SuggestionKind.PREPROCESSOR
        ),
        AutocompleteSuggestion(
            id = "hdr_define",
            label = "#define",
            detail = "Macro definition",
            insertText = "#define ",
            cursorOffsetInInsert = 8,
            kind = SuggestionKind.PREPROCESSOR
        ),

        // Standard Library Functions
        AutocompleteSuggestion(
            id = "fn_strlen",
            label = "strlen",
            detail = "size_t strlen(const char *s)",
            insertText = "strlen()",
            cursorOffsetInInsert = 7,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_strcpy",
            label = "strcpy",
            detail = "strcpy(dest, src);",
            insertText = "strcpy(, );",
            cursorOffsetInInsert = 7,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_strcmp",
            label = "strcmp",
            detail = "strcmp(s1, s2)",
            insertText = "strcmp(, )",
            cursorOffsetInInsert = 7,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_strcat",
            label = "strcat",
            detail = "strcat(dest, src);",
            insertText = "strcat(, );",
            cursorOffsetInInsert = 7,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_malloc",
            label = "malloc",
            detail = "malloc(size)",
            insertText = "malloc(sizeof() * )",
            cursorOffsetInInsert = 14,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_calloc",
            label = "calloc",
            detail = "calloc(n, sizeof(type))",
            insertText = "calloc(, sizeof())",
            cursorOffsetInInsert = 7,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_free",
            label = "free",
            detail = "free(ptr);",
            insertText = "free();",
            cursorOffsetInInsert = 5,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_sqrt",
            label = "sqrt",
            detail = "double sqrt(double x)",
            insertText = "sqrt()",
            cursorOffsetInInsert = 5,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_pow",
            label = "pow",
            detail = "double pow(base, exp)",
            insertText = "pow(, )",
            cursorOffsetInInsert = 4,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_abs",
            label = "abs",
            detail = "int abs(int x)",
            insertText = "abs()",
            cursorOffsetInInsert = 4,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_srand",
            label = "srand",
            detail = "srand(time(0));",
            insertText = "srand(time(0));",
            cursorOffsetInInsert = 15,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_rand",
            label = "rand",
            detail = "int rand(void)",
            insertText = "rand()",
            cursorOffsetInInsert = 6,
            kind = SuggestionKind.FUNCTION
        ),
        AutocompleteSuggestion(
            id = "fn_sizeof",
            label = "sizeof",
            detail = "sizeof(type_or_var)",
            insertText = "sizeof()",
            cursorOffsetInInsert = 7,
            kind = SuggestionKind.KEYWORD
        ),
        AutocompleteSuggestion(
            id = "fn_exit",
            label = "exit",
            detail = "exit(0);",
            insertText = "exit(0);",
            cursorOffsetInInsert = 8,
            kind = SuggestionKind.FUNCTION
        ),

        // Core Types & Keywords
        AutocompleteSuggestion("kw_int", "int", "Integer type", "int ", 4, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_float", "float", "Floating-point type", "float ", 6, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_double", "double", "Double precision float", "double ", 7, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_char", "char", "Character type", "char ", 5, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_void", "void", "Void type", "void ", 5, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_long", "long", "Long integer", "long ", 5, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_unsigned", "unsigned", "Unsigned modifier", "unsigned ", 9, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_const", "const", "Constant qualifier", "const ", 6, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_static", "static", "Static storage", "static ", 7, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_struct", "struct", "struct Name { ... };", "struct  {\n    \n};", 7, SuggestionKind.SNIPPET),
        AutocompleteSuggestion("kw_typedef", "typedef", "Type alias", "typedef ", 8, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_break", "break", "break;", "break;", 6, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_continue", "continue", "continue;", "continue;", 9, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_default", "default", "default:", "default:\n    ", 13, SuggestionKind.KEYWORD),
        AutocompleteSuggestion("kw_bool", "bool", "Boolean type", "bool ", 5, SuggestionKind.KEYWORD)
    )

    // Regexes for extracting user-declared symbols from the current C file
    private val macroRegex = Regex("""(?m)^\s*#\s*define\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val functionDeclRegex = Regex(
        """(?m)\b(?:(?:unsigned|signed|long|short|const|static|inline)\s+)*(?:int|void|float|double|char|long|short|bool|size_t|struct\s+\w+)\s*\*?\s*([A-Za-z_][A-Za-z0-9_]*)\s*\(([^;{}]*)\)"""
    )
    private val varDeclLineRegex = Regex(
        """\b(?:(?:unsigned|signed|long|short|const|static)\s+)*(?:int|float|double|char|bool|size_t)\s+([^;{}()\n]+)"""
    )
    private val paramDeclRegex = Regex(
        """\b(?:const\s+)?(?:unsigned\s+|signed\s+|long\s+|short\s+)*(?:int|float|double|char|bool|size_t)\s*\*?\s*([A-Za-z_][A-Za-z0-9_]*)"""
    )
    private val identStartRegex = Regex("""^\s*\*?\s*([A-Za-z_][A-Za-z0-9_]*)""")

    /**
     * Detects the partial identifier or preprocessor directive immediately preceding the cursor.
     * Returns null when cursor has a non-empty selection, sits inside a comment/string literal,
     * or has no active token being typed.
     */
    fun extractCurrentToken(text: String, cursorOffset: Int): PrefixToken? {
        if (text.isEmpty() || cursorOffset <= 0 || cursorOffset > text.length) return null
        if (isInsideStringOrComment(text, cursorOffset)) return null

        var start = cursorOffset
        while (start > 0 && isTokenChar(text[start - 1])) {
            start--
        }
        // Include leading '#' for preprocessor suggestions like #inc -> #include <stdio.h>
        if (start > 0 && text[start - 1] == '#') {
            start--
        }
        if (start == cursorOffset) return null

        val token = text.substring(start, cursorOffset)
        // Don't trigger on pure numbers (e.g. typing "123")
        if (token.first().isDigit()) return null
        return PrefixToken(token = token, startOffset = start, endOffset = cursorOffset)
    }

    /**
     * Produces ranked autocomplete suggestions for the current editor state, combining
     * built-in C snippets/keywords/functions with declared variables & functions in the file.
     */
    fun getSuggestions(
        code: String,
        cursorOffset: Int,
        maxResults: Int = 8
    ): List<AutocompleteSuggestion> {
        val prefix = extractCurrentToken(code, cursorOffset) ?: return emptyList()
        val query = prefix.token
        val queryLower = query.lowercase()

        val builtInLabels = builtInSuggestions.mapTo(HashSet()) { it.label.lowercase() }
        val fileSymbols = extractDeclaredSymbols(code, excludeWordAtCursor = query)
            .filterNot { it.label.lowercase() in builtInLabels }

        val combined = builtInSuggestions + fileSymbols

        // Filter and score matches: exact prefix > startsWith > contains
        return combined
            .mapNotNull { item ->
                val labelLower = item.label.lowercase()
                // Avoid suggesting the exact word the user already finished typing (unless it's a snippet that expands!)
                if (labelLower == queryLower && item.insertText.trim() == query) {
                    return@mapNotNull null
                }

                val matchRank = when {
                    labelLower.startsWith(queryLower) -> {
                        val kindBonus = when (item.kind) {
                            SuggestionKind.SNIPPET -> 0
                            SuggestionKind.VARIABLE -> 1
                            SuggestionKind.FUNCTION -> 2
                            SuggestionKind.PREPROCESSOR -> 3
                            SuggestionKind.KEYWORD -> 4
                            SuggestionKind.AI -> 5
                        }
                        kindBonus
                    }
                    query.length >= 2 && labelLower.contains(queryLower) -> 20
                    else -> return@mapNotNull null
                }
                item to matchRank
            }
            .sortedWith(compareBy<Pair<AutocompleteSuggestion, Int>> { it.second }.thenBy { it.first.label.length })
            .take(maxResults)
            .map { it.first }
    }

    /**
     * Extracts variable names, function names, and #define macros declared in the current file.
     */
    fun extractDeclaredSymbols(
        code: String,
        excludeWordAtCursor: String? = null
    ): List<AutocompleteSuggestion> {
        val stripped = stripCommentsAndStrings(code)
        val found = LinkedHashMap<String, AutocompleteSuggestion>()

        // 1. Macros (#define MAX 100)
        for (match in macroRegex.findAll(stripped)) {
            val name = match.groupValues[1]
            if (isUserSymbol(name, excludeWordAtCursor)) {
                found.putIfAbsent(
                    name,
                    AutocompleteSuggestion(
                        id = "sym_macro_$name",
                        label = name,
                        detail = "Macro in file",
                        insertText = name,
                        cursorOffsetInInsert = name.length,
                        kind = SuggestionKind.PREPROCESSOR
                    )
                )
            }
        }

        // 2. Function declarations & their parameters
        for (match in functionDeclRegex.findAll(stripped)) {
            val fnName = match.groupValues[1]
            val paramsRaw = match.groupValues[2]
            if (fnName != "main" && isUserSymbol(fnName, excludeWordAtCursor)) {
                val hasParams = paramsRaw.isNotBlank() && paramsRaw.trim() != "void"
                found[fnName] = AutocompleteSuggestion(
                    id = "sym_fn_$fnName",
                    label = fnName,
                    detail = "$fnName(${paramsRaw.trim().take(24)})",
                    insertText = "$fnName()",
                    cursorOffsetInInsert = if (hasParams) fnName.length + 1 else fnName.length + 2,
                    kind = SuggestionKind.FUNCTION
                )
            }
            for (pMatch in paramDeclRegex.findAll(paramsRaw)) {
                val paramName = pMatch.groupValues[1]
                if (isUserSymbol(paramName, excludeWordAtCursor)) {
                    found.putIfAbsent(
                        paramName,
                        AutocompleteSuggestion(
                            id = "sym_var_$paramName",
                            label = paramName,
                            detail = "Parameter in file",
                            insertText = paramName,
                            cursorOffsetInInsert = paramName.length,
                            kind = SuggestionKind.VARIABLE
                        )
                    )
                }
            }
        }

        // 3. Local & global variable declarations (including comma-separated lists like `int a, b = 0, sum;`)
        for (match in varDeclLineRegex.findAll(stripped)) {
            val declList = match.groupValues[1]
            val parts = splitTopLevelCommas(declList)
            for (part in parts) {
                val lhs = part.substringBefore('=').trim()
                val nameMatch = identStartRegex.find(lhs) ?: continue
                val varName = nameMatch.groupValues[1]
                if (isUserSymbol(varName, excludeWordAtCursor) && !found.containsKey(varName)) {
                    found[varName] = AutocompleteSuggestion(
                        id = "sym_var_$varName",
                        label = varName,
                        detail = "Variable in file",
                        insertText = varName,
                        cursorOffsetInInsert = varName.length,
                        kind = SuggestionKind.VARIABLE
                    )
                }
            }
        }

        return found.values.toList()
    }

    /**
     * Replaces the partially typed word (or inserts an AI next-line completion) and moves the
     * cursor cleanly to the snippet's target position, preserving current line indentation.
     */
    fun applySuggestion(
        current: TextFieldValue,
        suggestion: AutocompleteSuggestion
    ): TextFieldValue {
        val text = current.text
        val cursor = current.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0))
            .let { if (it == -1) 0 else it + 1 }
        val baseIndent = text.substring(lineStart, cursor).takeWhile { it == ' ' || it == '\t' }

        if (suggestion.isNextLineAi) {
            val cleanAi = suggestion.insertText.trimEnd()
            val prefixOnLine = text.substring(lineStart, cursor)
            val insertion = if (prefixOnLine.isBlank()) {
                // Cursor is already on an empty/indented line
                cleanAi.trimStart()
            } else {
                // Insert on next line matching indentation
                "\n$baseIndent${cleanAi.trimStart()}"
            }
            val newText = buildString(text.length + insertion.length) {
                append(text, 0, cursor)
                append(insertion)
                append(text, cursor, text.length)
            }
            val newCursor = (cursor + insertion.length).coerceIn(0, newText.length)
            return TextFieldValue(text = newText, selection = TextRange(newCursor))
        }

        val token = extractCurrentToken(text, cursor)
        val replaceStart = token?.startOffset ?: cursor
        val replaceEnd = token?.endOffset ?: cursor

        // Auto-indent multiline snippets so lines 2..N align with the active line's indentation
        val rawInsert = suggestion.insertText
        val rawCursorOffset = suggestion.cursorOffsetInInsert.coerceIn(0, rawInsert.length)
        val indentedBuilder = StringBuilder()
        var adjustedCursorOffset = rawCursorOffset
        var extraBeforeCursor = 0

        for (idx in rawInsert.indices) {
            val ch = rawInsert[idx]
            indentedBuilder.append(ch)
            if (ch == '\n' && baseIndent.isNotEmpty()) {
                indentedBuilder.append(baseIndent)
                if (idx < rawCursorOffset) {
                    extraBeforeCursor += baseIndent.length
                }
            }
        }
        adjustedCursorOffset += extraBeforeCursor
        val finalInsert = indentedBuilder.toString()

        val newText = buildString(text.length + finalInsert.length) {
            append(text, 0, replaceStart)
            append(finalInsert)
            append(text, replaceEnd, text.length)
        }
        val finalCursor = (replaceStart + adjustedCursorOffset).coerceIn(0, newText.length)
        return TextFieldValue(
            text = newText,
            selection = TextRange(finalCursor)
        )
    }

    private fun isTokenChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'

    private fun isUserSymbol(name: String, excludeWordAtCursor: String?): Boolean {
        if (name.length < 2) return false
        if (name in cKeywordsSet) return false
        if (excludeWordAtCursor != null && name == excludeWordAtCursor) return false
        return true
    }

    private fun splitTopLevelCommas(input: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in input.indices) {
            when (input[i]) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                ',' -> if (depth == 0) {
                    result.add(input.substring(start, i))
                    start = i + 1
                }
            }
        }
        if (start <= input.length) {
            result.add(input.substring(start))
        }
        return result
    }

    private fun isInsideStringOrComment(text: String, targetIndex: Int): Boolean {
        var i = 0
        var inLineComment = false
        var inBlockComment = false
        var inDoubleQuote = false
        var inSingleQuote = false

        val limit = targetIndex.coerceAtMost(text.length)
        while (i < limit) {
            val ch = text[i]
            val next = if (i + 1 < limit) text[i + 1] else '\u0000'
            when {
                inLineComment -> {
                    if (ch == '\n') inLineComment = false
                }
                inBlockComment -> {
                    if (ch == '*' && next == '/') {
                        inBlockComment = false
                        i++
                    }
                }
                inDoubleQuote -> {
                    if (ch == '\\') {
                        i++
                    } else if (ch == '"') {
                        inDoubleQuote = false
                    }
                }
                inSingleQuote -> {
                    if (ch == '\\') {
                        i++
                    } else if (ch == '\'') {
                        inSingleQuote = false
                    }
                }
                else -> {
                    when {
                        ch == '/' && next == '/' -> {
                            inLineComment = true
                            i++
                        }
                        ch == '/' && next == '*' -> {
                            inBlockComment = true
                            i++
                        }
                        ch == '"' -> inDoubleQuote = true
                        ch == '\'' -> inSingleQuote = true
                    }
                }
            }
            i++
        }
        return inLineComment || inBlockComment || inDoubleQuote || inSingleQuote
    }

    private fun stripCommentsAndStrings(code: String): String {
        val sb = StringBuilder(code.length)
        var i = 0
        val n = code.length
        while (i < n) {
            val ch = code[i]
            val next = if (i + 1 < n) code[i + 1] else '\u0000'
            when {
                ch == '/' && next == '/' -> {
                    i += 2
                    while (i < n && code[i] != '\n') i++
                }
                ch == '/' && next == '*' -> {
                    i += 2
                    while (i + 1 < n && !(code[i] == '*' && code[i + 1] == '/')) {
                        if (code[i] == '\n') sb.append('\n')
                        i++
                    }
                    i += 2
                }
                ch == '"' -> {
                    sb.append(' ')
                    i++
                    while (i < n && code[i] != '"') {
                        if (code[i] == '\\') i++
                        i++
                    }
                    i++
                }
                ch == '\'' -> {
                    sb.append(' ')
                    i++
                    while (i < n && code[i] != '\'') {
                        if (code[i] == '\\') i++
                        i++
                    }
                    i++
                }
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString()
    }
}
