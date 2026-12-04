package com.example.ui.components

import android.content.Context
import android.os.PowerManager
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.audio.LiveAudioLevel
import com.example.data.ModelStatus
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.ActiveBackgroundTask
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Architectural Monochrome Hairline Canvas Backdrop.
 * Provides a calm, zero-haze studio surface with an ultra-subtle top hairline light sheen
 * so crisp 1dp borders, isometric line figures, and editorial typography command full clarity.
 */
@Composable
fun AmbientStudioBackground(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val onBgColor = MaterialTheme.colorScheme.onBackground
    val hairline = RecruitTapeTokens.colors.hairline
    val isDark = RecruitTapeTokens.prefs.isDarkTheme

    CompositionLocalProvider(LocalContentColor provides onBgColor) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bgColor)
                .drawWithCache {
                    val topSheenAlpha = (if (isDark) 0.14f else 0.24f) * intensity.coerceIn(0f, 1.2f)
                    val topBrush = Brush.verticalGradient(
                        colors = listOf(
                            hairline.copy(alpha = topSheenAlpha),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = (size.height * 0.22f).coerceAtLeast(1f)
                    )
                    onDrawBehind {
                        drawRect(brush = topBrush)
                    }
                },
            content = content
        )
    }
}

/**
 * Plain non-Compose mutable water-physics state for the Siri Liquid Glass Orb.
 * Spring-damped fluid momentum + multi-harmonic wave phase stay strictly outside Compose Snapshot
 * state -> 0 recompositions/sec with silky, realistic water inertia.
 */
private class LiquidGlassOrbPhysics {
    var timeSec: Float = 0f
    var waterPhase: Float = 0f
    var swirlAngle: Float = 0f
    var smoothEnergy: Float = 0f
    var lowEnergy: Float = 0f
    var midEnergy: Float = 0f
    var highEnergy: Float = 0f
    var activeBlend: Float = 0f
    var pausedBlend: Float = 0f
    var speechBlend: Float = 0f
    // Spring-damped slosh tilt & surface surge for authentic liquid water inertia
    var fillLevel: Float = 0.56f
    var sloshAngleDeg: Float = 0f
    var sloshVelocity: Float = 0f
    var rippleStrength: Float = 0.14f
    var recordingPulsePhase: Float = 0f
}

/**
 * Geometry- and theme-keyed cache of static GPU brushes & sphere clip path for [SiriLiquidGlassOrb].
 * Eliminates 6+ Brush/List/Array allocations per frame during active 90Hz/120Hz/144Hz rendering.
 */
private class OrbStaticShaderCache {
    var sphereR: Float = -1f
    var cx: Float = -1f
    var cy: Float = -1f
    var isDark: Boolean = true
    var c1: Color = Color.Unspecified
    var c2: Color = Color.Unspecified
    var c3: Color = Color.Unspecified

    val clipSpherePath: Path = Path()
    var glassChamberBrush: Brush? = null
    var depthVignetteBrush: Brush? = null
    var domeSpecularBrush: Brush? = null
    var rimHighlightBrush: Brush? = null
    var sweepRimBrush: Brush? = null

    fun ensureUpdated(
        cx: Float,
        cy: Float,
        sphereR: Float,
        isDark: Boolean,
        c1: Color,
        c2: Color,
        c3: Color
    ) {
        val geomChanged = this.sphereR != sphereR || this.cx != cx || this.cy != cy
        val themeChanged = this.isDark != isDark
        val colorsChanged = this.c1 != c1 || this.c2 != c2 || this.c3 != c3
        if (!geomChanged && !themeChanged && !colorsChanged && glassChamberBrush != null) return

        this.cx = cx
        this.cy = cy
        this.sphereR = sphereR
        this.isDark = isDark
        this.c1 = c1
        this.c2 = c2
        this.c3 = c3
        val center = Offset(cx, cy)

        if (geomChanged) {
            clipSpherePath.reset()
            clipSpherePath.addOval(
                Rect(
                    left = cx - sphereR,
                    top = cy - sphereR,
                    right = cx + sphereR,
                    bottom = cy + sphereR
                )
            )
            depthVignetteBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.66f to Color.Transparent,
                    0.90f to Color(0x40050814),
                    1.0f to Color(0x8A030610)
                ),
                center = center,
                radius = sphereR
            )
            domeSpecularBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.46f),
                    Color.White.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                startY = cy - sphereR * 0.89f,
                endY = cy - sphereR * 0.12f
            )
            rimHighlightBrush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f),
                    Color.White.copy(alpha = 0.05f)
                ),
                start = Offset(cx - sphereR, cy - sphereR),
                end = Offset(cx + sphereR * 0.35f, cy + sphereR * 0.35f)
            )
        }

        if (geomChanged || themeChanged) {
            val glassTop = if (isDark) Color(0xCC0A0F1E) else Color(0xD8151F38)
            val glassMid = if (isDark) Color(0xE610182E) else Color(0xE81C294A)
            val glassBottom = if (isDark) Color(0xF2151E38) else Color(0xF2202E54)
            glassChamberBrush = Brush.verticalGradient(
                colors = listOf(glassTop, glassMid, glassBottom),
                startY = cy - sphereR,
                endY = cy + sphereR
            )
        }

        if (geomChanged || colorsChanged) {
            sweepRimBrush = Brush.sweepGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = 0.50f),
                    0.24f to c1.copy(alpha = 0.82f),
                    0.52f to c2.copy(alpha = 0.68f),
                    0.78f to c3.copy(alpha = 0.78f),
                    1.00f to Color.White.copy(alpha = 0.50f)
                ),
                center = center
            )
        }
    }
}

/**
 * Helper that writes a smooth, continuous organic water surface polygon into a pre-allocated [Path]
 * using quadratic midpoint smoothing (zero allocations, zero hard wireframe lines).
 */
private fun buildWaterBodyPath(
    path: Path,
    leftX: Float,
    rightX: Float,
    bottomY: Float,
    surfaceY: Float,
    waveAmp: Float,
    phase: Float,
    freq1: Float,
    freq2: Float,
    tiltSlope: Float,
    steps: Int = 22
) {
    path.reset()
    val width = rightX - leftX
    val invSteps = 1f / steps

    fun sampleY(i: Int): Float {
        val u = i * invSteps
        val centered = u - 0.5f
        val theta1 = u * freq1 + phase
        val theta2 = u * freq2 - phase * 1.37f + 1.15f
        val theta3 = u * (freq1 * 2.15f) + phase * 1.85f
        val wave = (sin(theta1) * 0.56f + cos(theta2) * 0.30f + sin(theta3) * 0.14f) * waveAmp
        return surfaceY + centered * tiltSlope + wave
    }

    val y0 = sampleY(0)
    path.moveTo(leftX, y0)
    var prevX = leftX
    var prevY = y0
    for (i in 1..steps) {
        val curX = leftX + width * (i * invSteps)
        val curY = sampleY(i)
        val midX = (prevX + curX) * 0.5f
        val midY = (prevY + curY) * 0.5f
        path.quadraticTo(prevX, prevY, midX, midY)
        prevX = curX
        prevY = curY
    }
    path.lineTo(rightX, prevY)
    path.lineTo(rightX, bottomY)
    path.lineTo(leftX, bottomY)
    path.close()
}

/**
 * Translucent Siri-Style Liquid Glass Orb filled with Realistic Swirling Water (0 recompositions/sec).
 *
 * - Zero hard wireframe wave lines: renders 3 translucent volumetric water bodies overlapping with
 *   subsurface color refraction, soft glossy water meniscus glow, underwater caustic light pools,
 *   gently rising micro-bubbles, and curved 3D liquid glass optics.
 * - Spring-damped water inertia reacts fluidly and seamlessly when recording starts, speech rises,
 *   or voices quiet down.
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

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val currentRecording by rememberUpdatedState(isRecording)
    val currentPaused by rememberUpdatedState(isPaused)
    val currentSpeech by rememberUpdatedState(isSpeechDetected)
    val currentPressed by rememberUpdatedState(isPressed)
    val currentProvider by rememberUpdatedState(audioLevelProvider)

    val physics = remember { LiquidGlassOrbPhysics() }
    // Single frame ticker read ONLY inside Canvas draw scope & graphicsLayer -> 0 recompositions/sec!
    val frameTick = remember { mutableLongStateOf(0L) }

    // Pre-allocated reusable Path & static shader cache -> minimal allocations per frame
    val shaderCache = remember { OrbStaticShaderCache() }
    val waterBackPath = remember { Path() }
    val waterMidPath = remember { Path() }
    val waterFrontPath = remember { Path() }

    LaunchedEffect(smooth, lifecycleOwner) {
        if (!smooth) {
            physics.timeSec = 0f
            physics.waterPhase = 0f
            physics.swirlAngle = 0f
            physics.smoothEnergy = 0f
            physics.lowEnergy = 0f
            physics.midEnergy = 0f
            physics.highEnergy = 0f
            physics.activeBlend = if (currentRecording) 1f else 0f
            physics.pausedBlend = if (currentPaused) 1f else 0f
            physics.fillLevel = if (currentRecording) 0.66f else 0.56f
            physics.sloshAngleDeg = 0f
            physics.rippleStrength = 0.14f
            frameTick.longValue = frameTick.longValue + 1L
            return@LaunchedEffect
        }
        // Automatically halts frame loop when app is backgrounded or screen turns off (0% GPU/CPU drain)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            var lastRenderCommitNanos = 0L
            var lastPowerCheckNanos = 0L
            var isPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)

            while (true) {
                withFrameNanos { frameNanos ->
                    if (frameNanos - lastPowerCheckNanos > 2_000_000_000L) {
                        lastPowerCheckNanos = frameNanos
                        isPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
                    }

                    val rec = currentRecording
                    val paused = currentPaused
                    val pressed = currentPressed

                    // Adaptive Refresh Rate Pacing:
                    // - Active (recording or pressed): unlocked native display Hz (60/90/120/144Hz)
                    // - Idle / Paused: low-power ~28fps cadence (~16fps in Power Saver) so LTPO steps down
                    val minFrameIntervalNs = when {
                        rec || pressed -> if (isPowerSave) 16_000_000L else 0L
                        isPowerSave -> 62_000_000L
                        else -> 35_000_000L
                    }
                    if (minFrameIntervalNs > 0L &&
                        lastRenderCommitNanos != 0L &&
                        (frameNanos - lastRenderCommitNanos) < minFrameIntervalNs
                    ) {
                        return@withFrameNanos
                    }

                    val dt = if (lastNanos == 0L) {
                        0.016f
                    } else {
                        ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    }
                    lastNanos = frameNanos
                    lastRenderCommitNanos = frameNanos
                    physics.timeSec += dt

                    val speech = currentSpeech

                val blendRate = (dt * 4.8f).coerceIn(0f, 1f)
                physics.activeBlend += ((if (rec) 1f else 0f) - physics.activeBlend) * blendRate
                physics.pausedBlend += ((if (paused) 1f else 0f) - physics.pausedBlend) * blendRate
                physics.speechBlend += ((if (rec && speech) 1f else 0f) - physics.speechBlend) * (dt * 6.0f).coerceIn(0f, 1f)

                val sample = if (rec) currentProvider() else LiveAudioLevel()
                val rawAmp = if (rec) {
                    val floor = if (speech) 0.22f else 0.08f
                    sample.amplitude.coerceIn(0f, 1f).coerceAtLeast(floor)
                } else {
                    0f
                }

                // Ultra-silky fluid envelope (smooth attack, languid water settle)
                val ampRate = if (rawAmp > physics.smoothEnergy) {
                    (dt * 9.5f).coerceIn(0f, 1f)
                } else {
                    (dt * 3.2f).coerceIn(0f, 1f)
                }
                physics.smoothEnergy += (rawAmp - physics.smoothEnergy) * ampRate

                val bandRate = (dt * 7.0f).coerceIn(0f, 1f)
                val targetLow = if (rec) sample.lowBand.coerceIn(0f, 1f).coerceAtLeast(rawAmp * 0.72f) else 0f
                val targetMid = if (rec) sample.midBand.coerceIn(0f, 1f).coerceAtLeast(rawAmp * 0.76f) else 0f
                val targetHigh = if (rec) sample.highBand.coerceIn(0f, 1f).coerceAtLeast(rawAmp * 0.68f) else 0f
                physics.lowEnergy += (targetLow - physics.lowEnergy) * bandRate
                physics.midEnergy += (targetMid - physics.midEnergy) * bandRate
                physics.highEnergy += (targetHigh - physics.highEnergy) * bandRate

                // Smooth water fill level rises organically when recording & speaking
                val targetFill = when {
                    rec -> (0.64f + physics.smoothEnergy * 0.16f).coerceIn(0.58f, 0.82f)
                    paused -> 0.52f
                    else -> 0.56f + sin(physics.timeSec * 0.9f) * 0.02f
                }
                physics.fillLevel += (targetFill - physics.fillLevel) * (dt * 3.6f).coerceIn(0f, 1f)

                // Harmonic spring-damped liquid slosh inertia (authentic water rocking inside glass)
                val targetSlosh = if (rec) {
                    sin(physics.timeSec * 2.1f) * (6.5f + physics.smoothEnergy * 11f) +
                        (physics.lowEnergy - physics.highEnergy) * 14f
                } else if (paused) {
                    sin(physics.timeSec * 0.7f) * 1.8f
                } else {
                    sin(physics.timeSec * 1.05f) * 4.2f
                }
                val springForce = (targetSlosh - physics.sloshAngleDeg) * 18f
                physics.sloshVelocity = (physics.sloshVelocity + springForce * dt) * (1f - (dt * 4.4f).coerceIn(0f, 0.5f))
                physics.sloshAngleDeg = (physics.sloshAngleDeg + physics.sloshVelocity * dt).coerceIn(-18f, 18f)

                // Smooth ripple energy
                val targetRipple = when {
                    rec -> 0.24f + physics.smoothEnergy * 0.76f
                    paused -> 0.08f
                    else -> 0.14f
                }
                physics.rippleStrength += (targetRipple - physics.rippleStrength) * (dt * 4.5f).coerceIn(0f, 1f)

                // Continuous fluid flow clocks
                val flowSpeed = when {
                    rec -> 2.35f + physics.smoothEnergy * 3.1f
                    paused -> 0.65f
                    else -> 1.15f
                }
                physics.waterPhase += flowSpeed * dt

                val swirlSpeed = when {
                    rec -> 28f + physics.smoothEnergy * 54f
                    paused -> 7f
                    else -> 14f
                }
                physics.swirlAngle = (physics.swirlAngle + swirlSpeed * dt) % 360f

                if (physics.activeBlend > 0.01f) {
                    physics.recordingPulsePhase = (physics.recordingPulsePhase + dt * (0.48f + physics.smoothEnergy * 0.32f)) % 1f
                }

                frameTick.longValue = frameNanos
                }
            }
        }
    }

    val auroraA = colors.auroraPrimary
    val auroraB = colors.auroraSecondary
    val auroraC = colors.auroraTertiary
    val pausedColor = colors.modifiedInk

    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed && smooth) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 460f),
        label = "liquidOrbPress"
    )

    Box(
        modifier = modifier.size(152.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val _tick = frameTick.longValue
                    val buoyancyScale = 1f + physics.smoothEnergy * 0.032f * physics.activeBlend
                    val totalScale = pressScaleState.value * buoyancyScale
                    scaleX = totalScale
                    scaleY = totalScale
                }
        ) {
            val _tick = frameTick.longValue

            val cx = size.width / 2f
            val cy = size.height / 2f
            val center = Offset(cx, cy)
            val sphereR = 54.dp.toPx()
            val maxR = size.minDimension / 2f

            val t = physics.timeSec
            val phase = physics.waterPhase
            val swirl = physics.swirlAngle
            val energy = physics.smoothEnergy
            val active = physics.activeBlend
            val ripple = physics.rippleStrength
            val breath = if (smooth) 0.5f + 0.5f * sin(t * (2f * PI.toFloat() / 4.6f)) else 0.5f

            val c1 = if (isPaused) pausedColor else auroraA
            val c2 = if (isPaused) pausedColor.copy(alpha = 0.78f) else auroraB
            val c3 = if (isPaused) auroraC.copy(alpha = 0.58f) else auroraC

            shaderCache.ensureUpdated(cx, cy, sphereR, isDark, c1, c2, c3)

            // 1. Soft Ambient Caustic Glow beneath the Glass Sphere
            val haloR = (sphereR + 13.dp.toPx() + breath * 4.dp.toPx() + energy * 14.dp.toPx()).coerceAtMost(maxR)
            val haloAlpha = ((if (isDark) 0.28f else 0.20f) + breath * 0.07f + energy * 0.24f).coerceIn(0f, 0.62f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c1.copy(alpha = haloAlpha),
                        c2.copy(alpha = haloAlpha * 0.42f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = haloR
                ),
                radius = haloR,
                center = center
            )

            // 1b. Silky Expanding Translucent Breath Halo while actively recording (soft mist, never harsh)
            if (active > 0.02f && smooth) {
                val p = physics.recordingPulsePhase
                val easeOut = 1f - (1f - p) * (1f - p)
                val pulseR = sphereR + 2.dp.toPx() + easeOut * (maxR - sphereR - 2.dp.toPx())
                val pulseAlpha = ((1f - p) * (1f - p) * (0.20f + energy * 0.34f) * active).coerceIn(0f, 0.52f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.72f to Color.Transparent,
                            0.90f to c1.copy(alpha = pulseAlpha),
                            0.97f to c2.copy(alpha = pulseAlpha * 0.7f),
                            1.00f to Color.Transparent
                        ),
                        center = center,
                        radius = pulseR
                    ),
                    radius = pulseR,
                    center = center
                )
            }

            // 2. Translucent Crystal Glass Chamber Base (cached GPU shader)
            shaderCache.glassChamberBrush?.let { glassBrush ->
                drawCircle(
                    brush = glassBrush,
                    radius = sphereR,
                    center = center
                )
            }

            // 3. Realistic Volumetric Translucent Water Inside the Glass Sphere
            clipPath(shaderCache.clipSpherePath) {
                val leftX = cx - sphereR * 1.18f
                val rightX = cx + sphereR * 1.18f
                val bottomY = cy + sphereR * 1.24f
                val waterSurfaceBaseY = cy + sphereR * (1f - 2f * physics.fillLevel)
                val sloshTiltPx = sin(Math.toRadians(physics.sloshAngleDeg.toDouble())).toFloat() * sphereR * 0.58f

                // Subtle colored ambient vapor refraction in the upper glass dome
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            c2.copy(alpha = 0.16f + energy * 0.12f),
                            c1.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(cx - sphereR * 0.12f, waterSurfaceBaseY - sphereR * 0.18f),
                        radius = sphereR * 0.95f
                    ),
                    radius = sphereR * 0.95f,
                    center = Offset(cx - sphereR * 0.12f, waterSurfaceBaseY - sphereR * 0.18f)
                )

                // 3a. Back Deep Water Layer (deep translucent jewel-toned volume)
                val backWaveAmp = sphereR * (0.045f + ripple * 0.095f + physics.lowEnergy * 0.04f)
                buildWaterBodyPath(
                    path = waterBackPath,
                    leftX = leftX,
                    rightX = rightX,
                    bottomY = bottomY,
                    surfaceY = waterSurfaceBaseY - sphereR * 0.055f,
                    waveAmp = backWaveAmp,
                    phase = -phase * 0.78f + 1.4f,
                    freq1 = 5.4f,
                    freq2 = 8.8f,
                    tiltSlope = -sloshTiltPx * 0.65f
                )
                drawPath(
                    path = waterBackPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            c2.copy(alpha = 0.56f + energy * 0.14f),
                            c1.copy(alpha = 0.48f + energy * 0.14f),
                            c2.copy(alpha = 0.68f)
                        ),
                        startY = waterSurfaceBaseY - sphereR * 0.16f,
                        endY = cy + sphereR
                    )
                )

                // 3b. Mid Swirling Translucent Water Current (chromatic liquid depth overlap)
                val midWaveAmp = sphereR * (0.050f + ripple * 0.115f + physics.midEnergy * 0.045f)
                buildWaterBodyPath(
                    path = waterMidPath,
                    leftX = leftX,
                    rightX = rightX,
                    bottomY = bottomY,
                    surfaceY = waterSurfaceBaseY + sphereR * 0.01f,
                    waveAmp = midWaveAmp,
                    phase = phase * 1.02f + 0.35f,
                    freq1 = 6.2f,
                    freq2 = 10.4f,
                    tiltSlope = sloshTiltPx * 0.85f
                )
                drawPath(
                    path = waterMidPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            c1.copy(alpha = 0.62f + energy * 0.18f),
                            c3.copy(alpha = 0.44f + energy * 0.16f),
                            c2.copy(alpha = 0.62f)
                        ),
                        start = Offset(cx - sphereR * 0.7f, waterSurfaceBaseY - sphereR * 0.1f),
                        end = Offset(cx + sphereR * 0.7f, cy + sphereR)
                    )
                )

                // 3c. Underwater Refracted Caustic Light Pools (soft moving light under the water surface)
                val causticAngle1 = Math.toRadians(swirl.toDouble())
                val causticAngle2 = Math.toRadians((-swirl * 0.85f + 140f).toDouble())
                val causticY = (waterSurfaceBaseY + sphereR * 0.48f).coerceAtMost(cy + sphereR * 0.65f)
                val caustic1 = Offset(
                    x = cx + (cos(causticAngle1) * sphereR * 0.36f).toFloat(),
                    y = causticY + (sin(causticAngle1) * sphereR * 0.16f).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            c3.copy(alpha = 0.44f + physics.highEnergy * 0.28f),
                            c1.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = caustic1,
                        radius = sphereR * (0.58f + energy * 0.18f)
                    ),
                    radius = sphereR * (0.58f + energy * 0.18f),
                    center = caustic1
                )
                val caustic2 = Offset(
                    x = cx + (cos(causticAngle2) * sphereR * 0.34f).toFloat(),
                    y = causticY - sphereR * 0.08f + (sin(causticAngle2) * sphereR * 0.14f).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f + physics.speechBlend * 0.20f),
                            c2.copy(alpha = 0.26f),
                            Color.Transparent
                        ),
                        center = caustic2,
                        radius = sphereR * (0.48f + physics.midEnergy * 0.18f)
                    ),
                    radius = sphereR * (0.48f + physics.midEnergy * 0.18f),
                    center = caustic2
                )

                // 3d. Front Liquid Water Body with Glossy Meniscus Shimmer (NO harsh stroked lines!)
                val frontWaveAmp = sphereR * (0.042f + ripple * 0.105f + physics.highEnergy * 0.04f)
                buildWaterBodyPath(
                    path = waterFrontPath,
                    leftX = leftX,
                    rightX = rightX,
                    bottomY = bottomY,
                    surfaceY = waterSurfaceBaseY + sphereR * 0.055f,
                    waveAmp = frontWaveAmp,
                    phase = phase * 1.24f + 2.7f,
                    freq1 = 6.8f,
                    freq2 = 11.6f,
                    tiltSlope = sloshTiltPx
                )
                drawPath(
                    path = waterFrontPath,
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.White.copy(alpha = 0.34f + energy * 0.22f),
                            0.11f to c3.copy(alpha = 0.56f + energy * 0.18f),
                            0.38f to c1.copy(alpha = 0.68f + energy * 0.14f),
                            1.00f to c2.copy(alpha = 0.84f)
                        ),
                        startY = waterSurfaceBaseY - frontWaveAmp,
                        endY = cy + sphereR
                    )
                )

                // 3e. Delicate Translucent Rising Micro-Bubbles inside the water volume
                if (smooth) {
                    val bubbleSpeed = 0.22f + active * 0.24f + energy * 0.28f
                    for (b in 0 until 5) {
                        val seed = b * 0.21f + 0.07f
                        val life = (t * bubbleSpeed * (0.85f + (b % 3) * 0.18f) + seed) % 1f
                        val bubbleBottom = cy + sphereR * 0.88f
                        val bubbleTop = waterSurfaceBaseY + sphereR * 0.08f
                        val by = bubbleBottom - life * (bubbleBottom - bubbleTop).coerceAtLeast(10f)
                        val bx = cx + sin(t * (1.3f + b * 0.35f) + b * 1.9f) * sphereR * (0.48f - (b % 2) * 0.14f)
                        val bRadius = (1.6f + (b % 3) * 0.75f).dp.toPx() * (0.75f + energy * 0.35f)
                        // Soft fade-in at bottom & dissolve right before surface
                        val fade = (sin(life * PI.toFloat())).coerceIn(0f, 1f)
                        val bAlpha = fade * (0.28f + active * 0.24f + energy * 0.20f)
                        if (by > waterSurfaceBaseY + bRadius) {
                            drawCircle(
                                color = Color.White.copy(alpha = bAlpha),
                                radius = bRadius,
                                center = Offset(bx, by)
                            )
                        }
                    }
                }

                // 3f. 3D Spherical Glass Depth Vignette & Bottom Refracted Caustic Light (cached)
                shaderCache.depthVignetteBrush?.let { vignette ->
                    drawCircle(
                        brush = vignette,
                        radius = sphereR,
                        center = center
                    )
                }

                // Bottom-right concentrated light refraction through water lens
                val bounceCenter = Offset(cx + sphereR * 0.24f, cy + sphereR * 0.56f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.26f + physics.speechBlend * 0.18f),
                            c3.copy(alpha = 0.24f + energy * 0.16f),
                            Color.Transparent
                        ),
                        center = bounceCenter,
                        radius = sphereR * 0.54f
                    ),
                    radius = sphereR * 0.54f,
                    center = bounceCenter
                )

                // Curved Upper-Left Liquid Glass Dome Specular Reflection (cached)
                shaderCache.domeSpecularBrush?.let { specular ->
                    drawOval(
                        brush = specular,
                        topLeft = Offset(cx - sphereR * 0.66f, cy - sphereR * 0.87f),
                        size = Size(sphereR * 1.16f, sphereR * 0.58f)
                    )
                }
                // Crisp wet-glass pinpoint catchlight
                drawOval(
                    color = Color.White.copy(alpha = 0.58f),
                    topLeft = Offset(cx - sphereR * 0.44f, cy - sphereR * 0.60f),
                    size = Size(sphereR * 0.26f, sphereR * 0.12f)
                )
            }

            // 4. Chromatic Liquid Glass Rim Refraction (cached sweep shader)
            shaderCache.sweepRimBrush?.let { sweepBrush ->
                rotate(degrees = swirl * 0.55f, pivot = center) {
                    drawCircle(
                        brush = sweepBrush,
                        radius = sphereR,
                        center = center,
                        style = Stroke(width = (1.8f + energy * 0.9f).dp.toPx())
                    )
                }
            }

            // Static crisp upper-left glass rim highlight arc (cached)
            shaderCache.rimHighlightBrush?.let { rimBrush ->
                drawArc(
                    brush = rimBrush,
                    startAngle = 198f,
                    sweepAngle = 112f,
                    useCenter = false,
                    topLeft = Offset(cx - sphereR + 1.dp.toPx(), cy - sphereR + 1.dp.toPx()),
                    size = Size((sphereR - 1.dp.toPx()) * 2f, (sphereR - 1.dp.toPx()) * 2f),
                    style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round)
                )
            }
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
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0x4A080C18)),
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
                                (scaleIn(spring(dampingRatio = 0.68f, stiffness = 460f), initialScale = 0.68f) +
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
 * Compact Fluid Wave Progress Track:
 * Renders a sculpted pill track filled with a living dual-harmonic liquid wave surface,
 * subtle specular top sheen, and a soft luminous meniscus riding proportionally to progress.
 */
@Composable
fun ShimmeringSummaryProgressBar(
    progress: Float?,
    isIndeterminate: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val powerSave = remember(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
    }
    val smooth = RecruitTapeTokens.prefs.smoothAnimations && !powerSave
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val colors = RecruitTapeTokens.colors
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.90f else 0.92f)
    val trackBorderColor = colors.hairlineStrong.copy(alpha = if (isDark) 0.36f else 0.50f)

    val wavePhase = if (smooth) {
        val transition = rememberInfiniteTransition(label = "fluidWavePhase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveAngle"
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    val sheenShift = if (smooth) {
        val transition = rememberInfiniteTransition(label = "fluidWaveSheen")
        transition.animateFloat(
            initialValue = -0.30f,
            targetValue = 1.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isIndeterminate) 1300 else 2100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sheenX"
        )
    } else {
        remember { mutableStateOf(0.5f) }
    }

    Canvas(
        modifier = modifier
            .height(16.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        val h = size.height
        val w = size.width
        val corner = CornerRadius(h / 2f, h / 2f)

        // Sculpted capsule track
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = corner
        )

        val outerClip = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = corner
                )
            )
        }

        if (isIndeterminate || progress == null) {
            clipPath(outerClip) {
                val pillW = (w * 0.38f).coerceAtLeast(h * 3f)
                val travel = w + pillW
                val startX = ((sheenShift.value + 0.30f) / 1.60f).coerceIn(0f, 1f) * travel - pillW
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            colors.studioAccent.copy(alpha = 0.16f),
                            colors.studioAccent,
                            colors.auroraSecondary,
                            colors.studioAccent.copy(alpha = 0.16f)
                        ),
                        startX = startX,
                        endX = startX + pillW
                    ),
                    topLeft = Offset(startX.coerceIn(0f, w), 0f),
                    size = Size(
                        ((startX + pillW).coerceIn(0f, w) - startX.coerceIn(0f, w)).coerceAtLeast(0f),
                        h
                    ),
                    cornerRadius = corner
                )
            }
            drawRoundRect(
                color = trackBorderColor,
                size = size,
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx())
            )
            return@Canvas
        }

        val clampedProgress = progress.coerceIn(0.01f, 1f)
        val fillW = (w * clampedProgress).coerceIn(h * 0.65f, w)
        val phase = wavePhase.value

        clipPath(outerClip) {
            // 1. Primary liquid fill body with gently undulating vertical meniscus along the leading edge
            val meniscusPath = Path().apply {
                moveTo(0f, 0f)
                if (clampedProgress >= 0.992f) {
                    lineTo(w, 0f)
                    lineTo(w, h)
                } else {
                    val meniscusAmp = (h * 0.18f).coerceAtMost(3.dp.toPx())
                    val steps = 16
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val y = t * h
                        val edgeWave = sin(t * PI.toFloat() * 1.6f + phase) * meniscusAmp
                        val x = (fillW + edgeWave).coerceIn(h * 0.45f, w)
                        if (i == 0) lineTo(x, y) else lineTo(x, y)
                    }
                }
                lineTo(0f, h)
                close()
            }

            drawPath(
                path = meniscusPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        colors.studioAccent,
                        colors.studioAccent.copy(alpha = 0.90f),
                        colors.auroraSecondary.copy(alpha = 0.88f)
                    ),
                    startX = 0f,
                    endX = fillW.coerceAtLeast(1f)
                )
            )

            // 2. Layered dual-harmonic fluid ribbon waves flowing across the liquid body
            clipPath(meniscusPath) {
                val waveSamples = 28
                val waveLen = (w * 0.46f).coerceAtLeast(72.dp.toPx())

                // Back harmonic wave
                val backWave = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..waveSamples) {
                        val x = (i / waveSamples.toFloat()) * (fillW + 8f)
                        val theta = (x / waveLen) * (2.0 * PI).toFloat() - phase * 1.0f
                        val y = h * 0.50f + sin(theta) * (h * 0.19f)
                        lineTo(x, y)
                    }
                    lineTo(fillW + 8f, h)
                    close()
                }
                drawPath(
                    path = backWave,
                    color = Color.White.copy(alpha = if (isDark) 0.16f else 0.24f)
                )

                // Front faster harmonic wave
                val frontWave = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..waveSamples) {
                        val x = (i / waveSamples.toFloat()) * (fillW + 8f)
                        val theta = (x / (waveLen * 0.72f)) * (2.0 * PI).toFloat() + phase * 1.45f
                        val y = h * 0.58f + sin(theta) * (h * 0.15f)
                        lineTo(x, y)
                    }
                    lineTo(fillW + 8f, h)
                    close()
                }
                drawPath(
                    path = frontWave,
                    color = colors.auroraTertiary.copy(alpha = if (isDark) 0.22f else 0.18f)
                )

                // Soft travelling specular sheen along top glass rim
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.26f else 0.40f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = h * 0.48f
                    ),
                    size = Size(fillW + 6f, h * 0.48f)
                )

                if (smooth && fillW > h) {
                    val sheenCenter = sheenShift.value * fillW
                    val sheenHalfW = (fillW * 0.30f).coerceAtLeast(28.dp.toPx())
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (isDark) 0.28f else 0.38f),
                                Color.Transparent
                            ),
                            startX = sheenCenter - sheenHalfW,
                            endX = sheenCenter + sheenHalfW
                        ),
                        size = Size(fillW + 6f, h)
                    )
                }

                // Luminous droplet glow riding the leading wave crest
                if (clampedProgress < 0.992f) {
                    val tipCenter = Offset((fillW - h * 0.18f).coerceAtLeast(h * 0.3f), h * 0.5f)
                    val glowR = h * 0.95f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.55f else 0.65f),
                                Color.Transparent
                            ),
                            center = tipCenter,
                            radius = glowR
                        ),
                        radius = glowR,
                        center = tipCenter
                    )
                }
            }
        }

        // Crisp hairline capsule outline
        drawRoundRect(
            color = trackBorderColor,
            size = size,
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx())
        )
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
            isReady && isActiveSelected -> colors.studioAccentContainer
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
            isReady && isActiveSelected -> colors.studioAccent.copy(alpha = 0.58f)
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
                                tint = colors.studioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Active Engine",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.studioAccent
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
        targetValue = if (copied) colors.studioAccentContainer else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyBg"
    )
    val fg by animateColorAsState(
        targetValue = if (copied) colors.studioAccent else MaterialTheme.colorScheme.onBackground,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyFg"
    )
    val border by animateColorAsState(
        targetValue = if (copied) colors.studioAccent.copy(alpha = 0.55f) else colors.hairlineStrong,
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

/**
 * Minimal Floating Top Processing Pill shown cleanly across tabs whenever transcription or
 * AI summarization runs in the background. Uses a 48dp accessible hit area wrapping a sleek
 * 38dp smoked-glass capsule with an animated mini radial progress ring and tabular %.
 */
@Composable
fun FloatingProcessingTopPill(
    task: ActiveBackgroundTask,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val isDark = uiPrefs.isDarkTheme
    val smooth = uiPrefs.smoothAnimations
    val interaction = remember { MutableInteractionSource() }

    val animatedProgress by animateFloatAsState(
        targetValue = (task.progress ?: 0.25f).coerceIn(0.02f, 0.99f),
        animationSpec = tween(durationMillis = if (smooth) 160 else 0),
        label = "topPillProgress"
    )
    val indeterminateSweepAngle = if (smooth && task.progress == null) {
        val transition = rememberInfiniteTransition(label = "topPillIndeterminate")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "topPillAngle"
        )
    } else {
        remember { mutableStateOf(-90f) }
    }

    val pctLabel = task.progress?.let { "${(it * 100f).roundToInt().coerceIn(1, 99)}%" }
    val actionWord = if (task.isSummarizing) "Summarizing" else "Transcribing"
    val pillLabel = if (pctLabel != null) "$actionWord · $pctLabel" else "$actionWord…"

    val pillHeight = if (task.isLocalProcessing) 44.dp else 36.dp
    Box(
        modifier = modifier
            .height(48.dp)
            .pressScale(interaction, pressedScale = 0.95f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    if (uiPrefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                }
            )
            .testTag("floating_processing_top_pill"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.35f)),
            shadowElevation = if (isDark) 8.dp else 4.dp
        ) {
            Row(
                modifier = Modifier
                    .height(pillHeight)
                    .padding(start = 11.dp, end = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Crisp monochrome track + restrained single-accent radial ring
                Canvas(modifier = Modifier.size(18.dp)) {
                    val strokePx = 2.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = colors.hairlineStrong,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx)
                    )
                    val startAngle = if (task.progress == null) indeterminateSweepAngle.value else -90f
                    val sweep = if (task.progress == null) 105f else (animatedProgress * 360f).coerceAtLeast(14f)
                    drawArc(
                        color = colors.studioAccent,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = colors.studioAccent,
                        radius = 2.dp.toPx(),
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }

                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (task.isLocalProcessing) {
                        Text(
                            text = "Local AI · Phone may slow briefly",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Normal
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("floating_pill_local_slowdown_notice")
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "View active processing",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

