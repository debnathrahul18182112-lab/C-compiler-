package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.editor.CEditorHelper
import com.example.editor.QuickSymbolItem
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedChrome
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.TextPrimary

@Composable
fun QuickSymbolToolbar(
    onSymbolClick: (QuickSymbolItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ElevatedChrome)
            .testTag("quick_symbol_toolbar")
    ) {
        HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CEditorHelper.quickSymbols.forEach { symbol ->
                val isSpecialKey = symbol.id == "tab" || symbol.id == "newline_escape"
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSpecialKey) ElectricCyan.copy(alpha = 0.14f) else SurfaceContainerHigh,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSpecialKey) ElectricCyan.copy(alpha = 0.35f) else HairlineBorder
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .widthIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics { contentDescription = symbol.contentDescription }
                        .testTag("quick_symbol_${symbol.id}")
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSymbolClick(symbol)
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = symbol.label,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSpecialKey) ElectricCyan else TextPrimary
                            )
                        )
                    }
                }
            }
        }
    }
}
