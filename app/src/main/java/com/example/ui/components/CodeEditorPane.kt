package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.CEditorHelper
import com.example.editor.CSyntaxVisualTransformation
import com.example.ui.theme.ActiveLineHighlight
import com.example.ui.theme.EditorSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedChrome
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.GutterSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun CodeEditorPane(
    fileName: String,
    codeFieldValue: TextFieldValue,
    fontSizeSp: Float,
    errorLines: Set<Int>,
    warningLines: Set<Int>,
    onCodeChange: (TextFieldValue) -> Unit,
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    val lineCount by remember(codeFieldValue.text) {
        derivedStateOf {
            maxOf(1, codeFieldValue.text.count { it == '\n' } + 1)
        }
    }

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
            letterSpacing = 0.sp
        )
    }

    val syntaxTransformation = remember(codeFieldValue.selection.start) {
        CSyntaxVisualTransformation(cursorOffset = codeFieldValue.selection.start)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EditorSurface)
    ) {
        // Editor Sub-Bar: Active file pill, Ln/Col indicator, and Font Size (+/-) adjuster
        EditorStatusBar(
            fileName = fileName,
            activeLine = activeLine,
            activeCol = activeCol,
            fontSizeSp = fontSizeSp,
            errorCount = errorLines.size,
            onDecreaseFontSize = onDecreaseFontSize,
            onIncreaseFontSize = onIncreaseFontSize
        )

        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)

        // Synchronized Vertical Scroll Container (Line Gutter + Horizontal-Scrollable Code Field)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(verticalScroll)
                .background(EditorSurface)
        ) {
            // Line Number Gutter
            val gutterMinWidth = if (lineCount >= 100) 48.dp else 40.dp
            Column(
                modifier = Modifier
                    .widthIn(min = gutterMinWidth)
                    .background(GutterSurface)
                    .padding(top = 12.dp, bottom = 120.dp, start = 4.dp, end = 8.dp),
                horizontalAlignment = Alignment.End
            ) {
                for (line in 1..lineCount) {
                    val isActive = line == activeLine
                    val isError = line in errorLines
                    val isWarning = line in warningLines

                    val bgColor = when {
                        isError -> ErrorCrimsonBg
                        isActive -> ActiveLineHighlight
                        else -> GutterSurface
                    }
                    val numColor = when {
                        isError -> ErrorCrimson
                        isWarning -> WarningAmber
                        isActive -> ElectricCyan
                        else -> TextMuted
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(bgColor)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (isError || isWarning) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (isError) ErrorCrimson else WarningAmber)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = line.toString(),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (fontSizeSp * 0.88f).sp,
                                lineHeight = lineHeightSp,
                                fontWeight = if (isActive || isError) FontWeight.SemiBold else FontWeight.Normal,
                                color = numColor,
                                textAlign = TextAlign.End
                            )
                        )
                    }
                }
            }

            VerticalDivider(
                thickness = 1.dp,
                color = HairlineBorder.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxHeight()
            )

            // Code Text Area (Horizontal scroll preserves exact 1:1 line-number alignment)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScroll)
                    .padding(start = 12.dp, end = 32.dp, top = 12.dp, bottom = 120.dp)
            ) {
                BasicTextField(
                    value = codeFieldValue,
                    onValueChange = onCodeChange,
                    modifier = Modifier
                        .widthIn(min = 320.dp)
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
    }
}

@Composable
private fun EditorStatusBar(
    fileName: String,
    activeLine: Int,
    activeCol: Int,
    fontSizeSp: Float,
    errorCount: Int,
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
        // Left: File tab badge + Line/Col readout
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ElectricCyan.copy(alpha = 0.12f)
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
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        )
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
                    color = ErrorCrimsonBg
                ) {
                    Text(
                        text = "$errorCount err",
                        style = MaterialTheme.typography.labelSmall.copy(color = ErrorCrimson),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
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
