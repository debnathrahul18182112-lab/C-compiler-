package com.example.editor

import com.example.data.AiErrorFixResult
import com.example.data.AiExplanationLanguage
import com.example.data.CompilerDiagnostic
import com.example.data.DiagnosticSeverity

/**
 * Instant, 100% offline C syntax error analyzer and fixer for common GCC errors:
 * - Missing semicolons (;)
 * - Missing #include headers (<stdio.h>, <stdlib.h>, <string.h>, <math.h>, <stdbool.h>, etc.)
 * - Common typos & auto-capitalized keywords from mobile keyboards (Int -> int, Main -> main, pritnf -> printf)
 * - Stray tokens/characters ('.', 'h', '@', extra closing braces, etc.)
 * - Missing '&' in scanf()
 * - Unclosed quotes ("), parentheses ()), brackets (]), and braces (})
 * - Variable redeclaration & simple undeclared variables
 *
 * Returns null for complex logic/pointer/struct errors so those route to Gemini AI.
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
        "swicth" to "switch",
        "incldue" to "include",
        "inlcude" to "include"
    )

    private val capitalizedTypes = mapOf(
        "Int" to "int",
        "Float" to "float",
        "Double" to "double",
        "Char" to "char",
        "Void" to "void",
        "Long" to "long",
        "Short" to "short",
        "Const" to "const",
        "Struct" to "struct",
        "String" to "char*",
        "Boolean" to "bool"
    )

    private val implicitFnRegex = Regex("""implicit declaration of function ['‘`]([A-Za-z_][A-Za-z0-9_]*)['’`]""")
    private val undeclaredRegex = Regex("""['‘`]([A-Za-z_][A-Za-z0-9_]*)['’`]\s+undeclared""")
    private val unknownTypeRegex = Regex("""unknown type name ['‘`]([A-Za-z_][A-Za-z0-9_]*)['’`]""")
    private val redeclarationRegex = Regex("""redeclaration of ['‘`]([A-Za-z_][A-Za-z0-9_]*)['’`]""")
    private val expectedBeforeTokenRegex = Regex(
        """expected\s+(?:identifier or ['‘`]\(['’`]|expression|declaration specifiers(?:\s+or\s+['‘`]\.\.\.['’`])?|statement)\s+before\s+['‘`]([^'’`]+)['’`]\s+token"""
    )
    private val expectedBeforeConstantRegex = Regex(
        """expected\s+(?:identifier or ['‘`]\(['’`]|expression|declaration specifiers(?:\s+or\s+['‘`]\.\.\.['’`])?|statement|['‘`];['’`])\s+before\s+(numeric|string|character)\s+constant"""
    )
    private val invalidSuffixRegex = Regex("""invalid suffix ['‘`]([^'’`]+)['’`]\s+on\s+(?:integer|floating)\s+constant""")
    private val strayCharRegex = Regex("""stray\s+['‘`]([^'’`]+)['’`]\s+in program""")
    private val expectedSemicolonRegex = Regex("""expected\s+['‘`];['’`]|expected\s+['‘`],['’`]\s+or\s+['‘`];['’`]""")
    private val expectedDeclEndRegex = Regex("""expected\s+['‘`]=['’`],\s*['‘`],['’`],\s*['‘`];['’`],\s*['‘`]asm['’`]\s+or\s+['‘`]__attribute__['’`]""")
    private val expectedCloseParenRegex = Regex("""expected\s+['‘`]\)['’`]""")
    private val expectedCloseBracketRegex = Regex("""expected\s+['‘`]\]['’`]""")
    private val expectedCloseBraceRegex = Regex("""expected\s+['‘`]\}['’`]|at end of input""")
    private val missingQuoteRegex = Regex("""missing terminating\s+["']\s+character""")
    private val scanfMissingAmpRegex = Regex("""expects argument of type ['‘`][^'’`]+\*['’`],\s+but argument \d+ has type""")
    private val unterminatedCommentRegex = Regex("""unterminated comment""")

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

        // 2. Stray character in program (e.g., stray '@' / '#' / non-ASCII from phone keyboard)
        val strayMatch = strayCharRegex.find(msg)
        if (strayMatch != null) {
            val idx = primaryLine - 1
            val original = lines[idx]
            val strayToken = strayMatch.groupValues[1]
            val cleaned = if (strayToken.startsWith("\\")) {
                original.filter { it.code in 32..126 || it == '\t' }
            } else {
                original.replace(strayToken, "")
            }
            if (cleaned != original) {
                if (cleaned.isBlank()) {
                    lines.removeAt(idx)
                } else {
                    lines[idx] = cleaned
                }
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ ভুল করে একটি অপ্রয়োজনীয় ক্যারেক্টার ('$strayToken') ঢুকে গেছে, যা C কোডে অনুমোদিত নয়। ওটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine contains a stray invalid character ('$strayToken') that is not allowed in C syntax. Removed it cleanly."
                    },
                    fixedLine = cleaned.ifBlank { "// Removed stray character on line $primaryLine" },
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 3. Stray / unexpected token before identifier, expression, or declaration (e.g. `expected identifier or '(' before '.' token`)
        val beforeTokenMatch = expectedBeforeTokenRegex.find(msg)
        if (beforeTokenMatch != null) {
            val badToken = beforeTokenMatch.groupValues[1]
            val idx = primaryLine - 1
            val original = lines[idx]
            val trimmed = original.trim()

            // Case 3a: Whole line is just stray punctuation/junk (like `.` or `..` or `;` or extra `}`)
            if (trimmed == badToken || trimmed.all { !it.isLetterOrDigit() && it != '{' && it != '#' }) {
                lines.removeAt(idx)
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ ভুল করে অতিরিক্ত '$badToken' লেখা হয়ে গেছে, যা বৈধ C স্টেটমেন্ট নয়। অপ্রয়োজনীয় '$badToken' লাইনটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine has an unexpected stray '$badToken' token that isn't valid C syntax. Removed the stray token."
                    },
                    fixedLine = "// Removed stray '$badToken' from line $primaryLine",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }

            // Case 3b: Remove the exact stray token at the reported column (or first occurrence on that line)
            val colIdx = (targetDiag?.column?.minus(1) ?: original.indexOf(badToken))
                .coerceIn(0, (original.length - badToken.length).coerceAtLeast(0))
            val updated = if (original.startsWith(badToken, colIdx)) {
                original.removeRange(colIdx, colIdx + badToken.length)
            } else {
                original.replaceFirst(badToken, "")
            }
            if (updated != original) {
                if (updated.isBlank()) lines.removeAt(idx) else lines[idx] = updated
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ ভুল জায়গায় '$badToken' বসে গিয়েছিল, তাই কম্পাইলার কোডটা বুঝতে পারেনি। অপ্রয়োজনীয় '$badToken' সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine had an unexpected '$badToken' token in the wrong position. Removed '$badToken' to fix the syntax."
                    },
                    fixedLine = updated.ifBlank { "// Removed unexpected '$badToken'" },
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 3c. Stray numeric / string / character constant (e.g., `expected identifier or '(' before numeric constant` when `00` is typed after `}`)
        val beforeConstMatch = expectedBeforeConstantRegex.find(msg)
        if (beforeConstMatch != null) {
            val constKind = beforeConstMatch.groupValues[1]
            val idx = primaryLine - 1
            val original = lines[idx]
            val trimmed = original.substringBefore("//").trim()

            // Whole line is a stray constant (like `00`, `123`, `"abc"`, `'x'`) or sits outside function braces
            val isStrayConstantLine = when (constKind) {
                "numeric" -> Regex("""^[+-]?[0-9]+(?:\.[0-9]+)?[uUlLfF]*;?$""").matches(trimmed)
                "string" -> Regex("""^".*";?$""").matches(trimmed)
                "character" -> Regex("""^'.*';?$""").matches(trimmed)
                else -> false
            }
            if (isStrayConstantLine || isOutsideFunctionBody(lines, idx)) {
                lines.removeAt(idx)
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ ভুল করে একটি অপ্রয়োজনীয় '$trimmed' ($constKind constant) লেখা হয়ে গেছে, যা বৈধ C স্টেটমেন্ট নয়। অপ্রয়োজনীয় লাইনটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine contains a stray $constKind constant ('$trimmed') that isn't a valid C declaration or statement. Removed the stray line."
                    },
                    fixedLine = "// Removed stray '$trimmed' from line $primaryLine",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 3d. Invalid suffix on integer/floating constant (e.g., stray `12abc` typed accidentally)
        val invalidSuffixMatch = invalidSuffixRegex.find(msg)
        if (invalidSuffixMatch != null) {
            val idx = primaryLine - 1
            val trimmed = lines[idx].substringBefore("//").trim()
            if (isOutsideFunctionBody(lines, idx) || Regex("""^[0-9]+[A-Za-z_][A-Za-z0-9_]*;?$""").matches(trimmed)) {
                lines.removeAt(idx)
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ ভুল করে '$trimmed' লেখা হয়ে গেছে, যা বৈধ C সংখ্যা বা ভেরিয়েবল নাম নয় (ভেরিয়েবল সংখ্যা দিয়ে শুরু হতে পারে না)। অপ্রয়োজনীয় লাইনটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine has an invalid token '$trimmed' (C identifiers cannot start with a number). Removed the stray line."
                    },
                    fixedLine = "// Removed invalid token '$trimmed' from line $primaryLine",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 3e. Unterminated block comment `/* ...`
        if (unterminatedCommentRegex.containsMatchIn(msg)) {
            lines.add("*/")
            return AiErrorFixResult(
                lineNumber = primaryLine,
                explanation = if (language == AiExplanationLanguage.BENGALI) {
                    "লাইন $primaryLine-এ শুরু হওয়া মাল্টি-লাইন কমেন্ট '/*' বন্ধ করা হয়নি। শেষে '*/' যোগ করে কমেন্টটি বন্ধ করে দেওয়া হয়েছে।"
                } else {
                    "The block comment starting at line $primaryLine was never closed. Added '*/' to close the comment."
                },
                fixedLine = "*/",
                fixedCode = lines.joinToString("\n"),
                isOfflineFix = true
            )
        }

        // 4. Unknown type name (auto-capitalized Int/Float/Char/Void/Double or missing <stdbool.h> for bool)
        val unknownTypeMatch = unknownTypeRegex.find(msg)
        if (unknownTypeMatch != null) {
            val typeName = unknownTypeMatch.groupValues[1]
            if (typeName == "bool" && !code.contains("<stdbool.h>")) {
                val includeLine = "#include <stdbool.h>"
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "C-তে 'bool' ব্যবহার করতে হলে #include <stdbool.h> যোগ করতে হয়। উপরে হেডারটা যোগ করে দেওয়া হয়েছে।"
                    } else {
                        "Using 'bool' in C requires #include <stdbool.h>. Added it at the top of your file."
                    },
                    fixedLine = includeLine,
                    fixedCode = "$includeLine\n$code",
                    isOfflineFix = true
                )
            }
            val fixedType = capitalizedTypes[typeName] ?: commonTypos[typeName.lowercase()]
            if (fixedType != null) {
                val idx = primaryLine - 1
                val updatedLine = lines[idx].replaceFirst(Regex("""\b${Regex.escape(typeName)}\b"""), fixedType)
                if (updatedLine != lines[idx]) {
                    lines[idx] = updatedLine
                    return AiErrorFixResult(
                        lineNumber = primaryLine,
                        explanation = if (language == AiExplanationLanguage.BENGALI) {
                            "C ল্যাঙ্গুয়েজ case-sensitive, তাই '$typeName'-এর বদলে ছোট হাতের '$fixedType' লিখতে হয়। লাইন $primaryLine ঠিক করে দেওয়া হয়েছে।"
                        } else {
                            "C is case-sensitive, so '$typeName' must be written as '$fixedType'. Fixed line $primaryLine."
                        },
                        fixedLine = updatedLine,
                        fixedCode = lines.joinToString("\n"),
                        isOfflineFix = true
                    )
                }
            }
        }

        // 5. Undefined reference to 'main' (user wrote Main() or mian())
        if (gccErrorOutput.contains("undefined reference to `main'") ||
            gccErrorOutput.contains("undefined reference to 'main'")
        ) {
            val mainTypoIdx = lines.indexOfFirst { Regex("""\b(Main|MAIN|mian)\s*\(""").containsMatchIn(it) }
            if (mainTypoIdx >= 0) {
                val updated = lines[mainTypoIdx].replace(Regex("""\b(Main|MAIN|mian)\s*\("""), "main(")
                lines[mainTypoIdx] = updated
                return AiErrorFixResult(
                    lineNumber = mainTypoIdx + 1,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "C প্রোগ্রামের এন্ট্রি ফাংশনের নাম সবসময় ছোট হাতের main() হতে হয়। লাইন ${mainTypoIdx + 1}-এ এটা ঠিক করে main() করা হয়েছে।"
                    } else {
                        "Every C program's entry function must be spelled lowercase main(). Fixed line ${mainTypoIdx + 1}."
                    },
                    fixedLine = updated,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 6. Missing #include header for standard C library functions (printf, sqrt, strlen, etc.)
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
                        "$fnName() ফাংশন ব্যবহার করার জন্য $includeLine হেডার ফাইল যোগ করা হয়নি। ফাইলের একদম উপরে $includeLine যোগ করা হয়েছে।"
                    } else {
                        "The function $fnName() requires the $header header file. Added $includeLine at the top of your program."
                    },
                    fixedLine = includeLine,
                    fixedCode = fixedCode,
                    isOfflineFix = true
                )
            }
            val correctedTypo = commonTypos[fnName.lowercase()]
            if (correctedTypo != null) {
                val idx = primaryLine - 1
                val updatedLine = lines[idx].replaceFirst(Regex("""\b${Regex.escape(fnName)}\b"""), correctedTypo)
                if (updatedLine != lines[idx]) {
                    lines[idx] = updatedLine
                    return AiErrorFixResult(
                        lineNumber = primaryLine,
                        explanation = if (language == AiExplanationLanguage.BENGALI) {
                            "লাইন $primaryLine-এ '$fnName' বানানটা ভুল ছিল। এটাকে ঠিক করে '$correctedTypo' করা হয়েছে।"
                        } else {
                            "Typo on line $primaryLine: '$fnName' is not a valid C function. Corrected it to '$correctedTypo'."
                        },
                        fixedLine = updatedLine,
                        fixedCode = lines.joinToString("\n"),
                        isOfflineFix = true
                    )
                }
            }
        }

        // 7. Missing '&' inside scanf("%d", varName)
        if (scanfMissingAmpRegex.containsMatchIn(gccErrorOutput) && lines[primaryLine - 1].contains("scanf")) {
            val idx = primaryLine - 1
            val line = lines[idx]
            val fixed = line.replace(Regex("""(scanf\s*\(\s*"[^"]*"\s*,\s*)([A-Za-z_][A-Za-z0-9_]*)"""), "$1&$2")
            if (fixed != line) {
                lines[idx] = fixed
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "scanf()-এ ভেরিয়েবলের মেমোরি ঠিকানা পাঠাতে ভেরিয়েবলের আগে '&' দিতে হয়। লাইন $primaryLine-এ '&' যোগ করে দেওয়া হয়েছে।"
                    } else {
                        "scanf() needs the address-of operator '&' before the variable name. Added '&' on line $primaryLine."
                    },
                    fixedLine = fixed,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 8. Redeclaration of existing variable (e.g., `int x = 5;` twice -> `x = 5;`)
        val redeclMatch = redeclarationRegex.find(msg)
        if (redeclMatch != null) {
            val varName = redeclMatch.groupValues[1]
            val idx = primaryLine - 1
            val original = lines[idx]
            val updated = original.replaceFirst(
                Regex("""^(\s*)(?:int|float|double|char|long|short|bool)\s+(${Regex.escape(varName)}\s*=)"""),
                "$1$2"
            )
            if (updated != original) {
                lines[idx] = updated
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "'$varName' ভেরিয়েবলটি আগে একবার declare করা আছে, তাই লাইন $primaryLine-এ আবার টাইপ লেখা যাবে না। বাড়তি টাইপটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Variable '$varName' was already declared earlier, so you shouldn't repeat its type on line $primaryLine. Removed the duplicate type."
                    },
                    fixedLine = updated,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 9. Undeclared identifier (typo, bool/true/false, stray accidental word like 'h', or missing int declaration)
        val undeclaredMatch = undeclaredRegex.find(msg)
        if (undeclaredMatch != null) {
            val ident = undeclaredMatch.groupValues[1]
            val idx = primaryLine - 1
            val currentLine = lines[idx]

            if ((ident == "bool" || ident == "true" || ident == "false") && !code.contains("<stdbool.h>")) {
                val includeLine = "#include <stdbool.h>"
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "C-তে '$ident' ব্যবহার করতে হলে #include <stdbool.h> যোগ করতে হয়। উপরে হেডারটা যোগ করে দেওয়া হয়েছে।"
                    } else {
                        "Using '$ident' in C requires #include <stdbool.h>. Added it at the top of your file."
                    },
                    fixedLine = includeLine,
                    fixedCode = "$includeLine\n$code",
                    isOfflineFix = true
                )
            }

            val typoFix = commonTypos[ident.lowercase()]
            if (typoFix != null) {
                val updatedLine = currentLine.replaceFirst(Regex("""\b${Regex.escape(ident)}\b"""), typoFix)
                if (updatedLine != currentLine) {
                    lines[idx] = updatedLine
                    return AiErrorFixResult(
                        lineNumber = primaryLine,
                        explanation = if (language == AiExplanationLanguage.BENGALI) {
                            "লাইন $primaryLine-এ '$ident' বানান ভুল ছিল। ঠিক করে '$typoFix' করে দেওয়া হয়েছে।"
                        } else {
                            "Typo on line $primaryLine: '$ident' was likely meant to be '$typoFix'."
                        },
                        fixedLine = updatedLine,
                        fixedCode = lines.joinToString("\n"),
                        isOfflineFix = true
                    )
                }
            }

            val trimmed = currentLine.trim()
            if (trimmed == ident || trimmed == "$ident;") {
                lines.removeAt(idx)
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ ভুল করে অতিরিক্ত '$ident' লেখা হয়ে গেছে, যেটা কোনো ভেরিয়েবল বা C স্টেটমেন্ট নয়। অপ্রয়োজনীয় লাইনটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine contains a stray undeclared token '$ident' that isn't a valid C statement or variable. Removed the stray line."
                    },
                    fixedLine = "// Removed stray '$ident' from line $primaryLine",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }

            val assignPattern = Regex("""^(\s*)(${Regex.escape(ident)})\s*=(?!=)""")
            if (assignPattern.containsMatchIn(currentLine)) {
                val updatedLine = currentLine.replaceFirst(assignPattern, "$1int $2 =")
                lines[idx] = updatedLine
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $primaryLine-এ '$ident' ভেরিয়েবলটি আগে declare করা হয়নি। এর আগে 'int' যোগ করে ভেরিয়েবলটি declare করা হয়েছে।"
                    } else {
                        "Variable '$ident' on line $primaryLine was used without declaring its data type. Declared it as 'int $ident'."
                    },
                    fixedLine = updatedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 10. Missing semicolon (`expected ';' before ...`)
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
                        "লাইন $targetLineNo-এর শেষে সেমিকোলন (;) বাদ পড়ে গেছে। C প্রোগ্রামে প্রতিটি স্টেটমেন্টের শেষে ';' দিতে হয়।"
                    } else {
                        "Missing semicolon (;) at the end of line $targetLineNo. Every C statement must end with ';'."
                    },
                    fixedLine = fixedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 11. Missing terminating quote (`missing terminating " character`)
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
                        "লাইন $primaryLine-এ স্ট্রিং-এর শেষের ডাবল কোট (\") বন্ধ করা হয়নি। কোটেশন মার্ক বন্ধ করে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine has an unclosed string literal (missing \"). Closed the quotation mark."
                    },
                    fixedLine = fixedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 12. Missing closing parenthesis `)` or bracket `]`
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
                        "লাইন $primaryLine-এ বন্ধনী ')' বন্ধ করা হয়নি। প্রয়োজনীয় '$missing' যোগ করে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine is missing a closing parenthesis ')'. Added '$missing' to balance the expression."
                    },
                    fixedLine = fixedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        if (expectedCloseBracketRegex.containsMatchIn(msg)) {
            val idx = primaryLine - 1
            val line = lines[idx]
            val openCount = line.count { it == '[' }
            val closeCount = line.count { it == ']' }
            if (openCount > closeCount) {
                val missing = "]".repeat(openCount - closeCount)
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
                        "লাইন $primaryLine-এ থার্ড ব্র্যাকেট ']' বন্ধ করা হয়নি। প্রয়োজনীয় '$missing' যোগ করে দেওয়া হয়েছে।"
                    } else {
                        "Line $primaryLine is missing a closing bracket ']'. Added '$missing'."
                    },
                    fixedLine = fixedLine,
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 13. Missing closing curly brace `}` at end of file/function
        if (expectedCloseBraceRegex.containsMatchIn(msg)) {
            val openBraces = code.count { it == '{' }
            val closeBraces = code.count { it == '}' }
            if (openBraces > closeBraces) {
                val missingCount = openBraces - closeBraces
                repeat(missingCount) { lines.add("}") }
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "তোমার কোডে $missingCount টি ক্লোজিং কার্লি ব্রেস ('}') বাদ পড়েছে। শেষে '}' যোগ করে ব্লকটা বন্ধ করে দেওয়া হয়েছে।"
                    } else {
                        "Your code is missing $missingCount closing curly brace(s) '}'. Added the missing '}' at the end."
                    },
                    fixedLine = "}",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }
        }

        // 14. Top-level declaration / EOF syntax error (`expected '=', ',', ';', 'asm' or '__attribute__' at end of input / before ...`)
        if (expectedDeclEndRegex.containsMatchIn(msg)) {
            val openBraces = code.count { it == '{' }
            val closeBraces = code.count { it == '}' }
            if (openBraces > closeBraces) {
                val missingCount = openBraces - closeBraces
                repeat(missingCount) { lines.add("}") }
                return AiErrorFixResult(
                    lineNumber = primaryLine,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "তোমার কোডে $missingCount টি ক্লোজিং কার্লি ব্রেস ('}') বাদ পড়েছে। শেষে '}' যোগ করে ব্লকটা বন্ধ করে দেওয়া হয়েছে।"
                    } else {
                        "Your code is missing $missingCount closing curly brace(s) '}'. Added the missing '}' at the end."
                    },
                    fixedLine = "}",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }

            // Find the offending non-blank line at or just before primaryLine
            var targetIdx = (primaryLine - 1).coerceIn(0, lines.lastIndex)
            while (targetIdx > 0 && lines[targetIdx].substringBefore("//").isBlank()) {
                targetIdx--
            }
            val rawLine = lines[targetIdx]
            val trimmed = rawLine.substringBefore("//").trim()
            val targetLineNo = targetIdx + 1

            // Case 14a: Missing () on main header (e.g. `int main` without `()`)
            if (Regex("""^(?:int|void)\s+main\s*$""").matches(trimmed)) {
                val fixed = "$trimmed() {\n    return 0;\n}"
                lines[targetIdx] = fixed
                return AiErrorFixResult(
                    lineNumber = targetLineNo,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $targetLineNo-এ main ফাংশনের পরে '()' আর '{ }' বাদ পড়ে গেছে। ওটা ঠিক করে দেওয়া হয়েছে।"
                    } else {
                        "Line $targetLineNo is missing '()' and a function body '{ }' after main. Added them cleanly."
                    },
                    fixedLine = "$trimmed() {",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }

            // Case 14b: Single stray identifier / junk word outside braces (e.g., accidental word after `}`)
            if (Regex("""^[A-Za-z_][A-Za-z0-9_]*$""").matches(trimmed)) {
                lines.removeAt(targetIdx)
                return AiErrorFixResult(
                    lineNumber = targetLineNo,
                    explanation = if (language == AiExplanationLanguage.BENGALI) {
                        "লাইন $targetLineNo-এ ফাংশনের বাইরে ভুল করে অতিরিক্ত '$trimmed' লেখা হয়ে গেছে, যা বৈধ C ডিক্লারেশন নয়। অপ্রয়োজনীয় লাইনটা সরিয়ে দেওয়া হয়েছে।"
                    } else {
                        "Line $targetLineNo has a stray incomplete token '$trimmed' outside a function block. Removed the stray line."
                    },
                    fixedLine = "// Removed stray '$trimmed' from line $targetLineNo",
                    fixedCode = lines.joinToString("\n"),
                    isOfflineFix = true
                )
            }

            // Case 14c: Incomplete declaration missing trailing semicolon (e.g., `int x` at top level)
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && !trimmed.endsWith(";") && !trimmed.endsWith("}") && !trimmed.endsWith("{")) {
                val fixed = appendSemicolonBeforeComment(rawLine)
                if (fixed != rawLine) {
                    lines[targetIdx] = fixed
                    return AiErrorFixResult(
                        lineNumber = targetLineNo,
                        explanation = if (language == AiExplanationLanguage.BENGALI) {
                            "লাইন $targetLineNo-এ ডিক্লারেশনের শেষে সেমিকোলন (;) বাদ পড়েছে। শেষে ';' যোগ করে দেওয়া হয়েছে।"
                        } else {
                            "Line $targetLineNo is missing a semicolon (;) at the end of the declaration. Added ';'."
                        },
                        fixedLine = fixed,
                        fixedCode = lines.joinToString("\n"),
                        isOfflineFix = true
                    )
                }
            }
        }

        // 15. Extra closing curly brace `}` (more `}` than `{`)
        val totalOpenBraces = code.count { it == '{' }
        val totalCloseBraces = code.count { it == '}' }
        if (totalCloseBraces > totalOpenBraces && lines[primaryLine - 1].trim() == "}") {
            lines.removeAt(primaryLine - 1)
            return AiErrorFixResult(
                lineNumber = primaryLine,
                explanation = if (language == AiExplanationLanguage.BENGALI) {
                    "লাইন $primaryLine-এ একটি অতিরিক্ত ক্লোজিং ব্রেস '}' আছে যার কোনো ওপেনিং '{' নেই। অতিরিক্ত '}' সরিয়ে দেওয়া হয়েছে।"
                } else {
                    "Line $primaryLine has an extra closing brace '}' without a matching '{'. Removed the extra '}'."
                },
                fixedLine = "// Removed extra '}' on line $primaryLine",
                fixedCode = lines.joinToString("\n"),
                isOfflineFix = true
            )
        }

        // Complex error — route to Gemini AI (or buildFallbackFix if no key / offline)
        return null
    }

    /**
     * Guaranteed GCC-diagnostic-powered fallback that ALWAYS returns an actionable AiErrorFixResult
     * with exact line number, clear English or Bengali explanation, and a working Apply Fix result.
     * Used whenever no Gemini API key is configured or if the cloud Gemini API fails.
     */
    fun buildFallbackFix(
        code: String,
        gccErrorOutput: String,
        diagnostics: List<CompilerDiagnostic>,
        focusLine: Int?,
        language: AiExplanationLanguage,
        fallbackNote: String? = null
    ): AiErrorFixResult {
        // First retry deterministic rules in case forceCloudAi bypassed them
        tryFix(code, gccErrorOutput, diagnostics, focusLine, language)?.let { deterministic ->
            return deterministic.copy(fallbackNote = fallbackNote)
        }

        val lines = code.lines().toMutableList().ifEmpty { mutableListOf("") }
        val parsedDiags = if (diagnostics.isNotEmpty()) {
            diagnostics
        } else {
            com.example.data.CompilerRepository.parseGccDiagnostics(gccErrorOutput)
        }
        val errorDiags = parsedDiags.filter { it.severity == DiagnosticSeverity.ERROR }
        val targetDiag = when {
            focusLine != null -> errorDiags.firstOrNull { it.line == focusLine } ?: errorDiags.firstOrNull()
            else -> errorDiags.firstOrNull()
        } ?: parsedDiags.firstOrNull()

        val primaryLine = (targetDiag?.line ?: focusLine ?: 1).coerceIn(1, lines.size)
        val idx = primaryLine - 1
        val originalLine = lines[idx]
        val trimmedLine = originalLine.substringBefore("//").trim()
        val rawGccMsg = (targetDiag?.message ?: extractFirstErrorLine(gccErrorOutput))
            .replace(Regex("""^error:\s*""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "syntax error near line $primaryLine" }

        // Safe best-effort repair so "Apply Fix" always yields a meaningful edit
        val (repairedLine, repairedCode, fixActionEn, fixActionBn) = when {
            // If line is outside any function body and isn't a preprocessor/declaration/brace, remove stray line
            trimmedLine.isNotEmpty() &&
                !trimmedLine.startsWith("#") &&
                !trimmedLine.startsWith("//") &&
                !trimmedLine.startsWith("/*") &&
                !trimmedLine.contains("(") &&
                !trimmedLine.contains("{") &&
                !trimmedLine.contains("}") &&
                isOutsideFunctionBody(lines, idx) -> {
                val updated = lines.toMutableList().apply { removeAt(idx) }
                Quadruple(
                    "// Removed stray line $primaryLine: $trimmedLine",
                    updated.joinToString("\n"),
                    "Removed the stray invalid code on line $primaryLine outside main().",
                    "লাইন $primaryLine-এ ফাংশনের বাইরে থাকা অবৈধ কোডটি সরিয়ে দেওয়া হয়েছে।"
                )
            }

            // Unbalanced parentheses on this line
            originalLine.count { it == '(' } > originalLine.count { it == ')' } -> {
                val missing = ")".repeat(originalLine.count { it == '(' } - originalLine.count { it == ')' })
                val fixed = if (originalLine.trimEnd().endsWith(";")) {
                    val pos = originalLine.lastIndexOf(';')
                    originalLine.substring(0, pos) + missing + originalLine.substring(pos)
                } else {
                    originalLine.trimEnd() + missing
                }
                val updated = lines.toMutableList().apply { this[idx] = fixed }
                Quadruple(
                    fixed,
                    updated.joinToString("\n"),
                    "Added missing '$missing' on line $primaryLine.",
                    "লাইন $primaryLine-এ বাদ পড়া '$missing' যোগ করে দেওয়া হয়েছে।"
                )
            }

            // Missing semicolon on a normal statement line
            trimmedLine.isNotEmpty() &&
                !trimmedLine.startsWith("#") &&
                !trimmedLine.startsWith("//") &&
                !trimmedLine.endsWith(";") &&
                !trimmedLine.endsWith("{") &&
                !trimmedLine.endsWith("}") &&
                !trimmedLine.endsWith(":") &&
                !Regex("""^(if|else|for|while|switch|do|struct|enum)\b""").containsMatchIn(trimmedLine) -> {
                val fixed = appendSemicolonBeforeComment(originalLine)
                val updated = lines.toMutableList().apply { this[idx] = fixed }
                Quadruple(
                    fixed,
                    updated.joinToString("\n"),
                    "Added a missing semicolon (;) at the end of line $primaryLine.",
                    "লাইন $primaryLine-এর শেষে সেমিকোলন (;) যোগ করে দেওয়া হয়েছে।"
                )
            }

            // Otherwise safely comment out the offending line with the exact GCC error note so code compiles or can be edited cleanly
            else -> {
                val indent = originalLine.takeWhile { it == ' ' || it == '\t' }
                val commented = if (trimmedLine.isEmpty()) {
                    "$indent// Check Line $primaryLine: $rawGccMsg"
                } else {
                    "$indent// FIXME (Line $primaryLine: $rawGccMsg) ${originalLine.trim()}"
                }
                val updated = lines.toMutableList().apply { this[idx] = commented }
                Quadruple(
                    commented,
                    updated.joinToString("\n"),
                    "Commented out the failing line with a FIXME note so you can revise it cleanly (or tap Undo).",
                    "ভুল লাইনটি FIXME কমেন্ট করে আলাদা করা হয়েছে যাতে সহজেই ঠিক করতে পারো (অথবা Undo চাপতে পারো)।"
                )
            }
        }

        val explanation = if (language == AiExplanationLanguage.BENGALI) {
            "লাইন $primaryLine-এ GCC কম্পাইলার এই ত্রুটি পেয়েছে: \"$rawGccMsg\"। $fixActionBn"
        } else {
            "GCC reported an error on line $primaryLine: \"$rawGccMsg\". $fixActionEn"
        }

        return AiErrorFixResult(
            lineNumber = primaryLine,
            explanation = explanation,
            fixedLine = repairedLine,
            fixedCode = repairedCode,
            isOfflineFix = true,
            fallbackNote = fallbackNote
        )
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    private fun isOutsideFunctionBody(lines: List<String>, targetIdx: Int): Boolean {
        var depth = 0
        for (i in 0 until targetIdx.coerceAtMost(lines.size)) {
            val codePart = lines[i].substringBefore("//")
            var inString = false
            var inChar = false
            var j = 0
            while (j < codePart.length) {
                val ch = codePart[j]
                if (ch == '\\') {
                    j += 2
                    continue
                }
                if (ch == '"' && !inChar) inString = !inString
                else if (ch == '\'' && !inString) inChar = !inChar
                else if (!inString && !inChar) {
                    if (ch == '{') depth++
                    else if (ch == '}') depth = (depth - 1).coerceAtLeast(0)
                }
                j++
            }
        }
        return depth == 0
    }

    private fun extractFirstErrorLine(stderr: String): String {
        val errorLine = stderr.lines().firstOrNull { it.contains("error:", ignoreCase = true) }
            ?: stderr.lines().firstOrNull { it.isNotBlank() }
            ?: return ""
        return errorLine.substringAfter("error:", errorLine).trim()
    }

    private fun findSemicolonTargetLine(lines: List<String>, reportedIdx: Int): Int {
        val currentTrim = lines[reportedIdx].trim()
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
