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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.RunEmerald
import com.example.ui.theme.RunEmeraldDark
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun OutputConsolePane(
    executionState: ExecutionUiState,
    fontSizeSp: Float,
    onJumpToLine: (Int) -> Unit,
    onCopyOutput: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalSurface)
            .testTag("output_console_pane")
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (executionState) {
                ExecutionUiState.Idle -> IdleOutputView()
                ExecutionUiState.Running -> RunningOutputView()
                is ExecutionUiState.Completed -> CompletedOutputView(
                    result = executionState.result,
                    fontSizeSp = fontSizeSp,
                    onJumpToLine = onJumpToLine,
                    onCopyOutput = onCopyOutput
                )
            }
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
    fontSizeSp: Float,
    onJumpToLine: (Int) -> Unit,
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

    // Status Header Strip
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
            is CompilerResult.Success -> {
                if (result.compileWarnings.isNotEmpty()) {
                    DiagnosticsSection(
                        diagnostics = result.compileWarnings,
                        onJumpToLine = onJumpToLine
                    )
                }

                TerminalBlock(
                    label = "STDOUT",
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
                if (result.diagnostics.isNotEmpty()) {
                    DiagnosticsSection(
                        diagnostics = result.diagnostics,
                        onJumpToLine = onJumpToLine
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
    onJumpToLine: (Int) -> Unit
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
                    verticalAlignment = Alignment.Top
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
