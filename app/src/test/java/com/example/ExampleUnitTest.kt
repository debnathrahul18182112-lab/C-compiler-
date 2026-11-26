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
}
