package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.CompilerResult
import com.example.editor.CEditorHelper
import com.example.remote.DynamicLabsScreen
import com.example.remote.EclipseRemoteManager
import com.example.remote.EclipseRemoteUrlValidator
import com.example.remote.MaintenanceGate
import com.example.remote.RemoteBannerCard
import com.example.ui.components.AboutDeveloperDialog
import com.example.ui.components.AiErrorFixSheet
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.ClearEditorConfirmDialog
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.DeleteWorkspaceConfirmDialog
import com.example.ui.components.NavigationDrawerContent
import com.example.ui.components.OutputConsolePane
import com.example.ui.components.QuickSymbolToolbar
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.SplashOverlay
import com.example.ui.components.StdinPane
import com.example.ui.components.TemplatesBottomSheet
import com.example.ui.components.WorkspaceNameDialog
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalCStudioColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CStudioScreen(
    activeThemeMode: AppThemeMode = AppThemeMode.OBSIDIAN_BLUE,
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    viewModel: IdeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val remoteManager = remember(context) { EclipseRemoteManager.getInstance(context) }
    val remoteConfig by remoteManager.config.collectAsStateWithLifecycle()
    val isRefreshingRemote by remoteManager.isRefreshing.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    val codeUsesInput = remember(uiState.codeFieldValue.text) {
        CEditorHelper.usesStandardInput(uiState.codeFieldValue.text)
    }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showLabsScreen by remember { mutableStateOf(false) }
    var dismissedBannerSignature by remember { mutableStateOf<String?>(null) }

    val exportCFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-csrc")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(uiState.codeFieldValue.text.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open output stream")
                val savedName = queryDisplayName(context, uri) ?: uiState.fileName
                viewModel.showSnackbar("Saved $savedName to storage")
            }.onFailure { err ->
                viewModel.showSnackbar("Save failed: ${err.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    val openCFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    it.readText()
                } ?: error("Unable to read file")
                val fileName = queryDisplayName(context, uri) ?: "imported.c"
                viewModel.loadExternalFile(fileName, content)
            }.onFailure { err ->
                viewModel.showSnackbar("Open failed: ${err.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    val copyCodeToClipboard: () -> Unit = {
        copyToClipboard(context, "C-Studio Source", uiState.codeFieldValue.text)
        viewModel.showSnackbar(context.getString(R.string.msg_code_copied))
    }

    val copyOutputToClipboard: (String) -> Unit = { outputText ->
        copyToClipboard(context, "C-Studio Output", outputText)
        viewModel.showSnackbar(context.getString(R.string.msg_output_copied))
    }

    val triggerSaveExport: () -> Unit = {
        val suggested = if (uiState.fileName.endsWith(".c", ignoreCase = true)) {
            uiState.fileName
        } else {
            "${uiState.fileName}.c"
        }
        exportCFileLauncher.launch(suggested)
    }

    val triggerOpenFile: () -> Unit = {
        openCFileLauncher.launch(arrayOf("text/*", "application/octet-stream"))
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = drawerState.isOpen || uiState.activeTab != WorkspaceTab.EDITOR) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            uiState.activeTab != WorkspaceTab.EDITOR -> viewModel.selectTab(WorkspaceTab.EDITOR)
        }
    }

    MaintenanceGate(
        config = remoteConfig,
        isRefreshing = isRefreshingRemote,
        onRetry = {
            scope.launch {
                remoteManager.refresh(force = true)
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                scrimColor = Color.Black.copy(alpha = 0.65f),
                drawerContent = {
                    NavigationDrawerContent(
                        currentFileName = uiState.fileName,
                        savedWorkspaces = uiState.savedWorkspaces,
                        activeWorkspaceId = uiState.activeWorkspaceId,
                        activeThemeMode = activeThemeMode,
                        isCloudAiEnabled = uiState.isCloudAiEnabled,
                        hasGeminiApiKey = uiState.geminiApiKey.isNotBlank(),
                        isCheckingUpdates = uiState.isCheckingUpdates,
                        availableUpdateVersion = uiState.availableUpdate?.latestVersionName,
                        onCreateNewWorkspace = {
                            scope.launch { drawerState.close() }
                            viewModel.openCreateWorkspaceDialog()
                        },
                        onSelectWorkspace = { workspace ->
                            scope.launch { drawerState.close() }
                            viewModel.openSavedWorkspace(workspace.id)
                        },
                        onRenameWorkspace = { workspace ->
                            scope.launch { drawerState.close() }
                            viewModel.requestRenameWorkspace(workspace)
                        },
                        onDeleteWorkspace = { workspace ->
                            scope.launch { drawerState.close() }
                            viewModel.requestDeleteWorkspace(workspace)
                        },
                        onSelectTemplate = { template ->
                            scope.launch { drawerState.close() }
                            viewModel.loadTemplate(template)
                        },
                        onSaveExportFile = {
                            scope.launch { drawerState.close() }
                            triggerSaveExport()
                        },
                        onOpenFile = {
                            scope.launch { drawerState.close() }
                            triggerOpenFile()
                        },
                        onCopyCode = {
                            scope.launch { drawerState.close() }
                            copyCodeToClipboard()
                        },
                        onClearEditor = {
                            scope.launch { drawerState.close() }
                            viewModel.requestClearEditor()
                        },
                        onOpenSettings = {
                            scope.launch { drawerState.close() }
                            viewModel.openSettingsSheet()
                        },
                        onCheckForUpdates = {
                            scope.launch { drawerState.close() }
                            viewModel.checkForUpdates(userInitiated = true)
                        },
                        onOpenAboutDeveloper = {
                            scope.launch { drawerState.close() }
                            viewModel.openAboutDialog()
                        },
                        enabledLabsCount = remoteConfig.enabledModules.size,
                        onOpenLabs = {
                            scope.launch { drawerState.close() }
                            showLabsScreen = true
                        }
                    )
                }
            ) {
                Scaffold(
                    containerColor = colors.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .navigationBarsPadding()
                                .imePadding()
                        )
                    },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = colors.background,
                                titleContentColor = colors.onBackground,
                                navigationIconContentColor = colors.onBackground,
                                actionIconContentColor = colors.onBackground
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = stringResource(R.string.cd_open_drawer)
                                    )
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = colors.onBackground
                                    )
                                    Text(
                                        text = com.example.BuildConfig.HEADER_SUBTITLE,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.secondary
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = viewModel::undo,
                                    enabled = uiState.canUndo,
                                    modifier = Modifier.testTag("undo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = stringResource(R.string.cd_undo),
                                        tint = if (uiState.canUndo) colors.onBackground else ext.textMuted
                                    )
                                }

                                IconButton(
                                    onClick = viewModel::redo,
                                    enabled = uiState.canRedo,
                                    modifier = Modifier.testTag("redo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                                        contentDescription = stringResource(R.string.cd_redo),
                                        tint = if (uiState.canRedo) colors.onBackground else ext.textMuted
                                    )
                                }

                                val isRunning = uiState.executionState is ExecutionUiState.Running
                                Button(
                                    onClick = {
                                        if (!codeUsesInput || uiState.stdinText.isNotBlank()) {
                                            keyboardController?.hide()
                                        }
                                        viewModel.runCode()
                                    },
                                    enabled = !isRunning,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary,
                                        disabledContainerColor = colors.primary.copy(alpha = 0.45f),
                                        disabledContentColor = colors.onPrimary
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 0.dp
                                    ),
                                    modifier = Modifier
                                        .height(38.dp)
                                        .padding(end = 4.dp)
                                        .testTag("run_code_button")
                                ) {
                                    if (isRunning) {
                                        CircularProgressIndicator(
                                            color = colors.onPrimary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(R.string.cd_run_code),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isRunning) "Run" else stringResource(R.string.action_run),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }

                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.testTag("more_options_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = stringResource(R.string.cd_more_options)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false },
                                        containerColor = colors.surface,
                                        tonalElevation = 0.dp,
                                        border = BorderStroke(1.dp, colors.outline)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_new_code_file), color = colors.secondary) },
                                            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = colors.secondary) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.openCreateWorkspaceDialog()
                                            },
                                            modifier = Modifier.testTag("menu_new_workspace")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_templates), color = colors.onSurface) },
                                            leadingIcon = { Icon(Icons.Rounded.ViewList, null, tint = colors.primary) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.openTemplatesSheet()
                                            },
                                            modifier = Modifier.testTag("menu_templates")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_save_export), color = colors.onSurface) },
                                            leadingIcon = { Icon(Icons.Rounded.SaveAs, null, tint = colors.secondary) },
                                            onClick = {
                                                showOverflowMenu = false
                                                triggerSaveExport()
                                            },
                                            modifier = Modifier.testTag("menu_save_export")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_open_file), color = colors.onSurface) },
                                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, tint = colors.onSurfaceVariant) },
                                            onClick = {
                                                showOverflowMenu = false
                                                triggerOpenFile()
                                            },
                                            modifier = Modifier.testTag("menu_open_file")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_copy_code), color = colors.onSurface) },
                                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = colors.onSurfaceVariant) },
                                            onClick = {
                                                showOverflowMenu = false
                                                copyCodeToClipboard()
                                            },
                                            modifier = Modifier.testTag("menu_copy_code")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_clear_editor), color = ext.diagnosticError) },
                                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = ext.diagnosticError) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.requestClearEditor()
                                            },
                                            modifier = Modifier.testTag("menu_clear_editor")
                                        )
                                        HorizontalDivider(color = colors.outline)
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_settings), color = colors.onSurface) },
                                            leadingIcon = { Icon(Icons.Rounded.Settings, null, tint = colors.primary) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.openSettingsSheet()
                                            },
                                            modifier = Modifier.testTag("menu_settings")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_check_updates), color = colors.onSurface) },
                                            leadingIcon = { Icon(Icons.Rounded.SystemUpdate, null, tint = ext.success) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.checkForUpdates(userInitiated = true)
                                            },
                                            modifier = Modifier.testTag("menu_check_updates")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_about_developer), color = colors.secondary) },
                                            leadingIcon = { Icon(Icons.Rounded.Info, null, tint = colors.secondary) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.openAboutDialog()
                                            },
                                            modifier = Modifier.testTag("menu_about_developer")
                                        )
                                    }
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        val activeBanner = remoteConfig.activeBanner
                        if (activeBanner != null && activeBanner.signature != dismissedBannerSignature) {
                            RemoteBannerCard(
                                banner = activeBanner,
                                onActionClick = { url ->
                                    if (EclipseRemoteUrlValidator.isSafeHttpsUrl(url)) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                },
                                onDismiss = {
                                    dismissedBannerSignature = activeBanner.signature
                                }
                            )
                        }

                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            val isExpandedScreen = maxWidth >= 780.dp

                            if (isExpandedScreen) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .fillMaxHeight()
                                    ) {
                                        CodeEditorPane(
                                            fileName = uiState.fileName,
                                            isAutoSavedWorkspace = uiState.activeWorkspaceId != null,
                                            isCloudAiEnabled = uiState.isCloudAiEnabled,
                                            codeFieldValue = uiState.codeFieldValue,
                                            fontSizeSp = uiState.fontSizeSp,
                                            errorLines = uiState.errorLines,
                                            warningLines = uiState.warningLines,
                                            errorDiagnostics = uiState.errorDiagnostics,
                                            autocompleteSuggestions = uiState.autocompleteSuggestions,
                                            isAiCompleting = uiState.isAiCompleting,
                                            onCodeChange = viewModel::onCodeChange,
                                            onSelectSuggestion = viewModel::applyAutocompleteSuggestion,
                                            onDismissAutocomplete = viewModel::dismissAutocomplete,
                                            onExplainAndFixError = viewModel::requestAiErrorFix,
                                            onRenameFileClick = viewModel::requestRenameActiveFile,
                                            onDecreaseFontSize = viewModel::decreaseFontSize,
                                            onIncreaseFontSize = viewModel::increaseFontSize,
                                            modifier = Modifier.weight(1f)
                                        )
                                        QuickSymbolToolbar(onSymbolClick = viewModel::insertQuickSymbol)
                                    }

                                    VerticalDivider(thickness = 1.dp, color = colors.outline)

                                    Column(
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .fillMaxHeight()
                                    ) {
                                        val rightTabIndex = if (uiState.activeTab == WorkspaceTab.INPUT) 0 else 1
                                        TabRow(
                                            selectedTabIndex = rightTabIndex,
                                            containerColor = colors.surface,
                                            contentColor = colors.primary,
                                            indicator = { tabPositions ->
                                                TabRowDefaults.SecondaryIndicator(
                                                    modifier = Modifier.tabIndicatorOffset(tabPositions[rightTabIndex]),
                                                    color = colors.primary
                                                )
                                            },
                                            divider = { HorizontalDivider(color = colors.outline) }
                                        ) {
                                            Tab(
                                                selected = rightTabIndex == 0,
                                                onClick = { viewModel.selectTab(WorkspaceTab.INPUT) },
                                                text = { Text(stringResource(R.string.tab_stdin)) }
                                            )
                                            Tab(
                                                selected = rightTabIndex == 1,
                                                onClick = { viewModel.selectTab(WorkspaceTab.OUTPUT) },
                                                text = { OutputTabLabel(uiState.executionState) }
                                            )
                                        }

                                        if (rightTabIndex == 0) {
                                            StdinPane(
                                                stdinText = uiState.stdinText,
                                                fontSizeSp = uiState.fontSizeSp,
                                                onStdinChange = viewModel::onStdinChange,
                                                onClearStdin = viewModel::clearStdin
                                            )
                                        } else {
                                            OutputConsolePane(
                                                executionState = uiState.executionState,
                                                codeUsesInput = codeUsesInput,
                                                isCloudAiEnabled = uiState.isCloudAiEnabled,
                                                fontSizeSp = uiState.fontSizeSp,
                                                onJumpToLine = viewModel::jumpToLine,
                                                onExplainAndFixWithAi = viewModel::requestAiErrorFix,
                                                onCopyOutput = copyOutputToClipboard,
                                                onSubmitTerminalInput = viewModel::submitTerminalInput,
                                                onRestartProgram = viewModel::runCode
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    val selectedIndex = uiState.activeTab.ordinal
                                    TabRow(
                                        selectedTabIndex = selectedIndex,
                                        containerColor = colors.background,
                                        contentColor = colors.primary,
                                        indicator = { tabPositions ->
                                            TabRowDefaults.SecondaryIndicator(
                                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                                height = 2.5.dp,
                                                color = colors.primary
                                            )
                                        },
                                        divider = { HorizontalDivider(color = colors.outline) }
                                    ) {
                                        Tab(
                                            selected = uiState.activeTab == WorkspaceTab.EDITOR,
                                            onClick = { viewModel.selectTab(WorkspaceTab.EDITOR) },
                                            modifier = Modifier.testTag("tab_editor"),
                                            text = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Code,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = stringResource(R.string.tab_editor),
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }
                                            },
                                            selectedContentColor = colors.primary,
                                            unselectedContentColor = colors.onSurfaceVariant
                                        )

                                        Tab(
                                            selected = uiState.activeTab == WorkspaceTab.INPUT,
                                            onClick = { viewModel.selectTab(WorkspaceTab.INPUT) },
                                            modifier = Modifier.testTag("tab_stdin"),
                                            text = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Input,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = stringResource(R.string.tab_stdin),
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                    if (uiState.stdinText.isNotBlank()) {
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Box(
                                                            modifier = Modifier
                                                                .size(6.dp)
                                                                .clip(CircleShape)
                                                                .background(colors.secondary)
                                                        )
                                                    }
                                                }
                                            },
                                            selectedContentColor = colors.primary,
                                            unselectedContentColor = colors.onSurfaceVariant
                                        )

                                        Tab(
                                            selected = uiState.activeTab == WorkspaceTab.OUTPUT,
                                            onClick = {
                                                keyboardController?.hide()
                                                viewModel.selectTab(WorkspaceTab.OUTPUT)
                                            },
                                            modifier = Modifier.testTag("tab_output"),
                                            text = { OutputTabLabel(uiState.executionState) },
                                            selectedContentColor = colors.primary,
                                            unselectedContentColor = colors.onSurfaceVariant
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    ) {
                                        when (uiState.activeTab) {
                                            WorkspaceTab.EDITOR -> {
                                                CodeEditorPane(
                                                    fileName = uiState.fileName,
                                                    isAutoSavedWorkspace = uiState.activeWorkspaceId != null,
                                                    isCloudAiEnabled = uiState.isCloudAiEnabled,
                                                    codeFieldValue = uiState.codeFieldValue,
                                                    fontSizeSp = uiState.fontSizeSp,
                                                    errorLines = uiState.errorLines,
                                                    warningLines = uiState.warningLines,
                                                    errorDiagnostics = uiState.errorDiagnostics,
                                                    autocompleteSuggestions = uiState.autocompleteSuggestions,
                                                    isAiCompleting = uiState.isAiCompleting,
                                                    onCodeChange = viewModel::onCodeChange,
                                                    onSelectSuggestion = viewModel::applyAutocompleteSuggestion,
                                                    onDismissAutocomplete = viewModel::dismissAutocomplete,
                                                    onExplainAndFixError = viewModel::requestAiErrorFix,
                                                    onRenameFileClick = viewModel::requestRenameActiveFile,
                                                    onDecreaseFontSize = viewModel::decreaseFontSize,
                                                    onIncreaseFontSize = viewModel::increaseFontSize
                                                )
                                            }

                                            WorkspaceTab.INPUT -> {
                                                StdinPane(
                                                    stdinText = uiState.stdinText,
                                                    fontSizeSp = uiState.fontSizeSp,
                                                    onStdinChange = viewModel::onStdinChange,
                                                    onClearStdin = viewModel::clearStdin
                                                )
                                            }

                                            WorkspaceTab.OUTPUT -> {
                                                OutputConsolePane(
                                                    executionState = uiState.executionState,
                                                    codeUsesInput = codeUsesInput,
                                                    isCloudAiEnabled = uiState.isCloudAiEnabled,
                                                    fontSizeSp = uiState.fontSizeSp,
                                                    onJumpToLine = viewModel::jumpToLine,
                                                    onExplainAndFixWithAi = viewModel::requestAiErrorFix,
                                                    onCopyOutput = copyOutputToClipboard,
                                                    onSubmitTerminalInput = viewModel::submitTerminalInput,
                                                    onRestartProgram = viewModel::runCode
                                                )
                                            }
                                        }
                                    }

                                    if (uiState.activeTab == WorkspaceTab.EDITOR) {
                                        QuickSymbolToolbar(onSymbolClick = viewModel::insertQuickSymbol)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.showUpdateDialog && uiState.availableUpdate != null) {
                val updateInfo = uiState.availableUpdate!!
                AppUpdateDialog(
                    updateInfo = updateInfo,
                    onDownloadUpdate = {
                        viewModel.dismissUpdateDialog()
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.apkUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure {
                            viewModel.showSnackbar("Open link in browser: ${updateInfo.releasePageUrl}")
                        }
                    },
                    onDismiss = viewModel::dismissUpdateDialog
                )
            }

            if (uiState.showAboutDialog) {
                AboutDeveloperDialog(onDismiss = viewModel::dismissAboutDialog)
            }

            if (uiState.showCreateWorkspaceDialog) {
                WorkspaceNameDialog(
                    title = stringResource(R.string.dialog_new_file_title),
                    helperText = stringResource(R.string.dialog_new_file_helper),
                    confirmLabel = stringResource(R.string.action_create),
                    initialName = "",
                    allowBlankDefault = true,
                    onConfirm = viewModel::createNewWorkspace,
                    onDismiss = viewModel::dismissCreateWorkspaceDialog
                )
            }

            val renameTarget = uiState.workspacePendingRename
            if (renameTarget != null) {
                WorkspaceNameDialog(
                    title = stringResource(R.string.dialog_rename_file_title),
                    helperText = stringResource(R.string.dialog_rename_file_helper),
                    confirmLabel = stringResource(R.string.action_rename),
                    initialName = renameTarget.name,
                    allowBlankDefault = false,
                    onConfirm = viewModel::confirmRenameWorkspace,
                    onDismiss = viewModel::dismissRenameDialog
                )
            } else if (uiState.showRenameActiveFileDialog) {
                WorkspaceNameDialog(
                    title = stringResource(R.string.dialog_save_as_file_title),
                    helperText = stringResource(R.string.dialog_save_as_file_helper),
                    confirmLabel = stringResource(R.string.action_save),
                    initialName = uiState.fileName,
                    allowBlankDefault = false,
                    onConfirm = viewModel::confirmRenameWorkspace,
                    onDismiss = viewModel::dismissRenameDialog
                )
            }

            val deleteTarget = uiState.workspacePendingDelete
            if (deleteTarget != null) {
                DeleteWorkspaceConfirmDialog(
                    workspaceName = deleteTarget.name,
                    onConfirm = viewModel::confirmDeleteWorkspace,
                    onDismiss = viewModel::dismissDeleteWorkspaceDialog
                )
            }

            if (uiState.showClearConfirmDialog) {
                ClearEditorConfirmDialog(
                    onConfirm = viewModel::confirmClearEditor,
                    onDismiss = viewModel::dismissClearEditor
                )
            }

            if (uiState.showTemplatesSheet) {
                TemplatesBottomSheet(
                    onSelectTemplate = viewModel::loadTemplate,
                    onDismiss = viewModel::dismissTemplatesSheet
                )
            }

            if (uiState.showSettingsSheet) {
                SettingsBottomSheet(
                    activeThemeMode = activeThemeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    isCloudAiEnabled = uiState.isCloudAiEnabled,
                    currentApiKey = uiState.geminiApiKey,
                    currentModel = uiState.geminiModel,
                    isCheckingUpdates = uiState.isCheckingUpdates,
                    availableUpdateVersion = uiState.availableUpdate?.latestVersionName,
                    updateStatusMessage = uiState.updateStatusMessage,
                    onSaveApiKey = viewModel::saveGeminiApiKey,
                    onSelectModel = viewModel::selectGeminiModel,
                    onCheckForUpdates = { viewModel.checkForUpdates(userInitiated = true) },
                    onDismiss = viewModel::dismissSettingsSheet,
                    enabledLabsCount = remoteConfig.enabledModules.size,
                    onOpenLabs = {
                        viewModel.dismissSettingsSheet()
                        showLabsScreen = true
                    }
                )
            }

            if (uiState.showAiFixSheet) {
                AiErrorFixSheet(
                    fixState = uiState.aiFixState,
                    selectedLanguage = uiState.aiExplanationLanguage,
                    isCloudAiEnabled = uiState.isCloudAiEnabled,
                    hasGeminiApiKey = uiState.geminiApiKey.isNotBlank(),
                    onSelectLanguage = viewModel::selectAiExplanationLanguage,
                    onApplyFix = viewModel::applyAiFix,
                    onAskGeminiInstead = {
                        viewModel.requestAiErrorFix(
                            focusLine = uiState.aiFixFocusLine,
                            forceCloudAi = true
                        )
                    },
                    onOpenSettings = viewModel::openSettingsSheet,
                    onJumpToLine = viewModel::jumpToLine,
                    onRetry = {
                        viewModel.requestAiErrorFix(
                            focusLine = uiState.aiFixFocusLine,
                            forceCloudAi = uiState.isCloudAiEnabled && uiState.geminiApiKey.isNotBlank()
                        )
                    },
                    onDismiss = viewModel::dismissAiFixSheet
                )
            }

            if (showLabsScreen) {
                DynamicLabsScreen(
                    modules = remoteConfig.enabledModules,
                    onClose = { showLabsScreen = false }
                )
            }

            SplashOverlay(
                visible = uiState.showSplash,
                onDismiss = viewModel::dismissSplash
            )
        }
    }
}

@Composable
private fun OutputTabLabel(executionState: ExecutionUiState) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.Terminal,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.tab_output),
            style = MaterialTheme.typography.labelLarge
        )
        val dotColor = when (executionState) {
            is ExecutionUiState.Completed -> when (executionState.result) {
                is CompilerResult.Success -> ext.success
                is CompilerResult.CompileError,
                is CompilerResult.RuntimeError -> ext.diagnosticError
                else -> null
            }
            is ExecutionUiState.InteractiveSession,
            ExecutionUiState.Running -> colors.primary
            ExecutionUiState.Idle -> null
        }
        if (dotColor != null) {
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    }.getOrNull()
}
