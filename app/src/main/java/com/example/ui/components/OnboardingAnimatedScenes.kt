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
import kotlin.math.sin

/**
 * Onboarding Slide 1 Hero — Hairline Touch-Reactive Isometric Acoustic Prism & Note Stack:
 * Hosts [CapturePrismIsoFigure] inside a razor-sharp 1dp monochrome architectural stage
 * with restrained single-accent studio telemetry framing. Touch or drag gently tilts
 * the isometric solids and ripples the acoustic rail while remaining 100% pager-safe.
 */
@Composable
fun AnimatedWaveToNotesScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive)
    val colors = RecruitTapeTokens.colors
    val pulse = 0.5f + 0.5f * sin(t * 2.2f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 0.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Interactive Hairline 30° Isometric Rounded-Solid Figure
            CapturePrismIsoFigure(
                isActive = isActive,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 24.dp, bottom = 24.dp)
            )

            // Crisp monochrome top studio telemetry header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.studioAccent.copy(alpha = 0.55f + 0.45f * pulse))
                    )
                    Text(
                        text = "FIG 01 · ACOUSTIC PRISM",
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
                            text = "TOUCH & TILT",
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

            // Clean bottom studio anchor bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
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
                    border = BorderStroke(0.85.dp, colors.studioAccent.copy(alpha = 0.34f))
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
        answer = "Nice-to-have only — strong Compose + Coroutines is core.",
        timestamp = "04:32"
    ),
    SampleQaPair(
        speakerLabel = "Q · Sourcer",
        question = "What is the target start timeline?",
        answer = "Aiming for Q2 start, flexible notice for senior hires.",
        timestamp = "09:18"
    )
)

/**
 * Onboarding Slide 2 Hero — Hairline Touch-Reactive Isometric Q&A Sieve & Live Signal Strip:
 * Hosts [HiringSieveIsoFigure] in the upper architectural stage above a crisp hairline
 * divider and a synchronized rotating Hiring Manager Q&A readout strip.
 */
@Composable
fun AnimatedHiringQaPrivacyScene(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive)
    val colors = RecruitTapeTokens.colors

    // 5.2-second smooth narrative beat per Q&A pair
    val cycleDur = 5.2f
    val cycleIdx = ((t / cycleDur).toInt()) % SAMPLE_QA_PAIRS.size
    val localPhase = (t % cycleDur) / cycleDur
    val pair = SAMPLE_QA_PAIRS[cycleIdx]

    val cardAlpha = when {
        localPhase < 0.08f -> (localPhase / 0.08f).coerceIn(0f, 1f)
        localPhase > 0.92f -> ((1f - localPhase) / 0.08f).coerceIn(0f, 1f)
        else -> 1f
    }
    val signalProgress = ((localPhase - 0.06f) / 0.42f).coerceIn(0f, 1f)
    val answerReveal = ((localPhase - 0.28f) / 0.20f).coerceIn(0f, 1f)

    Surface(
        modifier = modifier
            .fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Upper Interactive Hairline Sieve Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                HiringSieveIsoFigure(
                    isActive = isActive,
                    cycleProgress = signalProgress,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 20.dp, bottom = 6.dp)
                )

                // Minimal technical figure label + privacy pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FIG 02 · Q&A SIEVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.7.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.addedContainer,
                        border = BorderStroke(0.85.dp, colors.addedInk.copy(alpha = 0.30f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.addedInk,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "ON-DEVICE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.addedInk
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.hairline)

            // Synchronized Compact Rotating Hiring Manager Q&A Readout Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 14.dp, vertical = 11.dp)
                    .graphicsLayer { alpha = cardAlpha },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = pair.speakerLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = pair.question,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = 0.45f + 0.55f * answerReveal },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.addedInk,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = pair.answer,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = pair.timestamp,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.studioAccent
                    )
                }

                // Minimal cycle progress dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "HIRING MANAGER · AUTO-MATCHED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontSize = 9.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = colors.addedInk
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SAMPLE_QA_PAIRS.indices.forEach { idx ->
                            val active = idx == cycleIdx
                            Box(
                                modifier = Modifier
                                    .height(4.dp)
                                    .width(if (active) 14.dp else 4.dp)
                                    .clip(CircleShape)
                                    .background(if (active) colors.addedInk else colors.hairlineStrong)
                            )
                        }
                    }
                }
            }
        }
    }
}
