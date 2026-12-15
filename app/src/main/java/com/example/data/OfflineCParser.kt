package com.example.data

import kotlin.math.max

/**
 * Compilation / syntax error thrown by the offline C frontend with exact 1-based line & column.
 */
internal class CCompileException(
    val line: Int,
    val column: Int,
    override val message: String
) : RuntimeException(message)

// =============================================================================
// C Type Representation
// =============================================================================

internal sealed class CType {
    data object Void : CType()
    data object Bool : CType()
    data object Char : CType()
    data object UChar : CType()
    data object Short : CType()
    data object UShort : CType()
    data object Int32 : CType()
    data object UInt32 : CType()
    data object Long64 : CType()
    data object ULong64 : CType()
    data object Float32 : CType()
    data object Float64 : CType()
    data class Pointer(val base: CType) : CType()
    data class Array(val element: CType, val length: Int) : CType()
    data class Struct(val name: String, val isUnion: Boolean = false) : CType()

    val isFloating: Boolean
        get() = this == Float32 || this == Float64

    val isUnsigned: Boolean
        get() = this == UChar || this == UShort || this == UInt32 || this == ULong64

    val isInteger: Boolean
        get() = this == Bool || this == Char || this == UChar ||
            this == Short || this == UShort || this == Int32 || this == UInt32 ||
            this == Long64 || this == ULong64

    val isNumeric: Boolean
        get() = isInteger || isFloating

    val isScalar: Boolean
        get() = isNumeric || this is Pointer
}

// =============================================================================
// AST Nodes
// =============================================================================

internal data class CProgram(
    val structs: Map<String, CStructDef>,
    val enumConstants: Map<String, Long>,
    val globalDecls: List<CVarDecl>,
    val functions: List<CFuncDef>
)

internal data class CStructFieldDef(
    val name: String,
    val baseType: CType,
    val arrayDimExprs: List<CExpr?> = emptyList(),
    val line: Int
)

internal data class CStructDef(
    val name: String,
    val isUnion: Boolean,
    val fields: List<CStructFieldDef>,
    val line: Int
)

internal data class CParamDef(
    val name: String,
    val type: CType,
    val arrayDimExprs: List<CExpr?> = emptyList(),
    val line: Int
)

internal data class CFuncDef(
    val name: String,
    val returnType: CType,
    val params: List<CParamDef>,
    val body: CStmt.Block,
    val line: Int
)

internal data class CVarDecl(
    val name: String,
    val baseType: CType,
    val arrayDimExprs: List<CExpr?> = emptyList(),
    val initializer: CInit? = null,
    val isStatic: Boolean = false,
    val isConst: Boolean = false,
    val line: Int
)

internal sealed class CInit {
    data class ExprInit(val expr: CExpr) : CInit()
    data class ListInit(val items: List<CInit>, val line: Int) : CInit()
}

internal sealed class CStmt(val line: Int) {
    class Block(val statements: List<CStmt>, line: Int) : CStmt(line)
    class VarDecls(val decls: List<CVarDecl>, line: Int) : CStmt(line)
    class ExprStmt(val expr: CExpr?, line: Int) : CStmt(line)
    class IfStmt(val condition: CExpr, val thenBranch: CStmt, val elseBranch: CStmt?, line: Int) : CStmt(line)
    class WhileStmt(val condition: CExpr, val body: CStmt, line: Int) : CStmt(line)
    class DoWhileStmt(val body: CStmt, val condition: CExpr, line: Int) : CStmt(line)
    class ForStmt(
        val initDecl: VarDecls?,
        val initExpr: CExpr?,
        val condition: CExpr?,
        val step: CExpr?,
        val body: CStmt,
        line: Int
    ) : CStmt(line)

    data class SwitchCase(val valueExpr: CExpr?, val statements: List<CStmt>, val line: Int)
    class SwitchStmt(val expr: CExpr, val cases: List<SwitchCase>, line: Int) : CStmt(line)
    class BreakStmt(line: Int) : CStmt(line)
    class ContinueStmt(line: Int) : CStmt(line)
    class ReturnStmt(val value: CExpr?, line: Int) : CStmt(line)
}

internal sealed class CExpr(val line: Int) {
    class IntLit(val value: Long, val type: CType, line: Int) : CExpr(line)
    class FloatLit(val value: Double, val isFloat32: Boolean, line: Int) : CExpr(line)
    class CharLit(val value: Int, line: Int) : CExpr(line)
    class StringLit(val value: String, line: Int) : CExpr(line)
    class Ident(val name: String, line: Int) : CExpr(line)
    class Unary(val op: String, val operand: CExpr, line: Int) : CExpr(line)
    class Postfix(val op: String, val operand: CExpr, line: Int) : CExpr(line)
    class Binary(val op: String, val left: CExpr, val right: CExpr, line: Int) : CExpr(line)
    class Assign(val op: String, val target: CExpr, val value: CExpr, line: Int) : CExpr(line)
    class Ternary(val cond: CExpr, val thenExpr: CExpr, val elseExpr: CExpr, line: Int) : CExpr(line)
    class Cast(val targetType: CType, val operand: CExpr, line: Int) : CExpr(line)
    class SizeofType(val targetType: CType, line: Int) : CExpr(line)
    class SizeofExpr(val operand: CExpr, line: Int) : CExpr(line)
    class Call(val name: String, val args: List<CExpr>, line: Int) : CExpr(line)
    class Index(val target: CExpr, val index: CExpr, line: Int) : CExpr(line)
    class Member(val target: CExpr, val field: String, val isPointer: Boolean, line: Int) : CExpr(line)
    class Comma(val left: CExpr, val right: CExpr, line: Int) : CExpr(line)
}

// =============================================================================
// Preprocessor (line-number preserving)
// =============================================================================

internal object CPreprocessor {
    private data class MacroDef(
        val name: String,
        val params: List<String>?,
        val body: String
    )

    private val BUILTIN_MACROS = mapOf(
        "NULL" to "0",
        "EOF" to "(-1)",
        "EXIT_SUCCESS" to "0",
        "EXIT_FAILURE" to "1",
        "true" to "1",
        "false" to "0",
        "INT_MAX" to "2147483647",
        "INT_MIN" to "(-2147483647 - 1)",
        "UINT_MAX" to "4294967295U",
        "SHRT_MAX" to "32767",
        "SHRT_MIN" to "(-32768)",
        "USHRT_MAX" to "65535",
        "CHAR_BIT" to "8",
        "CHAR_MAX" to "127",
        "CHAR_MIN" to "(-128)",
        "UCHAR_MAX" to "255",
        "LONG_MAX" to "9223372036854775807L",
        "LONG_MIN" to "(-9223372036854775807L - 1)",
        "LLONG_MAX" to "9223372036854775807LL",
        "LLONG_MIN" to "(-9223372036854775807LL - 1)",
        "RAND_MAX" to "32767",
        "M_PI" to "3.14159265358979323846",
        "M_E" to "2.71828182845904523536",
        "M_SQRT2" to "1.41421356237309504880"
    )

    fun preprocess(source: String): String {
        val noComments = stripCommentsPreservingLines(source)
        val rawLines = noComments.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val macros = LinkedHashMap<String, MacroDef>()
        BUILTIN_MACROS.forEach { (k, v) -> macros[k] = MacroDef(k, null, v) }

        val outLines = ArrayList<String>(rawLines.size)
        val condStack = ArrayDeque<Pair<Boolean, Boolean>>() // (currentlyActive, branchAlreadyTaken)

        var idx = 0
        while (idx < rawLines.size) {
            val line = rawLines[idx]
            val trimmed = line.trimStart()
            val isActive = condStack.all { it.first }

            if (trimmed.startsWith("#")) {
                // Join backslash-continued directive lines while preserving line count
                var combined = trimmed.substring(1).trimStart()
                var consumedLines = 1
                while (combined.endsWith("\\") && idx + consumedLines < rawLines.size) {
                    combined = combined.dropLast(1) + " " + rawLines[idx + consumedLines].trim()
                    consumedLines++
                }

                val parts = combined.split(Regex("\\s+"), limit = 2)
                val directive = parts[0]
                val rest = parts.getOrElse(1) { "" }.trim()

                when (directive) {
                    "ifdef" -> {
                        val name = rest.takeWhile { it.isLetterOrDigit() || it == '_' }
                        val cond = macros.containsKey(name)
                        condStack.addLast((isActive && cond) to cond)
                    }
                    "ifndef" -> {
                        val name = rest.takeWhile { it.isLetterOrDigit() || it == '_' }
                        val cond = !macros.containsKey(name)
                        condStack.addLast((isActive && cond) to cond)
                    }
                    "if" -> {
                        val cond = evalIfCond(rest, macros)
                        condStack.addLast((isActive && cond) to cond)
                    }
                    "elif" -> {
                        if (condStack.isNotEmpty()) {
                            val (_, taken) = condStack.removeLast()
                            val parentActive = condStack.all { it.first }
                            val cond = !taken && evalIfCond(rest, macros)
                            condStack.addLast((parentActive && cond) to (taken || cond))
                        }
                    }
                    "else" -> {
                        if (condStack.isNotEmpty()) {
                            val (_, taken) = condStack.removeLast()
                            val parentActive = condStack.all { it.first }
                            condStack.addLast((parentActive && !taken) to true)
                        }
                    }
                    "endif" -> {
                        if (condStack.isNotEmpty()) condStack.removeLast()
                    }
                    "define" -> {
                        if (isActive && rest.isNotEmpty()) {
                            parseDefine(rest)?.let { def -> macros[def.name] = def }
                        }
                    }
                    "undef" -> {
                        if (isActive && rest.isNotEmpty()) {
                            val name = rest.takeWhile { it.isLetterOrDigit() || it == '_' }
                            macros.remove(name)
                        }
                    }
                    // #include, #pragma, etc. are handled transparently
                }

                repeat(consumedLines) { outLines.add("") }
                idx += consumedLines
            } else {
                if (!isActive) {
                    outLines.add("")
                } else {
                    outLines.add(expandMacrosInLine(line, macros))
                }
                idx++
            }
        }
        return outLines.joinToString("\n")
    }

    private fun evalIfCond(expr: String, macros: Map<String, MacroDef>): Boolean {
        val trimmed = expr.trim()
        if (trimmed == "0") return false
        if (trimmed == "1") return true
        val definedRegex = Regex("""defined\s*\(\s*([A-Za-z_][A-Za-z0-9_]*)\s*\)|defined\s+([A-Za-z_][A-Za-z0-9_]*)""")
        val replaced = definedRegex.replace(trimmed) { m ->
            val id = m.groupValues[1].ifEmpty { m.groupValues[2] }
            if (macros.containsKey(id)) "1" else "0"
        }
        val expanded = expandMacrosInLine(replaced, macros).trim()
        if (expanded == "0" || expanded == "!1") return false
        val num = expanded.toLongOrNull()
        if (num != null) return num != 0L
        return true
    }

    private fun parseDefine(rest: String): MacroDef? {
        var i = 0
        while (i < rest.length && (rest[i].isLetterOrDigit() || rest[i] == '_')) i++
        if (i == 0) return null
        val name = rest.substring(0, i)
        if (i < rest.length && rest[i] == '(') {
            val closeIdx = rest.indexOf(')', i + 1)
            if (closeIdx < 0) return null
            val rawParams = rest.substring(i + 1, closeIdx).trim()
            val params = if (rawParams.isEmpty()) emptyList() else rawParams.split(',').map { it.trim() }
            val body = rest.substring(closeIdx + 1).trim()
            return MacroDef(name, params, body)
        }
        val body = rest.substring(i).trim()
        return MacroDef(name, null, body)
    }

    private fun expandMacrosInLine(line: String, macros: Map<String, MacroDef>): String {
        if (line.isBlank()) return line
        var current = line
        // Up to 4 expansion passes to handle nested macros without infinite recursion
        repeat(4) {
            val next = expandOnce(current, macros)
            if (next == current) return current
            current = next
        }
        return current
    }

    private fun expandOnce(text: String, macros: Map<String, MacroDef>): String {
        val sb = StringBuilder(text.length)
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]
            // Preserve string & char literals verbatim
            if (ch == '"' || ch == '\'') {
                val quote = ch
                sb.append(ch)
                i++
                while (i < n) {
                    val c = text[i]
                    sb.append(c)
                    i++
                    if (c == '\\' && i < n) {
                        sb.append(text[i])
                        i++
                    } else if (c == quote) {
                        break
                    }
                }
                continue
            }
            if (ch.isLetter() || ch == '_') {
                val start = i
                while (i < n && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                val word = text.substring(start, i)
                val macro = macros[word]
                if (macro == null) {
                    sb.append(word)
                } else if (macro.params == null) {
                    sb.append(macro.body)
                } else {
                    // Function-like macro: expect '('
                    var look = i
                    while (look < n && (text[look] == ' ' || text[look] == '\t')) look++
                    if (look < n && text[look] == '(') {
                        val (args, endIdx) = parseMacroArgs(text, look)
                        if (args != null && args.size == macro.params.size) {
                            sb.append(substituteMacroParams(macro.body, macro.params, args))
                            i = endIdx
                        } else {
                            sb.append(word)
                        }
                    } else {
                        sb.append(word)
                    }
                }
                continue
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun parseMacroArgs(text: String, openParenIdx: Int): Pair<List<String>?, Int> {
        val args = mutableListOf<String>()
        var i = openParenIdx + 1
        var depth = 1
        var argStart = i
        while (i < text.length && depth > 0) {
            val c = text[i]
            when {
                c == '"' || c == '\'' -> {
                    val q = c
                    i++
                    while (i < text.length) {
                        if (text[i] == '\\') i += 2
                        else if (text[i] == q) { i++; break }
                        else i++
                    }
                    continue
                }
                c == '(' -> depth++
                c == ')' -> {
                    depth--
                    if (depth == 0) {
                        val seg = text.substring(argStart, i).trim()
                        if (args.isNotEmpty() || seg.isNotEmpty()) args.add(seg)
                        return args to (i + 1)
                    }
                }
                c == ',' && depth == 1 -> {
                    args.add(text.substring(argStart, i).trim())
                    argStart = i + 1
                }
            }
            i++
        }
        return null to openParenIdx
    }

    private fun substituteMacroParams(body: String, params: List<String>, args: List<String>): String {
        val map = params.zip(args).toMap()
        val sb = StringBuilder(body.length)
        var i = 0
        while (i < body.length) {
            val c = body[i]
            if (c == '"' || c == '\'') {
                val q = c
                sb.append(c); i++
                while (i < body.length) {
                    sb.append(body[i])
                    if (body[i] == '\\' && i + 1 < body.length) {
                        sb.append(body[i + 1]); i += 2
                    } else if (body[i] == q) {
                        i++; break
                    } else i++
                }
                continue
            }
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < body.length && (body[i].isLetterOrDigit() || body[i] == '_')) i++
                val w = body.substring(start, i)
                sb.append(map[w] ?: w)
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun stripCommentsPreservingLines(src: String): String {
        val sb = StringBuilder(src.length)
        var i = 0
        val n = src.length
        while (i < n) {
            val c = src[i]
            if (c == '"' || c == '\'') {
                val q = c
                sb.append(c); i++
                while (i < n) {
                    val ch = src[i]
                    sb.append(ch); i++
                    if (ch == '\\' && i < n) {
                        sb.append(src[i]); i++
                    } else if (ch == q || ch == '\n') {
                        break
                    }
                }
                continue
            }
            if (c == '/' && i + 1 < n && src[i + 1] == '/') {
                i += 2
                while (i < n && src[i] != '\n') i++
                continue
            }
            if (c == '/' && i + 1 < n && src[i + 1] == '*') {
                i += 2
                while (i < n) {
                    if (src[i] == '*' && i + 1 < n && src[i + 1] == '/') {
                        i += 2
                        break
                    }
                    if (src[i] == '\n') sb.append('\n')
                    i++
                }
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }
}

// =============================================================================
// Lexer
// =============================================================================

internal enum class CTokenKind {
    IDENT, INT_LIT, FLOAT_LIT, CHAR_LIT, STRING_LIT,
    LPAREN, RPAREN, LBRACE, RBRACE, LBRACKET, RBRACKET,
    SEMICOLON, COMMA, DOT, ARROW, QUESTION, COLON,
    PLUS, MINUS, STAR, SLASH, PERCENT,
    PLUS_PLUS, MINUS_MINUS,
    AMP, PIPE, CARET, TILDE, BANG,
    AMP_AMP, PIPE_PIPE,
    LT, LE, GT, GE, EQ_EQ, BANG_EQ,
    SHL, SHR,
    ASSIGN, PLUS_ASSIGN, MINUS_ASSIGN, STAR_ASSIGN, SLASH_ASSIGN, PERCENT_ASSIGN,
    AMP_ASSIGN, PIPE_ASSIGN, CARET_ASSIGN, SHL_ASSIGN, SHR_ASSIGN,
    EOF
}

internal data class CToken(
    val kind: CTokenKind,
    val text: String,
    val line: Int,
    val col: Int,
    val intVal: Long = 0L,
    val floatVal: Double = 0.0,
    val isUnsigned: Boolean = false,
    val isLong: Boolean = false,
    val isFloat32: Boolean = false
)

internal object CLexer {
    fun tokenize(source: String): List<CToken> {
        val tokens = ArrayList<CToken>(source.length / 4 + 16)
        var i = 0
        val n = source.length
        var line = 1
        var col = 1

        while (i < n) {
            val ch = source[i]
            if (ch == '\n') {
                line++; col = 1; i++
                continue
            }
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\u000C') {
                col++; i++
                continue
            }

            val startCol = col

            // String literal
            if (ch == '"') {
                val startLine = line
                i++; col++
                val sb = StringBuilder()
                var closed = false
                while (i < n) {
                    val c = source[i]
                    if (c == '\n') break
                    if (c == '"') {
                        i++; col++; closed = true; break
                    }
                    if (c == '\\') {
                        i++; col++
                        if (i >= n) break
                        val (decoded, consumed) = decodeEscape(source, i)
                        sb.append(decoded)
                        i += consumed
                        col += consumed
                    } else {
                        sb.append(c); i++; col++
                    }
                }
                if (!closed) {
                    throw CCompileException(startLine, startCol, "unterminated string literal")
                }
                // Merge adjacent string literals ("a" "b" -> "ab")
                if (tokens.isNotEmpty() && tokens.last().kind == CTokenKind.STRING_LIT) {
                    val prev = tokens.removeAt(tokens.lastIndex)
                    tokens.add(prev.copy(text = prev.text + sb.toString()))
                } else {
                    tokens.add(CToken(CTokenKind.STRING_LIT, sb.toString(), startLine, startCol))
                }
                continue
            }

            // Char literal
            if (ch == '\'') {
                val startLine = line
                i++; col++
                if (i >= n || source[i] == '\n') {
                    throw CCompileException(startLine, startCol, "unterminated character literal")
                }
                val charCode: Int
                if (source[i] == '\\') {
                    i++; col++
                    if (i >= n) throw CCompileException(startLine, startCol, "unterminated character literal")
                    val (decoded, consumed) = decodeEscape(source, i)
                    charCode = decoded.code
                    i += consumed; col += consumed
                } else {
                    charCode = source[i].code
                    i++; col++
                }
                if (i >= n || source[i] != '\'') {
                    throw CCompileException(startLine, startCol, "missing terminating ' character")
                }
                i++; col++
                tokens.add(CToken(CTokenKind.CHAR_LIT, charCode.toChar().toString(), startLine, startCol, intVal = charCode.toLong()))
                continue
            }

            // Number literal
            if (ch.isDigit() || (ch == '.' && i + 1 < n && source[i + 1].isDigit())) {
                val start = i
                var isFloat = false
                if (ch == '0' && i + 1 < n && (source[i + 1] == 'x' || source[i + 1] == 'X')) {
                    i += 2; col += 2
                    val hexStart = i
                    while (i < n && (source[i].isDigit() || source[i] in 'a'..'f' || source[i] in 'A'..'F')) {
                        i++; col++
                    }
                    if (i == hexStart) throw CCompileException(line, startCol, "invalid hexadecimal literal")
                    val hexText = source.substring(hexStart, i)
                    var isU = false; var isL = false
                    while (i < n && source[i] in "uUlL") {
                        if (source[i] == 'u' || source[i] == 'U') isU = true
                        if (source[i] == 'l' || source[i] == 'L') isL = true
                        i++; col++
                    }
                    val v = hexText.toULongOrNull(16)?.toLong()
                        ?: throw CCompileException(line, startCol, "hex literal overflow: 0x$hexText")
                    tokens.add(CToken(CTokenKind.INT_LIT, source.substring(start, i), line, startCol, intVal = v, isUnsigned = isU, isLong = isL))
                    continue
                }
                if (ch == '0' && i + 1 < n && (source[i + 1] == 'b' || source[i + 1] == 'B')) {
                    i += 2; col += 2
                    val binStart = i
                    while (i < n && (source[i] == '0' || source[i] == '1')) { i++; col++ }
                    val binText = source.substring(binStart, i)
                    while (i < n && source[i] in "uUlL") { i++; col++ }
                    val v = binText.toULongOrNull(2)?.toLong()
                        ?: throw CCompileException(line, startCol, "invalid binary literal")
                    tokens.add(CToken(CTokenKind.INT_LIT, source.substring(start, i), line, startCol, intVal = v))
                    continue
                }

                while (i < n && source[i].isDigit()) { i++; col++ }
                if (i < n && source[i] == '.') {
                    isFloat = true
                    i++; col++
                    while (i < n && source[i].isDigit()) { i++; col++ }
                }
                if (i < n && (source[i] == 'e' || source[i] == 'E')) {
                    isFloat = true
                    i++; col++
                    if (i < n && (source[i] == '+' || source[i] == '-')) { i++; col++ }
                    while (i < n && source[i].isDigit()) { i++; col++ }
                }
                val numPart = source.substring(start, i)
                var isF32 = false; var isU = false; var isL = false
                while (i < n && source[i] in "fFuUlL") {
                    when (source[i]) {
                        'f', 'F' -> { isFloat = true; isF32 = true }
                        'u', 'U' -> isU = true
                        'l', 'L' -> isL = true
                    }
                    i++; col++
                }
                val raw = source.substring(start, i)
                if (isFloat) {
                    val d = numPart.toDoubleOrNull()
                        ?: throw CCompileException(line, startCol, "invalid floating-point constant '$raw'")
                    tokens.add(CToken(CTokenKind.FLOAT_LIT, raw, line, startCol, floatVal = d, isFloat32 = isF32))
                } else {
                    val v = if (numPart.length > 1 && numPart.startsWith("0") && numPart.all { it in '0'..'7' }) {
                        numPart.toULongOrNull(8)?.toLong()
                    } else {
                        numPart.toULongOrNull(10)?.toLong()
                    } ?: throw CCompileException(line, startCol, "invalid integer constant '$raw'")
                    tokens.add(CToken(CTokenKind.INT_LIT, raw, line, startCol, intVal = v, isUnsigned = isU, isLong = isL))
                }
                continue
            }

            // Identifier / keyword
            if (ch.isLetter() || ch == '_') {
                val start = i
                while (i < n && (source[i].isLetterOrDigit() || source[i] == '_')) {
                    i++; col++
                }
                tokens.add(CToken(CTokenKind.IDENT, source.substring(start, i), line, startCol))
                continue
            }

            // 3-char operators
            val rem = n - i
            if (rem >= 3) {
                val three = source.substring(i, i + 3)
                val kind3 = when (three) {
                    "<<=" -> CTokenKind.SHL_ASSIGN
                    ">>=" -> CTokenKind.SHR_ASSIGN
                    else -> null
                }
                if (kind3 != null) {
                    tokens.add(CToken(kind3, three, line, startCol))
                    i += 3; col += 3
                    continue
                }
            }

            // 2-char operators
            if (rem >= 2) {
                val two = source.substring(i, i + 2)
                val kind2 = when (two) {
                    "++" -> CTokenKind.PLUS_PLUS
                    "--" -> CTokenKind.MINUS_MINUS
                    "->" -> CTokenKind.ARROW
                    "==" -> CTokenKind.EQ_EQ
                    "!=" -> CTokenKind.BANG_EQ
                    "<=" -> CTokenKind.LE
                    ">=" -> CTokenKind.GE
                    "&&" -> CTokenKind.AMP_AMP
                    "||" -> CTokenKind.PIPE_PIPE
                    "<<" -> CTokenKind.SHL
                    ">>" -> CTokenKind.SHR
                    "+=" -> CTokenKind.PLUS_ASSIGN
                    "-=" -> CTokenKind.MINUS_ASSIGN
                    "*=" -> CTokenKind.STAR_ASSIGN
                    "/=" -> CTokenKind.SLASH_ASSIGN
                    "%=" -> CTokenKind.PERCENT_ASSIGN
                    "&=" -> CTokenKind.AMP_ASSIGN
                    "|=" -> CTokenKind.PIPE_ASSIGN
                    "^=" -> CTokenKind.CARET_ASSIGN
                    else -> null
                }
                if (kind2 != null) {
                    tokens.add(CToken(kind2, two, line, startCol))
                    i += 2; col += 2
                    continue
                }
            }

            // 1-char operators & punctuation
            val kind1 = when (ch) {
                '(' -> CTokenKind.LPAREN
                ')' -> CTokenKind.RPAREN
                '{' -> CTokenKind.LBRACE
                '}' -> CTokenKind.RBRACE
                '[' -> CTokenKind.LBRACKET
                ']' -> CTokenKind.RBRACKET
                ';' -> CTokenKind.SEMICOLON
                ',' -> CTokenKind.COMMA
                '.' -> CTokenKind.DOT
                '?' -> CTokenKind.QUESTION
                ':' -> CTokenKind.COLON
                '+' -> CTokenKind.PLUS
                '-' -> CTokenKind.MINUS
                '*' -> CTokenKind.STAR
                '/' -> CTokenKind.SLASH
                '%' -> CTokenKind.PERCENT
                '&' -> CTokenKind.AMP
                '|' -> CTokenKind.PIPE
                '^' -> CTokenKind.CARET
                '~' -> CTokenKind.TILDE
                '!' -> CTokenKind.BANG
                '<' -> CTokenKind.LT
                '>' -> CTokenKind.GT
                '=' -> CTokenKind.ASSIGN
                else -> throw CCompileException(line, startCol, "stray '$ch' in program")
            }
            tokens.add(CToken(kind1, ch.toString(), line, startCol))
            i++; col++
        }

        tokens.add(CToken(CTokenKind.EOF, "", line, col))
        return tokens
    }

    private fun decodeEscape(source: String, idx: Int): Pair<Char, Int> {
        val c = source[idx]
        return when (c) {
            'n' -> '\n' to 1
            't' -> '\t' to 1
            'r' -> '\r' to 1
            '\\' -> '\\' to 1
            '"' -> '"' to 1
            '\'' -> '\'' to 1
            'a' -> '\u0007' to 1
            'b' -> '\b' to 1
            'f' -> '\u000C' to 1
            'v' -> '\u000B' to 1
            '0', '1', '2', '3', '4', '5', '6', '7' -> {
                var end = idx
                while (end < source.length && end - idx < 3 && source[end] in '0'..'7') end++
                val v = source.substring(idx, end).toInt(8) and 0xFF
                v.toChar() to (end - idx)
            }
            'x' -> {
                var end = idx + 1
                while (end < source.length && end - (idx + 1) < 2 &&
                    (source[end].isDigit() || source[end] in 'a'..'f' || source[end] in 'A'..'F')
                ) end++
                val hex = source.substring(idx + 1, end)
                val v = if (hex.isNotEmpty()) hex.toInt(16) and 0xFF else 0
                v.toChar() to (end - idx)
            }
            else -> c to 1
        }
    }
}

// =============================================================================
// Recursive-Descent C99/C11 Parser
// =============================================================================

internal class CParser(private val tokens: List<CToken>) {
    private var pos = 0

    private val structs = LinkedHashMap<String, CStructDef>()
    private val typedefs = LinkedHashMap<String, CType>().apply {
        put("size_t", CType.ULong64)
        put("ssize_t", CType.Long64)
        put("ptrdiff_t", CType.Long64)
        put("int8_t", CType.Char)
        put("uint8_t", CType.UChar)
        put("int16_t", CType.Short)
        put("uint16_t", CType.UShort)
        put("int32_t", CType.Int32)
        put("uint32_t", CType.UInt32)
        put("int64_t", CType.Long64)
        put("uint64_t", CType.ULong64)
        put("time_t", CType.Long64)
        put("clock_t", CType.Long64)
        put("FILE", CType.Int32)
    }
    private val enumConstants = LinkedHashMap<String, Long>()
    private val globalDecls = mutableListOf<CVarDecl>()
    private val functions = mutableListOf<CFuncDef>()
    private var anonStructCounter = 0

    private fun peek(offset: Int = 0): CToken {
        val target = (pos + offset).coerceIn(0, tokens.lastIndex)
        return tokens[target]
    }

    private fun advance(): CToken {
        val t = peek()
        if (pos < tokens.lastIndex) pos++
        return t
    }

    private fun check(kind: CTokenKind): Boolean = peek().kind == kind
    private fun checkIdent(text: String): Boolean = peek().kind == CTokenKind.IDENT && peek().text == text

    private fun match(kind: CTokenKind): Boolean {
        if (check(kind)) {
            advance()
            return true
        }
        return false
    }

    private fun expect(kind: CTokenKind, expectedMsg: String): CToken {
        val t = peek()
        if (t.kind == kind) return advance()
        val found = if (t.kind == CTokenKind.EOF) "end of file" else "'${t.text}'"
        throw CCompileException(t.line, t.col, "expected $expectedMsg before $found")
    }

    fun parseProgram(): CProgram {
        while (!check(CTokenKind.EOF)) {
            if (match(CTokenKind.SEMICOLON)) continue
            parseTopLevel()
        }
        return CProgram(
            structs = structs,
            enumConstants = enumConstants,
            globalDecls = globalDecls,
            functions = functions
        )
    }

    private fun parseTopLevel() {
        if (checkIdent("typedef")) {
            parseTypedef()
            return
        }

        val startLine = peek().line
        val (baseType, isStatic, isConst) = parseTypeSpecifiers(allowStructDef = true)

        // Standalone struct/union/enum definition: `struct Point { int x; };`
        if (match(CTokenKind.SEMICOLON)) return

        val declType = parsePointerStars(baseType)
        val nameTok = expect(CTokenKind.IDENT, "identifier")

        if (check(CTokenKind.LPAREN)) {
            // Function definition or prototype
            val params = parseParamList()
            if (match(CTokenKind.SEMICOLON)) {
                // Forward declaration / prototype: accepted cleanly
                return
            }
            val body = parseBlock()
            functions.add(
                CFuncDef(
                    name = nameTok.text,
                    returnType = declType,
                    params = params,
                    body = body,
                    line = startLine
                )
            )
            return
        }

        // Global variable(s)
        val dims = parseArrayDims()
        val init = if (match(CTokenKind.ASSIGN)) parseInitializer() else null
        globalDecls.add(
            CVarDecl(
                name = nameTok.text,
                baseType = declType,
                arrayDimExprs = dims,
                initializer = init,
                isStatic = isStatic,
                isConst = isConst,
                line = nameTok.line
            )
        )
        while (match(CTokenKind.COMMA)) {
            val nextType = parsePointerStars(baseType)
            val nextName = expect(CTokenKind.IDENT, "identifier")
            val nextDims = parseArrayDims()
            val nextInit = if (match(CTokenKind.ASSIGN)) parseInitializer() else null
            globalDecls.add(
                CVarDecl(
                    name = nextName.text,
                    baseType = nextType,
                    arrayDimExprs = nextDims,
                    initializer = nextInit,
                    isStatic = isStatic,
                    isConst = isConst,
                    line = nextName.line
                )
            )
        }
        expect(CTokenKind.SEMICOLON, "';'")
    }

    private fun parseTypedef() {
        advance() // consume 'typedef'
        val (baseType, _, _) = parseTypeSpecifiers(allowStructDef = true)
        val finalType = parsePointerStars(baseType)
        val alias = expect(CTokenKind.IDENT, "typedef alias name")
        // Ignore optional array suffix on typedef for simple alias
        parseArrayDims()
        typedefs[alias.text] = finalType
        while (match(CTokenKind.COMMA)) {
            val anotherType = parsePointerStars(baseType)
            val anotherAlias = expect(CTokenKind.IDENT, "typedef alias name")
            parseArrayDims()
            typedefs[anotherAlias.text] = anotherType
        }
        expect(CTokenKind.SEMICOLON, "';'")
    }

    private fun isTypeStart(offset: Int = 0): Boolean {
        val tok = peek(offset)
        if (tok.kind != CTokenKind.IDENT) return false
        return tok.text in TYPE_KEYWORDS || typedefs.containsKey(tok.text)
    }

    private data class ParsedTypeSpec(
        val type: CType,
        val isStatic: Boolean,
        val isConst: Boolean
    )

    private fun parseTypeSpecifiers(allowStructDef: Boolean): ParsedTypeSpec {
        var isStatic = false
        var isConst = false
        var isUnsigned = false
        var isSigned = false
        var longCount = 0
        var isShort = false
        var base: CType? = null

        var consumedAny = false
        loop@ while (peek().kind == CTokenKind.IDENT) {
            when (val w = peek().text) {
                "static" -> { isStatic = true; consumedAny = true; advance() }
                "const", "volatile", "register", "auto", "extern", "inline", "restrict" -> {
                    if (w == "const") isConst = true
                    consumedAny = true
                    advance()
                }
                "unsigned" -> { isUnsigned = true; consumedAny = true; advance() }
                "signed" -> { isSigned = true; consumedAny = true; advance() }
                "long" -> { longCount++; consumedAny = true; advance() }
                "short" -> { isShort = true; consumedAny = true; advance() }
                "void" -> { base = CType.Void; consumedAny = true; advance() }
                "bool", "_Bool" -> { base = CType.Bool; consumedAny = true; advance() }
                "char" -> { base = CType.Char; consumedAny = true; advance() }
                "int" -> { base = CType.Int32; consumedAny = true; advance() }
                "float" -> { base = CType.Float32; consumedAny = true; advance() }
                "double" -> { base = CType.Float64; consumedAny = true; advance() }
                "struct", "union" -> {
                    val isUnion = (w == "union")
                    val startTok = advance()
                    val structName = if (peek().kind == CTokenKind.IDENT && !check(CTokenKind.LBRACE)) {
                        advance().text
                    } else {
                        "__anon_${anonStructCounter++}"
                    }
                    if (allowStructDef && check(CTokenKind.LBRACE)) {
                        parseStructBody(structName, isUnion, startTok.line)
                    }
                    base = CType.Struct(structName, isUnion)
                    consumedAny = true
                    break@loop
                }
                "enum" -> {
                    advance()
                    if (peek().kind == CTokenKind.IDENT && !check(CTokenKind.LBRACE)) {
                        advance() // optional enum tag name
                    }
                    if (allowStructDef && check(CTokenKind.LBRACE)) {
                        parseEnumBody()
                    }
                    base = CType.Int32
                    consumedAny = true
                    break@loop
                }
                else -> {
                    val td = typedefs[w]
                    if (td != null && base == null && !isUnsigned && !isSigned && longCount == 0 && !isShort) {
                        base = td
                        consumedAny = true
                        advance()
                        break@loop
                    }
                    break@loop
                }
            }
        }

        if (!consumedAny) {
            val t = peek()
            throw CCompileException(t.line, t.col, "expected type specifier before '${t.text}'")
        }

        val resolved: CType = when {
            base == CType.Void -> CType.Void
            base == CType.Bool -> CType.Bool
            base == CType.Float32 -> CType.Float32
            base == CType.Float64 -> CType.Float64
            base is CType.Struct || base is CType.Pointer || base is CType.Array -> base
            base == CType.Char -> if (isUnsigned) CType.UChar else CType.Char
            isShort -> if (isUnsigned) CType.UShort else CType.Short
            longCount >= 1 -> if (isUnsigned) CType.ULong64 else CType.Long64
            base != null -> if (isUnsigned && base == CType.Int32) CType.UInt32 else base
            isUnsigned -> CType.UInt32
            else -> CType.Int32
        }

        return ParsedTypeSpec(resolved, isStatic, isConst)
    }

    private fun parseStructBody(name: String, isUnion: Boolean, line: Int) {
        expect(CTokenKind.LBRACE, "'{'")
        val fields = mutableListOf<CStructFieldDef>()
        while (!check(CTokenKind.RBRACE) && !check(CTokenKind.EOF)) {
            if (match(CTokenKind.SEMICOLON)) continue
            val (fieldBase, _, _) = parseTypeSpecifiers(allowStructDef = true)
            do {
                val fieldType = parsePointerStars(fieldBase)
                val fieldName = expect(CTokenKind.IDENT, "struct member name")
                val dims = parseArrayDims()
                fields.add(CStructFieldDef(fieldName.text, fieldType, dims, fieldName.line))
            } while (match(CTokenKind.COMMA))
            expect(CTokenKind.SEMICOLON, "';'")
        }
        expect(CTokenKind.RBRACE, "'}'")
        structs[name] = CStructDef(name, isUnion, fields, line)
    }

    private fun parseEnumBody() {
        expect(CTokenKind.LBRACE, "'{'")
        var nextVal = 0L
        while (!check(CTokenKind.RBRACE) && !check(CTokenKind.EOF)) {
            val nameTok = expect(CTokenKind.IDENT, "enum constant")
            if (match(CTokenKind.ASSIGN)) {
                val expr = parseAssignExpr()
                nextVal = evalConstIntExpr(expr)
            }
            enumConstants[nameTok.text] = nextVal
            nextVal++
            if (!match(CTokenKind.COMMA)) break
        }
        expect(CTokenKind.RBRACE, "'}'")
    }

    private fun evalConstIntExpr(expr: CExpr): Long = when (expr) {
        is CExpr.IntLit -> expr.value
        is CExpr.CharLit -> expr.value.toLong()
        is CExpr.Ident -> enumConstants[expr.name] ?: 0L
        is CExpr.Unary -> when (expr.op) {
            "-" -> -evalConstIntExpr(expr.operand)
            "+" -> evalConstIntExpr(expr.operand)
            "~" -> evalConstIntExpr(expr.operand).inv()
            "!" -> if (evalConstIntExpr(expr.operand) == 0L) 1L else 0L
            else -> 0L
        }
        is CExpr.Binary -> {
            val l = evalConstIntExpr(expr.left)
            val r = evalConstIntExpr(expr.right)
            when (expr.op) {
                "+" -> l + r
                "-" -> l - r
                "*" -> l * r
                "/" -> if (r != 0L) l / r else 0L
                "%" -> if (r != 0L) l % r else 0L
                "<<" -> l shl r.toInt()
                ">>" -> l shr r.toInt()
                "|" -> l or r
                "&" -> l and r
                "^" -> l xor r
                else -> 0L
            }
        }
        else -> 0L
    }

    private fun parsePointerStars(base: CType): CType {
        var t = base
        while (match(CTokenKind.STAR)) {
            t = CType.Pointer(t)
            while (checkIdent("const") || checkIdent("restrict") || checkIdent("volatile")) {
                advance()
            }
        }
        return t
    }

    private fun parseArrayDims(): List<CExpr?> {
        val dims = mutableListOf<CExpr?>()
        while (match(CTokenKind.LBRACKET)) {
            if (check(CTokenKind.RBRACKET)) {
                advance()
                dims.add(null)
            } else {
                val dimExpr = parseExpression()
                expect(CTokenKind.RBRACKET, "']'")
                dims.add(dimExpr)
            }
        }
        return dims
    }

    private fun parseParamList(): List<CParamDef> {
        expect(CTokenKind.LPAREN, "'('")
        val params = mutableListOf<CParamDef>()
        if (check(CTokenKind.RPAREN)) {
            advance()
            return params
        }
        // `int main(void)`
        if (checkIdent("void") && peek(1).kind == CTokenKind.RPAREN) {
            advance()
            expect(CTokenKind.RPAREN, "')'")
            return params
        }

        while (!check(CTokenKind.RPAREN) && !check(CTokenKind.EOF)) {
            val pLine = peek().line
            val (base, _, _) = parseTypeSpecifiers(allowStructDef = false)
            val ptrType = parsePointerStars(base)
            val paramName = if (peek().kind == CTokenKind.IDENT) {
                advance().text
            } else {
                "__param_${params.size}"
            }
            val dims = parseArrayDims()
            // In C, parameter `int arr[]` decays to `int*`; keep trailing dims for 2D params `int a[][10]`
            val finalParamType = if (dims.isNotEmpty()) CType.Pointer(ptrType) else ptrType
            params.add(CParamDef(paramName, finalParamType, dims, pLine))
            if (!match(CTokenKind.COMMA)) break
        }
        expect(CTokenKind.RPAREN, "')'")
        return params
    }

    private fun parseInitializer(): CInit {
        val tok = peek()
        if (match(CTokenKind.LBRACE)) {
            val items = mutableListOf<CInit>()
            while (!check(CTokenKind.RBRACE) && !check(CTokenKind.EOF)) {
                items.add(parseInitializer())
                if (!match(CTokenKind.COMMA)) break
            }
            expect(CTokenKind.RBRACE, "'}'")
            return CInit.ListInit(items, tok.line)
        }
        return CInit.ExprInit(parseAssignExpr())
    }

    // -------------------------------------------------------------------------
    // Statements
    // -------------------------------------------------------------------------

    private fun parseBlock(): CStmt.Block {
        val open = expect(CTokenKind.LBRACE, "'{'")
        val stmts = mutableListOf<CStmt>()
        while (!check(CTokenKind.RBRACE) && !check(CTokenKind.EOF)) {
            stmts.add(parseStatement())
        }
        expect(CTokenKind.RBRACE, "'}'")
        return CStmt.Block(stmts, open.line)
    }

    private fun parseStatement(): CStmt {
        val tok = peek()
        return when {
            check(CTokenKind.LBRACE) -> parseBlock()
            check(CTokenKind.SEMICOLON) -> { advance(); CStmt.ExprStmt(null, tok.line) }
            checkIdent("if") -> parseIf()
            checkIdent("while") -> parseWhile()
            checkIdent("do") -> parseDoWhile()
            checkIdent("for") -> parseFor()
            checkIdent("switch") -> parseSwitch()
            checkIdent("break") -> {
                advance()
                expect(CTokenKind.SEMICOLON, "';'")
                CStmt.BreakStmt(tok.line)
            }
            checkIdent("continue") -> {
                advance()
                expect(CTokenKind.SEMICOLON, "';'")
                CStmt.ContinueStmt(tok.line)
            }
            checkIdent("return") -> {
                advance()
                val expr = if (!check(CTokenKind.SEMICOLON)) parseExpression() else null
                expect(CTokenKind.SEMICOLON, "';'")
                CStmt.ReturnStmt(expr, tok.line)
            }
            checkIdent("typedef") -> {
                parseTypedef()
                CStmt.ExprStmt(null, tok.line)
            }
            isTypeStart() -> parseLocalVarDecls(expectSemicolon = true)
            else -> {
                val expr = parseExpression()
                expect(CTokenKind.SEMICOLON, "';'")
                CStmt.ExprStmt(expr, tok.line)
            }
        }
    }

    private fun parseLocalVarDecls(expectSemicolon: Boolean): CStmt.VarDecls {
        val startLine = peek().line
        val (baseType, isStatic, isConst) = parseTypeSpecifiers(allowStructDef = true)
        if (expectSemicolon && match(CTokenKind.SEMICOLON)) {
            return CStmt.VarDecls(emptyList(), startLine)
        }
        val decls = mutableListOf<CVarDecl>()
        do {
            val declType = parsePointerStars(baseType)
            val nameTok = expect(CTokenKind.IDENT, "variable name")
            val dims = parseArrayDims()
            val init = if (match(CTokenKind.ASSIGN)) parseInitializer() else null
            decls.add(
                CVarDecl(
                    name = nameTok.text,
                    baseType = declType,
                    arrayDimExprs = dims,
                    initializer = init,
                    isStatic = isStatic,
                    isConst = isConst,
                    line = nameTok.line
                )
            )
        } while (match(CTokenKind.COMMA))
        if (expectSemicolon) {
            expect(CTokenKind.SEMICOLON, "';'")
        }
        return CStmt.VarDecls(decls, startLine)
    }

    private fun parseIf(): CStmt.IfStmt {
        val tok = advance()
        expect(CTokenKind.LPAREN, "'('")
        val cond = parseExpression()
        expect(CTokenKind.RPAREN, "')'")
        val thenBranch = parseStatement()
        val elseBranch = if (checkIdent("else")) {
            advance()
            parseStatement()
        } else null
        return CStmt.IfStmt(cond, thenBranch, elseBranch, tok.line)
    }

    private fun parseWhile(): CStmt.WhileStmt {
        val tok = advance()
        expect(CTokenKind.LPAREN, "'('")
        val cond = parseExpression()
        expect(CTokenKind.RPAREN, "')'")
        val body = parseStatement()
        return CStmt.WhileStmt(cond, body, tok.line)
    }

    private fun parseDoWhile(): CStmt.DoWhileStmt {
        val tok = advance()
        val body = parseStatement()
        if (!checkIdent("while")) {
            val t = peek()
            throw CCompileException(t.line, t.col, "expected 'while' after 'do' body")
        }
        advance()
        expect(CTokenKind.LPAREN, "'('")
        val cond = parseExpression()
        expect(CTokenKind.RPAREN, "')'")
        expect(CTokenKind.SEMICOLON, "';'")
        return CStmt.DoWhileStmt(body, cond, tok.line)
    }

    private fun parseFor(): CStmt.ForStmt {
        val tok = advance()
        expect(CTokenKind.LPAREN, "'('")
        var initDecl: CStmt.VarDecls? = null
        var initExpr: CExpr? = null
        if (!check(CTokenKind.SEMICOLON)) {
            if (isTypeStart()) {
                initDecl = parseLocalVarDecls(expectSemicolon = false)
            } else {
                initExpr = parseExpression()
            }
        }
        expect(CTokenKind.SEMICOLON, "';'")
        val cond = if (!check(CTokenKind.SEMICOLON)) parseExpression() else null
        expect(CTokenKind.SEMICOLON, "';'")
        val step = if (!check(CTokenKind.RPAREN)) parseExpression() else null
        expect(CTokenKind.RPAREN, "')'")
        val body = parseStatement()
        return CStmt.ForStmt(initDecl, initExpr, cond, step, body, tok.line)
    }

    private fun parseSwitch(): CStmt.SwitchStmt {
        val tok = advance()
        expect(CTokenKind.LPAREN, "'('")
        val expr = parseExpression()
        expect(CTokenKind.RPAREN, "')'")
        expect(CTokenKind.LBRACE, "'{'")
        val cases = mutableListOf<CStmt.SwitchCase>()
        while (!check(CTokenKind.RBRACE) && !check(CTokenKind.EOF)) {
            when {
                checkIdent("case") -> {
                    val cTok = advance()
                    val caseVal = parseTernary()
                    expect(CTokenKind.COLON, "':'")
                    val stmts = mutableListOf<CStmt>()
                    while (!check(CTokenKind.RBRACE) && !check(CTokenKind.EOF) &&
                        !checkIdent("case") && !checkIdent("default")
                    ) {
                        stmts.add(parseStatement())
                    }
                    cases.add(CStmt.SwitchCase(caseVal, stmts, cTok.line))
                }
                checkIdent("default") -> {
                    val dTok = advance()
                    expect(CTokenKind.COLON, "':'")
                    val stmts = mutableListOf<CStmt>()
                    while (!check(CTokenKind.RBRACE) && !check(CTokenKind.EOF) &&
                        !checkIdent("case") && !checkIdent("default")
                    ) {
                        stmts.add(parseStatement())
                    }
                    cases.add(CStmt.SwitchCase(null, stmts, dTok.line))
                }
                else -> {
                    val bad = peek()
                    throw CCompileException(bad.line, bad.col, "expected 'case' or 'default' inside switch")
                }
            }
        }
        expect(CTokenKind.RBRACE, "'}'")
        return CStmt.SwitchStmt(expr, cases, tok.line)
    }

    // -------------------------------------------------------------------------
    // Expressions (full C99 precedence)
    // -------------------------------------------------------------------------

    private fun parseExpression(): CExpr {
        var left = parseAssignExpr()
        while (match(CTokenKind.COMMA)) {
            val right = parseAssignExpr()
            left = CExpr.Comma(left, right, left.line)
        }
        return left
    }

    private fun parseAssignExpr(): CExpr {
        val left = parseTernary()
        val tok = peek()
        val assignOp = when (tok.kind) {
            CTokenKind.ASSIGN -> "="
            CTokenKind.PLUS_ASSIGN -> "+="
            CTokenKind.MINUS_ASSIGN -> "-="
            CTokenKind.STAR_ASSIGN -> "*="
            CTokenKind.SLASH_ASSIGN -> "/="
            CTokenKind.PERCENT_ASSIGN -> "%="
            CTokenKind.AMP_ASSIGN -> "&="
            CTokenKind.PIPE_ASSIGN -> "|="
            CTokenKind.CARET_ASSIGN -> "^="
            CTokenKind.SHL_ASSIGN -> "<<="
            CTokenKind.SHR_ASSIGN -> ">>="
            else -> null
        }
        if (assignOp != null) {
            advance()
            val right = parseAssignExpr()
            return CExpr.Assign(assignOp, left, right, tok.line)
        }
        return left
    }

    private fun parseTernary(): CExpr {
        val cond = parseLogicalOr()
        if (match(CTokenKind.QUESTION)) {
            val thenExpr = parseExpression()
            expect(CTokenKind.COLON, "':'")
            val elseExpr = parseTernary()
            return CExpr.Ternary(cond, thenExpr, elseExpr, cond.line)
        }
        return cond
    }

    private fun parseLogicalOr(): CExpr {
        var left = parseLogicalAnd()
        while (check(CTokenKind.PIPE_PIPE)) {
            val op = advance()
            left = CExpr.Binary("||", left, parseLogicalAnd(), op.line)
        }
        return left
    }

    private fun parseLogicalAnd(): CExpr {
        var left = parseBitOr()
        while (check(CTokenKind.AMP_AMP)) {
            val op = advance()
            left = CExpr.Binary("&&", left, parseBitOr(), op.line)
        }
        return left
    }

    private fun parseBitOr(): CExpr {
        var left = parseBitXor()
        while (check(CTokenKind.PIPE)) {
            val op = advance()
            left = CExpr.Binary("|", left, parseBitXor(), op.line)
        }
        return left
    }

    private fun parseBitXor(): CExpr {
        var left = parseBitAnd()
        while (check(CTokenKind.CARET)) {
            val op = advance()
            left = CExpr.Binary("^", left, parseBitAnd(), op.line)
        }
        return left
    }

    private fun parseBitAnd(): CExpr {
        var left = parseEquality()
        while (check(CTokenKind.AMP)) {
            val op = advance()
            left = CExpr.Binary("&", left, parseEquality(), op.line)
        }
        return left
    }

    private fun parseEquality(): CExpr {
        var left = parseRelational()
        while (check(CTokenKind.EQ_EQ) || check(CTokenKind.BANG_EQ)) {
            val op = advance()
            left = CExpr.Binary(op.text, left, parseRelational(), op.line)
        }
        return left
    }

    private fun parseRelational(): CExpr {
        var left = parseShift()
        while (check(CTokenKind.LT) || check(CTokenKind.LE) || check(CTokenKind.GT) || check(CTokenKind.GE)) {
            val op = advance()
            left = CExpr.Binary(op.text, left, parseShift(), op.line)
        }
        return left
    }

    private fun parseShift(): CExpr {
        var left = parseAdditive()
        while (check(CTokenKind.SHL) || check(CTokenKind.SHR)) {
            val op = advance()
            left = CExpr.Binary(op.text, left, parseAdditive(), op.line)
        }
        return left
    }

    private fun parseAdditive(): CExpr {
        var left = parseMultiplicative()
        while (check(CTokenKind.PLUS) || check(CTokenKind.MINUS)) {
            val op = advance()
            left = CExpr.Binary(op.text, left, parseMultiplicative(), op.line)
        }
        return left
    }

    private fun parseMultiplicative(): CExpr {
        var left = parseUnary()
        while (check(CTokenKind.STAR) || check(CTokenKind.SLASH) || check(CTokenKind.PERCENT)) {
            val op = advance()
            left = CExpr.Binary(op.text, left, parseUnary(), op.line)
        }
        return left
    }

    private fun parseUnary(): CExpr {
        val tok = peek()

        // sizeof(type) or sizeof expr
        if (checkIdent("sizeof")) {
            advance()
            if (check(CTokenKind.LPAREN) && isTypeStart(1)) {
                advance()
                val (base, _, _) = parseTypeSpecifiers(allowStructDef = false)
                val full = parsePointerStars(base)
                expect(CTokenKind.RPAREN, "')'")
                return CExpr.SizeofType(full, tok.line)
            }
            val operand = parseUnary()
            return CExpr.SizeofExpr(operand, tok.line)
        }

        // Explicit C cast: `(type)expr`
        if (check(CTokenKind.LPAREN) && isTypeStart(1)) {
            val savedPos = pos
            advance() // '('
            val parsed = runCatching {
                val (base, _, _) = parseTypeSpecifiers(allowStructDef = false)
                val full = parsePointerStars(base)
                if (match(CTokenKind.RPAREN)) full else null
            }.getOrNull()
            if (parsed != null) {
                val operand = parseUnary()
                return CExpr.Cast(parsed, operand, tok.line)
            }
            pos = savedPos
        }

        return when (tok.kind) {
            CTokenKind.PLUS, CTokenKind.MINUS, CTokenKind.BANG, CTokenKind.TILDE,
            CTokenKind.PLUS_PLUS, CTokenKind.MINUS_MINUS, CTokenKind.STAR, CTokenKind.AMP -> {
                advance()
                CExpr.Unary(tok.text, parseUnary(), tok.line)
            }
            else -> parsePostfix()
        }
    }

    private fun parsePostfix(): CExpr {
        var expr = parsePrimary()
        while (true) {
            val tok = peek()
            when (tok.kind) {
                CTokenKind.LBRACKET -> {
                    advance()
                    val idxExpr = parseExpression()
                    expect(CTokenKind.RBRACKET, "']'")
                    expr = CExpr.Index(expr, idxExpr, tok.line)
                }
                CTokenKind.LPAREN -> {
                    val fnName = (expr as? CExpr.Ident)?.name
                        ?: throw CCompileException(tok.line, tok.col, "called object is not a function")
                    advance()
                    val args = mutableListOf<CExpr>()
                    if (!check(CTokenKind.RPAREN)) {
                        do {
                            args.add(parseAssignExpr())
                        } while (match(CTokenKind.COMMA))
                    }
                    expect(CTokenKind.RPAREN, "')'")
                    expr = CExpr.Call(fnName, args, tok.line)
                }
                CTokenKind.DOT -> {
                    advance()
                    val field = expect(CTokenKind.IDENT, "member name")
                    expr = CExpr.Member(expr, field.text, isPointer = false, line = tok.line)
                }
                CTokenKind.ARROW -> {
                    advance()
                    val field = expect(CTokenKind.IDENT, "member name")
                    expr = CExpr.Member(expr, field.text, isPointer = true, line = tok.line)
                }
                CTokenKind.PLUS_PLUS, CTokenKind.MINUS_MINUS -> {
                    advance()
                    expr = CExpr.Postfix(tok.text, expr, tok.line)
                }
                else -> break
            }
        }
        return expr
    }

    private fun parsePrimary(): CExpr {
        val tok = peek()
        return when (tok.kind) {
            CTokenKind.INT_LIT -> {
                advance()
                val t = when {
                    tok.isLong && tok.isUnsigned -> CType.ULong64
                    tok.isLong -> CType.Long64
                    tok.isUnsigned -> CType.UInt32
                    tok.intVal > Int.MAX_VALUE || tok.intVal < Int.MIN_VALUE -> CType.Long64
                    else -> CType.Int32
                }
                CExpr.IntLit(tok.intVal, t, tok.line)
            }
            CTokenKind.FLOAT_LIT -> {
                advance()
                CExpr.FloatLit(tok.floatVal, tok.isFloat32, tok.line)
            }
            CTokenKind.CHAR_LIT -> {
                advance()
                CExpr.CharLit(tok.intVal.toInt(), tok.line)
            }
            CTokenKind.STRING_LIT -> {
                advance()
                CExpr.StringLit(tok.text, tok.line)
            }
            CTokenKind.IDENT -> {
                advance()
                CExpr.Ident(tok.text, tok.line)
            }
            CTokenKind.LPAREN -> {
                advance()
                val inner = parseExpression()
                expect(CTokenKind.RPAREN, "')'")
                inner
            }
            else -> {
                val found = if (tok.kind == CTokenKind.EOF) "end of file" else "'${tok.text}'"
                throw CCompileException(tok.line, tok.col, "expected expression before $found")
            }
        }
    }

    companion object {
        private val TYPE_KEYWORDS = setOf(
            "void", "bool", "_Bool", "char", "short", "int", "long", "float", "double",
            "signed", "unsigned", "const", "static", "volatile", "register", "auto",
            "extern", "inline", "restrict", "struct", "union", "enum"
        )
    }
}
