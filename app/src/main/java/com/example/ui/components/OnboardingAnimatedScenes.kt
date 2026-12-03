package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import java.util.Locale
import kotlin.math.sin

/**
 * Onboarding Slide 1 Hero — Live Animated Acoustic Prism & Self-Writing Notes:
 * Compact architectural stage with active waveform bars, flowing signal packets,
 * a ticking recording clock, and touch-reactive 3D tilt parallax.
 */
@Composable
fun AnimatedWaveToNotesScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive)
    val colors = RecruitTapeTokens.colors
    val pulse = 0.5f + 0.5f * sin(t * 3.0f)
    val demoSec = 132 + (t.toInt() % 48)
    val clockLabel = String.format(Locale.US, "%02d:%02d", demoSec / 60, demoSec % 60)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(216.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 0.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            CapturePrismIsoFigure(
                isActive = isActive,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 20.dp, bottom = 22.dp)
            )

            // Top live studio telemetry bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                            .background(colors.studioAccent.copy(alpha = 0.45f + 0.55f * pulse))
                    )
                    Text(
                        text = "LIVE STUDIO CAPTURE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.7.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(0.85.dp, colors.hairline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "INTERACTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = TelemetryMonoFamily,
                                fontSize = 9.sp,
                                letterSpacing = 0.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Bottom anchor bar with live ticking clock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    border = BorderStroke(0.85.dp, colors.studioAccent.copy(alpha = 0.36f))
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
                            text = "LIVE NOTES · $clockLabel",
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

private data class SampleMeetingMoment(
    val speakerLabel: String,
    val prompt: String,
    val decision: String,
    val timestamp: String
)

private val SAMPLE_MEETING_MOMENTS = listOf(
    SampleMeetingMoment(
        speakerLabel = "Speaker 1 · Product Sync",
        prompt = "Should offline sync ship in this Friday's build?",
        decision = "Confirmed for Friday — mobile team owns final QA.",
        timestamp = "03:18"
    ),
    SampleMeetingMoment(
        speakerLabel = "Speaker 2 · Client Call",
        prompt = "Does our meeting audio stay private on-device?",
        decision = "Yes — zero bots, audio & notes stay on your phone.",
        timestamp = "07:42"
    ),
    SampleMeetingMoment(
        speakerLabel = "Speaker 1 · Design Review",
        prompt = "Who is polishing the Q2 roadmap deck?",
        decision = "Maya shares the revised slides by Tuesday 2 PM.",
        timestamp = "11:05"
    )
)

/**
 * Onboarding Slide 2 Hero — Live Animated Insight Sieve & Rotating Decision Strip:
 * Combines [HiringSieveIsoFigure] with a crisp accent-matched live readout strip cycling
 * cleanly through real meeting takeaways.
 */
@Composable
fun AnimatedHiringQaPrivacyScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive)
    val colors = RecruitTapeTokens.colors

    val cycleDur = 3.8f
    val cycleIdx = ((t / cycleDur).toInt()) % SAMPLE_MEETING_MOMENTS.size
    val localPhase = (t % cycleDur) / cycleDur
    val moment = SAMPLE_MEETING_MOMENTS[cycleIdx]

    val cardAlpha = when {
        localPhase < 0.09f -> (localPhase / 0.09f).coerceIn(0f, 1f)
        localPhase > 0.91f -> ((1f - localPhase) / 0.09f).coerceIn(0f, 1f)
        else -> 1f
    }
    val signalProgress = ((localPhase - 0.05f) / 0.45f).coerceIn(0f, 1f)
    val answerReveal = ((localPhase - 0.24f) / 0.22f).coerceIn(0f, 1f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                HiringSieveIsoFigure(
                    isActive = isActive,
                    cycleProgress = signalProgress,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 18.dp, bottom = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "INSIGHT SIEVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.7.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.studioAccentContainer,
                        border = BorderStroke(0.85.dp, colors.studioAccent.copy(alpha = 0.34f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.studioAccent,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "ON-DEVICE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.studioAccent
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.hairline)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .graphicsLayer { alpha = cardAlpha },
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = moment.speakerLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.studioAccent,
                        maxLines = 1
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = moment.timestamp,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.studioAccent
                    )
                }

                Text(
                    text = moment.prompt,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = 0.38f + 0.62f * answerReveal },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.studioAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = moment.decision,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AUTO-DISTILLED TAKEAWAY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SAMPLE_MEETING_MOMENTS.indices.forEach { idx ->
                            val active = idx == cycleIdx
                            Box(
                                modifier = Modifier
                                    .height(4.dp)
                                    .width(if (active) 14.dp else 4.dp)
                                    .clip(CircleShape)
                                    .background(if (active) colors.studioAccent else colors.hairlineStrong)
                            )
                        }
                    }
                }
            }
        }
    }
}
