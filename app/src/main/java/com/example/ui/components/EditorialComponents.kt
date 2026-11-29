package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.VadSegmentEntity
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

import androidx.compose.ui.graphics.graphicsLayer

fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && smooth) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "pressScale"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

@Composable
fun LiveMiniEqualizer(
    color: Color = RecruitTapeTokens.colors.studioAccent,
    modifier: Modifier = Modifier
) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val transition = rememberInfiniteTransition(label = "miniEq")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq3"
    )
    val heights = if (smooth) listOf(bar1, bar2, bar3) else listOf(0.55f, 0.95f, 0.65f)

    Row(
        modifier = modifier.height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((12f * frac).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun CircularAudioPulseVisualizer(
    amplitude: Float,
    radialBands: List<Float>,
    isRecording: Boolean,
    isPaused: Boolean,
    isSpeechDetected: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit,
    buttonTestTag: String,
    modifier: Modifier = Modifier
) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val accent = RecruitTapeTokens.colors.studioAccent
    val onAccent = RecruitTapeTokens.colors.onStudioAccent
    val pausedInk = RecruitTapeTokens.colors.modifiedInk
    val hairlineStrong = RecruitTapeTokens.colors.hairlineStrong
    val isActive = isRecording || isPaused

    val smoothedAmplitude by animateFloatAsState(
        targetValue = if (isRecording) amplitude.coerceIn(0f, 1f) else 0f,
        animationSpec = if (smooth) {
            spring(dampingRatio = 0.72f, stiffness = 460f)
        } else {
            tween(0)
        },
        label = "circularAmp"
    )

    val ringAccentColor by animateColorAsState(
        targetValue = when {
            isRecording && isSpeechDetected -> accent
            isRecording -> accent.copy(alpha = 0.72f)
            isPaused -> pausedInk
            else -> hairlineStrong
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "ringAccentColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulseRingMotion")
    val idleBreath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idleBreath"
    )
    val ripplePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripplePhase"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val buttonContainerColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            accent
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "recordButtonBg"
    )
    val buttonIconTint by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            onAccent
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "recordButtonTint"
    )
    val buttonBreathScale by animateFloatAsState(
        targetValue = if (isRecording) 1.0f + (smoothedAmplitude * 0.06f) else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "recordButtonLiveScale"
    )

    Box(
        modifier = modifier.size(152.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val buttonRadius = 36.dp.toPx()
            val maxOuterRadius = (size.minDimension / 2f) - 4.dp.toPx()

            if (isRecording) {
                // Soft ambient acoustic halo behind the button
                val haloRadius = buttonRadius + 10.dp.toPx() + (smoothedAmplitude * 24.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringAccentColor.copy(alpha = 0.24f + smoothedAmplitude * 0.16f),
                            ringAccentColor.copy(alpha = 0.0f)
                        ),
                        center = center,
                        radius = haloRadius.coerceAtLeast(buttonRadius + 4.dp.toPx())
                    ),
                    radius = haloRadius,
                    center = center
                )

                // Expanding concentric acoustic pulse rings
                if (smooth) {
                    val pulse1Radius = buttonRadius + 8.dp.toPx() + ripplePhase * (maxOuterRadius - buttonRadius - 8.dp.toPx())
                    val pulse1Alpha = ((1f - ripplePhase) * (0.28f + smoothedAmplitude * 0.42f)).coerceIn(0f, 0.7f)
                    drawCircle(
                        color = ringAccentColor.copy(alpha = pulse1Alpha),
                        radius = pulse1Radius,
                        center = center,
                        style = Stroke(width = (1.6f + smoothedAmplitude * 1.4f).dp.toPx())
                    )

                    val phase2 = (ripplePhase + 0.5f) % 1f
                    val pulse2Radius = buttonRadius + 8.dp.toPx() + phase2 * (maxOuterRadius - buttonRadius - 8.dp.toPx())
                    val pulse2Alpha = ((1f - phase2) * (0.22f + smoothedAmplitude * 0.34f)).coerceIn(0f, 0.55f)
                    drawCircle(
                        color = ringAccentColor.copy(alpha = pulse2Alpha),
                        radius = pulse2Radius,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }

                // 32 radial live microphone waveform bars around the circular button
                val barCount = 32
                val innerR = buttonRadius + 8.dp.toPx()
                val maxBarLen = (maxOuterRadius - innerR).coerceAtLeast(10.dp.toPx())
                val bands = if (radialBands.isNotEmpty()) radialBands else List(16) { smoothedAmplitude }

                for (i in 0 until barCount) {
                    val angleRad = (2.0 * PI * i / barCount) - (PI / 2.0)
                    // Mirror bands around left/right halves for balanced studio dial aesthetics
                    val bandIdx = if (i < barCount / 2) {
                        (i * bands.size) / (barCount / 2)
                    } else {
                        ((barCount - 1 - i) * bands.size) / (barCount / 2)
                    }.coerceIn(0, bands.lastIndex)

                    val rawLevel = (bands[bandIdx] * 0.78f + smoothedAmplitude * 0.38f).coerceIn(0.08f, 1f)
                    val barLen = (3.5.dp.toPx() + maxBarLen * rawLevel)
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()

                    val start = Offset(center.x + cosA * innerR, center.y + sinA * innerR)
                    val end = Offset(center.x + cosA * (innerR + barLen), center.y + sinA * (innerR + barLen))
                    val barAlpha = (0.38f + rawLevel * 0.62f).coerceIn(0.35f, 1f)

                    drawLine(
                        color = ringAccentColor.copy(alpha = barAlpha),
                        start = start,
                        end = end,
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            } else if (isPaused) {
                // Steady amber-ochre paused dial
                drawCircle(
                    color = pausedInk.copy(alpha = 0.14f),
                    radius = buttonRadius + 14.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = pausedInk.copy(alpha = 0.55f),
                    radius = buttonRadius + 14.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            } else {
                // Calm idle studio dial with gentle breathing halo
                val breathFactor = if (smooth) idleBreath else 0.5f
                val outerRingR = buttonRadius + 11.dp.toPx() + breathFactor * 5.dp.toPx()
                drawCircle(
                    color = accent.copy(alpha = 0.09f + breathFactor * 0.06f),
                    radius = outerRingR,
                    center = center
                )
                drawCircle(
                    color = accent.copy(alpha = 0.22f + breathFactor * 0.12f),
                    radius = outerRingR,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = hairlineStrong.copy(alpha = 0.55f),
                    radius = buttonRadius + 24.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        // Tactile Center Start / Stop Record Button
        Surface(
            modifier = Modifier
                .size(72.dp)
                .scale(buttonBreathScale)
                .pressScale(interactionSource, pressedScale = 0.93f)
                .testTag(buttonTestTag),
            shape = CircleShape,
            color = buttonContainerColor,
            shadowElevation = if (isRecording) 6.dp else 3.dp,
            enabled = !isSaving,
            interactionSource = interactionSource,
            onClick = onClick
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = buttonIconTint,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isActive) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (isActive) "Stop recording" else "Start recording",
                        tint = buttonIconTint,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EditorialMasthead(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    isLiveDotVisible: Boolean = false,
    trailing: @Composable (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLiveDotVisible) {
                        LiveMiniEqualizer(color = RecruitTapeTokens.colors.studioAccent)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = eyebrow.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLiveDotVisible) {
                            RecruitTapeTokens.colors.studioAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = RecruitTapeTokens.colors.hairline
        )
    }
}

@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color? = null,
    glowAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val colors = RecruitTapeTokens.colors
    val resolvedContainer = if (isDark && containerColor == MaterialTheme.colorScheme.surface) {
        containerColor.copy(alpha = 0.86f)
    } else {
        containerColor
    }
    val borderStroke = when {
        glowAccent -> BorderStroke(
            width = 1.25.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors.auroraPrimary.copy(alpha = 0.72f),
                    colors.auroraSecondary.copy(alpha = 0.28f)
                )
            )
        )
        borderColor != null -> BorderStroke(1.dp, borderColor)
        else -> BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(colors.glassBorderTop, colors.glassBorderBottom)
            )
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = resolvedContainer,
        border = borderStroke,
        shadowElevation = if (isDark) 0.dp else 2.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun EditorialBadge(
    label: String,
    contentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    mono: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(0.75.dp, contentColor.copy(alpha = 0.22f))
    ) {
        Text(
            text = label,
            style = if (mono) {
                MaterialTheme.typography.labelSmall
            } else {
                MaterialTheme.typography.labelMedium
            },
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun InlineStatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isError) RecruitTapeTokens.colors.removedContainer else RecruitTapeTokens.colors.addedContainer
    val fg = if (isError) RecruitTapeTokens.colors.removedInk else RecruitTapeTokens.colors.addedInk
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.Info,
                contentDescription = if (isError) "Error" else "Information",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss message",
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun LiveAcousticWaveformCanvas(
    bars: List<Float>,
    isRecording: Boolean,
    isSpeechDetected: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = if (isSpeechDetected) {
        RecruitTapeTokens.colors.studioAccent
    } else {
        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
    }
    val mutedBarColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.32f)
    val idleColor = RecruitTapeTokens.colors.hairlineStrong
    val baselineColor = RecruitTapeTokens.colors.hairline

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val midY = size.height / 2f
        drawLine(
            color = baselineColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        if (bars.isEmpty()) return@Canvas

        val count = bars.size
        val step = size.width / count
        val barWidth = (step * 0.56f).coerceAtLeast(2.dp.toPx())
        val maxHalfHeight = (size.height * 0.44f)

        bars.forEachIndexed { idx, rawAmp ->
            val amp = rawAmp.coerceIn(0.05f, 1f)
            val halfH = maxHalfHeight * amp
            val x = idx * step + (step - barWidth) / 2f
            val isRecent = idx >= count - 10
            val barColor = when {
                !isRecording -> idleColor
                isRecent && isSpeechDetected -> activeColor
                amp > 0.35f -> activeColor.copy(alpha = 0.85f)
                else -> mutedBarColor
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, midY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun VadPlaybackTimeline(
    durationMs: Long,
    positionMs: Long,
    vadSegments: List<VadSegmentEntity>,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackBg = MaterialTheme.colorScheme.surfaceVariant
    val vadFill = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
    val playedFill = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.88f)
    val bookmarkColor = RecruitTapeTokens.colors.modifiedInk
    val playheadColor = MaterialTheme.colorScheme.onBackground

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(trackBg)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0 && size.width > 0) {
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((durationMs * ratio).toLong())
                    }
                }
            }
    ) {
        val total = durationMs.coerceAtLeast(1L).toFloat()
        val progressRatio = (positionMs.toFloat() / total).coerceIn(0f, 1f)
        val playheadX = size.width * progressRatio

        // Draw non-destructive VAD speech windows
        vadSegments.forEach { seg ->
            val startX = (seg.startMs.toFloat() / total).coerceIn(0f, 1f) * size.width
            val endX = (seg.endMs.toFloat() / total).coerceIn(0f, 1f) * size.width
            val width = (endX - startX).coerceAtLeast(2.dp.toPx())
            val color = if (seg.isBookmarked) bookmarkColor.copy(alpha = 0.65f) else vadFill
            drawRoundRect(
                color = color,
                topLeft = Offset(startX, size.height * 0.22f),
                size = Size(width, size.height * 0.56f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }

        // Draw played bar overlay
        drawRect(
            color = playedFill.copy(alpha = 0.22f),
            topLeft = Offset.Zero,
            size = Size(playheadX, size.height)
        )

        // Draw crisp vertical playhead
        drawLine(
            color = playheadColor,
            start = Offset(playheadX, 4.dp.toPx()),
            end = Offset(playheadX, size.height - 4.dp.toPx()),
            strokeWidth = 2.5.dp.toPx()
        )
    }
}

@Composable
fun MonoMetricBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.onBackground
) {
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = TelemetryMonoFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
