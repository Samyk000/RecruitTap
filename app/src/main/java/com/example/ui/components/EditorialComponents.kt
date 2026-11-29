package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.VadSegmentEntity
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily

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
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(RecruitTapeTokens.colors.studioAccent)
                        )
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
    borderColor: Color = RecruitTapeTokens.colors.hairline,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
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
        shape = RoundedCornerShape(6.dp),
        color = containerColor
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
