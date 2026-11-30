package com.example.ui.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lifecycle- and pager-visibility-aware animation clock for onboarding mini-scenes.
 * Stops completely when off-page, backgrounded, or when Smooth Animations is disabled.
 */
@Composable
private fun rememberSceneTimeSec(isActive: Boolean): Float {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    val activeState = rememberUpdatedState(isActive)
    val timeSec = remember { mutableFloatStateOf(0.8f) }

    LaunchedEffect(smooth, isActive, lifecycleOwner) {
        if (!smooth || !isActive) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            var lastCommitNanos = 0L
            val powerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
            val minStepNs = if (powerSave) 32_000_000L else 0L
            while (activeState.value) {
                withFrameNanos { frameNanos ->
                    if (minStepNs > 0L && lastCommitNanos != 0L && frameNanos - lastCommitNanos < minStepNs) {
                        return@withFrameNanos
                    }
                    val dt = if (lastNanos == 0L) 0.016f
                    else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = frameNanos
                    lastCommitNanos = frameNanos
                    timeSec.floatValue = (timeSec.floatValue + dt) % 600f
                }
            }
        }
    }
    return timeSec.floatValue
}

/**
 * Onboarding Slide 1 Hero: Animated Obsidian Glass UI Mini-Scene
 * Live multi-bar acoustic waveform flowing seamlessly through a glowing energy conduit into
 * speaker-attributed structured summary notes with a clickable timestamp pill.
 */
@Composable
fun AnimatedWaveToNotesScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberSceneTimeSec(isActive)
    val colors = RecruitTapeTokens.colors
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val surfaceBg = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.88f else 0.96f)
    val innerChamberBg = MaterialTheme.colorScheme.background.copy(alpha = if (isDark) 0.72f else 0.88f)
    val mutedLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.28f else 0.22f)
    val brightLineColor = MaterialTheme.colorScheme.onBackground.copy(alpha = if (isDark) 0.82f else 0.76f)
    val speakerA = colors.speakerColors.getOrElse(0) { colors.studioAccent to colors.studioAccentContainer }
    val speakerB = colors.speakerColors.getOrElse(2) { colors.addedInk to colors.addedContainer }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(198.dp),
        shape = RoundedCornerShape(22.dp),
        color = surfaceBg,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(colors.dockBorderTop, colors.dockBorderBottom))
        ),
        shadowElevation = if (isDark) 10.dp else 4.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Soft ambient aurora bloom behind the glass scene
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pulse = 0.5f + 0.5f * sin(t * 1.6f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.auroraPrimary.copy(alpha = (if (isDark) 0.22f else 0.12f) + pulse * 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.22f, size.height * 0.52f),
                        radius = size.width * 0.45f
                    ),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.22f, size.height * 0.52f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.auroraSecondary.copy(alpha = if (isDark) 0.16f else 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.78f, size.height * 0.45f),
                        radius = size.width * 0.44f
                    ),
                    radius = size.width * 0.44f,
                    center = Offset(size.width * 0.78f, size.height * 0.45f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // LEFT MINI-CARD: Live Acoustic Capture
                Surface(
                    modifier = Modifier
                        .weight(0.92f)
                        .height(152.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = innerChamberBg,
                    border = BorderStroke(1.dp, colors.hairlineStrong.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(11.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val dotAlpha = 0.55f + 0.45f * sin(t * 3.4f)
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.studioAccent.copy(alpha = dotAlpha))
                            )
                            Text(
                                text = "LIVE AUDIO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.8.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Living multi-bar acoustic waveform
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                        ) {
                            val barCount = 11
                            val slotW = size.width / barCount
                            val barW = (slotW * 0.52f).coerceAtLeast(3.dp.toPx())
                            val midY = size.height / 2f
                            val maxHalfH = size.height * 0.45f

                            for (i in 0 until barCount) {
                                val norm = (i.toFloat() / (barCount - 1)) - 0.5f
                                val bell = 1f - (norm * norm * 2.5f).coerceIn(0f, 0.72f)
                                val w1 = sin(t * 3.8f + i * 0.72f) * 0.5f + 0.5f
                                val w2 = sin(t * 2.3f - i * 1.15f) * 0.5f + 0.5f
                                val amp = (0.18f + (w1 * 0.55f + w2 * 0.45f) * 0.82f) * bell
                                val halfH = (maxHalfH * amp).coerceAtLeast(4.dp.toPx())
                                val x = i * slotW + (slotW - barW) / 2f
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(colors.auroraPrimary, colors.auroraSecondary, colors.auroraTertiary),
                                        startY = midY - halfH,
                                        endY = midY + halfH
                                    ),
                                    topLeft = Offset(x, midY - halfH),
                                    size = Size(barW, halfH * 2f),
                                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "02:14",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "16kHz",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 9.5.sp
                                ),
                                color = colors.addedInk
                            )
                        }
                    }
                }

                // CENTER CONDUIT: Flowing luminous energy pulse (Audio -> Notes)
                Canvas(
                    modifier = Modifier
                        .width(26.dp)
                        .height(40.dp)
                ) {
                    val cy = size.height / 2f
                    drawLine(
                        color = colors.hairlineStrong.copy(alpha = 0.65f),
                        start = Offset(0f, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    val travel = (t * 0.72f) % 1f
                    val px = travel * size.width
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colors.auroraPrimary.copy(alpha = 0.9f), Color.Transparent),
                            center = Offset(px, cy),
                            radius = 9.dp.toPx()
                        ),
                        radius = 9.dp.toPx(),
                        center = Offset(px, cy)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.6.dp.toPx(),
                        center = Offset(px, cy)
                    )
                }

                // RIGHT MINI-CARD: Speaker-Separated Structured Notes
                Surface(
                    modifier = Modifier
                        .weight(1.22f)
                        .height(152.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = innerChamberBg,
                    border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.34f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(11.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = colors.studioAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "SMART NOTES",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = TelemetryMonoFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.studioAccent
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.studioAccentContainer
                            ) {
                                Text(
                                    text = "02:14",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = TelemetryMonoFamily,
                                        fontSize = 9.sp
                                    ),
                                    color = colors.studioAccent,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Diarized Speaker Pills
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = speakerA.second,
                                border = BorderStroke(0.8.dp, speakerA.first.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "Alex",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = speakerA.first,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = speakerB.second,
                                border = BorderStroke(0.8.dp, speakerB.first.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "Manager",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = speakerB.first,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Animated structured note skeleton lines with soft traveling shimmer
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(66.dp)
                        ) {
                            val rows = listOf(0.92f, 0.76f, 0.86f, 0.62f)
                            val rowH = 6.dp.toPx()
                            val gap = 10.dp.toPx()
                            val sweep = ((t * 0.55f) % 1.4f) - 0.2f

                            rows.forEachIndexed { idx, frac ->
                                val y = idx * (rowH + gap) + 2.dp.toPx()
                                val bulletX = 3.dp.toPx()
                                val lineStart = 12.dp.toPx()
                                val lineW = (size.width - lineStart) * frac
                                val highlight = (1f - kotlin.math.abs((idx * 0.26f) - sweep) * 2.2f).coerceIn(0f, 1f)

                                drawCircle(
                                    color = if (idx % 2 == 0) colors.studioAccent else colors.addedInk,
                                    radius = 2.4.dp.toPx(),
                                    center = Offset(bulletX, y + rowH / 2f)
                                )
                                drawRoundRect(
                                    color = mutedLineColor,
                                    topLeft = Offset(lineStart, y),
                                    size = Size(lineW, rowH),
                                    cornerRadius = CornerRadius(rowH / 2f, rowH / 2f)
                                )
                                if (highlight > 0.05f) {
                                    drawRoundRect(
                                        color = brightLineColor.copy(alpha = highlight * 0.42f),
                                        topLeft = Offset(lineStart, y),
                                        size = Size(lineW * (0.45f + highlight * 0.55f), rowH),
                                        cornerRadius = CornerRadius(rowH / 2f, rowH / 2f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Onboarding Slide 2 Hero: Animated Obsidian Glass UI Mini-Scene
 * Team Question bubble flowing seamlessly into an auto-detected Hiring Manager Answer card,
 * anchored by a softly breathing local-privacy shield badge.
 */
@Composable
fun AnimatedHiringQaPrivacyScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberSceneTimeSec(isActive)
    val colors = RecruitTapeTokens.colors
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val surfaceBg = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.88f else 0.96f)
    val innerCardBg = MaterialTheme.colorScheme.background.copy(alpha = if (isDark) 0.74f else 0.90f)
    val speakerQ = colors.speakerColors.getOrElse(0) { colors.studioAccent to colors.studioAccentContainer }
    val pulse = 0.5f + 0.5f * sin(t * 2.2f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(198.dp),
        shape = RoundedCornerShape(22.dp),
        color = surfaceBg,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(colors.dockBorderTop, colors.dockBorderBottom))
        ),
        shadowElevation = if (isDark) 10.dp else 4.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle breathing ambient halo
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.addedInk.copy(alpha = (if (isDark) 0.16f else 0.09f) + pulse * 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.72f, size.height * 0.62f),
                        radius = size.width * 0.52f
                    ),
                    radius = size.width * 0.52f,
                    center = Offset(size.width * 0.72f, size.height * 0.62f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Mini Glass Card: Team Question
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = innerCardBg,
                    border = BorderStroke(1.dp, speakerQ.first.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth(0.88f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = speakerQ.second
                        ) {
                            Text(
                                text = "Q · Team",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = speakerQ.first,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "Is Kotlin Multiplatform required?",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1
                        )
                    }
                }

                // Animated Vertical Energy Connector
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .padding(start = 28.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Canvas(modifier = Modifier.size(width = 16.dp, height = 14.dp)) {
                        val cx = size.width / 2f
                        drawLine(
                            color = colors.hairlineStrong,
                            start = Offset(cx, 0f),
                            end = Offset(cx, size.height),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        val py = ((t * 0.9f) % 1f) * size.height
                        drawCircle(
                            color = colors.addedInk,
                            radius = 2.6.dp.toPx(),
                            center = Offset(cx, py)
                        )
                    }
                }

                // Middle Elevated Card: Auto-Detected Hiring Manager Answer
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = innerCardBg,
                    border = BorderStroke(
                        width = 1.2.dp,
                        color = colors.addedInk.copy(alpha = 0.32f + pulse * 0.25f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.addedInk,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "HIRING MANAGER · ANSWER",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = TelemetryMonoFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.addedInk
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.studioAccentContainer
                            ) {
                                Text(
                                    text = "04:32",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = TelemetryMonoFamily,
                                        fontSize = 9.sp
                                    ),
                                    color = colors.studioAccent,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Nice-to-have only — strong Compose + Coroutines is the core must-have.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.8.sp, lineHeight = 15.5.sp),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Bottom Private On-Device Badge Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.addedContainer.copy(alpha = if (isDark) 0.72f else 0.90f),
                        border = BorderStroke(1.dp, colors.addedInk.copy(alpha = 0.30f + pulse * 0.16f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.addedInk,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "100% On-Device · Zero Meeting Bots",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.addedInk
                            )
                        }
                    }
                }
            }
        }
    }
}
