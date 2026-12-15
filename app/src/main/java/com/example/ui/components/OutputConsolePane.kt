package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CompilerDiagnostic
import com.example.data.CompilerResult
import com.example.data.DiagnosticSeverity
import com.example.data.OfflineCInterpreter
import com.example.ui.ExecutionUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCStudioColors

@Composable
fun OutputConsolePane(
    executionState: ExecutionUiState,
    codeUsesInput: Boolean,
    isCloudAiEnabled: Boolean = false,
    fontSizeSp: Float,
    onJumpToLine: (Int) -> Unit,
    onExplainAndFixWithAi: (Int?) -> Unit,
    onCopyOutput: (String) -> Unit,
    onSubmitTerminalInput: (String) -> Unit,
    onRestartProgram: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ext.terminalBackground)
            .testTag("output_console_pane")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (executionState) {
                ExecutionUiState.Idle -> IdleOutputView()
                ExecutionUiState.Running -> RunningOutputView()
                is ExecutionUiState.InteractiveSession -> InteractiveTerminalSessionView(
                    session = executionState,
                    fontSizeSp = fontSizeSp,
                    onSubmitInput = onSubmitTerminalInput,
                    onRestart = onRestartProgram,
                    onCopyOutput = onCopyOutput
                )
                is ExecutionUiState.Completed -> CompletedOutputView(
                    result = executionState.result,
                    usedStdin = executionState.usedStdin,
                    wasInteractiveSession = executionState.wasInteractiveSession,
                    isCloudAiEnabled = isCloudAiEnabled,
                    fontSizeSp = fontSizeSp,
                    onJumpToLine = onJumpToLine,
                    onExplainAndFixWithAi = onExplainAndFixWithAi,
                    onCopyOutput = onCopyOutput
                )
            }
        }

        if (executionState is ExecutionUiState.Completed && codeUsesInput) {
            InteractiveTerminalInputBar(
                placeholder = "Type new input & tap Send to run again…",
                fontSizeSp = fontSizeSp,
                enabled = true,
                autoFocus = false,
                clearOnSubmit = true,
                onSubmit = onSubmitTerminalInput
            )
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("output_developer_credit"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = colors.secondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = stringResource(R.string.developed_by_credit),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

@Composable
private fun InteractiveTerminalSessionView(
    session: ExecutionUiState.InteractiveSession,
    fontSizeSp: Float,
    onSubmitInput: (String) -> Unit,
    onRestart: () -> Unit,
    onCopyOutput: (String) -> Unit
) {
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    val terminalStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.5f).sp,
        color = colors.onBackground
    )

    LaunchedEffect(session.transcript, session.isExecutingTurn) {
        verticalScroll.animateScrollTo(verticalScroll.maxValue)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (session.isExecutingTurn) {
                            CircularProgressIndicator(
                                color = colors.onPrimaryContainer,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(13.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardReturn,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (session.isExecutingTurn) "EXECUTING…" else "WAITING FOR INPUT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.testTag("live_terminal_status")
                        )
                    }
                }

                Text(
                    text = session.gccVersion,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (session.transcript.isNotBlank()) {
                    IconButton(
                        onClick = { onCopyOutput(session.transcript) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.action_copy_output),
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onRestart,
                    enabled = !session.isExecutingTurn,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("restart_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Restart program",
                        tint = if (session.isExecutingTurn) ext.textMuted else colors.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.outline)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ext.terminalBackground)
                .verticalScroll(verticalScroll)
                .horizontalScroll(horizontalScroll)
                .padding(14.dp)
                .testTag("live_terminal_transcript")
        ) {
            SelectionContainer {
                Text(
                    text = session.transcript.ifEmpty { "$ ./a.out\n" },
                    style = terminalStyle
                )
            }

            if (session.isExecutingTurn) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Processing input…",
                        style = MaterialTheme.typography.labelSmall.copy(color = colors.secondary)
                    )
                }
            }
        }

        InteractiveTerminalInputBar(
            placeholder = if (session.isExecutingTurn) "Running…" else "Type input here & tap Send…",
            fontSizeSp = fontSizeSp,
            enabled = !session.isExecutingTurn,
            autoFocus = !session.isExecutingTurn,
            clearOnSubmit = true,
            onSubmit = onSubmitInput
        )
    }
}

@Composable
private fun InteractiveTerminalInputBar(
    placeholder: String,
    fontSizeSp: Float,
    enabled: Boolean,
    autoFocus: Boolean,
    clearOnSubmit: Boolean,
    onSubmit: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val triggerSend: () -> Unit = {
        if (enabled) {
            val toSend = draft
            if (clearOnSubmit) draft = ""
            onSubmit(toSend)
        }
    }

    HorizontalDivider(thickness = 1.dp, color = colors.outline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.background,
            border = BorderStroke(
                width = 1.dp,
                color = if (enabled) colors.primary.copy(alpha = 0.55f) else colors.outline
            ),
            tonalElevation = 0.dp,
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ">",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ext.success
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("output_inline_stdin_field"),
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = fontSizeSp.coerceAtMost(16f).sp,
                        color = colors.onBackground
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { triggerSend() }
                    ),
                    decorationBox = { inner ->
                        if (draft.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    color = ext.textMuted
                                ),
                                maxLines = 1
                            )
                        }
                        inner()
                    }
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (enabled) colors.primary else colors.primary.copy(alpha = 0.35f),
            tonalElevation = 0.dp,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = enabled, onClick = triggerSend)
                .testTag("output_inline_run_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send input",
                    tint = colors.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun IdleOutputView() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.output_idle_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.output_idle_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun RunningOutputView() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
            .testTag("output_running_indicator"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = colors.primary,
                trackColor = colors.outline,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.output_running_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.output_running_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompletedOutputView(
    result: CompilerResult,
    usedStdin: String,
    wasInteractiveSession: Boolean,
    isCloudAiEnabled: Boolean,
    fontSizeSp: Float,
    onJumpToLine: (Int) -> Unit,
    onExplainAndFixWithAi: (Int?) -> Unit,
    onCopyOutput: (String) -> Unit
) {
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    val consoleStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.48f).sp,
        color = colors.onBackground
    )

    val copyableText = when (result) {
        is CompilerResult.WaitingForInput -> result.transcriptSoFar
        is CompilerResult.Success -> buildString {
            append(result.stdout)
            if (result.stderr.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append(result.stderr)
            }
        }
        is CompilerResult.CompileError -> result.rawStderr
        is CompilerResult.RuntimeError -> buildString {
            if (result.stdout.isNotBlank()) append(result.stdout)
            if (result.stderr.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append(result.stderr)
            }
        }
        is CompilerResult.NetworkError -> "${result.title}: ${result.message}"
        is CompilerResult.ValidationError -> result.message
    }

    ConsoleStatusHeader(
        result = result,
        onCopyClick = if (copyableText.isNotBlank()) {
            { onCopyOutput(copyableText) }
        } else null
    )

    HorizontalDivider(thickness = 1.dp, color = colors.outline)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(verticalScroll)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (result) {
            is CompilerResult.WaitingForInput -> {
                TerminalBlock(
                    label = "TERMINAL",
                    labelColor = colors.secondary,
                    horizontalScroll = horizontalScroll
                ) {
                    Text(text = result.transcriptSoFar, style = consoleStyle)
                }
            }

            is CompilerResult.Success -> {
                if (result.compileWarnings.isNotEmpty()) {
                    DiagnosticsSection(
                        diagnostics = result.compileWarnings,
                        isCloudAiEnabled = isCloudAiEnabled,
                        onJumpToLine = onJumpToLine,
                        onExplainAndFixWithAi = null
                    )
                }

                if (usedStdin.isNotBlank() && !wasInteractiveSession) {
                    TerminalBlock(
                        label = "INPUT (STDIN)",
                        labelColor = colors.secondary,
                        horizontalScroll = rememberScrollState()
                    ) {
                        SelectionContainer {
                            Text(
                                text = usedStdin.trimEnd(),
                                style = consoleStyle.copy(color = colors.secondary)
                            )
                        }
                    }
                }

                TerminalBlock(
                    label = if (wasInteractiveSession) "TERMINAL OUTPUT" else "OUTPUT (STDOUT)",
                    labelColor = ext.success,
                    horizontalScroll = horizontalScroll
                ) {
                    if (result.stdout.isEmpty()) {
                        Text(
                            text = stringResource(R.string.output_empty_stdout),
                            style = consoleStyle.copy(color = ext.textMuted)
                        )
                    } else {
                        SelectionContainer {
                            Text(
                                text = result.stdout,
                                style = consoleStyle,
                                modifier = Modifier.testTag("console_stdout_text")
                            )
                        }
                    }
                }

                if (result.stderr.isNotBlank()) {
                    TerminalBlock(
                        label = "STDERR",
                        labelColor = ext.warning,
                        horizontalScroll = rememberScrollState()
                    ) {
                        SelectionContainer {
                            Text(
                                text = result.stderr,
                                style = consoleStyle.copy(color = ext.warning)
                            )
                        }
                    }
                }
            }

            is CompilerResult.CompileError -> {
                val primaryErrLine = result.diagnostics
                    .firstOrNull { it.severity == DiagnosticSeverity.ERROR }?.line

                Button(
                    onClick = { onExplainAndFixWithAi(primaryErrLine) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("output_explain_fix_ai_button")
                ) {
                    Icon(
                        imageVector = if (isCloudAiEnabled) Icons.Rounded.AutoAwesome else Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isCloudAiEnabled) R.string.action_explain_fix_ai
                            else R.string.action_explain_fix_offline
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (result.diagnostics.isNotEmpty()) {
                    DiagnosticsSection(
                        diagnostics = result.diagnostics,
                        isCloudAiEnabled = isCloudAiEnabled,
                        onJumpToLine = onJumpToLine,
                        onExplainAndFixWithAi = onExplainAndFixWithAi
                    )
                }

                val compilerLabel = if (result.gccVersion == OfflineCInterpreter.ENGINE_LABEL) {
                    "OFFLINE C ENGINE OUTPUT"
                } else {
                    "GCC COMPILER OUTPUT"
                }

                TerminalBlock(
                    label = compilerLabel,
                    labelColor = ext.diagnosticError,
                    horizontalScroll = horizontalScroll
                ) {
                    SelectionContainer {
                        Text(
                            text = result.rawStderr,
                            style = consoleStyle.copy(color = ext.diagnosticError.copy(alpha = 0.95f)),
                            modifier = Modifier.testTag("console_compile_error_text")
                        )
                    }
                }
            }

            is CompilerResult.RuntimeError -> {
                if (!result.friendlyHint.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.diagnosticErrorContainer,
                        border = BorderStroke(1.dp, ext.diagnosticError.copy(alpha = 0.4f)),
                        tonalElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Error,
                                contentDescription = null,
                                tint = ext.diagnosticError,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = result.friendlyHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onErrorContainer
                            )
                        }
                    }
                }

                if (result.stdout.isNotBlank()) {
                    TerminalBlock(
                        label = "STDOUT (BEFORE EXIT)",
                        labelColor = colors.onSurfaceVariant,
                        horizontalScroll = horizontalScroll
                    ) {
                        SelectionContainer {
                            Text(text = result.stdout, style = consoleStyle)
                        }
                    }
                }

                if (result.stderr.isNotBlank()) {
                    TerminalBlock(
                        label = "RUNTIME STDERR",
                        labelColor = ext.diagnosticError,
                        horizontalScroll = rememberScrollState()
                    ) {
                        SelectionContainer {
                            Text(
                                text = result.stderr,
                                style = consoleStyle.copy(color = ext.diagnosticError)
                            )
                        }
                    }
                }
            }

            is CompilerResult.NetworkError -> {
                MessageNoticeCard(
                    icon = if (result.isTimeout) Icons.Rounded.Schedule else Icons.Rounded.WifiOff,
                    tint = ext.warning,
                    containerColor = ext.warningContainer,
                    title = result.title,
                    message = result.message
                )
            }

            is CompilerResult.ValidationError -> {
                MessageNoticeCard(
                    icon = Icons.Rounded.Warning,
                    tint = colors.primary,
                    containerColor = colors.primaryContainer,
                    title = "Cannot Run Empty File",
                    message = result.message
                )
            }
        }
    }
}

@Composable
private fun ConsoleStatusHeader(
    result: CompilerResult,
    onCopyClick: (() -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    val (statusLabel, accentColor, bgColor, icon, metaText) = when (result) {
        is CompilerResult.WaitingForInput -> StatusMeta(
            label = "WAITING FOR INPUT",
            accent = colors.onPrimaryContainer,
            bg = colors.primaryContainer,
            icon = Icons.Rounded.KeyboardReturn,
            meta = "${result.gccVersion} • ${result.executionTimeMs} ms"
        )
        is CompilerResult.Success -> StatusMeta(
            label = "SUCCESS • Exit ${result.exitCode}",
            accent = ext.success,
            bg = ext.successContainer,
            icon = Icons.Rounded.CheckCircle,
            meta = "${result.gccVersion} • ${result.executionTimeMs} ms"
        )
        is CompilerResult.CompileError -> StatusMeta(
            label = "COMPILE ERROR",
            accent = ext.diagnosticError,
            bg = ext.diagnosticErrorContainer,
            icon = Icons.Rounded.Error,
            meta = "${result.gccVersion} • ${result.executionTimeMs} ms"
        )
        is CompilerResult.RuntimeError -> StatusMeta(
            label = result.signal ?: "EXIT CODE ${result.exitCode ?: -1}",
            accent = ext.diagnosticError,
            bg = ext.diagnosticErrorContainer,
            icon = Icons.Rounded.Error,
            meta = "${result.gccVersion} • ${result.executionTimeMs} ms"
        )
        is CompilerResult.NetworkError -> StatusMeta(
            label = if (result.isTimeout) "TIMED OUT" else "NETWORK ERROR",
            accent = ext.warning,
            bg = ext.warningContainer,
            icon = if (result.isTimeout) Icons.Rounded.Schedule else Icons.Rounded.WifiOff,
            meta = "Online Fallback"
        )
        is CompilerResult.ValidationError -> StatusMeta(
            label = "EMPTY CODE",
            accent = colors.onPrimaryContainer,
            bg = colors.primaryContainer,
            icon = Icons.Rounded.PlayArrow,
            meta = OfflineCInterpreter.ENGINE_LABEL
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = bgColor,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.testTag("console_status_badge")
                    )
                }
            }

            Text(
                text = metaText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.testTag("console_execution_time")
            )
        }

        if (onCopyClick != null) {
            IconButton(
                onClick = onCopyClick,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("copy_output_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.action_copy_output),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(
    diagnostics: List<CompilerDiagnostic>,
    isCloudAiEnabled: Boolean,
    onJumpToLine: (Int) -> Unit,
    onExplainAndFixWithAi: ((Int?) -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalCStudioColors.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.output_diagnostics_title),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.output_tap_to_jump),
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted
            )
        }

        diagnostics.forEach { diag ->
            val isError = diag.severity == DiagnosticSeverity.ERROR
            val tint = if (isError) ext.diagnosticError else ext.warning
            val bg = if (isError) ext.diagnosticErrorContainer else ext.warningContainer

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onJumpToLine(diag.line) }
                    .testTag("diagnostic_line_${diag.line}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = bg,
                        tonalElevation = 0.dp
                    ) {
                        Text(
                            text = if (diag.column != null) "Ln ${diag.line}:${diag.column}" else "Ln ${diag.line}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tint,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = diag.message,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.5.sp
                        ),
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (isError && onExplainAndFixWithAi != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.primaryContainer,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onExplainAndFixWithAi(diag.line) }
                                .testTag("diagnostic_ai_fix_${diag.line}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isCloudAiEnabled) Icons.Rounded.AutoAwesome else Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Fix",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = colors.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalBlock(
    label: String,
    labelColor: Color,
    horizontalScroll: androidx.compose.foundation.ScrollState,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = labelColor,
                    letterSpacing = 0.8.sp
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(horizontalScroll)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun MessageNoticeCard(
    icon: ImageVector,
    tint: Color,
    containerColor: Color,
    title: String,
    message: String
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface.copy(alpha = 0.9f)
                )
            }
        }
    }
}

private data class StatusMeta(
    val label: String,
    val accent: Color,
    val bg: Color,
    val icon: ImageVector,
    val meta: String
)
