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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lifecycle- and pager-visibility-aware animation clock for onboarding hero scenes.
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
 * Onboarding Slide 1 Hero — Minimal Editorial Fluid-Line Art & Prism Node Scene:
 * Three translucent harmonic Bezier acoustic ribbons flow gently from the left into a
 * luminous central prism node, resolving effortlessly into structured speaker-separated
 * summary bars with a soft traveling highlight and clickable timestamp badge.
 */
@Composable
fun AnimatedWaveToNotesScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberSceneTimeSec(isActive)
    val colors = RecruitTapeTokens.colors
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val surfaceBg = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.88f else 0.98f)
    val borderBrush = Brush.verticalGradient(
        listOf(
            if (isDark) colors.dockBorderTop else colors.hairlineStrong.copy(alpha = 0.65f),
            if (isDark) colors.dockBorderBottom else colors.hairline
        )
    )
    val mutedLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.24f else 0.18f)
    val brightLineColor = MaterialTheme.colorScheme.onBackground.copy(alpha = if (isDark) 0.85f else 0.72f)
    val speakerA = colors.speakerColors.getOrElse(0) { colors.studioAccent to colors.studioAccentContainer }
    val speakerB = colors.speakerColors.getOrElse(2) { colors.addedInk to colors.addedContainer }
    val pulse = 0.5f + 0.5f * sin(t * 2.0f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(242.dp),
        shape = RoundedCornerShape(24.dp),
        color = surfaceBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderBrush),
        shadowElevation = if (isDark) 6.dp else 3.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Minimal flowing harmonic audio ribbons -> central luminous prism -> structured bars
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cy = h * 0.54f
                val prismX = w * 0.45f

                // Soft atmospheric glow centered subtly on the prism node
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.auroraPrimary.copy(alpha = (if (isDark) 0.22f else 0.11f) + pulse * 0.04f),
                            colors.auroraSecondary.copy(alpha = if (isDark) 0.08f else 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(prismX, cy),
                        radius = w * 0.46f
                    ),
                    radius = w * 0.46f,
                    center = Offset(prismX, cy)
                )

                // Subtle fine studio grid dots for architectural precision
                val dotColor = colors.hairlineStrong.copy(alpha = if (isDark) 0.22f else 0.28f)
                val step = 22.dp.toPx()
                var gx = step
                while (gx < w - step * 0.5f) {
                    var gy = step
                    while (gy < h - step * 0.5f) {
                        drawCircle(color = dotColor, radius = 0.9.dp.toPx(), center = Offset(gx, gy))
                        gy += step
                    }
                    gx += step
                }

                // 3-strand harmonic fluid audio waves converging gracefully to the center prism node
                val startX = 18.dp.toPx()
                val spanW = (prismX - startX).coerceAtLeast(1f)
                val strands = listOf(
                    Triple(1.0f, 1.0f, colors.auroraPrimary),
                    Triple(0.72f, 1.45f, colors.auroraSecondary),
                    Triple(0.46f, 0.78f, colors.auroraTertiary)
                )
                val segments = 44
                strands.forEachIndexed { strandIdx, (ampScale, freqScale, strandColor) ->
                    val path = Path()
                    val phaseShift = strandIdx * 1.35f
                    for (i in 0..segments) {
                        val u = i.toFloat() / segments.toFloat()
                        val x = startX + u * spanW
                        // Smooth bell envelope tapers neatly to zero at both left edge and prism entry
                        val envelope = sin(u * PI).toFloat() * (1f - u * 0.28f)
                        val wave = sin(u * 6.8f * freqScale - t * 2.5f + phaseShift) * 0.68f +
                            cos(u * 3.6f + t * 1.4f - phaseShift) * 0.32f
                        val y = cy + wave * (h * 0.21f * ampScale) * envelope
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                strandColor.copy(alpha = 0.08f),
                                strandColor.copy(alpha = if (strandIdx == 0) 0.88f else 0.52f),
                                colors.auroraPrimary.copy(alpha = 0.92f)
                            ),
                            startX = startX,
                            endX = prismX
                        ),
                        style = Stroke(
                            width = (if (strandIdx == 0) 2.4.dp else 1.5.dp).toPx(),
                            cap = StrokeCap.Round
                        )
                    )
                }

                // Subtle luminous photon sliding along the main audio strand toward the prism
                val photonU = (t * 0.42f) % 1f
                val photonX = startX + photonU * spanW
                val photonEnv = sin(photonU * PI).toFloat() * (1f - photonU * 0.28f)
                val photonY = cy + (sin(photonU * 6.8f - t * 2.5f) * 0.68f +
                    cos(photonU * 3.6f + t * 1.4f) * 0.32f) * (h * 0.21f) * photonEnv
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.auroraPrimary.copy(alpha = 0.8f), Color.Transparent),
                        center = Offset(photonX, photonY),
                        radius = 10.dp.toPx()
                    ),
                    radius = 10.dp.toPx(),
                    center = Offset(photonX, photonY)
                )
                drawCircle(
                    color = if (isDark) Color.White else colors.auroraPrimary,
                    radius = 2.6.dp.toPx(),
                    center = Offset(photonX, photonY)
                )

                // Connecting fine hairline rays fanning gently from prism to structured note rows
                val notesLeft = prismX + 24.dp.toPx()
                val notesRight = w - 18.dp.toPx()
                val notesWidth = (notesRight - notesLeft).coerceAtLeast(1f)
                val rowFracs = listOf(0.88f, 0.72f, 0.94f, 0.64f)
                val rowH = 6.5.dp.toPx()
                val rowGap = 15.dp.toPx()
                val totalRowsH = rowFracs.size * rowH + (rowFracs.size - 1) * rowGap
                val startRowY = cy - totalRowsH / 2f + 10.dp.toPx()
                val sweep = ((t * 0.48f) % 1.45f) - 0.22f

                rowFracs.forEachIndexed { idx, frac ->
                    val y = startRowY + idx * (rowH + rowGap)
                    val rowMidY = y + rowH / 2f
                    val highlight = (1f - abs((idx * 0.26f) - sweep) * 2.3f).coerceIn(0f, 1f)

                    // Delicate fan connector from prism node to each note bullet
                    val rayPath = Path().apply {
                        moveTo(prismX + 10.dp.toPx(), cy)
                        cubicTo(
                            prismX + 16.dp.toPx(), cy,
                            notesLeft - 10.dp.toPx(), rowMidY,
                            notesLeft - 2.dp.toPx(), rowMidY
                        )
                    }
                    drawPath(
                        path = rayPath,
                        color = (if (idx % 2 == 0) colors.studioAccent else colors.addedInk)
                            .copy(alpha = 0.18f + highlight * 0.36f),
                        style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Speaker-coded bullet node
                    drawCircle(
                        color = if (idx % 2 == 0) speakerA.first else speakerB.first,
                        radius = (2.6f + highlight * 0.8f).dp.toPx(),
                        center = Offset(notesLeft + 3.dp.toPx(), rowMidY)
                    )

                    // Clean note line pill
                    val barStart = notesLeft + 12.dp.toPx()
                    val barW = (notesWidth - 12.dp.toPx()) * frac
                    drawRoundRect(
                        color = mutedLineColor,
                        topLeft = Offset(barStart, y),
                        size = Size(barW, rowH),
                        cornerRadius = CornerRadius(rowH / 2f, rowH / 2f)
                    )
                    if (highlight > 0.04f) {
                        drawRoundRect(
                            color = brightLineColor.copy(alpha = highlight * 0.42f),
                            topLeft = Offset(barStart, y),
                            size = Size(barW * (0.42f + highlight * 0.58f), rowH),
                            cornerRadius = CornerRadius(rowH / 2f, rowH / 2f)
                        )
                    }
                }

                // Central luminous Prism Node (breathing outer ring + clean inner studio core)
                val ringR = (13.dp + (pulse * 3f).dp).toPx()
                drawCircle(
                    color = colors.studioAccent.copy(alpha = 0.16f + pulse * 0.14f),
                    radius = ringR,
                    center = Offset(prismX, cy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawCircle(
                    color = surfaceBg,
                    radius = 10.dp.toPx(),
                    center = Offset(prismX, cy)
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(colors.auroraPrimary, colors.auroraSecondary)
                    ),
                    radius = 10.dp.toPx(),
                    center = Offset(prismX, cy),
                    style = Stroke(width = 1.8.dp.toPx())
                )
                drawCircle(
                    color = colors.studioAccent,
                    radius = 3.5.dp.toPx(),
                    center = Offset(prismX, cy)
                )
            }

            // Minimal crisp floating top telemetry strip (Audio -> Smart Notes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.studioAccent.copy(alpha = 0.5f + 0.5f * pulse))
                    )
                    Text(
                        text = "LIVE CAPTURE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = speakerA.second,
                        border = BorderStroke(0.8.dp, speakerA.first.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "Alex",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = speakerA.first,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = speakerB.second,
                        border = BorderStroke(0.8.dp, speakerB.first.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "Manager",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = speakerB.first,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Clean bottom anchor telemetry strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "16kHz · ZERO BOTS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = TelemetryMonoFamily,
                        fontSize = 9.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.studioAccentContainer,
                    border = BorderStroke(0.8.dp, colors.studioAccent.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = colors.studioAccent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "SMART NOTES · 02:14",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = TelemetryMonoFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.studioAccent
                        )
                    }
                }
            }
        }
    }
}

private data class SampleQaPair(
    val speakerLabel: String,
    val question: String,
    val answer: String,
    val timestamp: String
)

private val SAMPLE_QA_PAIRS = listOf(
    SampleQaPair(
        speakerLabel = "Q · Recruiter",
        question = "Is Kotlin Multiplatform a must-have?",
        answer = "Nice-to-have only — strong Compose + Coroutines is the core requirement.",
        timestamp = "04:32"
    ),
    SampleQaPair(
        speakerLabel = "Q · Sourcer",
        question = "What is the target start timeline?",
        answer = "Aiming for Q2 start, with flexible notice for senior candidates.",
        timestamp = "09:18"
    )
)

/**
 * Onboarding Slide 2 Hero — Minimal Choreographed Q&A Signal Flow Scene:
 * Smoothly rotates between realistic recruiting Q&A beats, animating a curved cubic-Bezier
 * signal arc and traveling luminous spark from the Team Question card into a softly pulsing
 * Hiring Manager Auto-Lock answer card above an understated privacy strip.
 */
@Composable
fun AnimatedHiringQaPrivacyScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberSceneTimeSec(isActive)
    val colors = RecruitTapeTokens.colors
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val surfaceBg = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.88f else 0.98f)
    val innerCardBg = MaterialTheme.colorScheme.background.copy(alpha = if (isDark) 0.72f else 0.96f)
    val borderBrush = Brush.verticalGradient(
        listOf(
            if (isDark) colors.dockBorderTop else colors.hairlineStrong.copy(alpha = 0.65f),
            if (isDark) colors.dockBorderBottom else colors.hairline
        )
    )
    val speakerQ = colors.speakerColors.getOrElse(0) { colors.studioAccent to colors.studioAccentContainer }

    // 5.2-second smooth narrative beat per Q&A pair
    val cycleDur = 5.2f
    val cycleIdx = ((t / cycleDur).toInt()) % SAMPLE_QA_PAIRS.size
    val localPhase = (t % cycleDur) / cycleDur // 0f..1f
    val pair = SAMPLE_QA_PAIRS[cycleIdx]

    // Gentle fade-in/out envelope across each cycle so transitions feel weightless and fluid
    val cardAlpha = when {
        localPhase < 0.08f -> (localPhase / 0.08f).coerceIn(0f, 1f)
        localPhase > 0.92f -> ((1f - localPhase) / 0.08f).coerceIn(0f, 1f)
        else -> 1f
    }
    val signalProgress = ((localPhase - 0.08f) / 0.34f).coerceIn(0f, 1f)
    val answerReveal = ((localPhase - 0.30f) / 0.20f).coerceIn(0f, 1f)
    val lockPulse = 0.5f + 0.5f * sin(t * 2.6f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(242.dp),
        shape = RoundedCornerShape(24.dp),
        color = surfaceBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderBrush),
        shadowElevation = if (isDark) 6.dp else 3.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle architectural canvas: breathing emerald aura + fine curved Bezier signal arc
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Soft atmospheric emerald halo behind the Hiring Manager card
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.addedInk.copy(alpha = (if (isDark) 0.16f else 0.09f) + lockPulse * 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.72f, h * 0.62f),
                        radius = w * 0.54f
                    ),
                    radius = w * 0.54f,
                    center = Offset(w * 0.72f, h * 0.62f)
                )

                // Fine curved Bezier connector running along the left margin from Q -> A
                val x0 = 26.dp.toPx()
                val y0 = 62.dp.toPx()
                val x1 = 44.dp.toPx()
                val y1 = 104.dp.toPx()
                val cx0 = x0
                val cy0 = y0 + (y1 - y0) * 0.62f
                val cx1 = x0 + (x1 - x0) * 0.25f
                val cy1 = y1

                val arcPath = Path().apply {
                    moveTo(x0, y0)
                    cubicTo(cx0, cy0, cx1, cy1, x1, y1)
                }
                drawPath(
                    path = arcPath,
                    color = colors.hairlineStrong.copy(alpha = 0.55f),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )

                // Animated illuminated trace & glowing node traveling along the Bezier curve
                val u = signalProgress
                val inv = 1f - u
                val px = inv * inv * inv * x0 + 3f * inv * inv * u * cx0 + 3f * inv * u * u * cx1 + u * u * u * x1
                val py = inv * inv * inv * y0 + 3f * inv * inv * u * cy0 + 3f * inv * u * u * cy1 + u * u * u * y1

                drawPath(
                    path = arcPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            speakerQ.first.copy(alpha = 0.55f * cardAlpha),
                            colors.addedInk.copy(alpha = (0.35f + 0.55f * answerReveal) * cardAlpha)
                        ),
                        startY = y0,
                        endY = y1
                    ),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                )

                if (signalProgress in 0.02f..0.98f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colors.addedInk.copy(alpha = 0.85f), Color.Transparent),
                            center = Offset(px, py),
                            radius = 9.dp.toPx()
                        ),
                        radius = 9.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = if (isDark) Color.White else colors.addedInk,
                        radius = 2.6.dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Question Card
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = innerCardBg,
                    border = BorderStroke(1.dp, speakerQ.first.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .graphicsLayer {
                            alpha = cardAlpha
                            translationY = (1f - cardAlpha) * 4.dp.toPx()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = speakerQ.second
                        ) {
                            Text(
                                text = pair.speakerLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = speakerQ.first,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = pair.question,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Elevated Auto-Detected Hiring Manager Answer Card
                Surface(
                    shape = RoundedCornerShape(17.dp),
                    color = innerCardBg,
                    border = BorderStroke(
                        width = 1.3.dp,
                        color = colors.addedInk.copy(alpha = (0.28f + 0.34f * answerReveal + 0.10f * lockPulse))
                    ),
                    shadowElevation = if (isDark) 2.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 28.dp)
                        .graphicsLayer {
                            val effective = cardAlpha * (0.45f + 0.55f * answerReveal)
                            alpha = effective
                            translationY = (1f - answerReveal) * 5.dp.toPx()
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "HIRING MANAGER · AUTO-MATCHED",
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
                                    text = pair.timestamp,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = TelemetryMonoFamily,
                                        fontSize = 9.5.sp
                                    ),
                                    color = colors.studioAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = pair.answer,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Bottom Privacy & Cycle Dots Anchor Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.addedContainer.copy(alpha = if (isDark) 0.72f else 0.92f),
                        border = BorderStroke(1.dp, colors.addedInk.copy(alpha = 0.28f + lockPulse * 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                                text = "Private On-Device · Zero Bots",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.addedInk
                            )
                        }
                    }

                    // Minimal subtle beat indicator showing live Q&A rotation
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SAMPLE_QA_PAIRS.indices.forEach { idx ->
                            val active = idx == cycleIdx
                            Box(
                                modifier = Modifier
                                    .height(5.dp)
                                    .width(if (active) 16.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) colors.addedInk else colors.hairlineStrong
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}
