package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.CompilerDiagnostic
import com.example.editor.AutocompleteSuggestion
import com.example.editor.CEditorHelper
import com.example.editor.CSyntaxVisualTransformation
import com.example.editor.SuggestionKind
import com.example.ui.theme.ActiveLineHighlight
import com.example.ui.theme.CSyntaxColors
import com.example.ui.theme.EditorSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedChrome
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.GutterSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.RunEmerald
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import kotlin.math.roundToInt

@Composable
fun CodeEditorPane(
    fileName: String,
    isAutoSavedWorkspace: Boolean = false,
    codeFieldValue: TextFieldValue,
    fontSizeSp: Float,
    errorLines: Set<Int>,
    warningLines: Set<Int>,
    errorDiagnostics: Map<Int, CompilerDiagnostic>,
    autocompleteSuggestions: List<AutocompleteSuggestion>,
    isAiCompleting: Boolean,
    onCodeChange: (TextFieldValue) -> Unit,
    onSelectSuggestion: (AutocompleteSuggestion) -> Unit,
    onDismissAutocomplete: () -> Unit,
    onExplainAndFixError: (Int?) -> Unit,
    onRenameFileClick: () -> Unit = {},
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val density = LocalDensity.current

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val lineStartOffsets by remember(codeFieldValue.text) {
        derivedStateOf {
            val text = codeFieldValue.text
            buildList {
                add(0)
                for (i in text.indices) {
                    if (text[i] == '\n') {
                        add(i + 1)
                    }
                }
            }
        }
    }
    val lineCount = lineStartOffsets.size

    val cursorPosition by remember(codeFieldValue.text, codeFieldValue.selection.start) {
        derivedStateOf {
            CEditorHelper.computeLineAndColumn(
                codeFieldValue.text,
                codeFieldValue.selection.start
            )
        }
    }
    val activeLine = cursorPosition.first
    val activeCol = cursorPosition.second

    val lineHeightSp = (fontSizeSp * 1.52f).sp
    val codeTextStyle = remember(fontSizeSp) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = fontSizeSp.sp,
            lineHeight = lineHeightSp,
            color = TextPrimary,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None
            )
        )
    }

    val syntaxTransformation = remember(codeFieldValue.selection.start) {
        CSyntaxVisualTransformation(cursorOffset = codeFieldValue.selection.start)
    }

    val gutterMinWidth = if (lineCount >= 100) 56.dp else 48.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EditorSurface)
    ) {
        // Editor Sub-Bar: Active file pill (tap to rename), Ln/Col indicator, Error count, and Font Size (+/-) adjuster
        EditorStatusBar(
            fileName = fileName,
            isAutoSavedWorkspace = isAutoSavedWorkspace,
            activeLine = activeLine,
            activeCol = activeCol,
            fontSizeSp = fontSizeSp,
            errorCount = errorLines.size,
            isAiCompleting = isAiCompleting,
            onRenameFileClick = onRenameFileClick,
            onErrorBadgeClick = { onExplainAndFixError(errorLines.minOrNull()) },
            onDecreaseFontSize = onDecreaseFontSize,
            onIncreaseFontSize = onIncreaseFontSize
        )

        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

        // Inline GCC Error Banner with 1-tap "Explain & Fix with AI" action
        if (errorLines.isNotEmpty()) {
            val focusLine = if (activeLine in errorLines) activeLine else errorLines.minOrNull()
            val primaryDiag = focusLine?.let { errorDiagnostics[it] }
            EditorErrorFixBanner(
                lineNumber = focusLine ?: 1,
                errorMessage = primaryDiag?.message ?: "GCC compilation error detected",
                totalErrors = errorLines.size,
                onFixClick = { onExplainAndFixError(focusLine) }
            )
            HorizontalDivider(thickness = 1.dp, color = ErrorCrimson.copy(alpha = 0.35f))
        }

        // Main Editor Viewport + Floating Cursor-Anchored Autocomplete Popup Overlay
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(EditorSurface)
        ) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }
            val viewportHeightPx = with(density) { maxHeight.toPx() }
            val gutterWidthPx = with(density) { gutterMinWidth.toPx() + 13.dp.toPx() }
            val topPaddingPx = with(density) { 12.dp.toPx() }

            // Synchronized Vertical Scroll Container (Line Gutter + Horizontal-Scrollable Code Field)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
                    .background(EditorSurface)
            ) {
                // Line Number Gutter locked pixel-for-pixel to BasicTextField's TextLayoutResult
                val fallbackLineHeightPx = with(density) { lineHeightSp.toPx() }
                val layout = textLayoutResult
                val layoutTextLen = layout?.layoutInput?.text?.length ?: 0
                val gutterContentHeightDp = with(density) {
                    val measuredHeightPx = layout?.size?.height?.toFloat() ?: 0f
                    val minLinesHeightPx = lineCount * fallbackLineHeightPx
                    maxOf(measuredHeightPx, minLinesHeightPx).toDp()
                }

                Box(
                    modifier = Modifier
                        .width(gutterMinWidth + 10.dp)
                        .background(GutterSurface)
                        .padding(top = 12.dp, bottom = 140.dp, start = 4.dp, end = 6.dp)
                        .height(gutterContentHeightDp)
                ) {
                    for (line in 1..lineCount) {
                        val lineIdx = line - 1
                        val startOffset = lineStartOffsets[lineIdx]
                        val (topPx, bottomPx) = if (layout != null && layout.lineCount > 0) {
                            if (startOffset <= layoutTextLen) {
                                val visualLine = layout.getLineForOffset(startOffset)
                                    .coerceIn(0, layout.lineCount - 1)
                                layout.getLineTop(visualLine) to layout.getLineBottom(visualLine)
                            } else {
                                val lastIdx = layout.lineCount - 1
                                val lastBottom = layout.getLineBottom(lastIdx)
                                val lastHeight = (lastBottom - layout.getLineTop(lastIdx))
                                    .coerceAtLeast(fallbackLineHeightPx)
                                val extraLines = (lineIdx - lastIdx).coerceAtLeast(1)
                                val top = lastBottom + (extraLines - 1) * lastHeight
                                top to (top + lastHeight)
                            }
                        } else {
                            val top = lineIdx * fallbackLineHeightPx
                            top to (top + fallbackLineHeightPx)
                        }
                        val rowHeightDp = with(density) {
                            (bottomPx - topPx).coerceAtLeast(fallbackLineHeightPx * 0.8f).toDp()
                        }

                        val isActive = line == activeLine
                        val isError = line in errorLines
                        val isWarning = line in warningLines

                        val bgColor = when {
                            isError -> ErrorCrimsonBg
                            isActive -> ActiveLineHighlight
                            else -> Color.Transparent
                        }
                        val numColor = when {
                            isError -> ErrorCrimson
                            isWarning -> WarningAmber
                            isActive -> ElectricCyan
                            else -> TextMuted
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset { IntOffset(0, topPx.roundToInt()) }
                                .height(rowHeightDp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(bgColor)
                                .then(
                                    if (isError) {
                                        Modifier
                                            .clickable { onExplainAndFixError(line) }
                                            .testTag("editor_error_gutter_line_$line")
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (isError) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(CircleShape)
                                        .background(ErrorCrimson),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "!",
                                        style = TextStyle(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = ObsidianBase,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.width(3.dp))
                            } else if (isWarning) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(WarningAmber)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            Text(
                                text = line.toString(),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = fontSizeSp.sp,
                                    fontWeight = if (isActive || isError) FontWeight.SemiBold else FontWeight.Normal,
                                    color = numColor,
                                    textAlign = TextAlign.End,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                VerticalDivider(
                    thickness = 1.dp,
                    color = HairlineBorder.copy(alpha = 0.7f),
                    modifier = Modifier.height(gutterContentHeightDp + 152.dp)
                )

                // Code Text Area with Line-by-Line Error Row Highlights & Red Wavy Underlines
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll)
                        .padding(start = 12.dp, end = 36.dp, top = 12.dp, bottom = 140.dp)
                ) {
                    val waveAmpPx = with(density) { 1.6.dp.toPx() }
                    val waveStepPx = with(density) { 4.dp.toPx() }
                    val waveStrokePx = with(density) { 1.5.dp.toPx() }

                    BasicTextField(
                        value = codeFieldValue,
                        onValueChange = onCodeChange,
                        onTextLayout = { layoutResult -> textLayoutResult = layoutResult },
                        modifier = Modifier
                            .widthIn(min = 320.dp)
                            .drawBehind {
                                val drawLayout = textLayoutResult ?: return@drawBehind
                                val totalLayoutLines = drawLayout.lineCount
                                val drawTextLen = drawLayout.layoutInput.text.length

                                fun visualLineForLogical(logicalLine: Int): Int? {
                                    val idx = logicalLine - 1
                                    if (idx !in lineStartOffsets.indices) return null
                                    val offset = lineStartOffsets[idx]
                                    if (offset > drawTextLen) return null
                                    val vLine = drawLayout.getLineForOffset(offset)
                                    return if (vLine in 0 until totalLayoutLines) vLine else null
                                }

                                // Subtle active line highlight
                                val activeVisualLine = visualLineForLogical(activeLine)
                                if (activeVisualLine != null && activeLine !in errorLines) {
                                    val top = drawLayout.getLineTop(activeVisualLine)
                                    val bottom = drawLayout.getLineBottom(activeVisualLine)
                                    drawRect(
                                        color = ActiveLineHighlight.copy(alpha = 0.45f),
                                        topLeft = Offset(x = -12f, y = top),
                                        size = Size(width = size.width + 48f, height = bottom - top)
                                    )
                                }

                                // Highlight every GCC error line with subtle red row tint + wavy red underline
                                for (errLine in errorLines) {
                                    val idx = visualLineForLogical(errLine) ?: continue

                                    val top = drawLayout.getLineTop(idx)
                                    val bottom = drawLayout.getLineBottom(idx)
                                    val left = drawLayout.getLineLeft(idx)
                                    val right = drawLayout.getLineRight(idx).coerceAtLeast(left + 40f)

                                    // Row highlight
                                    drawRect(
                                        color = ErrorCrimson.copy(alpha = 0.14f),
                                        topLeft = Offset(x = -12f, y = top),
                                        size = Size(width = size.width + 48f, height = bottom - top)
                                    )

                                    // Left accent bar
                                    drawRect(
                                        color = ErrorCrimson,
                                        topLeft = Offset(x = -12f, y = top + 2f),
                                        size = Size(width = 3f, height = (bottom - top - 4f).coerceAtLeast(4f))
                                    )

                                    // Red wavy underline beneath the buggy code line
                                    val yBase = bottom - waveAmpPx - 1f
                                    val wavePath = Path().apply {
                                        moveTo(left, yBase)
                                        var x = left
                                        var up = true
                                        while (x < right) {
                                            val nextX = (x + waveStepPx).coerceAtMost(right)
                                            val peakY = if (up) yBase - waveAmpPx else yBase + waveAmpPx
                                            lineTo((x + nextX) / 2f, peakY)
                                            lineTo(nextX, yBase)
                                            x = nextX
                                            up = !up
                                        }
                                    }
                                    drawPath(
                                        path = wavePath,
                                        color = ErrorCrimson,
                                        style = Stroke(width = waveStrokePx)
                                    )
                                }
                            }
                            .testTag("c_code_editor_input"),
                        textStyle = codeTextStyle,
                        cursorBrush = SolidColor(ElectricCyan),
                        visualTransformation = syntaxTransformation,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii
                        ),
                        decorationBox = { innerTextField ->
                            if (codeFieldValue.text.isEmpty()) {
                                Text(
                                    text = "// Start writing your C program here...\n#include <stdio.h>",
                                    style = codeTextStyle.copy(color = TextMuted.copy(alpha = 0.65f))
                                )
                            }
                            innerTextField()
                        }
                    )
                }
            }

            // IDE-Style Floating Autocomplete Popup anchored directly below the active cursor/line
            if (autocompleteSuggestions.isNotEmpty()) {
                val popupWidthDp = 292.dp
                val popupWidthPx = with(density) { popupWidthDp.toPx() }
                val estimatedPopupHeightPx = with(density) {
                    (autocompleteSuggestions.size.coerceAtMost(5) * 44 + 34).dp.toPx()
                }
                val marginPx = with(density) { 8.dp.toPx() }

                val cursorRect = remember(
                    textLayoutResult,
                    codeFieldValue.selection.start,
                    codeFieldValue.text.length
                ) {
                    textLayoutResult?.let { layout ->
                        val safeOffset = codeFieldValue.selection.start.coerceIn(0, codeFieldValue.text.length)
                        runCatching { layout.getCursorRect(safeOffset) }.getOrNull()
                    }
                }

                val rawAnchorX = if (cursorRect != null) {
                    gutterWidthPx + cursorRect.left - horizontalScroll.value
                } else {
                    gutterWidthPx + marginPx
                }
                val rawBelowY = if (cursorRect != null) {
                    topPaddingPx + cursorRect.bottom - verticalScroll.value + marginPx / 2f
                } else {
                    topPaddingPx + with(density) { (activeLine * fontSizeSp * 1.52f).dp.toPx() } - verticalScroll.value
                }
                val rawAboveY = if (cursorRect != null) {
                    topPaddingPx + cursorRect.top - verticalScroll.value - estimatedPopupHeightPx - marginPx / 2f
                } else {
                    marginPx
                }

                // Place right below cursor line; flip above if not enough room below
                val fitsBelow = rawBelowY + estimatedPopupHeightPx <= viewportHeightPx - marginPx
                val finalY = if (fitsBelow) {
                    rawBelowY.coerceIn(marginPx, (viewportHeightPx - estimatedPopupHeightPx - marginPx).coerceAtLeast(marginPx))
                } else if (rawAboveY >= marginPx) {
                    rawAboveY
                } else {
                    (viewportHeightPx - estimatedPopupHeightPx - marginPx).coerceAtLeast(marginPx)
                }

                val maxX = (viewportWidthPx - popupWidthPx - marginPx).coerceAtLeast(marginPx)
                val finalX = rawAnchorX.coerceIn(marginPx, maxX)

                AutocompletePopupCard(
                    suggestions = autocompleteSuggestions,
                    isAiCompleting = isAiCompleting,
                    onSelectSuggestion = onSelectSuggestion,
                    onDismiss = onDismissAutocomplete,
                    modifier = Modifier
                        .offset { IntOffset(finalX.roundToInt(), finalY.roundToInt()) }
                        .width(popupWidthDp)
                        .zIndex(10f)
                )
            }
        }
    }
}

@Composable
private fun EditorErrorFixBanner(
    lineNumber: Int,
    errorMessage: String,
    totalErrors: Int,
    onFixClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ErrorCrimsonBg)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag("editor_error_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Error,
            contentDescription = null,
            tint = ErrorCrimson,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (totalErrors > 1) "Line $lineNumber (+${totalErrors - 1} more)" else "Line $lineNumber error",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = ErrorCrimson,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp
                ),
                color = Color(0xFFFECACA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = ElectricCyan,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onFixClick)
                .testTag("editor_explain_fix_ai_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = ObsidianBase,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Fix with AI",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = ObsidianBase,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun AutocompletePopupCard(
    suggestions: List<AutocompleteSuggestion>,
    isAiCompleting: Boolean,
    onSelectSuggestion: (AutocompleteSuggestion) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1A1F2B),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        shadowElevation = 12.dp,
        modifier = modifier.testTag("autocomplete_popup")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Popup Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElevatedChrome)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Suggestions",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp
                        )
                    )
                    if (isAiCompleting) {
                        CircularProgressIndicator(
                            color = ElectricCyan,
                            strokeWidth = 1.5.dp,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "AI…",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = ElectricCyan,
                                fontSize = 10.sp
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .testTag("dismiss_autocomplete_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_dismiss_autocomplete),
                        tint = TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

            // Scrollable Suggestion Rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                suggestions.forEachIndexed { idx, suggestion ->
                    val badgeColor = when (suggestion.kind) {
                        SuggestionKind.AI -> ElectricCyan
                        SuggestionKind.SNIPPET -> TealAccent
                        SuggestionKind.FUNCTION -> CSyntaxColors.FunctionCall
                        SuggestionKind.VARIABLE -> RunEmerald
                        SuggestionKind.PREPROCESSOR -> CSyntaxColors.Preprocessor
                        SuggestionKind.KEYWORD -> CSyntaxColors.Keyword
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (suggestion.kind == SuggestionKind.AI) {
                                    ElectricCyan.copy(alpha = 0.09f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable { onSelectSuggestion(suggestion) }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                            .testTag("autocomplete_item_${suggestion.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = badgeColor.copy(alpha = 0.16f),
                            border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (suggestion.kind == SuggestionKind.AI) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                }
                                Text(
                                    text = suggestion.kind.badge,
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor
                                    )
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = suggestion.label,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (suggestion.kind == SuggestionKind.AI) ElectricCyan else TextPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = suggestion.detail,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 10.5.sp,
                                    color = TextMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (idx < suggestions.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = HairlineBorder.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorStatusBar(
    fileName: String,
    isAutoSavedWorkspace: Boolean,
    activeLine: Int,
    activeCol: Int,
    fontSizeSp: Float,
    errorCount: Int,
    isAiCompleting: Boolean,
    onRenameFileClick: () -> Unit,
    onErrorBadgeClick: () -> Unit,
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ElevatedChrome)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: File tab badge (tappable to custom-rename) + Line/Col readout + clickable error chip
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ElectricCyan.copy(alpha = 0.12f),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onRenameFileClick)
                    .testTag("editor_file_name_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = fileName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.widthIn(max = 124.dp)
                    )
                    if (isAutoSavedWorkspace) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(RunEmerald)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.cd_rename_file),
                        tint = ElectricCyan.copy(alpha = 0.8f),
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            Text(
                text = "Ln $activeLine, Col $activeCol",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.testTag("editor_cursor_position")
            )

            if (errorCount > 0) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ErrorCrimsonBg,
                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onErrorBadgeClick)
                        .testTag("editor_status_error_badge")
                ) {
                    Text(
                        text = "$errorCount err",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = ErrorCrimson,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else if (isAiCompleting) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SurfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = ElectricCyan,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }
        }

        // Right: Compact Font Size (- / 14sp / +) Controls
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onDecreaseFontSize,
                enabled = fontSizeSp > 10f,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("font_size_decrease_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.cd_font_decrease),
                    tint = if (fontSizeSp > 10f) TextPrimary else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = "${fontSizeSp.toInt()}sp",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .testTag("font_size_indicator")
            )

            IconButton(
                onClick = onIncreaseFontSize,
                enabled = fontSizeSp < 24f,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("font_size_increase_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_font_increase),
                    tint = if (fontSizeSp < 24f) TextPrimary else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
