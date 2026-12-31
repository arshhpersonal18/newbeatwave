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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beatwave.music.ui.ios.compat.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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

/** Depth factor per bar (center bar sits closest to the camera, outer dots recess slightly). */
private val LogoBarDepth = floatArrayOf(
    0.25f, 0.45f, 0.65f, 0.85f, 1.00f, 0.85f, 0.65f, 0.45f, 0.25f,
)

/**
 * BeatWave cold-start 3D 9-bar logo animation:
 * Enters with a 3D perspective camera tilt, extrudes each liquid-chrome glass capsule with
 * cylindrical shading, extruded side bevels, specular end caps, ambient studio floor reflection,
 * and a sweeping light band before locking front-on and fading into the app.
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
    val cameraTiltX = remember { Animatable(24f) }
    val cameraTiltY = remember { Animatable(-20f) }
    val emblemScale = remember { Animatable(0.82f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkOffset = remember { Animatable(18f) }
    val wordmarkTracking = remember { Animatable(12f) }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            safeDismiss()
            return@LaunchedEffect
        }

        // 3D camera swoop into front-on lock.
        launch {
            cameraTiltX.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            )
        }
        launch {
            cameraTiltY.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            )
        }
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }

        // Ambient studio glow ramps up smoothly behind the 3D bars.
        launch {
            glowStrength.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            )
        }

        // Symmetric wave entrance from the center bar (index 4) outward to 0 and 8.
        val center = LogoBarHeights.size / 2
        for (i in LogoBarHeights.indices) {
            val dist = abs(i - center)
            launch {
                delay(dist * 70L)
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
                targetValue = (2.6f * PI).toFloat(),
                animationSpec = tween(durationMillis = 2050, easing = LinearEasing),
            )
        }

        // Specular liquid-chrome light sweep across all 9 3D cylinders.
        launch {
            delay(380L)
            shimmerPosition.animateTo(
                targetValue = 1.65f,
                animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            )
        }

        // Reveal wordmark with tracking settle and slight depth rise.
        launch {
            delay(540L)
            launch {
                wordmarkAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                )
            }
            launch {
                wordmarkOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                )
            }
            launch {
                wordmarkTracking.animateTo(
                    targetValue = 7f,
                    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                )
            }
        }

        delay(2050L)
        isVisible = false
    }

    if (reducedMotion) return

    val overlayAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "beatwaveIntroAlpha",
        finishedListener = { if (!isVisible) safeDismiss() },
    )
    val overlayScale by animateFloatAsState(
        targetValue = if (isVisible) 1f else 1.12f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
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
            modifier = Modifier.graphicsLayer {
                val subtleFloat = sin(pulsePhase.value * 0.9f)
                rotationX = cameraTiltX.value + subtleFloat * 2.2f
                rotationY = cameraTiltY.value + cos(pulsePhase.value * 0.65f) * 3.0f
                scaleX = emblemScale.value
                scaleY = emblemScale.value
                cameraDistance = 12f * density
            },
        ) {
            Canvas(modifier = Modifier.size(width = 240.dp, height = 228.dp)) {
                val barCount = LogoBarHeights.size
                val barWidth = size.width * 0.068f
                val gap = (size.width - barWidth * barCount) / (barCount - 1)
                val mainRegionHeight = size.height * 0.72f
                val maxBarHeight = mainRegionHeight * 0.90f
                val centerY = mainRegionHeight * 0.50f
                val floorY = mainRegionHeight * 1.03f
                val centerIdx = barCount / 2
                val phase = pulsePhase.value
                val glow = glowStrength.value
                val shimmerX = shimmerPosition.value * size.width
                val tiltFactorY = (cameraTiltY.value / 20f).coerceIn(-1f, 1f)
                val tiltFactorX = (cameraTiltX.value / 24f).coerceIn(-1f, 1f)

                // Deep ambient radial studio backdrop glow with subtle cool silver-blue core.
                if (glow > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFDCE8FF).copy(alpha = 0.20f * glow),
                                Color(0xFF9EB0CC).copy(alpha = 0.08f * glow),
                                Color.Transparent,
                            ),
                            center = Offset(size.width / 2f, centerY),
                            radius = size.width * 0.62f,
                        ),
                        radius = size.width * 0.62f,
                        center = Offset(size.width / 2f, centerY),
                    )
                }

                // Subtle studio floor horizon glow under the floating bars.
                if (glow > 0f) {
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.14f * glow),
                                Color.Transparent,
                            ),
                            center = Offset(size.width / 2f, floorY),
                            radius = size.width * 0.48f,
                        ),
                        topLeft = Offset(size.width * 0.06f, floorY - 12.dp.toPx()),
                        size = Size(size.width * 0.88f, 24.dp.toPx()),
                    )
                }

                // Draw outer bars first and center peak last for true z-depth painter's order.
                val drawOrder = (0 until barCount).sortedByDescending { abs(it - centerIdx) }

                for (i in drawOrder) {
                    val progress = barProgress[i].value.coerceIn(0f, 1.35f)
                    if (progress <= 0.01f) continue

                    val depth = LogoBarDepth[i]
                    val distFromCenter = abs(i - centerIdx)
                    val waveAmp = if (distFromCenter == 4) 0.05f else 0.11f
                    val wave = 1f + sin(phase - distFromCenter * 0.65f) * waveAmp * glow * (1f - distFromCenter * 0.07f)

                    // Parallax scale makes center bars feel physically closer.
                    val depthScale = 0.90f + depth * 0.14f
                    val w = barWidth * depthScale
                    val rawHeight = (maxBarHeight * LogoBarHeights[i] * progress * wave * depthScale)
                        .coerceAtLeast(w)
                        .coerceAtMost(mainRegionHeight * 0.96f)

                    val slotCenterX = i * (barWidth + gap) + barWidth / 2f
                    val parallaxShiftX = (slotCenterX - size.width / 2f) * (depth - 0.5f) * 0.06f * (1f + abs(tiltFactorY))
                    val x = slotCenterX - w / 2f + parallaxShiftX
                    val top = centerY - rawHeight / 2f
                    val corner = CornerRadius(w / 2f, w / 2f)
                    val barCenterX = x + w / 2f
                    val shimmerProximity = (1f - abs(barCenterX - shimmerX) / (size.width * 0.24f)).coerceIn(0f, 1f)

                    // Extrusion vector shifts slightly with 3D camera tilt.
                    val extrudeX = (3.6.dp.toPx() * depth) * (0.65f - tiltFactorY * 0.7f)
                    val extrudeY = (4.2.dp.toPx() * depth) * (0.55f + tiltFactorX * 0.8f)

                    // 1. Soft dark drop shadow / ambient occlusion directly behind each extruded bar.
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.55f * depth * progress.coerceAtMost(1f)),
                        topLeft = Offset(x + extrudeX * 1.4f, top + extrudeY * 1.4f),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                    )

                    // 2. Extruded 3D side bevel (thick metallic glass wall depth).
                    val bevelSteps = 4
                    for (step in bevelSteps downTo 1) {
                        val t = step / bevelSteps.toFloat()
                        val shade = (0.14f + (1f - t) * 0.28f) * (0.65f + depth * 0.35f)
                        drawRoundRect(
                            color = Color(
                                red = shade * 0.94f,
                                green = shade * 0.97f,
                                blue = (shade * 1.05f).coerceAtMost(1f),
                                alpha = (0.58f + (1f - t) * 0.32f) * progress.coerceAtMost(1f),
                            ),
                            topLeft = Offset(x + extrudeX * t, top + extrudeY * t),
                            size = Size(w, rawHeight),
                            cornerRadius = corner,
                        )
                    }

                    // 3. Soft outer light bloom that flares as the specular band passes.
                    val bloomPad = w * (0.28f + shimmerProximity * 0.14f)
                    drawRoundRect(
                        color = Color(0xFFEAF2FF).copy(
                            alpha = (0.10f + shimmerProximity * 0.22f) * glow * depth * progress.coerceAtMost(1f),
                        ),
                        topLeft = Offset(x - bloomPad, top - bloomPad),
                        size = Size(w + bloomPad * 2f, rawHeight + bloomPad * 2f),
                        cornerRadius = CornerRadius(w * 0.82f, w * 0.82f),
                    )

                    // 4. Main curved 3D cylinder fill (horizontal lighting for real round volume).
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFFFFFFF).copy(alpha = 0.92f),
                                Color(0xFFB5BDC9).copy(alpha = 0.72f + shimmerProximity * 0.22f),
                                Color(0xFF343942).copy(alpha = 0.56f + shimmerProximity * 0.22f),
                                Color(0xFF9AA3B0).copy(alpha = 0.68f + shimmerProximity * 0.24f),
                                Color(0xFFF2F6FC).copy(alpha = 0.88f),
                            ),
                            startX = x,
                            endX = x + w,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                    )

                    // 5. Vertical studio reflection overlay across the glass tube.
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.52f + shimmerProximity * 0.34f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.42f + shimmerProximity * 0.24f),
                            ),
                            startY = top,
                            endY = top + rawHeight,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                    )

                    // 6. Crisp bright glass rim stroke around the front face.
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.98f),
                                Color(0xFFC8D0DC).copy(alpha = 0.62f + shimmerProximity * 0.32f),
                                Color.White.copy(alpha = 0.95f),
                            ),
                            startY = top,
                            endY = top + rawHeight,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                        style = Stroke(width = (1.25f + depth * 0.55f).dp.toPx()),
                    )

                    // 7. Glossy spherical specular cap highlight at top of each glass capsule.
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.78f + shimmerProximity * 0.20f) * progress.coerceAtMost(1f)),
                                Color.Transparent,
                            ),
                            center = Offset(x + w * 0.38f, top + w * 0.36f),
                            radius = w * 0.44f,
                        ),
                        radius = w * 0.44f,
                        center = Offset(x + w * 0.38f, top + w * 0.36f),
                    )

                    // 8. Sharp vertical specular streak down the left ridge of the cylinder.
                    val streakHeight = (rawHeight - w * 0.72f).coerceAtLeast(0f)
                    if (streakHeight > 2f) {
                        val streakX = x + w * 0.26f
                        drawLine(
                            color = Color.White.copy(alpha = 0.66f + shimmerProximity * 0.30f),
                            start = Offset(streakX, top + w * 0.36f),
                            end = Offset(streakX, top + rawHeight - w * 0.36f),
                            strokeWidth = (1.0f + depth * 0.35f).dp.toPx(),
                        )
                    }

                    // 9. Faded studio floor reflection underneath each bar.
                    val reflHeight = (rawHeight * 0.34f).coerceAtLeast(w * 0.65f)
                    val reflTop = floorY + (mainRegionHeight - (top + rawHeight)) * 0.16f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFDDE6F5).copy(alpha = (0.18f + shimmerProximity * 0.10f) * glow * depth * progress.coerceAtMost(1f)),
                                Color.Transparent,
                            ),
                            startY = reflTop,
                            endY = reflTop + reflHeight,
                        ),
                        topLeft = Offset(x, reflTop),
                        size = Size(w, reflHeight),
                        cornerRadius = corner,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "BEATWAVE",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.96f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = wordmarkTracking.value.sp,
                    shadow = Shadow(
                        color = Color(0xFF9EB4D8).copy(alpha = 0.55f),
                        offset = Offset(0f, 3f),
                        blurRadius = 14f,
                    ),
                ),
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value
                    translationY = wordmarkOffset.value
                    rotationX = (1f - wordmarkAlpha.value) * 28f
                    cameraDistance = 12f * density
                },
            )
        }
    }
}
