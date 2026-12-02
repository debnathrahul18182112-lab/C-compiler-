package com.example

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.CompilerRepository
import com.example.data.DiagnosticSeverity
import com.example.editor.CEditorHelper
import com.example.editor.CSyntaxVisualTransformation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `auto indent adds 4 spaces after opening brace`() {
        val before = TextFieldValue("int main() {", TextRange(12))
        val afterEnter = TextFieldValue("int main() {\n", TextRange(13))

        val result = CEditorHelper.applySmartEdit(before, afterEnter)
        assertEquals("int main() {\n    ", result.text)
        assertEquals(TextRange(17), result.selection)
    }

    @Test
    fun `auto indent expands empty braces block on Enter`() {
        val before = TextFieldValue("int main() {}", TextRange(12))
        val afterEnter = TextFieldValue("int main() {\n}", TextRange(13))

        val result = CEditorHelper.applySmartEdit(before, afterEnter)
        assertEquals("int main() {\n    \n}", result.text)
        assertEquals(TextRange(17), result.selection)
    }

    @Test
    fun `quick symbol wraps selection for paired braces`() {
        val current = TextFieldValue("printf", TextRange(0, 6))
        val parens = CEditorHelper.quickSymbols.first { it.id == "parens" }

        val updated = CEditorHelper.insertSymbol(current, parens)
        assertEquals("(printf)", updated.text)
        assertEquals(TextRange(1, 7), updated.selection)
    }

    @Test
    fun `gcc diagnostics parser extracts line column severity and message`() {
        val gccStderr = """
            main.c: In function 'main':
            main.c:5:5: error: expected ';' before 'return'
            main.c:3:9: warning: unused variable 'x' [-Wunused-variable]
        """.trimIndent()

        val diagnostics = CompilerRepository.parseGccDiagnostics(gccStderr)
        assertEquals(2, diagnostics.size)
        assertEquals(5, diagnostics[0].line)
        assertEquals(5, diagnostics[0].column)
        assertEquals(DiagnosticSeverity.ERROR, diagnostics[0].severity)
        assertTrue(diagnostics[0].message.contains("expected ';'"))
        assertEquals(3, diagnostics[1].line)
        assertEquals(DiagnosticSeverity.WARNING, diagnostics[1].severity)
    }

    @Test
    fun `syntax highlighter preserves exact text length for OffsetMapping Identity`() {
        val sample = "#include <stdio.h>\nint main() { printf(\"Hi %d\\n\", 42); return 0; }\n"
        val highlighted = CSyntaxVisualTransformation.highlightCCode(sample, cursorOffset = 31)
        assertEquals(sample, highlighted.text)
        assertTrue(highlighted.spanStyles.isNotEmpty())
    }

    @Test
    fun `interactive shim parses wait sentinel and echoes typed turns inline`() {
        val raw = "Enter your guess: \u001EToo low!\nEnter your guess: \n__CSTUDIO_WAIT_INPUT__\n"
        val parsed = com.example.editor.CInteractiveShim.parseInteractiveOutput(raw, listOf("50"))
        assertTrue(parsed.isWaitingForInput)
        assertEquals("Enter your guess: 50\nToo low!\nEnter your guess: ", parsed.displayTranscript)
    }

    @Test
    fun `usesStandardInput detects scanf while ignoring comments`() {
        val withScanf = "#include <stdio.h>\nint main(){ int x; scanf(\"%d\", &x); return 0; }"
        val onlyComment = "#include <stdio.h>\nint main(){ /* scanf(\"%d\", &x); */ printf(\"hi\"); }"
        assertTrue(CEditorHelper.usesStandardInput(withScanf))
        assertEquals(false, CEditorHelper.usesStandardInput(onlyComment))
    }

    @Test
    fun `normalizePcSource preserves line count for conio and void main`() {
        val pcCode = """
            #include <stdio.h>
            #include <conio.h>
            void main() {
                clrscr();
                printf("Hello");
                getch();
            }
        """.trimIndent()
        val normalized = com.example.editor.CInteractiveShim.normalizePcSource(pcCode)
        assertEquals(pcCode.lines().size, normalized.lines().size)
        assertTrue(normalized.contains("int main("))
        assertEquals(false, normalized.contains("<conio.h>"))
    }

    @Test
    fun `autocomplete suggests printf snippet and places cursor inside quotes`() {
        val code = "int main() {\n    print"
        val current = TextFieldValue(code, TextRange(code.length))

        val suggestions = com.example.editor.CAutocompleteEngine.getSuggestions(code, code.length)
        val printfItem = suggestions.first { it.label == "printf" }

        val applied = com.example.editor.CAutocompleteEngine.applySuggestion(current, printfItem)
        assertEquals("int main() {\n    printf(\"\");", applied.text)
        // Cursor should sit right inside the quotes of printf("|");
        val quoteStart = applied.text.indexOf("\"\"")
        assertEquals(TextRange(quoteStart + 1), applied.selection)
    }

    @Test
    fun `autocomplete extracts declared variables and functions from current C file`() {
        val code = """
            #include <stdio.h>
            #define MAX_SCORE 100
            int calculateSum(int firstVal, int secondVal) {
                int totalMarks = firstVal + secondVal;
                return tot
        """.trimIndent()

        val suggestions = com.example.editor.CAutocompleteEngine.getSuggestions(code, code.length)
        assertTrue(suggestions.any { it.label == "totalMarks" })

        val fnQuery = "$code\n    calc"
        val fnSuggestions = com.example.editor.CAutocompleteEngine.getSuggestions(fnQuery, fnQuery.length)
        assertTrue(fnSuggestions.any { it.label == "calculateSum" })
    }

    @Test
    fun `autocomplete suppresses popup inside string literals and comments`() {
        val inString = "printf(\"print"
        val inComment = "// print"
        assertTrue(com.example.editor.CAutocompleteEngine.getSuggestions(inString, inString.length).isEmpty())
        assertTrue(com.example.editor.CAutocompleteEngine.getSuggestions(inComment, inComment.length).isEmpty())
    }

    @Test
    fun `offline fixer removes stray undeclared token like h before closing brace`() {
        val code = """
            #include <stdio.h>
            int main() {
                printf("Hi\n");
                return 0;
                h
            }
        """.trimIndent()
        val stderr = "main.c:5:5: error: 'h' undeclared (first use in this function)\nmain.c:5:6: error: expected ';' before '}' token"
        val diags = CompilerRepository.parseGccDiagnostics(stderr)

        val fix = com.example.editor.OfflineCFixer.tryFix(
            code = code,
            gccErrorOutput = stderr,
            diagnostics = diags,
            focusLine = 5,
            language = com.example.data.AiExplanationLanguage.BENGALI
        )
        assertTrue(fix != null)
        assertTrue(fix!!.isOfflineFix)
        assertEquals(5, fix.lineNumber)
        assertEquals(false, fix.fixedCode.lines().any { it.trim() == "h" })
        assertTrue(fix.explanation.contains("লাইন 5"))
    }

    @Test
    fun `offline fixer adds missing semicolon on previous line when gcc points to return`() {
        val code = """
            #include <stdio.h>
            int main() {
                printf("Hello")
                return 0;
            }
        """.trimIndent()
        val stderr = "main.c:4:5: error: expected ';' before 'return'"
        val diags = CompilerRepository.parseGccDiagnostics(stderr)

        val fix = com.example.editor.OfflineCFixer.tryFix(
            code = code,
            gccErrorOutput = stderr,
            diagnostics = diags,
            focusLine = 4,
            language = com.example.data.AiExplanationLanguage.ENGLISH
        )
        assertTrue(fix != null)
        assertEquals(3, fix!!.lineNumber)
        assertTrue(fix.fixedCode.contains("printf(\"Hello\");"))
    }

    @Test
    fun `offline fixer adds missing stdio header for implicit printf`() {
        val code = "int main() {\n    printf(\"Hi\");\n    return 0;\n}"
        val stderr = "main.c:2:5: error: implicit declaration of function 'printf'"
        val diags = CompilerRepository.parseGccDiagnostics(stderr)

        val fix = com.example.editor.OfflineCFixer.tryFix(
            code = code,
            gccErrorOutput = stderr,
            diagnostics = diags,
            focusLine = 2,
            language = com.example.data.AiExplanationLanguage.ENGLISH
        )
        assertTrue(fix != null)
        assertTrue(fix!!.fixedCode.startsWith("#include <stdio.h>"))
    }

    @Test
    fun `offline fixer removes stray dot before identifier error from line 8`() {
        val code = "#include <stdio.h>\nint main() {\n    printf(\"Hi\");\n    return 0;\n}\n."
        val stderr = "main.c:6:1: error: expected identifier or '(' before '.' token"
        val diags = CompilerRepository.parseGccDiagnostics(stderr)

        val fix = com.example.editor.OfflineCFixer.tryFix(
            code = code,
            gccErrorOutput = stderr,
            diagnostics = diags,
            focusLine = 6,
            language = com.example.data.AiExplanationLanguage.ENGLISH
        )
        assertTrue(fix != null)
        assertTrue(fix!!.isOfflineFix)
        assertEquals(false, fix.fixedCode.lines().any { it.trim() == "." })
    }

    @Test
    fun `offline fixer corrects auto capitalized Int type and missing scanf ampersand`() {
        val capCode = "#include <stdio.h>\nint main() {\n    Int x = 5;\n    return 0;\n}"
        val capErr = "main.c:3:5: error: unknown type name 'Int'"
        val capFix = com.example.editor.OfflineCFixer.tryFix(
            code = capCode,
            gccErrorOutput = capErr,
            diagnostics = CompilerRepository.parseGccDiagnostics(capErr),
            focusLine = 3,
            language = com.example.data.AiExplanationLanguage.ENGLISH
        )
        assertTrue(capFix != null)
        assertTrue(capFix!!.fixedCode.contains("int x = 5;"))

        val scanfCode = "#include <stdio.h>\nint main() {\n    int n;\n    scanf(\"%d\", n);\n    return 0;\n}"
        val scanfErr = "main.c:4:13: error: format '%d' expects argument of type 'int *', but argument 2 has type 'int'"
        val scanfFix = com.example.editor.OfflineCFixer.tryFix(
            code = scanfCode,
            gccErrorOutput = scanfErr,
            diagnostics = CompilerRepository.parseGccDiagnostics(scanfErr),
            focusLine = 4,
            language = com.example.data.AiExplanationLanguage.ENGLISH
        )
        assertTrue(scanfFix != null)
        assertTrue(scanfFix!!.fixedCode.contains("scanf(\"%d\", &n);"))
    }

    @Test
    fun `offline fixer handles expected equals comma semicolon asm or attribute at end of input`() {
        val strayWordCode = "#include <stdio.h>\nint main() {\n    printf(\"Hi\");\n    return 0;\n}\nabc"
        val strayErr = "main.c:6:1: error: expected '=', ',', ';', 'asm' or '__attribute__' at end of input"
        val strayFix = com.example.editor.OfflineCFixer.tryFix(
            code = strayWordCode,
            gccErrorOutput = strayErr,
            diagnostics = CompilerRepository.parseGccDiagnostics(strayErr),
            focusLine = 6,
            language = com.example.data.AiExplanationLanguage.ENGLISH
        )
        assertTrue(strayFix != null)
        assertTrue(strayFix!!.isOfflineFix)
        assertEquals(false, strayFix.fixedCode.lines().any { it.trim() == "abc" })

        val missingSemiDeclCode = "#include <stdio.h>\nint main() {\n    return 0;\n}\nint g"
        val declErr = "main.c:5:5: error: expected '=', ',', ';', 'asm' or '__attribute__' at end of input"
        val declFix = com.example.editor.OfflineCFixer.tryFix(
            code = missingSemiDeclCode,
            gccErrorOutput = declErr,
            diagnostics = CompilerRepository.parseGccDiagnostics(declErr),
            focusLine = 5,
            language = com.example.data.AiExplanationLanguage.BENGALI
        )
        assertTrue(declFix != null)
        assertTrue(declFix!!.fixedCode.contains("int g;"))
    }

    @Test
    fun `app update checker detects newer versionCode and validates github direct apk url`() {
        val json = """
            {
              "latestVersionCode": 15,
              "latestVersionName": "1.6.0",
              "apkUrl": "https://github.com/debnathrahul18182112-lab/C-compiler-/releases/latest/download/C-Studio-v1.6.0.apk",
              "releaseNotes": "New release"
            }
        """.trimIndent()

        val newer = com.example.data.AppUpdateChecker.parseAndEvaluate(json, currentVersionCode = 14)
        assertTrue(newer is com.example.data.UpdateCheckResult.UpdateAvailable)
        val info = (newer as com.example.data.UpdateCheckResult.UpdateAvailable).info
        assertEquals(15, info.latestVersionCode)
        assertEquals("1.6.0", info.latestVersionName)
        assertTrue(info.apkUrl.endsWith("C-Studio-v1.6.0.apk"))

        val upToDate = com.example.data.AppUpdateChecker.parseAndEvaluate(json, currentVersionCode = 15)
        assertEquals(com.example.data.UpdateCheckResult.UpToDate, upToDate)

        val untrustedJson = """
            {
              "latestVersionCode": 99,
              "latestVersionName": "9.9.9",
              "apkUrl": "https://evil.example.com/fake.apk"
            }
        """.trimIndent()
        val rejected = com.example.data.AppUpdateChecker.parseAndEvaluate(untrustedJson, currentVersionCode = 14)
        assertTrue(rejected is com.example.data.UpdateCheckResult.Failed)
    }

    @Test
    fun `offline fixer removes stray numeric constant 00 after main closing brace`() {
        val code = """
            #include <stdio.h>

            int main(void) {
                printf("Hello, World!\n");
                printf("Welcome to C-Studio!\n");
                return 0;
            }
            00
        """.trimIndent()
        val stderr = "main.c:8:1: error: expected identifier or '(' before numeric constant"
        val diags = CompilerRepository.parseGccDiagnostics(stderr)

        val enFix = com.example.editor.OfflineCFixer.tryFix(
            code = code,
            gccErrorOutput = stderr,
            diagnostics = diags,
            focusLine = 8,
            language = com.example.data.AiExplanationLanguage.ENGLISH
        )
        assertTrue(enFix != null)
        assertEquals(8, enFix!!.lineNumber)
        assertEquals(false, enFix.fixedCode.lines().any { it.trim() == "00" })

        val bnFix = com.example.editor.OfflineCFixer.tryFix(
            code = code,
            gccErrorOutput = stderr,
            diagnostics = diags,
            focusLine = 8,
            language = com.example.data.AiExplanationLanguage.BENGALI
        )
        assertTrue(bnFix != null)
        assertTrue(bnFix!!.explanation.contains("লাইন 8"))
    }

    @Test
    fun `offline fallback fixer always produces actionable fix for complex gcc errors`() {
        val code = """
            #include <stdio.h>
            int main(void) {
                int *p = 12345;
                printf("%d\n", *p);
                return 0;
            }
        """.trimIndent()
        val stderr = "main.c:3:14: error: initialization of 'int *' from 'int' makes pointer from integer without a cast"
        val diags = CompilerRepository.parseGccDiagnostics(stderr)

        val fallback = com.example.editor.OfflineCFixer.buildFallbackFix(
            code = code,
            gccErrorOutput = stderr,
            diagnostics = diags,
            focusLine = 3,
            language = com.example.data.AiExplanationLanguage.BENGALI,
            fallbackNote = "Offline fallback"
        )
        assertEquals(3, fallback.lineNumber)
        assertTrue(fallback.isOfflineFix)
        assertTrue(fallback.explanation.contains("লাইন 3"))
        assertTrue(fallback.fixedCode.isNotBlank())
    }

    @Test
    fun `app update checker supports remote json schema and github releases api fallback`() {
        val remoteJson = """
            {
              "latestVersion": "1.6.0",
              "latestVersionCode": 15,
              "downloadUrl": "https://github.com/debnathrahul18182112-lab/C-compiler-/releases/latest/download/C-Studio-v1.6.0.apk",
              "releaseNotes": "Fixed AI Error Fixer"
            }
        """.trimIndent()

        val result = com.example.data.AppUpdateChecker.parseAndEvaluate(remoteJson, currentVersionCode = 14)
        assertTrue(result is com.example.data.UpdateCheckResult.UpdateAvailable)
        val info = (result as com.example.data.UpdateCheckResult.UpdateAvailable).info
        assertEquals("1.6.0", info.latestVersionName)
        assertEquals(15, info.latestVersionCode)

        val ghApiJson = """
            {
              "tag_name": "v1.6.0",
              "html_url": "https://github.com/debnathrahul18182112-lab/C-compiler-/releases/tag/v1.6.0",
              "body": "Direct APK (versionCode 15) with AI Error Fixer fix.",
              "assets": [
                {
                  "name": "C-Studio-v1.6.0.apk",
                  "browser_download_url": "https://github.com/debnathrahul18182112-lab/C-compiler-/releases/download/v1.6.0/C-Studio-v1.6.0.apk"
                }
              ]
            }
        """.trimIndent()

        val apiResult = com.example.data.AppUpdateChecker.parseGitHubReleaseApi(
            rawJson = ghApiJson,
            currentVersionCode = 14,
            currentVersionName = "1.5.1"
        )
        assertTrue(apiResult is com.example.data.UpdateCheckResult.UpdateAvailable)
        val apiInfo = (apiResult as com.example.data.UpdateCheckResult.UpdateAvailable).info
        assertEquals(15, apiInfo.latestVersionCode)
        assertTrue(apiInfo.apkUrl.endsWith("C-Studio-v1.6.0.apk"))
    }

    @Test
    fun `ai assistant uses gemini-4-hydrogen default and exact fallback chain on 404 429 503`() {
        assertEquals("gemini-4-hydrogen", com.example.data.AiCodeAssistant.DEFAULT_MODEL)
        assertEquals(
            listOf(
                "gemini-4-hydrogen",
                "gemini-4-neon",
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite"
            ),
            com.example.data.AiCodeAssistant.buildFallbackOrder("gemini-4-hydrogen")
        )
        assertEquals(
            listOf(
                "gemini-4-neon",
                "gemini-4-hydrogen",
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite"
            ),
            com.example.data.AiCodeAssistant.buildFallbackOrder("gemini-4-neon")
        )
        assertTrue(com.example.data.AiCodeAssistant.shouldRetryNextModel(404, "Not found"))
        assertTrue(com.example.data.AiCodeAssistant.shouldRetryNextModel(429, "Too many requests"))
        assertTrue(com.example.data.AiCodeAssistant.shouldRetryNextModel(503, "Service unavailable"))
        assertEquals(false, com.example.data.AiCodeAssistant.shouldRetryNextModel(401, "Invalid API key"))
    }

    @Test
    fun `saved workspace store serializes persists and generates unique custom names`() {
        val ws1 = com.example.data.SavedWorkspace(
            id = "ws-1",
            name = "Lab 5 Bubble Sort",
            code = "#include <stdio.h>\nint main(void) { return 0; }\n",
            stdin = "5\n1 2 3 4 5",
            updatedAtMillis = 1700000000000L
        )
        val ws2 = com.example.data.SavedWorkspace(
            id = "ws-2",
            name = "program_1.c",
            code = com.example.data.SavedWorkspaceStore.DEFAULT_NEW_FILE_CODE,
            stdin = "",
            updatedAtMillis = 1700000001000L
        )
        val snapshot = com.example.data.SavedWorkspaceSnapshot(
            activeWorkspaceId = ws1.id,
            workspaces = listOf(ws1, ws2)
        )

        val rawJson = com.example.data.SavedWorkspaceStore.serializeSnapshot(snapshot)
        val parsed = com.example.data.SavedWorkspaceStore.parseSnapshot(rawJson)
        assertEquals(snapshot.activeWorkspaceId, parsed.activeWorkspaceId)
        assertEquals(2, parsed.workspaces.size)
        assertEquals("Lab 5 Bubble Sort", parsed.workspaces[0].name)
        assertEquals("5\n1 2 3 4 5", parsed.workspaces[0].stdin)

        assertEquals("program_2.c", com.example.data.SavedWorkspaceStore.generateNextDefaultName(listOf(ws1, ws2)))

        val tempDir = java.nio.file.Files.createTempDirectory("cstudio_ws_test").toFile()
        try {
            val storeFile = java.io.File(tempDir, "workspaces.json")
            val store = com.example.data.SavedWorkspaceStore(storeFile)
            kotlinx.coroutines.runBlocking {
                store.save(snapshot)
                val reloaded = store.load()
                assertEquals(ws1.id, reloaded.activeWorkspaceId)
                assertEquals(2, reloaded.workspaces.size)
                assertEquals(ws1.code, reloaded.workspaces[0].code)
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
