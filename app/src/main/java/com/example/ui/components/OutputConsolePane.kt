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
import com.example.ui.ExecutionUiState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedChrome
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.RunEmerald
import com.example.ui.theme.RunEmeraldDark
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun OutputConsolePane(
    executionState: ExecutionUiState,
    codeUsesInput: Boolean,
    fontSizeSp: Float,
    onJumpToLine: (Int) -> Unit,
    onExplainAndFixWithAi: (Int?) -> Unit,
    onCopyOutput: (String) -> Unit,
    onSubmitTerminalInput: (String) -> Unit,
    onRestartProgram: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalSurface)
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
                    fontSizeSp = fontSizeSp,
                    onJumpToLine = onJumpToLine,
                    onExplainAndFixWithAi = onExplainAndFixWithAi,
                    onCopyOutput = onCopyOutput
                )
            }
        }

        // Quick re-run bar after a program completes if it accepts stdin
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

        // Persistent Output Console Developer Attribution Bar
        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ElevatedChrome)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("output_developer_credit"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = stringResource(R.string.developed_by_credit),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = TextSecondary,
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

    val terminalStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.5f).sp,
        color = TextPrimary
    )

    // Auto-scroll to latest line whenever transcript updates
    LaunchedEffect(session.transcript, session.isExecutingTurn) {
        verticalScroll.animateScrollTo(verticalScroll.maxValue)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Live Terminal Status Header
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ElevatedChrome)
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
                color = ElectricCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (session.isExecutingTurn) {
                        CircularProgressIndicator(
                            color = ElectricCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardReturn,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (session.isExecutingTurn) "EXECUTING…" else "WAITING FOR INPUT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.testTag("live_terminal_status")
                    )
                }
            }

            Text(
                text = session.gccVersion,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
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
                        tint = TextSecondary,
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
                    tint = if (session.isExecutingTurn) TextMuted else TextPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }

    HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

    // Scrollable Live Terminal Output Area
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .background(Color(0xFF0A0D12))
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
                    color = ElectricCyan,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Processing input…",
                    style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                )
            }
        }
    }

        // Live Input Box pinned right at the bottom of the Output Terminal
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

    HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF141821))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF0A0D12),
            border = BorderStroke(
                width = 1.dp,
                color = if (enabled) ElectricCyan.copy(alpha = 0.55f) else HairlineBorder
            ),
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
                        color = RunEmerald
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
                        color = ElectricCyan
                    ),
                    cursorBrush = SolidColor(ElectricCyan),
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
                                    color = TextMuted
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
            color = if (enabled) RunEmerald else RunEmerald.copy(alpha = 0.35f),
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
                    tint = RunEmeraldDark,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun IdleOutputView() {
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
                    .background(ElevatedChrome),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.output_idle_title),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.output_idle_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun RunningOutputView() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
            .testTag("output_running_indicator"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = ElectricCyan,
                trackColor = HairlineBorder,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.output_running_title),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.output_running_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun CompletedOutputView(
    result: CompilerResult,
    usedStdin: String,
    wasInteractiveSession: Boolean,
    fontSizeSp: Float,
    onJumpToLine: (Int) -> Unit,
    onExplainAndFixWithAi: (Int?) -> Unit,
    onCopyOutput: (String) -> Unit
) {
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val consoleStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.48f).sp,
        color = TextPrimary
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

    HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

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
                    labelColor = ElectricCyan,
                    horizontalScroll = horizontalScroll
                ) {
                    Text(text = result.transcriptSoFar, style = consoleStyle)
                }
            }

            is CompilerResult.Success -> {
                if (result.compileWarnings.isNotEmpty()) {
                    DiagnosticsSection(
                        diagnostics = result.compileWarnings,
                        onJumpToLine = onJumpToLine,
                        onExplainAndFixWithAi = null
                    )
                }

                if (usedStdin.isNotBlank() && !wasInteractiveSession) {
                    TerminalBlock(
                        label = "INPUT (STDIN)",
                        labelColor = TealAccent,
                        horizontalScroll = rememberScrollState()
                    ) {
                        SelectionContainer {
                            Text(
                                text = usedStdin.trimEnd(),
                                style = consoleStyle.copy(color = ElectricCyan)
                            )
                        }
                    }
                }

                TerminalBlock(
                    label = if (wasInteractiveSession) "TERMINAL OUTPUT" else "OUTPUT (STDOUT)",
                    labelColor = RunEmerald,
                    horizontalScroll = horizontalScroll
                ) {
                    if (result.stdout.isEmpty()) {
                        Text(
                            text = stringResource(R.string.output_empty_stdout),
                            style = consoleStyle.copy(color = TextMuted)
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
                        labelColor = WarningAmber,
                        horizontalScroll = rememberScrollState()
                    ) {
                        SelectionContainer {
                            Text(
                                text = result.stderr,
                                style = consoleStyle.copy(color = WarningAmber)
                            )
                        }
                    }
                }
            }

            is CompilerResult.CompileError -> {
                val primaryErrLine = result.diagnostics
                    .firstOrNull { it.severity == DiagnosticSeverity.ERROR }?.line

                // Prominent "Explain & Fix with AI" Action Card
                Button(
                    onClick = { onExplainAndFixWithAi(primaryErrLine) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBase
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("output_explain_fix_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_explain_fix_ai),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (result.diagnostics.isNotEmpty()) {
                    DiagnosticsSection(
                        diagnostics = result.diagnostics,
                        onJumpToLine = onJumpToLine,
                        onExplainAndFixWithAi = onExplainAndFixWithAi
                    )
                }

                TerminalBlock(
                    label = "GCC COMPILER OUTPUT",
                    labelColor = ErrorCrimson,
                    horizontalScroll = horizontalScroll
                ) {
                    SelectionContainer {
                        Text(
                            text = result.rawStderr,
                            style = consoleStyle.copy(color = ErrorCrimson.copy(alpha = 0.95f)),
                            modifier = Modifier.testTag("console_compile_error_text")
                        )
                    }
                }
            }

            is CompilerResult.RuntimeError -> {
                if (!result.friendlyHint.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ErrorCrimsonBg,
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.4f))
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
                                tint = ErrorCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = result.friendlyHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFFECACA)
                            )
                        }
                    }
                }

                if (result.stdout.isNotBlank()) {
                    TerminalBlock(
                        label = "STDOUT (BEFORE EXIT)",
                        labelColor = TextSecondary,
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
                        labelColor = ErrorCrimson,
                        horizontalScroll = rememberScrollState()
                    ) {
                        SelectionContainer {
                            Text(
                                text = result.stderr,
                                style = consoleStyle.copy(color = ErrorCrimson)
                            )
                        }
                    }
                }
            }

            is CompilerResult.NetworkError -> {
                MessageNoticeCard(
                    icon = if (result.isTimeout) Icons.Rounded.Schedule else Icons.Rounded.WifiOff,
                    tint = WarningAmber,
                    containerColor = WarningAmberBg,
                    title = result.title,
                    message = result.message
                )
            }

            is CompilerResult.ValidationError -> {
                MessageNoticeCard(
                    icon = Icons.Rounded.Warning,
                    tint = ElectricCyan,
                    containerColor = ElectricCyan.copy(alpha = 0.12f),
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
    val (statusLabel, accentColor, bgColor, icon, metaText) = when (result) {
        is CompilerResult.WaitingForInput -> StatusMeta(
            label = "WAITING FOR INPUT",
            accent = ElectricCyan,
            bg = ElectricCyan.copy(alpha = 0.14f),
            icon = Icons.Rounded.KeyboardReturn,
            meta = "${result.executionTimeMs} ms • ${result.gccVersion}"
        )
        is CompilerResult.Success -> StatusMeta(
            label = "SUCCESS • Exit ${result.exitCode}",
            accent = RunEmerald,
            bg = RunEmeraldDark,
            icon = Icons.Rounded.CheckCircle,
            meta = "${result.executionTimeMs} ms • ${result.gccVersion}"
        )
        is CompilerResult.CompileError -> StatusMeta(
            label = "COMPILE ERROR",
            accent = ErrorCrimson,
            bg = ErrorCrimsonBg,
            icon = Icons.Rounded.Error,
            meta = "${result.executionTimeMs} ms • ${result.gccVersion}"
        )
        is CompilerResult.RuntimeError -> StatusMeta(
            label = result.signal ?: "EXIT CODE ${result.exitCode ?: -1}",
            accent = ErrorCrimson,
            bg = ErrorCrimsonBg,
            icon = Icons.Rounded.Error,
            meta = "${result.executionTimeMs} ms • ${result.gccVersion}"
        )
        is CompilerResult.NetworkError -> StatusMeta(
            label = if (result.isTimeout) "TIMED OUT" else "NETWORK ERROR",
            accent = WarningAmber,
            bg = WarningAmberBg,
            icon = if (result.isTimeout) Icons.Rounded.Schedule else Icons.Rounded.WifiOff,
            meta = "GCC Cloud Engine"
        )
        is CompilerResult.ValidationError -> StatusMeta(
            label = "EMPTY CODE",
            accent = ElectricCyan,
            bg = ElectricCyan.copy(alpha = 0.14f),
            icon = Icons.Rounded.PlayArrow,
            meta = "Write C code first"
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ElevatedChrome)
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
                color = bgColor,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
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
                color = TextSecondary,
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
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(
    diagnostics: List<CompilerDiagnostic>,
    onJumpToLine: (Int) -> Unit,
    onExplainAndFixWithAi: ((Int?) -> Unit)?
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.output_diagnostics_title),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextSecondary
            )
            Text(
                text = stringResource(R.string.output_tap_to_jump),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }

        diagnostics.forEach { diag ->
            val isError = diag.severity == DiagnosticSeverity.ERROR
            val tint = if (isError) ErrorCrimson else WarningAmber
            val bg = if (isError) ErrorCrimsonBg else WarningAmberBg

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ElevatedChrome,
                border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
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
                        color = bg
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
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (isError && onExplainAndFixWithAi != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ElectricCyan.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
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
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Fix",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = ElectricCyan,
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
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0A0D12),
        border = BorderStroke(1.dp, HairlineBorder),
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
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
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
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary.copy(alpha = 0.9f)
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
