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
    data object Running : ExecutionUiState
    data class InteractiveSession(
        val transcript: String,
        val isExecutingTurn: Boolean,
        val turnCount: Int,
        val gccVersion: String
    ) : ExecutionUiState
    data class Completed(
        val result: CompilerResult,
        val usedStdin: String = "",
        val wasInteractiveSession: Boolean = false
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

    // Live interactive terminal session state (for multi-turn scanf / while-loop games)
    private var activeSessionSeed: Long? = null
    private var activeSessionTurns: MutableList<String> = mutableListOf()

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
        resetInteractiveSession()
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
        resetInteractiveSession()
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
        resetInteractiveSession()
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
     * Starts a fresh compilation & execution of the C program.
     * - If the program uses scanf()/fgets()/getchar() and the Input (stdin) tab is empty,
     *   launches a live turn-by-turn Interactive Terminal Session right inside the Output screen
     *   so single-input AND do/while loop games (like Number Guessing) work seamlessly!
     * - If the user pre-filled values in the Input (stdin) tab, runs directly in batch mode
     *   (still wrapped with the EOF guard so missing extra inputs never infinite-loop!).
     */
    fun runCode() {
        val snapshot = _uiState.value
        val code = snapshot.codeFieldValue.text
        val usesInput = code.isNotBlank() && CEditorHelper.usesStandardInput(code)

        if (usesInput) {
            val seed = System.currentTimeMillis() / 1000L
            activeSessionSeed = seed
            activeSessionTurns = if (snapshot.stdinText.isNotBlank()) {
                snapshot.stdinText
                    .trimEnd('\n', '\r')
                    .split('\n')
                    .toMutableList()
            } else {
                mutableListOf()
            }
            executeInteractiveTurn(
                code = code,
                fileName = snapshot.fileName,
                seed = seed,
                turns = activeSessionTurns.toList(),
                previousTranscript = null
            )
        } else {
            resetInteractiveSession()
            executeBatch(
                code = code,
                stdin = snapshot.stdinText,
                fileName = snapshot.fileName
            )
        }
    }

    /**
     * Sends the next interactive input line typed directly inside the Output terminal.
     * If a live interactive session is active, appends this line as the next turn (preserving
     * srand(time(0)) secret numbers and prior guesses!). Otherwise starts a fresh run with this input.
     */
    fun submitTerminalInput(inputLine: String) {
        val snapshot = _uiState.value
        val code = snapshot.codeFieldValue.text
        val currentExec = snapshot.executionState

        if (currentExec is ExecutionUiState.InteractiveSession && activeSessionSeed != null) {
            val cleanLine = inputLine.trimEnd('\r', '\n')
            activeSessionTurns.add(cleanLine)
            val optimisticTranscript = buildString {
                append(currentExec.transcript)
                append(cleanLine)
                append('\n')
            }
            executeInteractiveTurn(
                code = code,
                fileName = snapshot.fileName,
                seed = activeSessionSeed!!,
                turns = activeSessionTurns.toList(),
                previousTranscript = optimisticTranscript
            )
        } else {
            // Start a fresh interactive run seeded with this single input line
            val seed = System.currentTimeMillis() / 1000L
            activeSessionSeed = seed
            val cleanLine = inputLine.trimEnd('\r', '\n')
            activeSessionTurns = if (cleanLine.isNotEmpty()) {
                cleanLine.split('\n').toMutableList()
            } else {
                mutableListOf()
            }
            executeInteractiveTurn(
                code = code,
                fileName = snapshot.fileName,
                seed = seed,
                turns = activeSessionTurns.toList(),
                previousTranscript = null
            )
        }
    }

    private fun executeInteractiveTurn(
        code: String,
        fileName: String,
        seed: Long,
        turns: List<String>,
        previousTranscript: String?
    ) {
        runJob?.cancel()
        val combinedStdin = if (turns.isEmpty()) "" else turns.joinToString("\n") + "\n"

        runJob = viewModelScope.launch {
            _uiState.update { state ->
                val nextExecState = if (previousTranscript != null) {
                    val prevVersion = (state.executionState as? ExecutionUiState.InteractiveSession)?.gccVersion
                        ?: "GCC C"
                    ExecutionUiState.InteractiveSession(
                        transcript = previousTranscript,
                        isExecutingTurn = true,
                        turnCount = turns.size,
                        gccVersion = prevVersion
                    )
                } else {
                    ExecutionUiState.Running
                }
                state.copy(
                    activeTab = WorkspaceTab.OUTPUT,
                    executionState = nextExecState,
                    errorLines = emptySet(),
                    warningLines = emptySet()
                )
            }

            val result = compilerRepository.compileAndRun(
                code = code,
                stdin = combinedStdin,
                fileName = fileName,
                interactiveSessionSeed = seed,
                submittedTurns = turns
            )

            applyCompilerResult(
                result = result,
                usedStdin = combinedStdin.trimEnd(),
                turnCount = turns.size,
                wasInteractive = true
            )
        }
    }

    private fun executeBatch(code: String, stdin: String, fileName: String) {
        runJob?.cancel()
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

            applyCompilerResult(
                result = result,
                usedStdin = stdin,
                turnCount = 0,
                wasInteractive = false
            )
        }
    }

    private fun applyCompilerResult(
        result: CompilerResult,
        usedStdin: String,
        turnCount: Int,
        wasInteractive: Boolean
    ) {
        when (result) {
            is CompilerResult.WaitingForInput -> {
                _uiState.update {
                    it.copy(
                        executionState = ExecutionUiState.InteractiveSession(
                            transcript = result.transcriptSoFar,
                            isExecutingTurn = false,
                            turnCount = turnCount,
                            gccVersion = result.gccVersion
                        ),
                        errorLines = emptySet(),
                        warningLines = emptySet()
                    )
                }
            }

            else -> {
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
                            usedStdin = usedStdin,
                            wasInteractiveSession = wasInteractive
                        ),
                        errorLines = errors,
                        warningLines = warnings
                    )
                }
            }
        }
    }

    private fun resetInteractiveSession() {
        activeSessionSeed = null
        activeSessionTurns.clear()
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
