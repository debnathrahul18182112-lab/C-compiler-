package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.RunEmerald
import com.example.ui.theme.TealAccent
import kotlinx.coroutines.delay

@Composable
fun SplashOverlay(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(380, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 1.06f, animationSpec = tween(380, easing = FastOutSlowInEasing))
    ) {
        var stage1Logo by remember { mutableStateOf(false) }
        var stage2Title by remember { mutableStateOf(false) }
        var stage3Footer by remember { mutableStateOf(false) }
        val terminalCommand = "gcc main.c -o app && ./app"
        var typedChars by remember { mutableIntStateOf(0) }

        LaunchedEffect(Unit) {
            stage1Logo = true
            delay(180L)
            stage2Title = true
            delay(140L)
            stage3Footer = true
            for (i in 1..terminalCommand.length) {
                typedChars = i
                delay(36L)
            }
        }

        val infiniteTransition = rememberInfiniteTransition(label = "splash_ambient")
        val ringRotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ring_rotation"
        )
        val pulseFactor by infiniteTransition.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_factor"
        )
        val cursorAlpha by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cursor_blink"
        )

        val logoScale by animateFloatAsState(
            targetValue = if (stage1Logo) 1f else 0.62f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            ),
            label = "splash_logo_scale"
        )
        val logoAlpha by animateFloatAsState(
            targetValue = if (stage1Logo) 1f else 0f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            label = "splash_logo_alpha"
        )
        val titleAlpha by animateFloatAsState(
            targetValue = if (stage2Title) 1f else 0f,
            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            label = "splash_title_alpha"
        )
        val titleOffsetY by animateFloatAsState(
            targetValue = if (stage2Title) 0f else 22f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "splash_title_offset"
        )
        val footerAlpha by animateFloatAsState(
            targetValue = if (stage3Footer) 1f else 0f,
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            label = "splash_footer_alpha"
        )
        val footerOffsetY by animateFloatAsState(
            targetValue = if (stage3Footer) 0f else 28f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "splash_footer_offset"
        )
        val progressSweep by animateFloatAsState(
            targetValue = if (stage2Title) 1f else 0f,
            animationSpec = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
            label = "splash_progress"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBase)
                .drawBehind {
                    val center = Offset(size.width * 0.5f, size.height * 0.41f)
                    // Ambient pulsing nebula glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ElectricCyan.copy(alpha = 0.22f),
                                RunEmerald.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.62f * pulseFactor
                        ),
                        center = center,
                        radius = size.minDimension * 0.62f * pulseFactor
                    )
                    // Subtle concentric IDE radar rings
                    drawCircle(
                        color = ElectricCyan.copy(alpha = 0.08f),
                        radius = size.minDimension * 0.28f * pulseFactor,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                    drawCircle(
                        color = TealAccent.copy(alpha = 0.05f),
                        radius = size.minDimension * 0.44f,
                        center = center,
                        style = Stroke(width = 1.2f)
                    )
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("splash_overlay")
        ) {
            // Center Emblem, Animated Ring & Live Terminal Boot Line
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .scale(logoScale)
                        .alpha(logoAlpha)
                        .drawBehind {
                            rotate(ringRotation) {
                                drawCircle(
                                    brush = Brush.sweepGradient(
                                        colors = listOf(
                                            ElectricCyan,
                                            RunEmerald,
                                            TealAccent.copy(alpha = 0.2f),
                                            Color.Transparent,
                                            ElectricCyan
                                        )
                                    ),
                                    radius = size.minDimension / 2f - 2.dp.toPx(),
                                    style = Stroke(width = 3.dp.toPx())
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF12151C),
                        border = BorderStroke(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    ElectricCyan.copy(alpha = 0.75f),
                                    RunEmerald.copy(alpha = 0.45f)
                                )
                            )
                        ),
                        shadowElevation = 18.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_cstudio_launcher_icon),
                            contentDescription = stringResource(R.string.cd_app_logo),
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(28.dp))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                Column(
                    modifier = Modifier
                        .offset(y = titleOffsetY.dp)
                        .alpha(titleAlpha),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.8).sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Animated live typewriter GCC terminal pill
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0E131A),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$ ",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = RunEmerald
                            )
                            Text(
                                text = terminalCommand.take(typedChars),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                ),
                                color = ElectricCyan
                            )
                            Text(
                                text = "▌",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                ),
                                color = ElectricCyan.copy(alpha = cursorAlpha)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Sleek animated boot progress line
                    Box(
                        modifier = Modifier
                            .width(168.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(HairlineBorder)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressSweep)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(ElectricCyan, RunEmerald)
                                    )
                                )
                        )
                    }
                }
            }

            // Prominent Developer Credit sliding up at bottom
            val verLabel = if (BuildConfig.VERSION_NAME.startsWith("v", ignoreCase = true)) {
                BuildConfig.VERSION_NAME
            } else {
                "v${BuildConfig.VERSION_NAME}"
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp, start = 24.dp, end = 24.dp)
                    .offset(y = footerOffsetY.dp)
                    .alpha(footerAlpha)
                    .testTag("splash_developer_credit"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.developed_by_credit),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "GCC C11 IDE • $verLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
