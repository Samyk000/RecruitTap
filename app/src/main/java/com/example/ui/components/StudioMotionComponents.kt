package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.LiveAudioLevel
import com.example.data.ModelStatus
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cached Obsidian Glass / Daylight Studio atmospheric container.
 * Uses `drawWithCache` so radial gradient shaders allocate ONLY when size/theme/intensity change,
 * eliminating per-frame GPU allocations across every screen.
 */
@Composable
fun AmbientStudioBackground(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val auroraA = RecruitTapeTokens.colors.auroraPrimary
    val auroraB = RecruitTapeTokens.colors.auroraSecondary
    val isDark = RecruitTapeTokens.prefs.isDarkTheme

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawWithCache {
                val topAlphaA = (if (isDark) 0.16f else 0.08f) * intensity
                val topAlphaB = (if (isDark) 0.10f else 0.05f) * intensity
                val centerA = Offset(size.width * 0.28f, -size.height * 0.04f)
                val radiusA = (size.width * 0.92f).coerceAtLeast(1f)
                val centerB = Offset(size.width * 0.85f, size.height * 0.08f)
                val radiusB = (size.width * 0.72f).coerceAtLeast(1f)

                val brushA = Brush.radialGradient(
                    colors = listOf(
                        auroraA.copy(alpha = topAlphaA),
                        auroraA.copy(alpha = topAlphaA * 0.32f),
                        Color.Transparent
                    ),
                    center = centerA,
                    radius = radiusA
                )
                val brushB = Brush.radialGradient(
                    colors = listOf(
                        auroraB.copy(alpha = topAlphaB),
                        Color.Transparent
                    ),
                    center = centerB,
                    radius = radiusB
                )
                onDrawBehind {
                    drawCircle(brush = brushA, center = centerA, radius = radiusA)
                    drawCircle(brush = brushB, center = centerB, radius = radiusB)
                }
            },
        content = content
    )
}

/**
 * Plain non-Compose mutable physics state for the Siri Liquid Glass Orb.
 * Keeping all 60-120fps motion math outside Compose Snapshot state guarantees
 * ZERO composable recompositions per second while animating.
 */
private class LiquidGlassOrbPhysics {
    var timeSec: Float = 0f
    var swirlAngle: Float = 0f
    var smoothEnergy: Float = 0f
    var lowEnergy: Float = 0f
    var midEnergy: Float = 0f
    var highEnergy: Float = 0f
    var activeBlend: Float = 0f
    var pausedBlend: Float = 0f
    var speechBlend: Float = 0f
}

/**
 * Translucent Siri-Style Liquid Glass Orb with Swirling Internal Fluid (0 recompositions/sec).
 *
 * - Reads 20Hz microphone levels lock-free from `audioLevelProvider` strictly inside `withFrameNanos`
 *   and draws inside `Canvas` using pre-allocated reusable `Path` instances and hardware-accelerated
 *   alpha compositing (zero `BlendMode.Screen` software saveLayers).
 * - Visual anatomy:
 *   1. Soft breathing outer glass aura halo
 *   2. Deep translucent glass sphere base
 *   3. Swirling multi-color caustic fluid pools + 3 undulating cubic-bezier liquid ribbons clipped
 *      strictly inside the glass dome, surging gracefully with voice low/mid/high energy
 *   4. Curved upper-left specular glass lens highlight, secondary glint, bottom internal bounce light,
 *      and slowly rotating chromatic glass rim refraction
 *   5. Direct tactile tap target with frosted translucent center Mic / Stop icon and GPU spring press squish
 */
@Composable
fun SiriLiquidGlassOrb(
    audioLevelProvider: () -> LiveAudioLevel,
    isRecording: Boolean,
    isPaused: Boolean,
    isSpeechDetected: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit,
    buttonTestTag: String,
    modifier: Modifier = Modifier
) {
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val isDark = uiPrefs.isDarkTheme
    val smooth = uiPrefs.smoothAnimations
    val isActive = isRecording || isPaused

    val currentRecording by rememberUpdatedState(isRecording)
    val currentPaused by rememberUpdatedState(isPaused)
    val currentSpeech by rememberUpdatedState(isSpeechDetected)
    val currentProvider by rememberUpdatedState(audioLevelProvider)

    val physics = remember { LiquidGlassOrbPhysics() }
    // Single frame ticker read ONLY inside Canvas draw scope & graphicsLayer -> 0 recompositions/sec!
    val frameTick = remember { mutableLongStateOf(0L) }

    // Pre-allocated reusable Path objects -> 0 Path allocations per frame
    val clipSpherePath = remember { Path() }
    val wavePath1 = remember { Path() }
    val wavePath2 = remember { Path() }
    val wavePath3 = remember { Path() }
    var cachedClipRadius by remember { mutableStateOf(-1f) }

    LaunchedEffect(smooth) {
        if (!smooth) {
            physics.timeSec = 0f
            physics.swirlAngle = 0f
            physics.smoothEnergy = 0f
            physics.lowEnergy = 0f
            physics.midEnergy = 0f
            physics.highEnergy = 0f
            physics.activeBlend = if (currentRecording) 1f else 0f
            physics.pausedBlend = if (currentPaused) 1f else 0f
            frameTick.longValue = frameTick.longValue + 1L
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = frameNanos
                physics.timeSec += dt

                val rec = currentRecording
                val paused = currentPaused
                val speech = currentSpeech

                val blendRate = (dt * 6.0f).coerceIn(0f, 1f)
                physics.activeBlend += ((if (rec) 1f else 0f) - physics.activeBlend) * blendRate
                physics.pausedBlend += ((if (paused) 1f else 0f) - physics.pausedBlend) * blendRate
                physics.speechBlend += ((if (rec && speech) 1f else 0f) - physics.speechBlend) * (dt * 7.5f).coerceIn(0f, 1f)

                val sample = if (rec) currentProvider() else LiveAudioLevel()
                val rawAmp = if (rec) {
                    val floor = if (speech) 0.24f else 0.09f
                    sample.amplitude.coerceIn(0f, 1f).coerceAtLeast(floor)
                } else {
                    0f
                }

                // Silky asymmetric attack & release envelope
                val ampRate = if (rawAmp > physics.smoothEnergy) {
                    (dt * 14f).coerceIn(0f, 1f)
                } else {
                    (dt * 4.5f).coerceIn(0f, 1f)
                }
                physics.smoothEnergy += (rawAmp - physics.smoothEnergy) * ampRate

                val bandRate = (dt * 9.0f).coerceIn(0f, 1f)
                val targetLow = if (rec) sample.lowBand.coerceIn(0f, 1f).coerceAtLeast(rawAmp * 0.7f) else 0f
                val targetMid = if (rec) sample.midBand.coerceIn(0f, 1f).coerceAtLeast(rawAmp * 0.75f) else 0f
                val targetHigh = if (rec) sample.highBand.coerceIn(0f, 1f).coerceAtLeast(rawAmp * 0.65f) else 0f
                physics.lowEnergy += (targetLow - physics.lowEnergy) * bandRate
                physics.midEnergy += (targetMid - physics.midEnergy) * bandRate
                physics.highEnergy += (targetHigh - physics.highEnergy) * bandRate

                val speedDeg = when {
                    rec -> 42f + physics.smoothEnergy * 96f
                    paused -> 10f
                    else -> 20f
                }
                physics.swirlAngle = (physics.swirlAngle + speedDeg * dt) % 360f
                frameTick.longValue = frameNanos
            }
        }
    }

    val auroraA = colors.auroraPrimary
    val auroraB = colors.auroraSecondary
    val auroraC = colors.auroraTertiary
    val pausedColor = colors.modifiedInk

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed && smooth) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "liquidOrbPress"
    )

    Box(
        modifier = modifier.size(152.dp),
        contentAlignment = Alignment.Center
    ) {
        // GPU-accelerated Liquid Glass Canvas + voice-reactive micro-scale in graphicsLayer
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Read frameTick & pressScale inside graphicsLayer -> zero recomposition!
                    val _tick = frameTick.longValue
                    val voiceScale = 1f + physics.smoothEnergy * 0.042f * physics.activeBlend
                    val totalScale = pressScaleState.value * voiceScale
                    scaleX = totalScale
                    scaleY = totalScale
                }
        ) {
            // Subscribe draw scope to frameTick (only draw phase invalidates, never composition!)
            val _tick = frameTick.longValue

            val cx = size.width / 2f
            val cy = size.height / 2f
            val center = Offset(cx, cy)
            val sphereR = 54.dp.toPx()
            val maxR = size.minDimension / 2f

            if (cachedClipRadius != sphereR) {
                cachedClipRadius = sphereR
                clipSpherePath.reset()
                clipSpherePath.addOval(
                    Rect(
                        left = cx - sphereR,
                        top = cy - sphereR,
                        right = cx + sphereR,
                        bottom = cy + sphereR
                    )
                )
            }

            val t = physics.timeSec
            val swirl = physics.swirlAngle
            val energy = physics.smoothEnergy
            val active = physics.activeBlend
            val breath = if (smooth) 0.5f + 0.5f * sin(t * (2f * PI.toFloat() / 4.4f)) else 0.5f

            val c1 = if (isPaused) pausedColor else auroraA
            val c2 = if (isPaused) pausedColor.copy(alpha = 0.78f) else auroraB
            val c3 = if (isPaused) auroraC.copy(alpha = 0.58f) else auroraC

            // 1. Subtle Soft Ambient Glass Aura Halo behind the sphere
            val haloR = (sphereR + 12.dp.toPx() + breath * 5.dp.toPx() + energy * 14.dp.toPx()).coerceAtMost(maxR)
            val haloAlpha = ((if (isDark) 0.30f else 0.22f) + breath * 0.08f + energy * 0.24f).coerceIn(0f, 0.65f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c1.copy(alpha = haloAlpha),
                        c2.copy(alpha = haloAlpha * 0.45f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = haloR
                ),
                radius = haloR,
                center = center
            )

            // 2. Translucent 3D Glass Sphere Base Shell
            val baseInner = if (isDark) Color(0xE80C1222) else Color(0xEB151D34)
            val baseOuter = if (isDark) Color(0xF2151E36) else Color(0xF01F2B4D)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(baseInner, baseOuter),
                    center = Offset(cx - sphereR * 0.15f, cy - sphereR * 0.18f),
                    radius = sphereR * 1.15f
                ),
                radius = sphereR,
                center = center
            )

            // 3. Swirling Multi-Color Liquid Fluid & Undulating Caustics strictly clipped inside Glass Sphere
            clipPath(clipSpherePath) {
                // 3a. Three Counter-Drifting Swirling Liquid Light Pools (Siri chromatic plasma depth)
                val orbitBase = sphereR * (0.34f + energy * 0.14f)
                val angle1 = Math.toRadians(swirl.toDouble())
                val angle2 = Math.toRadians((-swirl * 0.74f + 125f).toDouble())
                val angle3 = Math.toRadians((swirl * 1.18f + 245f).toDouble())

                val pool1Center = Offset(
                    x = cx + (cos(angle1) * orbitBase * (1f + physics.lowEnergy * 0.25f)).toFloat(),
                    y = cy + (sin(angle1 * 1.1) * orbitBase * 0.85f).toFloat()
                )
                val pool1R = sphereR * (0.78f + breath * 0.08f + physics.lowEnergy * 0.28f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            c1.copy(alpha = (0.72f + energy * 0.22f).coerceIn(0f, 0.94f)),
                            c1.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = pool1Center,
                        radius = pool1R
                    ),
                    radius = pool1R,
                    center = pool1Center
                )

                val pool2Center = Offset(
                    x = cx + (cos(angle2) * orbitBase * 1.05f).toFloat(),
                    y = cy + (sin(angle2 * 0.92) * orbitBase * (0.9f + physics.midEnergy * 0.2f)).toFloat()
                )
                val pool2R = sphereR * (0.74f + breath * 0.06f + physics.midEnergy * 0.26f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            c2.copy(alpha = (0.68f + energy * 0.24f).coerceIn(0f, 0.92f)),
                            c2.copy(alpha = 0.20f),
                            Color.Transparent
                        ),
                        center = pool2Center,
                        radius = pool2R
                    ),
                    radius = pool2R,
                    center = pool2Center
                )

                val pool3Center = Offset(
                    x = cx + (cos(angle3) * orbitBase * 0.88f).toFloat(),
                    y = cy + (sin(angle3) * orbitBase * 0.95f).toFloat()
                )
                val pool3R = sphereR * (0.66f + physics.highEnergy * 0.30f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            c3.copy(alpha = (0.62f + physics.highEnergy * 0.28f).coerceIn(0f, 0.90f)),
                            c3.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = pool3Center,
                        radius = pool3R
                    ),
                    radius = pool3R,
                    center = pool3Center
                )

                // 3b. Three Flowing Cubic-Bezier Liquid Fluid Ribbons inside the glass dome
                val leftX = cx - sphereR * 1.18f
                val rightX = cx + sphereR * 1.18f
                val bottomY = cy + sphereR * 1.25f
                val spanW = rightX - leftX

                // Fluid Ribbon 1 (Deep Primary Current)
                val amp1 = sphereR * (0.14f + breath * 0.05f + physics.lowEnergy * 0.32f)
                val base1Y = cy + sphereR * (0.12f - active * 0.10f)
                val p1 = t * (1.8f + active * 2.4f)
                wavePath1.reset()
                wavePath1.moveTo(leftX, base1Y + sin(p1) * amp1)
                wavePath1.cubicTo(
                    leftX + spanW * 0.33f, base1Y - cos(p1 * 1.15f) * amp1 * 1.35f,
                    leftX + spanW * 0.66f, base1Y + sin(p1 * 0.92f + 1.4f) * amp1 * 1.35f,
                    rightX, base1Y - sin(p1 + 0.8f) * amp1
                )
                wavePath1.lineTo(rightX, bottomY)
                wavePath1.lineTo(leftX, bottomY)
                wavePath1.close()

                rotate(degrees = sin(t * 0.55f) * 14f, pivot = center) {
                    drawPath(
                        path = wavePath1,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                c1.copy(alpha = 0.44f + energy * 0.20f),
                                c2.copy(alpha = 0.26f),
                                Color.Transparent
                            ),
                            startY = base1Y - amp1,
                            endY = cy + sphereR
                        )
                    )
                    drawPath(
                        path = wavePath1,
                        color = Color.White.copy(alpha = 0.24f + energy * 0.22f),
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Fluid Ribbon 2 (Mid Swirling Cyan/Violet Silk Ribbon)
                val amp2 = sphereR * (0.12f + breath * 0.04f + physics.midEnergy * 0.34f)
                val base2Y = cy + sphereR * (0.02f - active * 0.06f)
                val p2 = -t * (2.2f + active * 2.9f) + 2.1f
                wavePath2.reset()
                wavePath2.moveTo(leftX, base2Y + cos(p2) * amp2)
                wavePath2.cubicTo(
                    leftX + spanW * 0.30f, base2Y + sin(p2 * 1.2f) * amp2 * 1.4f,
                    leftX + spanW * 0.70f, base2Y - cos(p2 * 0.88f + 1.0f) * amp2 * 1.35f,
                    rightX, base2Y + sin(p2) * amp2
                )
                wavePath2.lineTo(rightX, bottomY)
                wavePath2.lineTo(leftX, bottomY)
                wavePath2.close()

                rotate(degrees = -18f + cos(t * 0.65f) * 16f, pivot = center) {
                    drawPath(
                        path = wavePath2,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                c2.copy(alpha = 0.40f + energy * 0.22f),
                                c3.copy(alpha = 0.20f),
                                Color.Transparent
                            ),
                            startY = base2Y - amp2,
                            endY = cy + sphereR
                        )
                    )
                    drawPath(
                        path = wavePath2,
                        color = c3.copy(alpha = 0.36f + energy * 0.26f),
                        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Fluid Ribbon 3 (High-Frequency Luminous Caustic Filament)
                val amp3 = sphereR * (0.09f + physics.highEnergy * 0.30f)
                val base3Y = cy - sphereR * 0.06f
                val p3 = t * (2.9f + active * 3.6f) + 4.0f
                wavePath3.reset()
                wavePath3.moveTo(leftX, base3Y - sin(p3) * amp3)
                wavePath3.cubicTo(
                    leftX + spanW * 0.35f, base3Y + cos(p3 * 1.3f) * amp3 * 1.45f,
                    leftX + spanW * 0.65f, base3Y - sin(p3 * 1.05f) * amp3 * 1.45f,
                    rightX, base3Y + cos(p3) * amp3
                )
                rotate(degrees = 22f + sin(t * 0.78f) * 14f, pivot = center) {
                    drawPath(
                        path = wavePath3,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.36f + physics.highEnergy * 0.38f),
                                c3.copy(alpha = 0.50f + physics.highEnergy * 0.32f),
                                Color.Transparent
                            ),
                            startX = cx - sphereR,
                            endX = cx + sphereR
                        ),
                        style = Stroke(width = (1.6f + physics.highEnergy * 1.5f).dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // 3c. Translucent Inner Glass Depth Shading (thick refractive crystal rim shadow)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.68f to Color.Transparent,
                            0.92f to Color(0x45050812),
                            1.0f to Color(0x8804060E)
                        ),
                        center = center,
                        radius = sphereR
                    ),
                    radius = sphereR,
                    center = center
                )

                // 3d. Bottom-Right Internal Caustic Bounce Glow (light refracting out of glass sphere)
                val bounceCenter = Offset(cx + sphereR * 0.28f, cy + sphereR * 0.42f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.20f + physics.speechBlend * 0.18f),
                            c2.copy(alpha = 0.24f + energy * 0.16f),
                            Color.Transparent
                        ),
                        center = bounceCenter,
                        radius = sphereR * 0.58f
                    ),
                    radius = sphereR * 0.58f,
                    center = bounceCenter
                )

                // 3e. Curved Upper-Left Liquid Glass Specular Lens Highlight (signature iOS Liquid Glass sheen)
                val specCenter = Offset(cx - sphereR * 0.26f, cy - sphereR * 0.38f)
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.48f),
                            Color.White.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        startY = cy - sphereR * 0.88f,
                        endY = cy - sphereR * 0.08f
                    ),
                    topLeft = Offset(cx - sphereR * 0.68f, cy - sphereR * 0.86f),
                    size = Size(sphereR * 1.18f, sphereR * 0.62f)
                )
                // Crisp secondary specular glass glint
                drawOval(
                    color = Color.White.copy(alpha = 0.56f),
                    topLeft = Offset(specCenter.x - sphereR * 0.18f, specCenter.y - sphereR * 0.22f),
                    size = Size(sphereR * 0.28f, sphereR * 0.13f)
                )
            }

            // 4. Chromatic Refractive Liquid Glass Rim & Razor Specular Bevel
            rotate(degrees = swirl * 0.6f, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colorStops = arrayOf(
                            0.00f to Color.White.copy(alpha = 0.52f),
                            0.22f to c1.copy(alpha = 0.88f),
                            0.50f to c2.copy(alpha = 0.72f),
                            0.76f to c3.copy(alpha = 0.82f),
                            1.00f to Color.White.copy(alpha = 0.52f)
                        ),
                        center = center
                    ),
                    radius = sphereR,
                    center = center,
                    style = Stroke(width = (1.9f + energy * 1.1f).dp.toPx())
                )
            }

            // Crisp static top-left glass edge catchlight
            drawArc(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.72f),
                        Color.White.copy(alpha = 0.06f)
                    ),
                    start = Offset(cx - sphereR, cy - sphereR),
                    end = Offset(cx + sphereR * 0.4f, cy + sphereR * 0.4f)
                ),
                startAngle = 195f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(cx - sphereR + 1.dp.toPx(), cy - sphereR + 1.dp.toPx()),
                size = Size((sphereR - 1.dp.toPx()) * 2f, (sphereR - 1.dp.toPx()) * 2f),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // 5. Direct Tactile Glass Tap Zone + Crisp Translucent Center Icon
        Box(
            modifier = Modifier
                .size(112.dp)
                .graphicsLayer {
                    val s = pressScaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .clickable(
                    enabled = !isSaving,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.35f)),
                    onClick = onClick
                )
                .testTag(buttonTestTag),
            contentAlignment = Alignment.Center
        ) {
            // Subtle frosted lens disc behind the Mic / Stop symbol so it stays razor-legible over bright caustics
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color(0x52090D18)),
                contentAlignment = Alignment.Center
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.6.dp,
                        modifier = Modifier.size(26.dp)
                    )
                } else {
                    AnimatedContent(
                        targetState = isActive,
                        transitionSpec = {
                            if (!smooth) {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                (scaleIn(spring(dampingRatio = 0.68f, stiffness = 480f), initialScale = 0.68f) +
                                    fadeIn(tween(150))) togetherWith
                                    (scaleOut(tween(110), targetScale = 0.68f) + fadeOut(tween(110)))
                            }
                        },
                        label = "liquidGlassIconMorph"
                    ) { active ->
                        Icon(
                            imageVector = if (active) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (active) "Stop recording" else "Start recording",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Sleek glowing rounded progress bar with a subtle GPU-drawn shimmer sheen gliding across
 * the filled progress track while AI summary generation is active so work visibly never stalls.
 */
@Composable
fun ShimmeringSummaryProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val colors = RecruitTapeTokens.colors
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val clampedProgress = progress.coerceIn(0.03f, 1f)

    val shimmerShift = if (smooth) {
        val transition = rememberInfiniteTransition(label = "summaryBarShimmer")
        transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerX"
        )
    } else {
        remember { mutableStateOf(0.5f) }
    }

    Canvas(
        modifier = modifier
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
    ) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        // Track
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = corner
        )

        val fillW = (size.width * clampedProgress).coerceAtLeast(size.height)
        val fillBrush = Brush.horizontalGradient(
            colors = listOf(colors.auroraPrimary, colors.auroraSecondary, colors.auroraPrimary),
            startX = 0f,
            endX = fillW
        )
        drawRoundRect(
            brush = fillBrush,
            size = Size(fillW, size.height),
            cornerRadius = corner
        )

        if (smooth && fillW > size.height * 2f) {
            val sheenCenter = shimmerShift.value * fillW
            val sheenHalfW = (fillW * 0.34f).coerceAtLeast(24.dp.toPx())
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.44f),
                        Color.Transparent
                    ),
                    startX = sheenCenter - sheenHalfW,
                    endX = sheenCenter + sheenHalfW
                ),
                size = Size(fillW, size.height),
                cornerRadius = corner
            )
        }
    }
}

/**
 * Amicro-inspired Rolling Odometer Clock: each changing digit smoothly rolls vertically
 * while unchanged digits and colons stay rock-steady in tabular monospace.
 */
@Composable
fun RollingClockText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        text.forEachIndexed { index, ch ->
            if (!smooth || ch == ':') {
                Text(
                    text = ch.toString(),
                    style = style,
                    color = color
                )
            } else {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(tween(190)) { h -> h / 2 } + fadeIn(tween(160))) togetherWith
                            (slideOutVertically(tween(170)) { h -> -h / 2 } + fadeOut(tween(130)))
                    },
                    label = "clockDigit_$index"
                ) { digit ->
                    Text(
                        text = digit.toString(),
                        style = style,
                        color = color
                    )
                }
            }
        }
    }
}

/**
 * Native Jetpack Compose port of `@amicro/download-button` (zero idle frame animations):
 * Morphs seamlessly across Idle -> Downloading (live liquid interior progress fill + tabular %)
 * -> Paused -> Verifying -> Ready (Use This Model) -> Active (emerald checkmark celebration).
 */
@Composable
fun MorphingDownloadButton(
    modelId: String,
    status: String,
    progress: Float,
    isActiveSelected: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onUseModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val smooth = uiPrefs.smoothAnimations
    val interaction = remember { MutableInteractionSource() }

    val isReady = status == ModelStatus.READY || status == ModelStatus.LOADED
    val isDownloading = status == ModelStatus.DOWNLOADING
    val isPaused = status == ModelStatus.PAUSED
    val isVerifying = status == ModelStatus.VERIFYING
    val isFailed = status == ModelStatus.FAILED

    val animatedProgress by animateFloatAsState(
        targetValue = when {
            isVerifying -> 1f
            isDownloading || isPaused -> progress.coerceIn(0.02f, 1f)
            else -> 0f
        },
        animationSpec = if (smooth) {
            spring(dampingRatio = 0.85f, stiffness = 240f)
        } else {
            tween(0)
        },
        label = "downloadFillProgress"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isReady && isActiveSelected -> colors.addedContainer
            isReady -> colors.studioAccent
            isDownloading || isPaused || isVerifying -> MaterialTheme.colorScheme.surfaceVariant
            isFailed -> colors.removedContainer
            else -> colors.studioAccent
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "dlBtnBg"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isReady && isActiveSelected -> colors.addedInk.copy(alpha = 0.55f)
            isDownloading -> colors.studioAccent.copy(alpha = 0.72f)
            isPaused -> colors.modifiedInk.copy(alpha = 0.55f)
            isFailed -> colors.removedInk.copy(alpha = 0.55f)
            else -> colors.studioAccent.copy(alpha = 0.35f)
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "dlBtnBorder"
    )

    val buttonTestTag = when {
        status == ModelStatus.NOT_DOWNLOADED || isFailed -> "download_model_$modelId"
        isDownloading -> "pause_model_$modelId"
        isPaused -> "resume_model_$modelId"
        isReady && !isActiveSelected -> "use_model_$modelId"
        isReady && isActiveSelected -> "active_model_$modelId"
        else -> "verifying_model_$modelId"
    }

    val isClickable = !(isVerifying || (isReady && isActiveSelected))

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pressScale(interaction, pressedScale = 0.96f)
            .testTag(buttonTestTag),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.2.dp, borderColor),
        interactionSource = interaction,
        enabled = isClickable,
        onClick = {
            if (uiPrefs.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            when {
                status == ModelStatus.NOT_DOWNLOADED || isFailed || isPaused -> onDownload()
                isDownloading -> onPause()
                isReady && !isActiveSelected -> onUseModel()
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Live liquid horizontal fill sweeping smoothly inside the capsule during download/pause
            if (isDownloading || isPaused || isVerifying) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction = animatedProgress)
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isPaused) {
                                    listOf(
                                        colors.modifiedInk.copy(alpha = 0.24f),
                                        colors.modifiedInk.copy(alpha = 0.42f)
                                    )
                                } else {
                                    listOf(
                                        colors.auroraPrimary.copy(alpha = 0.28f),
                                        colors.auroraSecondary.copy(alpha = 0.42f)
                                    )
                                }
                            )
                        )
                )
            }

            // Morphing icon + label foreground
            AnimatedContent(
                targetState = Triple(status, isActiveSelected, (animatedProgress * 100).toInt()),
                transitionSpec = {
                    if (!smooth || targetState.first == initialState.first) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.92f)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.94f))
                    }
                },
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
                label = "dlButtonContentMorph"
            ) { (curStatus, curActive, pct) ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        curStatus == ModelStatus.NOT_DOWNLOADED -> {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = colors.onStudioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Download Model",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onStudioAccent
                            )
                        }

                        curStatus == ModelStatus.FAILED -> {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = colors.removedInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Retry Download",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.removedInk
                            )
                        }

                        curStatus == ModelStatus.DOWNLOADING -> {
                            Icon(
                                imageVector = Icons.Default.Pause,
                                contentDescription = "Pause download",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Downloading · $pct%",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        curStatus == ModelStatus.PAUSED -> {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Resume download",
                                tint = colors.modifiedInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Resume · $pct%",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.modifiedInk
                            )
                        }

                        curStatus == ModelStatus.VERIFYING -> {
                            CircularProgressIndicator(
                                color = colors.studioAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Verifying & Extracting…",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        (curStatus == ModelStatus.READY || curStatus == ModelStatus.LOADED) && !curActive -> {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.onStudioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Use This Model",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onStudioAccent
                            )
                        }

                        else -> {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.addedInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Active Engine",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.addedInk
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Amicro-inspired Morphing Copy Button: springs into an emerald checkmark + "Copied!"
 * state for 1.8 seconds upon tap so copy feedback feels tactile and alive.
 */
@Composable
fun MorphingCopyButton(
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    idleLabel: String = "Copy Notes"
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val smooth = uiPrefs.smoothAnimations
    var copied by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val bg by animateColorAsState(
        targetValue = if (copied) colors.addedContainer else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyBg"
    )
    val fg by animateColorAsState(
        targetValue = if (copied) colors.addedInk else MaterialTheme.colorScheme.onBackground,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyFg"
    )
    val border by animateColorAsState(
        targetValue = if (copied) colors.addedInk.copy(alpha = 0.55f) else colors.hairlineStrong,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyBorder"
    )

    Surface(
        modifier = modifier
            .height(46.dp)
            .pressScale(interaction, pressedScale = 0.95f),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        interactionSource = interaction,
        onClick = {
            if (uiPrefs.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onCopy()
            copied = true
        }
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                if (!smooth) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (scaleIn(spring(dampingRatio = 0.65f, stiffness = 480f), initialScale = 0.85f) +
                        fadeIn(tween(150))) togetherWith
                        (scaleOut(tween(110), targetScale = 0.85f) + fadeOut(tween(110)))
                }
            },
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
            label = "morphCopyState"
        ) { isCopied ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = if (isCopied) Icons.Default.Check else Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isCopied) "Copied!" else idleLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}
