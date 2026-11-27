package com.example.editor

import com.example.data.AiErrorFixResult
import com.example.data.AiExplanationLanguage
import com.example.data.CompilerDiagnostic
import com.example.data.DiagnosticSeverity

/**
 * Instant, 100% offline C syntax error analyzer and fixer for common GCC errors
 * (missing semicolons, missing #include headers, common function typos, stray tokens,
 * unclosed quotes/parentheses/braces, and undeclared simple variables).
 *
 * Returns null for complex semantic/pointer/logic errors so those automatically route to Gemini AI.
 */
object OfflineCFixer {

    private val headerForFunction = mapOf(
        "printf" to "<stdio.h>",
        "scanf" to "<stdio.h>",
        "puts" to "<stdio.h>",
        "gets" to "<stdio.h>",
        "fgets" to "<stdio.h>",
        "getchar" to "<stdio.h>",
        "putchar" to "<stdio.h>",
        "sprintf" to "<stdio.h>",
        "fprintf" to "<stdio.h>",
        "malloc" to "<stdlib.h>",
        "calloc" to "<stdlib.h>",
        "realloc" to "<stdlib.h>",
        "free" to "<stdlib.h>",
        "exit" to "<stdlib.h>",
        "rand" to "<stdlib.h>",
        "srand" to "<stdlib.h>",
        "atoi" to "<stdlib.h>",
        "abs" to "<stdlib.h>",
        "strlen" to "<string.h>",
        "strcpy" to "<string.h>",
        "strncpy" to "<string.h>",
        "strcmp" to "<string.h>",
        "strcat" to "<string.h>",
        "memset" to "<string.h>",
        "memcpy" to "<string.h>",
        "sqrt" to "<math.h>",
        "pow" to "<math.h>",
        "sin" to "<math.h>",
        "cos" to "<math.h>",
        "tan" to "<math.h>",
        "fabs" to "<math.h>",
        "ceil" to "<math.h>",
        "floor" to "<math.h>",
        "log" to "<math.h>",
        "time" to "<time.h>",
        "clock" to "<time.h>",
        "isalpha" to "<ctype.h>",
        "isdigit" to "<ctype.h>",
        "toupper" to "<ctype.h>",
        "tolower" to "<ctype.h>"
    )

    private val commonTypos = mapOf(
        "print" to "printf",
        "pritnf" to "printf",
        "prinf" to "printf",
        "prntf" to "printf",
        "pirntf" to "printf",
        "scnaf" to "scanf",
        "sacnf" to "scanf",
        "scan" to "scanf",
        "retrun" to "return",
        "reutrn" to "return",
        "mian" to "main",
        "viod" to "void",
        "flaot" to "float",
        "duoble" to "double",
        "cahr" to "char",
        "whlie" to "while",
        "swicth" to "switch"
    )

    private val implicitFnRegex = Regex("""implicit declaration of function ['‘`]([A-Za-z_][A-Za-z0-9_]*)['’`]""")
    private val undeclaredRegex = Regex("""['‘`]([A-Za-z_][A-Za-z0-9_]*)['’`]\s+undeclared""")
    private val expectedSemicolonRegex = Regex("""expected\s+['‘`];['’`]|expected\s+['‘`],['’`]\s+or\s+['‘`];['’`]""")
    private val expectedCloseParenRegex = Regex("""expected\s+['‘`]\)['’`]""")
    private val expectedCloseBraceRegex = Regex("""expected\s+['‘`]\}['’`]|at end of input""")
    private val missingQuoteRegex = Regex("""missing terminating\s+["']\s+character""")

    fun tryFix(
        code: String,
        gccErrorOutput: String,
        diagnostics: List<CompilerDiagnostic>,
        focusLine: Int?,
        language: AiExplanationLanguage
    ): AiErrorFixResult? {
        val lines = code.lines().toMutableList()
        if (lines.isEmpty()) return null

        val errorDiags = diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }
        val targetDiag = when {
            focusLine != null -> errorDiags.firstOrNull { it.line == focusLine } ?: errorDiags.firstOrNull()
            else -> errorDiags.firstOrNull()
        }
        val primaryLine = (targetDiag?.line ?: focusLine ?: 1).coerceIn(1, lines.size)
        val msg = targetDiag?.message ?: gccErrorOutput

        // 1. Smart/Curly Quotes accidentally typed from mobile keyboard (“ ” ‘ ’)
        if (code.contains('“') || code.contains('”') || code.contains('‘') || code.contains('’')) {
            val fixedLines = lines.map { line ->
                line.replace('“', '"').replace('”', '"').replace('‘', '\'').replace('’', '\'')
            }
            val firstSmartIdx = lines.indexOfFirst {
                it.contains('“') || it.contains('”') || it.contains('‘') || it.contains('’')
            }.coerceAtLeast(0)
            return AiErrorFixResult(
                lineNumber = firstSmartIdx + 1,
                explanation = if (language == AiExplanationLanguage.BENGALI) {
                    "লাইন ${firstSmartIdx + 1}-এ স্ট্যান্ডার্ড কোটেশন মার্ক (\" \")-এর বদলে বাঁকা স্মার্ট কোট (“ ”) ব্যবহার হয়েছে। এগুলোকে স্ট্যান্ডার্ড কোট-এ বদলে দেওয়া হয়েছে।"
                } else {
                    "Line ${firstSmartIdx + 1} used curly quotes (“ ”) instead of standard straight C quotes (\" \"). Replaced them with standard quotes."
                },
                fixedLine = fixedLines[firstSmartIdx],
                fixedCode = fixedLines.joinToString("\n"),
                isOfflineFix = true
            )
        }

        // 2. Missing #include header for standard C library functions (printf, sqrt, strlen, etc.)
        val implicitMatch = implicitFnRegex.find(msg) ?: implicitFnRegex.find(gccErrorOutput)
        if (implicitMatch != null) {
            val fnName = implicitMatch.groupValues[1]
            val header = headerForFunction[fnName]
            if (header != null && !code.contains(header)) {
                val includeLine = "#include $header"
                val fixedCode = "$includeLine\n$code"
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "`$fnName()` ফাংশন ব্যবহার করার জন্য `$includeLine` হেডার ফাইল যোগ করা হয়নি। ফাইলের একদম উপরে `$includeLine` যোগ করা হয়েছে।"
                    } else {
                        "The function `$fnName()` requires the `$header` header file. Added `$includeLine` at the top of your program."
                    },
                    fixedLine = includeLine,
                    fixedCode = fixedCode,
                    isOfflineFix = true
                )
            }
            // Common typo in function call (e.g., pritnf -> printf)
            val correctedTypo = commonTypos[fnName.lowercase()]
            if (correctedTypo != null) {
                val idx = primaryLine - 1
                val updatedLine = lines[idx].replaceFirst(Regex("""\b${Regex.escape(fnName)}\b"""), correctedTypo)
                if (updatedLine != lines[idx]) {
                    lines[idx] = updatedLine
                    return AiErrorFixResult(
                        lineNumber = primaryLine,
                        explanation = if (language == AiExplanationLanguage.BENGALI) {
                            "লাইন $primaryLine-এ `$fnName` বানানটা ভুল ছিল। এটাকে ঠিক করে `$correctedTypo` করা হয়েছে।"
                        } else {
                            "Typo on line $primaryLine: `$fnName` is not a valid C function. Corrected it to `$correctedTypo`."
                        },
                        fixedLine = updatedLine,
                        fixedCode = lines.joinToString("\n"),
                        isOfflineFix = true
                    )
                }
            }
        }

        // 3. Undeclared identifier (typo, bool/true/false, stray accidental word like 'h', or missing int declaration)
        val undeclaredMatch = undeclaredRegex.find(msg)
        if (undeclaredMatch != null) {
            val ident = undeclaredMatch.groupValues[1]
            val idx = primaryLine - 1
            val currentLine = lines[idx]

            // 3a. bool / true / false missing <stdbool.h>
            if ((ident == "bool" || ident == "true" || ident == "false") && !code.contains("<stdbool.h>")) {
                val includeLine = "#include <stdbool.h>"
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "C-তে `$ident` ব্যবহার করতে হলে `#include <stdbool.h>` যোগ করতে হয়। উপরে হেডারটা যোগ করে দেওয়া হয়েছে।"
                    } else {
                        "Using `$ident` in C requires `#include <stdbool.h>`. Added it at the top of your file."
                    },
                    fixedLine = includeLine,
                    fixedCode = "$includeLine\n$code",
                    isOfflineFix = true
                )
            }

            // 3b. Common keyword/function typo (e.g., print -> printf, scnaf -> scanf, retrun -> return)
            val typoFix = commonTypos[ident.lowercase()]
            if (typoFix != null) {
                val updatedLine = currentLine.replaceFirst(Regex("""\b${Regex.escape(ident)}\b"""), typoFix)
                if (updatedLine != currentLine) {
                    lines[idx] = updatedLine
                    return AiErrorFixResult(
                        lineNumber = primaryLine,
                        explanation = if (language == AiExplanationLanguage.BENGALI) {
                            "লাইন $primaryLine-এ `$ident` বানান ভুল ছিল। ঠিক করে `$typoFix` করে দেওয়া হয়েছে।"
                        } else {
                            "Typo on line $primaryLine: `$ident` was likely meant to be `$typoFix`."
                        },
                        fixedLine = updatedLine,
                        fixedCode = lines.joinToString("\n"),
                        isOfflineFix = true
                    )
                }
            }

            // 3c. Stray accidental identifier alone on a line (e.g., user accidentally typed "h" before "}")
            val trimmed = currentLine.trim()
            if (trimmed == ident || trimmed == "$ident;") {
                lines.removeAt(idx)
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ ভুল করে অতিরিক্ত `$ident` লেখা হয়ে গেছে, যেটা কোনো ভেরিয়েবল বা C স্টেটমেন্ট নয়। অপ্রয়োজনীয় লাইনটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine contains a stray undeclared token `$ident` that isn't a valid C statement or variable. Removed the stray line."
                    },
                    fixedLine = "// Removed stray '$ident' from line $primaryLine",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }

            // 3d. Undeclared simple variable assigned on that line (e.g. `x = 10;` -> `int x = 10;`)
            val assignPattern = Regex("""^(\s*)(${Regex.escape(ident)})\s*=(?!=)""")
            if (assignPattern.containsMatchIn(currentLine)) {
                val updatedLine = currentLine.replaceFirst(assignPattern, "$1int $2 =")
                lines[idx] = updatedLine
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ `$ident` ভেরিয়েবলটি আগে declare করা হয়নি। এর আগে `int` যোগ করে ভেরিয়েবলটি declare করা হয়েছে।"
                    } else {
                        "Variable `$ident` on line $primaryLine was used without declaring its data type. Declared it as `int $ident`."
                    },
                    fixedLine = updatedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 4. Missing semicolon (`expected ';' before ...`)
        if (expectedSemicolonRegex.containsMatchIn(msg)) {
            val semicolonTargetIdx = findSemicolonTargetLine(lines, primaryLine - 1)
            val originalLine = lines[semicolonTargetIdx]
            val fixedLine = appendSemicolonBeforeComment(originalLine)
            if (fixedLine != originalLine) {
                lines[semicolonTargetIdx] = fixedLine
                val targetLineNo = semicolonTargetIdx + 1
                return AiErrorFixResult(
                    lineNumber = targetLineNo,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $targetLineNo-এর শেষে সেমিকোলন (`;`) বাদ পড়ে গেছে। C প্রোগ্রামে প্রতিটি স্টেটমেন্টের শেষে `;` দিতে হয়।"
                    } else {
                        "Missing semicolon (`;`) at the end of line $targetLineNo. Every C statement must end with `;`."
                    },
                    fixedLine = fixedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 5. Missing terminating quote (`missing terminating " character`)
        if (missingQuoteRegex.containsMatchIn(msg)) {
            val idx = primaryLine - 1
            val line = lines[idx]
            val quoteCount = countUnescapedQuotes(line)
            if (quoteCount % 2 == 1) {
                val fixedLine = when {
                    line.trimEnd().endsWith(");") -> {
                        val pos = line.lastIndexOf(");")
                        line.substring(0, pos) + "\");" + line.substring(pos + 2)
                    }
                    line.trimEnd().endsWith(")") -> {
                        val pos = line.lastIndexOf(")")
                        line.substring(0, pos) + "\")" + line.substring(pos + 1)
                    }
                    else -> "${line.trimEnd()}\""
                }
                lines[idx] = fixedLine
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ স্ট্রিং-এর শেষের ডাবল কোট (`\"`) বন্ধ করা হয়নি। কোটেশন মার্ক বন্ধ করে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine has an unclosed string literal (missing `\"`). Closed the quotation mark."
                    },
                    fixedLine = fixedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 6. Missing closing parenthesis `)`
        if (expectedCloseParenRegex.containsMatchIn(msg)) {
            val idx = primaryLine - 1
            val line = lines[idx]
            val openCount = line.count { it == '(' }
            val closeCount = line.count { it == ')' }
            if (openCount > closeCount) {
                val missing = ")".repeat(openCount - closeCount)
                val fixedLine = if (line.trimEnd().endsWith(";")) {
                    val semiPos = line.lastIndexOf(';')
                    line.substring(0, semiPos) + missing + line.substring(semiPos)
                } else {
                    line.trimEnd() + missing
                }
                lines[idx] = fixedLine
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ বন্ধনী `)` বন্ধ করা হয়নি। প্রয়োজনীয় `$missing` যোগ করে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine is missing a closing parenthesis `)`. Added `$missing` to balance the expression."
                    },
                    fixedLine = fixedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 7. Missing closing curly brace `}` at end of file/function
        if (expectedCloseBraceRegex.containsMatchIn(msg)) {
            val openBraces = code.count { it == '{' }
            val closeBraces = code.count { it == '}' }
            if (openBraces > closeBraces) {
                val missingCount = openBraces - closeBraces
                repeat(missingCount) { lines.add("}") }
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "তোমার কোডে $missingCount টি ক্লোজিং কার্লি ব্রেস (`}`) বাদ পড়েছে। শেষে `}` যোগ করে ব্লকটা বন্ধ করে দেওয়া হয়েছে।"
                    } else {
                        "Your code is missing $missingCount closing curly brace(s) `}`. Added the missing `}` at the end."
                    },
                    fixedLine = "}",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // Complex error — let Gemini AI handle it!
        return null
    }

    private fun findSemicolonTargetLine(lines: List<String>, reportedIdx: Int): Int {
        val currentTrim = lines[reportedIdx].trim()
        // If GCC reported expected ';' before '}', 'return', 'printf', etc., usually the previous non-empty line is missing ';'
        if (reportedIdx > 0 && (currentTrim.startsWith("}") || currentTrim.startsWith("return") || currentTrim.startsWith("else") || currentTrim.endsWith(";"))) {
            var prev = reportedIdx - 1
            while (prev >= 0) {
                val t = lines[prev].substringBefore("//").trim()
                if (t.isNotEmpty() && !t.startsWith("#") && !t.endsWith(";") && !t.endsWith("{") && !t.endsWith("}") && !t.endsWith(":")) {
                    return prev
                }
                if (t.isNotEmpty()) break
                prev--
            }
        }
        return reportedIdx
    }

    private fun appendSemicolonBeforeComment(line: String): String {
        val commentIdx = findLineCommentStart(line)
        return if (commentIdx >= 0) {
            val codePart = line.substring(0, commentIdx).trimEnd()
            val commentPart = line.substring(commentIdx)
            if (codePart.endsWith(";")) line else "$codePart; $commentPart"
        } else {
            val trimmed = line.trimEnd()
            if (trimmed.endsWith(";")) line else "$trimmed;"
        }
    }

    private fun findLineCommentStart(line: String): Int {
        var inQuotes = false
        for (i in 0 until line.length - 1) {
            if (line[i] == '"' && (i == 0 || line[i - 1] != '\\')) {
                inQuotes = !inQuotes
            } else if (!inQuotes && line[i] == '/' && line[i + 1] == '/') {
                return i
            }
        }
        return -1
    }

    private fun countUnescapedQuotes(line: String): Int {
        var count = 0
        var i = 0
        while (i < line.length) {
            if (line[i] == '\\') {
                i += 2
                continue
            }
            if (line[i] == '"') count++
            i++
        }
        return count
    }
}
