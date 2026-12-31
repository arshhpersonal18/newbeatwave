/**
 * BeatWave Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.beatwave.music.ui.component

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Exact symmetric 9-bar silhouette matching the BeatWave glass waveform logo. */
private val LogoBarHeights = floatArrayOf(
    0.09f, // 0: outer dot
    0.22f, // 1: short
    0.44f, // 2: medium
    0.72f, // 3: tall
    1.00f, // 4: center peak
    0.72f, // 5: tall
    0.44f, // 6: medium
    0.22f, // 7: short
    0.09f, // 8: outer dot
)

/** Z-depth weight per bar: center sits closest to camera, outer dots recess into studio space. */
private val LogoBarDepth = floatArrayOf(
    0.24f, 0.44f, 0.66f, 0.86f, 1.00f, 0.86f, 0.66f, 0.44f, 0.24f,
)

/** Symmetric angular speeds (rad/s) for continuous organic equalizer breathing. */
private val BarAngularSpeed = floatArrayOf(
    1.70f, 1.98f, 2.32f, 2.16f, 1.84f, 2.16f, 2.32f, 1.98f, 1.70f,
)

/** Symmetric painter's order (outermost recessed bars first, center peak last). Zero allocation per frame. */
private val BarDrawOrder = intArrayOf(0, 8, 1, 7, 2, 6, 3, 5, 4)

/** Timeline durations (ms). */
private const val EntranceDurationMs = 2150
private const val ExitDurationMs = 360
private const val TwoPi = (2.0 * PI).toFloat()

/** Refined deceleration curves for deliberate, restrained studio motion. */
private val StudioDecelEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val ExitEasing = CubicBezierEasing(0.28f, 0f, 0.16f, 1f)

/** Pre-allocated monochrome studio chrome palette constants. */
private val CoreDarkColor = Color(0xFF21252C)
private val CoreMidColor = Color(0xFF6B7380)
private val CoreLightColor = Color(0xFFBDC5D2)
private val RimWhiteColor = Color(0xFFF6F9FF)
private val RimSilverColor = Color(0xFFC6CEDB)
private val RimCoolTint = Color(0xFFD6E2F5)
private val AmbientBlueWhite = Color(0xFFDCE6F7)
private val AmbientSlate = Color(0xFF8E9BB0)
private val ReflectionBaseColor = Color(0xFFD5DFEE)
private val WordmarkShadowColor = Color(0xFF9AAEC9)

/** Precomputed endpoint value for exact C0 continuity at t = 1f in [refinedSpring]. */
private const val SpringDecay = 7.2f
private const val SpringOmega = 6.4f
private val SpringEndResidue = exp(-SpringDecay) * cos(SpringOmega)

/** Fast introSmoothstep clamped to [0, 1]. */
private fun introSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Mathematically audited damped-spring curve:
 * - `f(0) = 0f` exact
 * - `f(1) = 1f` exact (linear residue correction eliminates endpoint step)
 * - Controlled single micro-overshoot ≈ 5.6% (peak at t ≈ 0.37) — never distorts the silhouette
 * - Strictly clamped to `[0f, 1.07f]`
 */
private fun refinedSpring(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    if (x == 0f) return 0f
    if (x == 1f) return 1f
    val raw = 1f - exp(-SpringDecay * x) * cos(SpringOmega * x)
    return (raw + x * SpringEndResidue).coerceIn(0f, 1.07f)
}

private fun isReducedMotionEnabled(context: Context): Boolean =
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f

/**
 * BeatWave flagship cold-start 3D 9-bar logo animation.
 *
 * Architecture:
 * - [timeline]: unified master entrance/camera/sweep/wordmark curve (0..1).
 * - [ambientTimeSec]: lifecycle-safe continuous clock for seamless organic breathing during hold,
 *   halted cleanly as soon as dismissal begins.
 * - [exitProgress]: interruptible cohesive exit curve (0..1) shared by natural finish and tap-to-skip.
 *
 * Respects live Android reduced-motion changes via a [ContentObserver].
 */
@Composable
fun BeatWaveIntro(onFinished: () -> Unit) {
    val context = LocalContext.current
    val currentOnFinished by rememberUpdatedState(onFinished)

    var reducedMotion by remember { mutableStateOf(isReducedMotionEnabled(context)) }
    var dismissed by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }

    val safeDismiss = remember {
        {
            if (!dismissed) {
                dismissed = true
                currentOnFinished()
            }
        }
    }

    // Observe live changes to the system animator duration scale while mounted.
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val nowReduced = isReducedMotionEnabled(context)
                reducedMotion = nowReduced
                if (nowReduced) safeDismiss()
            }
        }
        resolver.registerContentObserver(uri, false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    // Unified master timeline (0..1), continuous hold clock (seconds), and exit curve (0..1).
    val timeline = remember { Animatable(0f) }
    val ambientTimeSec = remember { mutableFloatStateOf(0f) }
    val exitProgress = remember { Animatable(0f) }

    // Master entrance timeline.
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            safeDismiss()
            return@LaunchedEffect
        }
        timeline.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = EntranceDurationMs, easing = LinearEasing),
        )
        if (!exiting) exiting = true
    }

    // Continuous lifecycle-safe organic motion clock; stops immediately when exiting begins.
    LaunchedEffect(exiting, reducedMotion) {
        if (exiting || reducedMotion) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (!exiting) {
            val now = withFrameNanos { it }
            // Clamp frame delta so backgrounding/jank never causes a phase jump.
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            ambientTimeSec.floatValue += dt
        }
    }

    // Interruptible cohesive exit transition (used by both natural end and tap-to-skip).
    LaunchedEffect(exiting) {
        if (!exiting) return@LaunchedEffect
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = ExitDurationMs, easing = ExitEasing),
        )
        safeDismiss()
    }

    if (reducedMotion) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val e = exitProgress.value
                alpha = (1f - e.pow(1.4f)).coerceIn(0f, 1f)
            }
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!exiting) exiting = true
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                val t = timeline.value
                val e = exitProgress.value
                val holdSec = ambientTimeSec.floatValue

                // Deliberate studio camera swoop settling into dead-center front-on lock.
                val camT = StudioDecelEasing.transform((t / 0.68f).coerceIn(0f, 1f))
                val driftWeight = introSmoothstep(0.32f, 0.72f, t) * (1f - e)

                val baseTiltX = 20f * (1f - camT)
                val baseTiltY = -16f * (1f - camT)
                val driftX = sin(holdSec * 1.45f) * 1.3f * driftWeight
                val driftY = cos(holdSec * 1.12f) * 1.8f * driftWeight

                rotationX = baseTiltX + driftX - e * 3.5f
                rotationY = baseTiltY + driftY

                // Restrained approach on entrance, calm poised forward glide on exit (no exaggerated zoom).
                val enterScale = 0.86f + 0.14f * camT
                val exitScale = 1f + e * 0.09f
                scaleX = enterScale * exitScale
                scaleY = enterScale * exitScale

                alpha = (1f - introSmoothstep(0.14f, 0.96f, e)).coerceIn(0f, 1f)
                cameraDistance = 13.5f * density
            },
        ) {
            Canvas(modifier = Modifier.size(width = 248.dp, height = 236.dp)) {
                val t = timeline.value
                val e = exitProgress.value
                val holdSec = ambientTimeSec.floatValue
                val visibility = (1f - e).coerceIn(0f, 1f)

                val barCount = LogoBarHeights.size
                val barWidth = size.width * 0.068f
                val gap = (size.width - barWidth * barCount) / (barCount - 1)
                val mainRegionHeight = size.height * 0.72f
                val maxBarHeight = mainRegionHeight * 0.84f
                val centerY = mainRegionHeight * 0.50f
                val floorY = mainRegionHeight * 1.035f
                val centerIdx = barCount / 2

                val camT = StudioDecelEasing.transform((t / 0.68f).coerceIn(0f, 1f))
                val glowRamp = introSmoothstep(0.0f, 0.42f, t) * (1f - introSmoothstep(0.0f, 0.82f, e))
                val eqWeight = introSmoothstep(0.28f, 0.62f, t) * visibility

                // Coherent virtual camera tilt factors drive dynamic extrusion and lighting response.
                val tiltFactorY = (-(1f - camT) * 0.85f + cos(holdSec * 1.12f) * 0.07f * eqWeight).coerceIn(-1f, 1f)
                val tiltFactorX = ((1f - camT) * 0.85f + sin(holdSec * 1.45f) * 0.05f * eqWeight).coerceIn(-1f, 1f)

                // Signature travelling light sweep: single controlled core with smooth falloff.
                val sweepRaw = ((t - 0.16f) / 0.58f).coerceIn(0f, 1f)
                val sweepEase = StudioDecelEasing.transform(sweepRaw)
                val sweepEnvelope = if (t in 0.14f..0.82f) {
                    introSmoothstep(0.14f, 0.28f, t) * (1f - introSmoothstep(0.64f, 0.82f, t)) * visibility
                } else {
                    0f
                }
                val sweepX = (-0.38f + sweepEase * 1.76f) * size.width

                // Coherent studio key-light halo behind the floating liquid-chrome sculpture.
                if (glowRamp > 0.005f) {
                    val keyLightCenter = Offset(
                        x = size.width * (0.44f + tiltFactorY * 0.05f),
                        y = centerY - mainRegionHeight * 0.08f,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AmbientBlueWhite.copy(alpha = 0.17f * glowRamp),
                                AmbientSlate.copy(alpha = 0.065f * glowRamp),
                                Color.Transparent,
                            ),
                            center = keyLightCenter,
                            radius = size.width * 0.60f,
                        ),
                        radius = size.width * 0.60f,
                        center = keyLightCenter,
                    )

                    // Restrained studio floor horizon glow anchored beneath the bars.
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                RimCoolTint.copy(alpha = 0.12f * glowRamp),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.5f, floorY),
                            radius = size.width * 0.46f,
                        ),
                        topLeft = Offset(size.width * 0.08f, floorY - 10.dp.toPx()),
                        size = Size(size.width * 0.84f, 20.dp.toPx()),
                    )
                }

                val densityPx = density
                val bevelSteps = 4

                // Painter's order: recessed outer dots first, center focal bar last.
                for (orderIdx in BarDrawOrder.indices) {
                    val i = BarDrawOrder[orderIdx]
                    val distFromCenter = abs(i - centerIdx)

                    // Precise symmetrical stagger starting from the center focal bar (index 4).
                    val barStart = distFromCenter * 0.052f
                    val barLocalT = ((t - barStart) / 0.34f).coerceIn(0f, 1f)
                    if (barLocalT <= 0.005f) continue

                    val barSpring = refinedSpring(barLocalT)
                    val barAlpha = (introSmoothstep(0f, 0.22f, barLocalT) * visibility).coerceIn(0f, 1f)
                    if (barAlpha <= 0.005f) continue

                    val depth = LogoBarDepth[i]

                    // Continuous, symmetric low-amplitude organic equalizer breathing during hold.
                    val waveAmp = when (distFromCenter) {
                        0 -> 0.042f // center dominant & composed
                        4 -> 0.032f // outer dots stay refined spheres
                        else -> 0.075f
                    }
                    val phase = (holdSec * BarAngularSpeed[i] - distFromCenter * 0.58f) % TwoPi
                    val wave = 1f + sin(phase) * waveAmp * eqWeight

                    // Depth-based parallax scaling makes the center bar feel physically nearer.
                    val depthScale = 0.90f + depth * 0.12f
                    val w = barWidth * depthScale
                    val rawHeight = (maxBarHeight * LogoBarHeights[i] * barSpring * wave * depthScale)
                        .coerceAtLeast(w)
                        .coerceAtMost(mainRegionHeight * 0.96f)

                    val slotCenterX = i * (barWidth + gap) + barWidth * 0.5f
                    val parallaxShiftX = (slotCenterX - size.width * 0.5f) * (depth - 0.5f) * 0.06f * (1f + abs(tiltFactorY))
                    val x = slotCenterX - w * 0.5f + parallaxShiftX
                    val top = centerY - rawHeight * 0.5f
                    val barBottom = top + rawHeight
                    val corner = CornerRadius(w * 0.5f, w * 0.5f)
                    val barCenterX = x + w * 0.5f

                    // Travelling light sweep Gaussian-like core + soft falloff per bar.
                    val sweepDist = abs(barCenterX - sweepX) / (size.width * 0.18f)
                    val sweepHit = if (sweepEnvelope > 0.005f) {
                        exp(-sweepDist * sweepDist * 1.4f) * sweepEnvelope
                    } else {
                        0f
                    }

                    // Coherent extrusion vector driven by virtual key light & camera angle.
                    val extrudeX = (3.4f * densityPx * depth) * (0.62f - tiltFactorY * 0.65f)
                    val extrudeY = (4.0f * densityPx * depth) * (0.58f + tiltFactorX * 0.72f)

                    // 1. Depth-sensitive ambient occlusion shadow behind the machined wall.
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.56f * depth * barAlpha),
                        topLeft = Offset(x + extrudeX * 1.45f, top + extrudeY * 1.45f),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                    )

                    // 2. Machined metallic 3D side extrusion bevels.
                    for (step in bevelSteps downTo 1) {
                        val s = step / bevelSteps.toFloat()
                        val wallShade = (0.12f + (1f - s) * 0.28f + sweepHit * 0.08f) * (0.68f + depth * 0.32f)
                        drawRoundRect(
                            color = Color(
                                red = (wallShade * 0.94f).coerceIn(0f, 1f),
                                green = (wallShade * 0.97f).coerceIn(0f, 1f),
                                blue = (wallShade * 1.04f).coerceIn(0f, 1f),
                                alpha = (0.62f + (1f - s) * 0.28f) * barAlpha,
                            ),
                            topLeft = Offset(x + extrudeX * s, top + extrudeY * s),
                            size = Size(w, rawHeight),
                            cornerRadius = corner,
                        )
                    }

                    // 3. Restrained optical bloom responding to the sweeping light core.
                    val bloomAlpha = (0.075f + sweepHit * 0.20f) * glowRamp * depth * barAlpha
                    if (bloomAlpha > 0.008f) {
                        val bloomPad = w * (0.24f + sweepHit * 0.14f)
                        drawRoundRect(
                            color = AmbientBlueWhite.copy(alpha = bloomAlpha),
                            topLeft = Offset(x - bloomPad, top - bloomPad),
                            size = Size(w + bloomPad * 2f, rawHeight + bloomPad * 2f),
                            cornerRadius = CornerRadius(w * 0.8f, w * 0.8f),
                        )
                    }

                    // 4. Primary curved cylindrical liquid-chrome body.
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.00f to RimWhiteColor.copy(alpha = (0.86f + sweepHit * 0.14f) * barAlpha),
                                0.18f to CoreLightColor.copy(alpha = (0.76f + sweepHit * 0.20f) * barAlpha),
                                0.44f to CoreDarkColor.copy(alpha = (0.72f + sweepHit * 0.16f) * barAlpha),
                                0.66f to CoreMidColor.copy(alpha = (0.62f + sweepHit * 0.24f) * barAlpha),
                                0.86f to CoreLightColor.copy(alpha = (0.64f + sweepHit * 0.22f) * barAlpha),
                                1.00f to RimSilverColor.copy(alpha = (0.84f + sweepHit * 0.16f) * barAlpha),
                            ),
                            startX = x,
                            endX = x + w,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                    )

                    // 5. Environmental vertical studio reflection.
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = (0.48f + sweepHit * 0.30f) * barAlpha),
                                0.24f to Color.Transparent,
                                0.56f to Color.Black.copy(alpha = 0.26f * barAlpha),
                                0.84f to RimCoolTint.copy(alpha = (0.16f + sweepHit * 0.18f) * barAlpha),
                                1.00f to Color.White.copy(alpha = (0.36f + sweepHit * 0.22f) * barAlpha),
                            ),
                            startY = top,
                            endY = barBottom,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                    )

                    // 6. Signature angled travelling light band interacting directly with chrome face.
                    if (sweepHit > 0.015f) {
                        val bandOffset = (barCenterX - sweepX) * 0.22f
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    RimWhiteColor.copy(alpha = 0.34f * sweepHit * barAlpha),
                                    Color.Transparent,
                                ),
                                start = Offset(x - w * 0.3f, top + bandOffset),
                                end = Offset(x + w * 1.3f, barBottom + bandOffset),
                            ),
                            topLeft = Offset(x, top),
                            size = Size(w, rawHeight),
                            cornerRadius = corner,
                        )
                    }

                    // 7. Fresnel-inspired machined edge rim stroke.
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.White.copy(alpha = (0.94f + sweepHit * 0.06f) * barAlpha),
                                0.50f to RimSilverColor.copy(alpha = (0.56f + sweepHit * 0.34f) * barAlpha),
                                1.00f to RimWhiteColor.copy(alpha = (0.88f + sweepHit * 0.12f) * barAlpha),
                            ),
                            startY = top,
                            endY = barBottom,
                        ),
                        topLeft = Offset(x, top),
                        size = Size(w, rawHeight),
                        cornerRadius = corner,
                        style = Stroke(width = (1.15f + depth * 0.50f) * densityPx),
                    )

                    // 8. Top & subtle bottom spherical specular highlights on the rounded glass caps.
                    val topSpecCenter = Offset(x + w * 0.36f, top + w * 0.35f)
                    val topSpecRadius = w * 0.42f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.72f + sweepHit * 0.24f) * barAlpha),
                                Color.Transparent,
                            ),
                            center = topSpecCenter,
                            radius = topSpecRadius,
                        ),
                        radius = topSpecRadius,
                        center = topSpecCenter,
                    )
                    if (rawHeight > w * 1.5f) {
                        val bottomSpecCenter = Offset(x + w * 0.62f, barBottom - w * 0.34f)
                        val bottomSpecRadius = w * 0.34f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    RimCoolTint.copy(alpha = (0.30f + sweepHit * 0.22f) * barAlpha),
                                    Color.Transparent,
                                ),
                                center = bottomSpecCenter,
                                radius = bottomSpecRadius,
                            ),
                            radius = bottomSpecRadius,
                            center = bottomSpecCenter,
                        )
                    }

                    // 9. Internal glass ridge specular streak + faint opposite secondary edge glint.
                    val streakSpan = rawHeight - w * 0.72f
                    if (streakSpan > 2f) {
                        val primaryStreakX = x + w * 0.25f
                        drawLine(
                            color = Color.White.copy(alpha = (0.56f + sweepHit * 0.34f) * barAlpha),
                            start = Offset(primaryStreakX, top + w * 0.36f),
                            end = Offset(primaryStreakX, barBottom - w * 0.36f),
                            strokeWidth = (0.95f + depth * 0.32f) * densityPx,
                        )
                        val secondaryStreakX = x + w * 0.78f
                        drawLine(
                            color = RimCoolTint.copy(alpha = (0.20f + sweepHit * 0.22f) * barAlpha),
                            start = Offset(secondaryStreakX, top + w * 0.44f),
                            end = Offset(secondaryStreakX, barBottom - w * 0.44f),
                            strokeWidth = 0.65f * densityPx,
                        )
                    }

                    // 10. Restrained studio floor mirror reflection anchored beneath each capsule.
                    val reflHeight = (rawHeight * 0.30f).coerceAtLeast(w * 0.58f)
                    val reflTop = floorY + (mainRegionHeight - barBottom) * 0.14f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ReflectionBaseColor.copy(alpha = (0.14f + sweepHit * 0.08f) * glowRamp * depth * barAlpha),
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

            // Wordmark: animated purely in graphicsLayer for zero per-frame text recomposition.
            Text(
                text = "BEATWAVE",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 7.5.sp,
                    shadow = Shadow(
                        color = WordmarkShadowColor.copy(alpha = 0.48f),
                        offset = Offset(0f, 3f),
                        blurRadius = 12f,
                    ),
                ),
                modifier = Modifier.graphicsLayer {
                    val t = timeline.value
                    val e = exitProgress.value
                    val revealT = StudioDecelEasing.transform(introSmoothstep(0.28f, 0.62f, t))

                    alpha = (revealT * (1f - introSmoothstep(0.08f, 0.86f, e))).coerceIn(0f, 1f)
                    translationY = (1f - revealT) * 14f * density + e * 6f * density
                    rotationX = (1f - revealT) * 24f - e * 6f
                    val trackScale = (1.10f - 0.10f * revealT) * (1f + e * 0.03f)
                    scaleX = trackScale
                    scaleY = 0.96f + 0.04f * revealT
                    cameraDistance = 13.5f * density
                },
            )
        }
    }
}
