/**
 * BeatWave Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.beatwave.music.ui.component

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatwave.music.ui.ios.compat.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Symmetric 9-bar target heights matching the BeatWave glass waveform logo. */
private val LogoBarHeights = floatArrayOf(
    0.09f, // 1: dot
    0.22f, // 2: short
    0.44f, // 3: medium
    0.72f, // 4: tall
    1.00f, // 5: center peak
    0.72f, // 6: tall
    0.44f, // 7: medium
    0.22f, // 8: short
    0.09f, // 9: dot
)

/**
 * BeatWave cold-start 9-bar logo animation:
 * Ignites from the center bar outward into the symmetric 9-bar liquid-chrome waveform,
 * runs a smooth harmonic pulse with a specular sweep, reveals the BEATWAVE wordmark,
 * and smoothly scales/fades into the app.
 *
 * Tap anywhere to skip. Skipped outright when system animator scale is 0 (reduced motion).
 */
@Composable
fun BeatWaveIntro(onFinished: () -> Unit) {
    val context = LocalContext.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    val reducedMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }

    var dismissed by remember { mutableStateOf(false) }
    val safeDismiss = remember {
        {
            if (!dismissed) {
                dismissed = true
                currentOnFinished()
            }
        }
    }

    var isVisible by remember { mutableStateOf(true) }

    val barProgress = remember { Array(LogoBarHeights.size) { Animatable(0f) } }
    val pulsePhase = remember { Animatable(0f) }
    val glowStrength = remember { Animatable(0f) }
    val shimmerPosition = remember { Animatable(-0.6f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkOffset = remember { Animatable(12f) }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            safeDismiss()
            return@LaunchedEffect
        }

        // Glow ramps up smoothly behind the bars.
        launch {
            glowStrength.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            )
        }

        // Symmetric wave entrance from the center bar (index 4) outward to 0 and 8.
        val center = LogoBarHeights.size / 2
        for (i in LogoBarHeights.indices) {
            val dist = abs(i - center)
            launch {
                delay(dist * 75L)
                barProgress[i].animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }

        // Continuous subtle equalizer wave while the logo holds on screen.
        launch {
            pulsePhase.animateTo(
                targetValue = (2.5f * PI).toFloat(),
                animationSpec = tween(durationMillis = 1950, easing = LinearEasing),
            )
        }

        // Specular liquid-chrome sweep across all 9 bars.
        launch {
            delay(360L)
            shimmerPosition.animateTo(
                targetValue = 1.6f,
                animationSpec = tween(durationMillis = 980, easing = FastOutSlowInEasing),
            )
        }

        // Reveal wordmark as the outer dots settle.
        launch {
            delay(500L)
            launch {
                wordmarkAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                )
            }
            launch {
                wordmarkOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                )
            }
        }

        delay(1900L)
        isVisible = false
    }

    if (reducedMotion) return

    val overlayAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "beatwaveIntroAlpha",
        finishedListener = { if (!isVisible) safeDismiss() },
    )
    val overlayScale by animateFloatAsState(
        targetValue = if (isVisible) 1f else 1.09f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "beatwaveIntroScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha
                scaleX = overlayScale
                scaleY = overlayScale
            }
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                isVisible = false
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(modifier = Modifier.size(width = 220.dp, height = 172.dp)) {
                val barCount = LogoBarHeights.size
                val barWidth = size.width * 0.068f
                val gap = (size.width - barWidth * barCount) / (barCount - 1)
                val maxBarHeight = size.height * 0.88f
                val centerY = size.height / 2f
                val centerIdx = barCount / 2
                val phase = pulsePhase.value
                val glow = glowStrength.value
                val shimmerX = shimmerPosition.value * size.width

                // Soft ambient radial glow behind the center bars.
                if (glow > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f * glow),
                                Color.White.copy(alpha = 0.05f * glow),
                                Color.Transparent,
                            ),
                            center = Offset(size.width / 2f, centerY),
                            radius = size.width * 0.56f,
                        ),
                        radius = size.width * 0.56f,
                        center = Offset(size.width / 2f, centerY),
                    )
                }

                for (i in 0 until barCount) {
                    val progress = barProgress[i].value.coerceIn(0f, 1.35f)
                    if (progress <= 0.01f) continue

                    val distFromCenter = abs(i - centerIdx)
                    // Gentle wave modulation once bars enter, keeping the outer dots compact.
                    val waveAmp = if (distFromCenter == 4) 0.06f else 0.11f
                    val wave = 1f + sin(phase - distFromCenter * 0.65f) * waveAmp * glow * (1f - distFromCenter * 0.08f)

                    val rawHeight = (maxBarHeight * LogoBarHeights[i] * progress * wave)
                        .coerceAtLeast(barWidth)
                        .coerceAtMost(size.height * 0.96f)

                    val x = i * (barWidth + gap)
                    val top = centerY - rawHeight / 2f
                    val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
                    val barCenterX = x + barWidth / 2f
                    val shimmerProximity = (1f - abs(barCenterX - shimmerX) / (size.width * 0.24f)).coerceIn(0f, 1f)

                    // Outer soft bloom behind each glass bar.
                    val bloomPad = barWidth * 0.28f
                    drawRoundRect(
                        color = Color.White.copy(alpha = (0.12f + shimmerProximity * 0.18f) * glow * progress.coerceAtMost(1f)),
                        topLeft = Offset(x - bloomPad, top - bloomPad),
                        size = Size(barWidth + bloomPad * 2f, rawHeight + bloomPad * 2f),
                        cornerRadius = CornerRadius(barWidth * 0.78f, barWidth * 0.78f),
                    )

                    // Liquid-chrome translucent interior fill.
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFF5F7FA).copy(alpha = 0.85f + shimmerProximity * 0.15f),
                                Color(0xFF8C929C).copy(alpha = 0.52f + shimmerProximity * 0.25f),
                                Color(0xFF3E424A).copy(alpha = 0.36f + shimmerProximity * 0.20f),
                                Color(0xFFE5E9F0).copy(alpha = 0.80f + shimmerProximity * 0.20f),
                            ),
                            startY = top,
                            endY = top + rawHeight,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(barWidth, rawHeight),
                        cornerRadius = corner,
                    )

                    // Bright glass rim stroke.
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.96f),
                                Color(0xFFC8CED8).copy(alpha = 0.65f + shimmerProximity * 0.30f),
                                Color.White.copy(alpha = 0.94f),
                            ),
                            startY = top,
                            endY = top + rawHeight,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(barWidth, rawHeight),
                        cornerRadius = corner,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )

                    // Crisp left specular glass highlight streak.
                    val streakHeight = (rawHeight - barWidth * 0.7f).coerceAtLeast(0f)
                    if (streakHeight > 2f) {
                        val streakX = x + barWidth * 0.28f
                        drawLine(
                            color = Color.White.copy(alpha = 0.58f + shimmerProximity * 0.30f),
                            start = Offset(streakX, top + barWidth * 0.35f),
                            end = Offset(streakX, top + rawHeight - barWidth * 0.35f),
                            strokeWidth = 1.2.dp.toPx(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            Text(
                text = "BEATWAVE",
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 7.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value
                    translationY = wordmarkOffset.value
                },
            )
        }
    }
}
