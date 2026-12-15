package com.example.ui

import android.app.Application
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AiCodeAssistant
import com.example.data.AiErrorFixResult
import com.example.data.AiExplanationLanguage
import com.example.data.AiFixUiState
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateInfo
import com.example.data.CCodeTemplate
import com.example.data.CodeTemplates
import com.example.data.CompilerDiagnostic
import com.example.data.CompilerRepository
import com.example.data.CompilerResult
import com.example.data.DiagnosticSeverity
import com.example.data.EditorPreferences
import com.example.data.OfflineCInterpreter
import com.example.data.SavedWorkspace
import com.example.data.SavedWorkspaceSnapshot
import com.example.data.SavedWorkspaceStore
import com.example.data.UpdateCheckResult
import com.example.editor.AutocompleteSuggestion
import com.example.editor.CAutocompleteEngine
import com.example.editor.CEditorHelper
import com.example.editor.OfflineCFixer
import com.example.editor.QuickSymbolItem
import com.example.editor.SuggestionKind
import com.example.remote.EclipseRemoteManager
import kotlinx.coroutines.CancellationException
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
    val errorDiagnostics: Map<Int, CompilerDiagnostic> = emptyMap(),
    val lastCompileErrorStderr: String? = null,
    val autocompleteSuggestions: List<AutocompleteSuggestion> = emptyList(),
    val isAiCompleting: Boolean = false,
    val showAiFixSheet: Boolean = false,
    val aiFixState: AiFixUiState = AiFixUiState.Idle,
    val aiExplanationLanguage: AiExplanationLanguage = AiExplanationLanguage.ENGLISH,
    val aiFixFocusLine: Int? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showAboutDialog: Boolean = false,
    val showClearConfirmDialog: Boolean = false,
    val showTemplatesSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val savedWorkspaces: List<SavedWorkspace> = emptyList(),
    val activeWorkspaceId: String? = null,
    val showCreateWorkspaceDialog: Boolean = false,
    val workspacePendingRename: SavedWorkspace? = null,
    val showRenameActiveFileDialog: Boolean = false,
    val workspacePendingDelete: SavedWorkspace? = null,
    val geminiApiKey: String = "",
    val geminiModel: String = AiCodeAssistant.DEFAULT_MODEL,
    val isCloudAiEnabled: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isCheckingUpdates: Boolean = false,
    val updateStatusMessage: String? = null,
    val snackbarMessage: String? = null
)

class IdeViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val compilerRepository = CompilerRepository()
    private val editorPreferences = EditorPreferences(application.applicationContext)
    private val workspaceStore = SavedWorkspaceStore(application.applicationContext)
    private val aiCodeAssistant = AiCodeAssistant()
    private val appUpdateChecker = AppUpdateChecker()
    private val remoteManager = EclipseRemoteManager.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow(IdeUiState())
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()
    private val maxHistorySize = 60

    // Live interactive terminal session state (for multi-turn scanf / while-loop games)
    private var activeSessionSeed: Long? = null
    private var activeSessionTurns: MutableList<String> = mutableListOf()

    private var runJob: Job? = null
    private var aiAutocompleteJob: Job? = null
    private var aiFixJob: Job? = null
    private var updateCheckJob: Job? = null
    private var workspaceAutoSaveJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = editorPreferences.prefsFlow.first()
            val workspaceSnapshot = workspaceStore.load()
            val activeWorkspace = workspaceSnapshot.activeWorkspaceId?.let { activeId ->
                workspaceSnapshot.workspaces.firstOrNull { it.id == activeId }
            }
            _uiState.update { state ->
                val base = state.copy(
                    fontSizeSp = saved.fontSizeSp,
                    geminiApiKey = saved.geminiApiKey,
                    geminiModel = saved.geminiModel,
                    savedWorkspaces = workspaceSnapshot.workspaces
                )
                if (activeWorkspace != null) {
                    base.copy(
                        activeWorkspaceId = activeWorkspace.id,
                        fileName = activeWorkspace.name,
                        codeFieldValue = TextFieldValue(
                            text = activeWorkspace.code,
                            selection = TextRange(activeWorkspace.code.length)
                        ),
                        stdinText = activeWorkspace.stdin
                    )
                } else {
                    base
                }
            }
        }
        viewModelScope.launch {
            remoteManager.config.collect { remoteCfg ->
                val cloudAiFlag = remoteCfg.isFlagEnabled("ai_fixer_enabled", false)
                _uiState.update { state ->
                    if (state.isCloudAiEnabled == cloudAiFlag) state else state.copy(isCloudAiEnabled = cloudAiFlag)
                }
            }
        }
        viewModelScope.launch {
            delay(1800L)
            _uiState.update { it.copy(showSplash = false) }
            checkForUpdates(userInitiated = false)
        }
    }

    fun checkForUpdates(userInitiated: Boolean) {
        if (_uiState.value.isCheckingUpdates) return
        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdates = true,
                    updateStatusMessage = if (userInitiated) null else it.updateStatusMessage
                )
            }
            when (val result = appUpdateChecker.checkForUpdate(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            availableUpdate = result.info,
                            showSettingsSheet = false,
                            showUpdateDialog = true,
                            updateStatusMessage = "Update v${result.info.latestVersionName} available"
                        )
                    }
                }
                UpdateCheckResult.UpToDate -> {
                    val verLabel = if (BuildConfig.VERSION_NAME.startsWith("v", ignoreCase = true)) {
                        BuildConfig.VERSION_NAME
                    } else {
                        "v${BuildConfig.VERSION_NAME}"
                    }
                    val upToDateMsg = "You are on the latest version ($verLabel)"
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            availableUpdate = null,
                            updateStatusMessage = if (userInitiated) upToDateMsg else it.updateStatusMessage,
                            snackbarMessage = if (userInitiated && !it.showSettingsSheet) {
                                upToDateMsg
                            } else {
                                it.snackbarMessage
                            }
                        )
                    }
                }
                is UpdateCheckResult.Failed -> {
                    val errMsg = "Update check failed: ${result.message}"
                    _uiState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            updateStatusMessage = if (userInitiated) errMsg else it.updateStatusMessage,
                            snackbarMessage = if (userInitiated && !it.showSettingsSheet) {
                                errMsg
                            } else {
                                it.snackbarMessage
                            }
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun dismissSplash() {
        _uiState.update { it.copy(showSplash = false) }
    }

    fun selectTab(tab: WorkspaceTab) {
        if (tab != WorkspaceTab.EDITOR) {
            dismissAutocomplete()
        }
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onCodeChange(updatedValue: TextFieldValue) {
        val current = _uiState.value.codeFieldValue
        val processed = CEditorHelper.applySmartEdit(current, updatedValue)
        val textChanged = processed.text != current.text

        if (textChanged) {
            pushUndoSnapshot(current)
            redoStack.clear()
        }

        // Compute fast local suggestions only when text changed and cursor is collapsed
        val localSuggestions = if (textChanged && processed.selection.collapsed) {
            CAutocompleteEngine.getSuggestions(
                code = processed.text,
                cursorOffset = processed.selection.start
            )
        } else {
            emptyList()
        }

        aiAutocompleteJob?.cancel()

        _uiState.update { state ->
            state.copy(
                codeFieldValue = processed,
                errorLines = if (textChanged) emptySet() else state.errorLines,
                warningLines = if (textChanged) emptySet() else state.warningLines,
                errorDiagnostics = if (textChanged) emptyMap() else state.errorDiagnostics,
                autocompleteSuggestions = localSuggestions,
                isAiCompleting = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }

        if (textChanged) {
            syncAndScheduleAutoSave()
        }

        // Schedule debounced (~1.5s pause) Gemini context-aware next-line completion ONLY when
        // Cloud AI is explicitly enabled via Eclipse Core flag (ai_fixer_enabled = true) and API key is configured.
        if (textChanged &&
            processed.selection.collapsed &&
            processed.text.trim().length >= 12 &&
            remoteManager.isFeatureEnabled("ai_fixer_enabled", false) &&
            _uiState.value.geminiApiKey.isNotBlank()
        ) {
            scheduleAiNextLineCompletion(
                snapshotText = processed.text,
                snapshotCursor = processed.selection.start
            )
        }
    }

    private fun scheduleAiNextLineCompletion(snapshotText: String, snapshotCursor: Int) {
        aiAutocompleteJob?.cancel()
        aiAutocompleteJob = viewModelScope.launch {
            delay(1500L)
            // Ensure user hasn't edited or left Editor tab during debounce
            val live = _uiState.value
            val apiKey = live.geminiApiKey
            if (apiKey.isBlank() ||
                live.activeTab != WorkspaceTab.EDITOR ||
                live.codeFieldValue.text != snapshotText ||
                live.codeFieldValue.selection.start != snapshotCursor
            ) {
                return@launch
            }

            _uiState.update { it.copy(isAiCompleting = true) }
            try {
                val result = aiCodeAssistant.suggestNextLine(
                    code = snapshotText,
                    cursorOffset = snapshotCursor,
                    apiKey = apiKey,
                    preferredModel = live.geminiModel
                )
                val nextLine = result.getOrNull()

                val latest = _uiState.value
                val stillMatches = latest.activeTab == WorkspaceTab.EDITOR &&
                    latest.codeFieldValue.text == snapshotText &&
                    latest.codeFieldValue.selection.start == snapshotCursor

                if (stillMatches && nextLine != null) {
                    val aiItem = AutocompleteSuggestion(
                        id = "ai_next_line_${nextLine.completion.hashCode()}",
                        label = nextLine.completion,
                        detail = nextLine.description,
                        insertText = nextLine.completion,
                        cursorOffsetInInsert = nextLine.completion.length,
                        kind = SuggestionKind.AI,
                        isNextLineAi = true
                    )
                    _uiState.update { state ->
                        val withoutOldAi = state.autocompleteSuggestions.filterNot { it.isNextLineAi }
                        state.copy(
                            autocompleteSuggestions = listOf(aiItem) + withoutOldAi,
                            isAiCompleting = false
                        )
                    }
                } else {
                    _uiState.update { it.copy(isAiCompleting = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isAiCompleting = false) }
            }
        }
    }

    fun applyAutocompleteSuggestion(suggestion: AutocompleteSuggestion) {
        aiAutocompleteJob?.cancel()
        val current = _uiState.value.codeFieldValue
        pushUndoSnapshot(current)
        redoStack.clear()
        val updated = CAutocompleteEngine.applySuggestion(current, suggestion)
        _uiState.update { state ->
            state.copy(
                codeFieldValue = updated,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                errorLines = emptySet(),
                warningLines = emptySet(),
                errorDiagnostics = emptyMap(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        syncAndScheduleAutoSave()
    }

    fun dismissAutocomplete() {
        aiAutocompleteJob?.cancel()
        _uiState.update { state ->
            if (state.autocompleteSuggestions.isEmpty() && !state.isAiCompleting) {
                state
            } else {
                state.copy(autocompleteSuggestions = emptyList(), isAiCompleting = false)
            }
        }
    }

    fun insertQuickSymbol(symbol: QuickSymbolItem) {
        aiAutocompleteJob?.cancel()
        val current = _uiState.value.codeFieldValue
        pushUndoSnapshot(current)
        redoStack.clear()
        val updated = CEditorHelper.insertSymbol(current, symbol)
        val localSuggestions = if (updated.selection.collapsed) {
            CAutocompleteEngine.getSuggestions(updated.text, updated.selection.start)
        } else {
            emptyList()
        }
        _uiState.update { state ->
            state.copy(
                codeFieldValue = updated,
                autocompleteSuggestions = localSuggestions,
                isAiCompleting = false,
                errorLines = emptySet(),
                warningLines = emptySet(),
                errorDiagnostics = emptyMap(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
        syncAndScheduleAutoSave()
    }

    fun undo() {
        aiAutocompleteJob?.cancel()
        val previous = undoStack.removeLastOrNull() ?: return
        val current = _uiState.value.codeFieldValue
        redoStack.addLast(current)
        _uiState.update { state ->
            state.copy(
                codeFieldValue = previous,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                errorLines = emptySet(),
                errorDiagnostics = emptyMap(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        syncAndScheduleAutoSave()
    }

    fun redo() {
        aiAutocompleteJob?.cancel()
        val next = redoStack.removeLastOrNull() ?: return
        val current = _uiState.value.codeFieldValue
        undoStack.addLast(current)
        _uiState.update { state ->
            state.copy(
                codeFieldValue = next,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                errorLines = emptySet(),
                errorDiagnostics = emptyMap(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        syncAndScheduleAutoSave()
    }

    fun onStdinChange(newStdin: String) {
        _uiState.update { it.copy(stdinText = newStdin) }
        syncAndScheduleAutoSave()
    }

    fun clearStdin() {
        _uiState.update { it.copy(stdinText = "") }
        syncAndScheduleAutoSave()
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
        aiAutocompleteJob?.cancel()
        syncAndScheduleAutoSave(immediate = true)
        val current = _uiState.value.codeFieldValue
        if (current.text != template.code) {
            pushUndoSnapshot(current)
            redoStack.clear()
        }
        resetInteractiveSession()
        _uiState.update { state ->
            state.copy(
                activeWorkspaceId = null,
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
                errorDiagnostics = emptyMap(),
                lastCompileErrorStderr = null,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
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
        persistWorkspaceSnapshotImmediate()
        viewModelScope.launch {
            editorPreferences.saveFileName(template.fileName)
        }
    }

    fun loadExternalFile(fileName: String, content: String) {
        aiAutocompleteJob?.cancel()
        syncAndScheduleAutoSave(immediate = true)
        val current = _uiState.value.codeFieldValue
        pushUndoSnapshot(current)
        redoStack.clear()
        resetInteractiveSession()
        val cleanName = fileName.ifBlank { "program.c" }
        _uiState.update { state ->
            state.copy(
                activeWorkspaceId = null,
                fileName = cleanName,
                codeFieldValue = TextFieldValue(
                    text = content,
                    selection = TextRange(0)
                ),
                activeTab = WorkspaceTab.EDITOR,
                executionState = ExecutionUiState.Idle,
                errorLines = emptySet(),
                warningLines = emptySet(),
                errorDiagnostics = emptyMap(),
                lastCompileErrorStderr = null,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                snackbarMessage = "Loaded $cleanName"
            )
        }
        persistWorkspaceSnapshotImmediate()
    }

    fun requestClearEditor() {
        _uiState.update { it.copy(showClearConfirmDialog = true) }
    }

    fun dismissClearEditor() {
        _uiState.update { it.copy(showClearConfirmDialog = false) }
    }

    fun confirmClearEditor() {
        aiAutocompleteJob?.cancel()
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
                errorDiagnostics = emptyMap(),
                lastCompileErrorStderr = null,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                showClearConfirmDialog = false,
                snackbarMessage = "Editor cleared"
            )
        }
        syncAndScheduleAutoSave(immediate = true)
    }

    fun runCode() {
        dismissAutocomplete()
        syncAndScheduleAutoSave(immediate = true)
        val snapshot = _uiState.value
        val code = snapshot.codeFieldValue.text
        val allowOnlineFallback = remoteManager.isFeatureEnabled("online_gcc_fallback", false)

        if (!allowOnlineFallback) {
            resetInteractiveSession()
            executeBatch(
                code = code,
                stdin = snapshot.stdinText,
                fileName = snapshot.fileName,
                allowOnlineFallback = false
            )
            return
        }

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
                fileName = snapshot.fileName,
                allowOnlineFallback = true
            )
        }
    }

    fun submitTerminalInput(inputLine: String) {
        val snapshot = _uiState.value
        val code = snapshot.codeFieldValue.text
        val allowOnlineFallback = remoteManager.isFeatureEnabled("online_gcc_fallback", false)

        if (!allowOnlineFallback) {
            val cleanLine = inputLine.trimEnd('\r', '\n')
            val combinedStdin = if (snapshot.stdinText.isBlank()) {
                cleanLine
            } else {
                "${snapshot.stdinText.trimEnd('\r', '\n')}\n$cleanLine"
            }
            _uiState.update { it.copy(stdinText = combinedStdin) }
            syncAndScheduleAutoSave()
            resetInteractiveSession()
            executeBatch(
                code = code,
                stdin = combinedStdin,
                fileName = snapshot.fileName,
                allowOnlineFallback = false
            )
            return
        }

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
        val maxSteps = remoteManager.getVar("offline_max_steps", "500000")
            .toLongOrNull() ?: OfflineCInterpreter.DEFAULT_MAX_STEPS
        val timeoutMs = remoteManager.getVar("offline_timeout_ms", "5000")
            .toLongOrNull() ?: OfflineCInterpreter.DEFAULT_TIMEOUT_MS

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
                    warningLines = emptySet(),
                    errorDiagnostics = emptyMap()
                )
            }

            val result = compilerRepository.compileAndRun(
                code = code,
                stdin = combinedStdin,
                fileName = fileName,
                interactiveSessionSeed = seed,
                submittedTurns = turns,
                offlineMaxSteps = maxSteps,
                offlineTimeoutMs = timeoutMs,
                allowOnlineFallback = true
            )

            applyCompilerResult(
                result = result,
                usedStdin = combinedStdin.trimEnd(),
                turnCount = turns.size,
                wasInteractive = true
            )
        }
    }

    private fun executeBatch(
        code: String,
        stdin: String,
        fileName: String,
        allowOnlineFallback: Boolean = false
    ) {
        runJob?.cancel()
        val normalizedStdin = if (stdin.isNotEmpty() && !stdin.endsWith("\n")) "$stdin\n" else stdin
        val maxSteps = remoteManager.getVar("offline_max_steps", "500000")
            .toLongOrNull() ?: OfflineCInterpreter.DEFAULT_MAX_STEPS
        val timeoutMs = remoteManager.getVar("offline_timeout_ms", "5000")
            .toLongOrNull() ?: OfflineCInterpreter.DEFAULT_TIMEOUT_MS

        runJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    executionState = ExecutionUiState.Running,
                    activeTab = WorkspaceTab.OUTPUT,
                    errorLines = emptySet(),
                    warningLines = emptySet(),
                    errorDiagnostics = emptyMap()
                )
            }

            val result = compilerRepository.compileAndRun(
                code = code,
                stdin = normalizedStdin,
                fileName = fileName,
                offlineMaxSteps = maxSteps,
                offlineTimeoutMs = timeoutMs,
                allowOnlineFallback = allowOnlineFallback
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
                        warningLines = emptySet(),
                        errorDiagnostics = emptyMap(),
                        lastCompileErrorStderr = null
                    )
                }
            }

            else -> {
                val errorDiagMap = LinkedHashMap<Int, CompilerDiagnostic>()
                if (result is CompilerResult.CompileError) {
                    result.diagnostics
                        .filter { it.severity == DiagnosticSeverity.ERROR }
                        .forEach { diag -> errorDiagMap.putIfAbsent(diag.line, diag) }
                }
                val warnings = when (result) {
                    is CompilerResult.CompileError -> result.diagnostics
                        .filter { it.severity == DiagnosticSeverity.WARNING }
                        .map { it.line }
                        .toSet()
                    is CompilerResult.Success -> result.compileWarnings
                        .map { it.line }
                        .toSet()
                    else -> emptySet()
                }
                val compileStderr = (result as? CompilerResult.CompileError)?.rawStderr

                _uiState.update {
                    it.copy(
                        executionState = ExecutionUiState.Completed(
                            result = result,
                            usedStdin = usedStdin,
                            wasInteractiveSession = wasInteractive
                        ),
                        errorLines = errorDiagMap.keys,
                        warningLines = warnings,
                        errorDiagnostics = errorDiagMap,
                        lastCompileErrorStderr = compileStderr
                    )
                }
            }
        }
    }

    /**
     * Explains & fixes the current GCC compiler error.
     * - For common C syntax errors (missing ';', missing #include, typos, stray tokens like 'h' or '00',
     *   unclosed quotes/parens/braces), runs OfflineCFixer instantly (< 10ms, works offline!).
     * - For complex errors or when forceCloudAi = true, calls Gemini 2.5 Flash REST API directly if
     *   the user configured a Gemini API key in Settings.
     * - If no Gemini API key is configured OR the Gemini REST call fails, automatically falls back to
     *   OfflineCFixer.buildFallbackFix() + GCC diagnostic parsing so tapping "Fix with AI" ALWAYS works!
     */
    fun requestAiErrorFix(focusLine: Int? = null, forceCloudAi: Boolean = false) {
        val state = _uiState.value
        val compileResult = (state.executionState as? ExecutionUiState.Completed)?.result as? CompilerResult.CompileError
        val stderr = state.lastCompileErrorStderr ?: compileResult?.rawStderr ?: return
        val diagnostics = compileResult?.diagnostics
            ?: state.errorDiagnostics.values.toList()
        val code = state.codeFieldValue.text
        if (code.isBlank()) return

        val resolvedFocusLine = focusLine ?: state.errorLines.minOrNull()
        val language = state.aiExplanationLanguage
        val cloudAiEnabled = remoteManager.isFeatureEnabled("ai_fixer_enabled", false)
        val apiKey = state.geminiApiKey.trim()
        aiFixJob?.cancel()

        // 1. Instant Offline Fix for common C errors (0ms latency, works without internet or API key)
        if (!forceCloudAi || !cloudAiEnabled) {
            val offlineFix = OfflineCFixer.tryFix(
                code = code,
                gccErrorOutput = stderr,
                diagnostics = diagnostics,
                focusLine = resolvedFocusLine,
                language = language
            )
            if (offlineFix != null) {
                _uiState.update {
                    it.copy(
                        showAiFixSheet = true,
                        aiFixState = AiFixUiState.Success(offlineFix),
                        aiFixFocusLine = resolvedFocusLine
                    )
                }
                return
            }
        }

        // 2. If Cloud AI is disabled (default) or no Gemini API key is set, stay 100% offline
        if (!cloudAiEnabled || apiKey.isBlank()) {
            val note = if (!cloudAiEnabled) {
                "Instant Offline C Fixer is active."
            } else {
                "Using Offline C Fixer. Add a Gemini API key in Settings for cloud Gemini AI."
            }
            val fallbackFix = OfflineCFixer.buildFallbackFix(
                code = code,
                gccErrorOutput = stderr,
                diagnostics = diagnostics,
                focusLine = resolvedFocusLine,
                language = language,
                fallbackNote = note
            )
            _uiState.update {
                it.copy(
                    showAiFixSheet = true,
                    aiFixState = AiFixUiState.Success(fallbackFix),
                    aiFixFocusLine = resolvedFocusLine
                )
            }
            return
        }

        // 3. Direct Gemini 2.5 Flash REST API call with automatic fallback to OfflineCFixer on failure
        _uiState.update {
            it.copy(
                showAiFixSheet = true,
                aiFixState = AiFixUiState.Loading,
                aiFixFocusLine = resolvedFocusLine
            )
        }

        aiFixJob = viewModelScope.launch {
            try {
                val result = aiCodeAssistant.explainAndFixError(
                    code = code,
                    gccErrorOutput = stderr,
                    focusLine = resolvedFocusLine,
                    language = language,
                    apiKey = apiKey,
                    preferredModel = state.geminiModel
                )
                result.fold(
                    onSuccess = { fix ->
                        _uiState.update { it.copy(aiFixState = AiFixUiState.Success(fix)) }
                    },
                    onFailure = { err ->
                        val reason = err.localizedMessage?.take(90) ?: "network or key issue"
                        val fallbackFix = OfflineCFixer.buildFallbackFix(
                            code = code,
                            gccErrorOutput = stderr,
                            diagnostics = diagnostics,
                            focusLine = resolvedFocusLine,
                            language = language,
                            fallbackNote = "Cloud Gemini unavailable ($reason). Showing Offline C Fixer result."
                        )
                        _uiState.update { it.copy(aiFixState = AiFixUiState.Success(fallbackFix)) }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun selectAiExplanationLanguage(language: AiExplanationLanguage) {
        val currentWasCloud = (_uiState.value.aiFixState as? AiFixUiState.Success)?.fix?.isOfflineFix == false
        _uiState.update { it.copy(aiExplanationLanguage = language) }
        if (_uiState.value.showAiFixSheet) {
            requestAiErrorFix(
                focusLine = _uiState.value.aiFixFocusLine,
                forceCloudAi = currentWasCloud
            )
        }
    }

    fun applyAiFix(fix: AiErrorFixResult) {
        aiAutocompleteJob?.cancel()
        aiFixJob?.cancel()
        val current = _uiState.value.codeFieldValue
        pushUndoSnapshot(current)
        redoStack.clear()

        val updatedCode = fix.fixedCode
        val targetOffset = CEditorHelper.offsetForLine(updatedCode, fix.lineNumber)

        _uiState.update { state ->
            state.copy(
                codeFieldValue = TextFieldValue(
                    text = updatedCode,
                    selection = TextRange(targetOffset)
                ),
                activeTab = WorkspaceTab.EDITOR,
                errorLines = emptySet(),
                warningLines = emptySet(),
                errorDiagnostics = emptyMap(),
                lastCompileErrorStderr = null,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                showAiFixSheet = false,
                aiFixState = AiFixUiState.Idle,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                snackbarMessage = "Applied fix for Line ${fix.lineNumber} (tap Undo to revert)"
            )
        }
        syncAndScheduleAutoSave(immediate = true)
    }

    fun dismissAiFixSheet() {
        aiFixJob?.cancel()
        _uiState.update {
            it.copy(
                showAiFixSheet = false,
                aiFixState = AiFixUiState.Idle
            )
        }
    }

    private fun resetInteractiveSession() {
        activeSessionSeed = null
        activeSessionTurns.clear()
    }

    fun jumpToLine(lineNumber: Int) {
        dismissAutocomplete()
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

    fun openSettingsSheet() {
        _uiState.update { it.copy(showSettingsSheet = true) }
    }

    fun dismissSettingsSheet() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun saveGeminiApiKey(apiKey: String) {
        val clean = apiKey.trim()
        _uiState.update {
            it.copy(
                geminiApiKey = clean,
                snackbarMessage = if (clean.isNotEmpty()) {
                    "Gemini API key saved (Cloud AI enabled)"
                } else {
                    "Gemini API key removed (Offline C Fixer active)"
                }
            )
        }
        viewModelScope.launch {
            editorPreferences.saveGeminiApiKey(clean)
        }
    }

    fun selectGeminiModel(modelId: String) {
        val normalized = AiCodeAssistant.normalizeModelId(modelId)
        _uiState.update {
            it.copy(
                geminiModel = normalized,
                snackbarMessage = "Gemini model set to $normalized"
            )
        }
        viewModelScope.launch {
            editorPreferences.saveGeminiModel(normalized)
        }
    }

    fun openCreateWorkspaceDialog() {
        _uiState.update { it.copy(showCreateWorkspaceDialog = true) }
    }

    fun dismissCreateWorkspaceDialog() {
        _uiState.update { it.copy(showCreateWorkspaceDialog = false) }
    }

    fun createNewWorkspace(rawName: String) {
        aiAutocompleteJob?.cancel()
        syncAndScheduleAutoSave(immediate = true)
        val existing = _uiState.value.savedWorkspaces
        val cleanName = rawName.trim().ifBlank {
            SavedWorkspaceStore.generateNextDefaultName(existing)
        }
        val starterCode = SavedWorkspaceStore.DEFAULT_NEW_FILE_CODE
        val cursorPos = starterCode.indexOf("    \n").let { if (it >= 0) it + 4 else starterCode.length }
        val newWorkspace = SavedWorkspace(
            name = cleanName,
            code = starterCode,
            stdin = "",
            updatedAtMillis = System.currentTimeMillis()
        )

        undoStack.clear()
        redoStack.clear()
        resetInteractiveSession()

        val updatedList = listOf(newWorkspace) + existing
        _uiState.update { state ->
            state.copy(
                savedWorkspaces = updatedList,
                activeWorkspaceId = newWorkspace.id,
                fileName = newWorkspace.name,
                codeFieldValue = TextFieldValue(
                    text = starterCode,
                    selection = TextRange(cursorPos)
                ),
                stdinText = "",
                activeTab = WorkspaceTab.EDITOR,
                executionState = ExecutionUiState.Idle,
                errorLines = emptySet(),
                warningLines = emptySet(),
                errorDiagnostics = emptyMap(),
                lastCompileErrorStderr = null,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                canUndo = false,
                canRedo = false,
                showCreateWorkspaceDialog = false,
                snackbarMessage = "Created $cleanName (auto-save on)"
            )
        }
        persistWorkspaceSnapshotImmediate()
    }

    fun openSavedWorkspace(workspaceId: String) {
        if (_uiState.value.activeWorkspaceId == workspaceId) return
        aiAutocompleteJob?.cancel()
        syncAndScheduleAutoSave(immediate = true)
        val target = _uiState.value.savedWorkspaces.firstOrNull { it.id == workspaceId } ?: return

        undoStack.clear()
        redoStack.clear()
        resetInteractiveSession()

        _uiState.update { state ->
            state.copy(
                activeWorkspaceId = target.id,
                fileName = target.name,
                codeFieldValue = TextFieldValue(
                    text = target.code,
                    selection = TextRange(target.code.length)
                ),
                stdinText = target.stdin,
                activeTab = WorkspaceTab.EDITOR,
                executionState = ExecutionUiState.Idle,
                errorLines = emptySet(),
                warningLines = emptySet(),
                errorDiagnostics = emptyMap(),
                lastCompileErrorStderr = null,
                autocompleteSuggestions = emptyList(),
                isAiCompleting = false,
                canUndo = false,
                canRedo = false,
                snackbarMessage = "Opened ${target.name}"
            )
        }
        persistWorkspaceSnapshotImmediate()
    }

    fun requestRenameWorkspace(workspace: SavedWorkspace) {
        _uiState.update {
            it.copy(
                workspacePendingRename = workspace,
                showRenameActiveFileDialog = false
            )
        }
    }

    fun requestRenameActiveFile() {
        val state = _uiState.value
        val activeWs = state.activeWorkspaceId?.let { id ->
            state.savedWorkspaces.firstOrNull { it.id == id }
        }
        if (activeWs != null) {
            _uiState.update {
                it.copy(
                    workspacePendingRename = activeWs,
                    showRenameActiveFileDialog = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    workspacePendingRename = null,
                    showRenameActiveFileDialog = true
                )
            }
        }
    }

    fun dismissRenameDialog() {
        _uiState.update {
            it.copy(
                workspacePendingRename = null,
                showRenameActiveFileDialog = false
            )
        }
    }

    fun confirmRenameWorkspace(newRawName: String) {
        val cleanName = newRawName.trim()
        if (cleanName.isBlank()) {
            dismissRenameDialog()
            return
        }
        val state = _uiState.value
        val target = state.workspacePendingRename
        if (target != null) {
            val now = System.currentTimeMillis()
            val updatedList = state.savedWorkspaces.map { ws ->
                if (ws.id == target.id) {
                    val isCurrentlyActive = state.activeWorkspaceId == ws.id
                    ws.copy(
                        name = cleanName,
                        code = if (isCurrentlyActive) state.codeFieldValue.text else ws.code,
                        stdin = if (isCurrentlyActive) state.stdinText else ws.stdin,
                        updatedAtMillis = now
                    )
                } else {
                    ws
                }
            }
            _uiState.update { current ->
                current.copy(
                    savedWorkspaces = updatedList,
                    fileName = if (current.activeWorkspaceId == target.id) cleanName else current.fileName,
                    workspacePendingRename = null,
                    showRenameActiveFileDialog = false,
                    snackbarMessage = "Renamed to $cleanName"
                )
            }
            persistWorkspaceSnapshotImmediate()
        } else if (state.showRenameActiveFileDialog) {
            // Save the current template / imported buffer as a new auto-saved custom workspace
            val newWorkspace = SavedWorkspace(
                name = cleanName,
                code = state.codeFieldValue.text,
                stdin = state.stdinText,
                updatedAtMillis = System.currentTimeMillis()
            )
            val updatedList = listOf(newWorkspace) + state.savedWorkspaces
            _uiState.update { current ->
                current.copy(
                    savedWorkspaces = updatedList,
                    activeWorkspaceId = newWorkspace.id,
                    fileName = cleanName,
                    workspacePendingRename = null,
                    showRenameActiveFileDialog = false,
                    snackbarMessage = "Saved as $cleanName (auto-save on)"
                )
            }
            persistWorkspaceSnapshotImmediate()
        }
    }

    fun requestDeleteWorkspace(workspace: SavedWorkspace) {
        _uiState.update { it.copy(workspacePendingDelete = workspace) }
    }

    fun dismissDeleteWorkspaceDialog() {
        _uiState.update { it.copy(workspacePendingDelete = null) }
    }

    fun confirmDeleteWorkspace() {
        val state = _uiState.value
        val target = state.workspacePendingDelete ?: return
        val remaining = state.savedWorkspaces.filterNot { it.id == target.id }
        val deletedActive = state.activeWorkspaceId == target.id

        if (deletedActive) {
            undoStack.clear()
            redoStack.clear()
            resetInteractiveSession()
            val nextWorkspace = remaining.firstOrNull()
            if (nextWorkspace != null) {
                _uiState.update { current ->
                    current.copy(
                        savedWorkspaces = remaining,
                        activeWorkspaceId = nextWorkspace.id,
                        fileName = nextWorkspace.name,
                        codeFieldValue = TextFieldValue(
                            text = nextWorkspace.code,
                            selection = TextRange(nextWorkspace.code.length)
                        ),
                        stdinText = nextWorkspace.stdin,
                        executionState = ExecutionUiState.Idle,
                        errorLines = emptySet(),
                        warningLines = emptySet(),
                        errorDiagnostics = emptyMap(),
                        lastCompileErrorStderr = null,
                        canUndo = false,
                        canRedo = false,
                        workspacePendingDelete = null,
                        snackbarMessage = "Deleted ${target.name}"
                    )
                }
            } else {
                val fallback = CodeTemplates.helloWorld
                _uiState.update { current ->
                    current.copy(
                        savedWorkspaces = remaining,
                        activeWorkspaceId = null,
                        fileName = fallback.fileName,
                        codeFieldValue = TextFieldValue(
                            text = fallback.code,
                            selection = TextRange(fallback.code.length)
                        ),
                        stdinText = fallback.sampleStdin,
                        executionState = ExecutionUiState.Idle,
                        errorLines = emptySet(),
                        warningLines = emptySet(),
                        errorDiagnostics = emptyMap(),
                        lastCompileErrorStderr = null,
                        canUndo = false,
                        canRedo = false,
                        workspacePendingDelete = null,
                        snackbarMessage = "Deleted ${target.name}"
                    )
                }
            }
        } else {
            _uiState.update { current ->
                current.copy(
                    savedWorkspaces = remaining,
                    workspacePendingDelete = null,
                    snackbarMessage = "Deleted ${target.name}"
                )
            }
        }
        persistWorkspaceSnapshotImmediate()
    }

    private fun syncAndScheduleAutoSave(immediate: Boolean = false) {
        val state = _uiState.value
        val activeId = state.activeWorkspaceId ?: return
        val currentCode = state.codeFieldValue.text
        val currentStdin = state.stdinText
        val now = System.currentTimeMillis()

        val updatedList = state.savedWorkspaces.map { ws ->
            if (ws.id == activeId) {
                ws.copy(
                    code = currentCode,
                    stdin = currentStdin,
                    updatedAtMillis = now
                )
            } else {
                ws
            }
        }
        _uiState.update { it.copy(savedWorkspaces = updatedList) }

        val snapshot = SavedWorkspaceSnapshot(
            activeWorkspaceId = activeId,
            workspaces = updatedList
        )
        workspaceAutoSaveJob?.cancel()
        workspaceAutoSaveJob = viewModelScope.launch {
            if (!immediate) {
                delay(350L)
            }
            workspaceStore.save(snapshot)
        }
    }

    private fun persistWorkspaceSnapshotImmediate() {
        val state = _uiState.value
        val snapshot = SavedWorkspaceSnapshot(
            activeWorkspaceId = state.activeWorkspaceId,
            workspaces = state.savedWorkspaces
        )
        workspaceAutoSaveJob?.cancel()
        workspaceAutoSaveJob = viewModelScope.launch {
            workspaceStore.save(snapshot)
        }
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
