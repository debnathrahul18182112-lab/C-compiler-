package com.example.ui

import android.app.Application
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CCodeTemplate
import com.example.data.CodeTemplates
import com.example.data.CompilerRepository
import com.example.data.CompilerResult
import com.example.data.EditorPreferences
import com.example.editor.CEditorHelper
import com.example.editor.QuickSymbolItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WorkspaceTab {
    EDITOR,
    INPUT,
    OUTPUT
}

sealed interface ExecutionUiState {
    data object Idle : ExecutionUiState
    data class AwaitingInput(val detectedPrompts: List<String>) : ExecutionUiState
    data object Running : ExecutionUiState
    data class Completed(
        val result: CompilerResult,
        val usedStdin: String = ""
    ) : ExecutionUiState
}

data class IdeUiState(
    val showSplash: Boolean = true,
    val fileName: String = CodeTemplates.helloWorld.fileName,
    val codeFieldValue: TextFieldValue = TextFieldValue(
        text = CodeTemplates.helloWorld.code,
        selection = TextRange(CodeTemplates.helloWorld.code.length)
    ),
    val stdinText: String = "",
    val fontSizeSp: Float = 14f,
    val activeTab: WorkspaceTab = WorkspaceTab.EDITOR,
    val executionState: ExecutionUiState = ExecutionUiState.Idle,
    val errorLines: Set<Int> = emptySet(),
    val warningLines: Set<Int> = emptySet(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showAboutDialog: Boolean = false,
    val showClearConfirmDialog: Boolean = false,
    val showTemplatesSheet: Boolean = false,
    val snackbarMessage: String? = null
)

class IdeViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val compilerRepository = CompilerRepository()
    private val editorPreferences = EditorPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(IdeUiState())
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()
    private val maxHistorySize = 60

    private var runJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = editorPreferences.prefsFlow.first()
            _uiState.update { it.copy(fontSizeSp = saved.fontSizeSp) }
        }
        viewModelScope.launch {
            delay(1800L)
            _uiState.update { it.copy(showSplash = false) }
        }
    }

    fun dismissSplash() {
        _uiState.update { it.copy(showSplash = false) }
    }

    fun selectTab(tab: WorkspaceTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onCodeChange(updatedValue: TextFieldValue) {
        val current = _uiState.value.codeFieldValue
        val processed = CEditorHelper.applySmartEdit(current, updatedValue)

        if (processed.text != current.text) {
            pushUndoSnapshot(current)
            redoStack.clear()
        }

        _uiState.update { state ->
            state.copy(
                codeFieldValue = processed,
                errorLines = if (processed.text != current.text) emptySet() else state.errorLines,
                warningLines = if (processed.text != current.text) emptySet() else state.warningLines,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun insertQuickSymbol(symbol: QuickSymbolItem) {
        val current = _uiState.value.codeFieldValue
        pushUndoSnapshot(current)
        redoStack.clear()
        val updated = CEditorHelper.insertSymbol(current, symbol)
        _uiState.update { state ->
            state.copy(
                codeFieldValue = updated,
                errorLines = emptySet(),
                warningLines = emptySet(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        val current = _uiState.value.codeFieldValue
        redoStack.addLast(current)
        _uiState.update { state ->
            state.copy(
                codeFieldValue = previous,
                errorLines = emptySet(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        val current = _uiState.value.codeFieldValue
        undoStack.addLast(current)
        _uiState.update { state ->
            state.copy(
                codeFieldValue = next,
                errorLines = emptySet(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun onStdinChange(newStdin: String) {
        _uiState.update { it.copy(stdinText = newStdin) }
    }

    fun clearStdin() {
        _uiState.update { it.copy(stdinText = "") }
    }

    fun increaseFontSize() {
        val next = (_uiState.value.fontSizeSp + 1f).coerceAtMost(24f)
        updateFontSize(next)
    }

    fun decreaseFontSize() {
        val next = (_uiState.value.fontSizeSp - 1f).coerceAtLeast(10f)
        updateFontSize(next)
    }

    private fun updateFontSize(sizeSp: Float) {
        _uiState.update { it.copy(fontSizeSp = sizeSp) }
        viewModelScope.launch {
            editorPreferences.saveFontSize(sizeSp)
        }
    }

    fun loadTemplate(template: CCodeTemplate) {
        val current = _uiState.value.codeFieldValue
        if (current.text != template.code) {
            pushUndoSnapshot(current)
            redoStack.clear()
        }
        _uiState.update { state ->
            state.copy(
                fileName = template.fileName,
                codeFieldValue = TextFieldValue(
                    text = template.code,
                    selection = TextRange(0)
                ),
                stdinText = template.sampleStdin,
                activeTab = WorkspaceTab.EDITOR,
                executionState = ExecutionUiState.Idle,
                errorLines = emptySet(),
                warningLines = emptySet(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                showTemplatesSheet = false,
                snackbarMessage = if (template.sampleStdin.isNotBlank()) {
                    "Loaded ${template.title} (sample stdin pre-filled)"
                } else {
                    "Loaded ${template.title}"
                }
            )
        }
        viewModelScope.launch {
            editorPreferences.saveFileName(template.fileName)
        }
    }

    fun loadExternalFile(fileName: String, content: String) {
        val current = _uiState.value.codeFieldValue
        pushUndoSnapshot(current)
        redoStack.clear()
        val cleanName = fileName.ifBlank { "program.c" }
        _uiState.update { state ->
            state.copy(
                fileName = cleanName,
                codeFieldValue = TextFieldValue(
                    text = content,
                    selection = TextRange(0)
                ),
                activeTab = WorkspaceTab.EDITOR,
                executionState = ExecutionUiState.Idle,
                errorLines = emptySet(),
                warningLines = emptySet(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                snackbarMessage = "Loaded $cleanName"
            )
        }
    }

    fun requestClearEditor() {
        _uiState.update { it.copy(showClearConfirmDialog = true) }
    }

    fun dismissClearEditor() {
        _uiState.update { it.copy(showClearConfirmDialog = false) }
    }

    fun confirmClearEditor() {
        val current = _uiState.value.codeFieldValue
        if (current.text.isNotEmpty()) {
            pushUndoSnapshot(current)
            redoStack.clear()
        }
        _uiState.update { state ->
            state.copy(
                codeFieldValue = TextFieldValue(""),
                stdinText = "",
                executionState = ExecutionUiState.Idle,
                errorLines = emptySet(),
                warningLines = emptySet(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                showClearConfirmDialog = false,
                snackbarMessage = "Editor cleared"
            )
        }
    }

    /**
     * Compiles and runs the active C code.
     * If the program reads stdin (scanf/fgets/getchar) and no input has been typed yet,
     * switches to the Output terminal in interactive AwaitingInput mode so the user can type
     * values directly inside the Output screen!
     */
    fun runCode(forceExecute: Boolean = false) {
        val snapshot = _uiState.value
        val code = snapshot.codeFieldValue.text

        if (!forceExecute && code.isNotBlank() && snapshot.stdinText.isBlank() && CEditorHelper.usesStandardInput(code)) {
            val prompts = CEditorHelper.extractInputPrompts(code)
            _uiState.update {
                it.copy(
                    activeTab = WorkspaceTab.OUTPUT,
                    executionState = ExecutionUiState.AwaitingInput(detectedPrompts = prompts)
                )
            }
            return
        }

        executeImmediately(code = code, stdin = snapshot.stdinText, fileName = snapshot.fileName)
    }

    /**
     * Submits input typed directly inside the Output console terminal bar and runs the C program immediately.
     */
    fun submitTerminalInputAndRun(terminalInput: String) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(stdinText = terminalInput) }
        executeImmediately(
            code = snapshot.codeFieldValue.text,
            stdin = terminalInput,
            fileName = snapshot.fileName
        )
    }

    private fun executeImmediately(code: String, stdin: String, fileName: String) {
        runJob?.cancel()
        // Append trailing newline if user entered input without newline so scanf/fgets always terminates cleanly
        val normalizedStdin = if (stdin.isNotEmpty() && !stdin.endsWith("\n")) "$stdin\n" else stdin

        runJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    executionState = ExecutionUiState.Running,
                    activeTab = WorkspaceTab.OUTPUT,
                    errorLines = emptySet(),
                    warningLines = emptySet()
                )
            }

            val result = compilerRepository.compileAndRun(
                code = code,
                stdin = normalizedStdin,
                fileName = fileName
            )

            val errors = when (result) {
                is CompilerResult.CompileError -> result.diagnostics
                    .filter { it.severity == com.example.data.DiagnosticSeverity.ERROR }
                    .map { it.line }
                    .toSet()
                else -> emptySet()
            }

            val warnings = when (result) {
                is CompilerResult.CompileError -> result.diagnostics
                    .filter { it.severity == com.example.data.DiagnosticSeverity.WARNING }
                    .map { it.line }
                    .toSet()
                is CompilerResult.Success -> result.compileWarnings
                    .map { it.line }
                    .toSet()
                else -> emptySet()
            }

            _uiState.update {
                it.copy(
                    executionState = ExecutionUiState.Completed(
                        result = result,
                        usedStdin = stdin
                    ),
                    errorLines = errors,
                    warningLines = warnings
                )
            }
        }
    }

    fun jumpToLine(lineNumber: Int) {
        val text = _uiState.value.codeFieldValue.text
        val offset = CEditorHelper.offsetForLine(text, lineNumber)
        _uiState.update { state ->
            state.copy(
                codeFieldValue = state.codeFieldValue.copy(selection = TextRange(offset)),
                activeTab = WorkspaceTab.EDITOR
            )
        }
    }

    fun openAboutDialog() {
        _uiState.update { it.copy(showAboutDialog = true) }
    }

    fun dismissAboutDialog() {
        _uiState.update { it.copy(showAboutDialog = false) }
    }

    fun openTemplatesSheet() {
        _uiState.update { it.copy(showTemplatesSheet = true) }
    }

    fun dismissTemplatesSheet() {
        _uiState.update { it.copy(showTemplatesSheet = false) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun pushUndoSnapshot(value: TextFieldValue) {
        if (undoStack.size >= maxHistorySize) {
            undoStack.removeFirst()
        }
        undoStack.addLast(value)
    }
}
