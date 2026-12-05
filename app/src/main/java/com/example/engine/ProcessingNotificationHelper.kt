package com.example.engine

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.ProcessingNotificationGateway
import kotlin.math.abs

/**
 * Play-policy-compliant Android status bar notification manager for transcription and
 * AI summarization jobs.
 *
 * - Silent low-importance channel for live 0-100% progress updates (throttled to prevent rate drops).
 * - Default-importance channel for the final tappable "Summary ready" / "Transcript ready" alert.
 * - Gracefully respects Android 13+ POST_NOTIFICATIONS permission with zero crashes if denied.
 */
class ProcessingNotificationHelper(private val context: Context) : ProcessingNotificationGateway {

    private var channelsCreated = false
    private var lastNotifyAtMs = 0L
    private var lastNotifiedPercent = -1
    private var lastNotifiedStatus = ""

    private fun ensureChannels() {
        if (channelsCreated || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            "Live Processing Progress",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows silent live progress while transcribing or summarizing meetings."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE,
            "Completed Summaries & Transcripts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts you when a meeting transcript or AI summary is ready."
        }
        nm.createNotificationChannel(progressChannel)
        nm.createNotificationChannel(completeChannel)
        channelsCreated = true
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(true)
    }

    private fun buildOpenMeetingIntent(meetingId: Long, openSummaryTab: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_MEETING_ID, meetingId)
            putExtra(EXTRA_OPEN_SUMMARY_TAB, openSummaryTab)
        }
        return PendingIntent.getActivity(
            context,
            (meetingId.toInt() and 0xFFFF) + if (openSummaryTab) 10_000 else 0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun showProgress(
        meetingId: Long,
        meetingTitle: String,
        taskHeadline: String,
        statusText: String,
        progressPercent: Int?,
        etaSeconds: Int?,
        openSummaryTab: Boolean,
        force: Boolean
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels()

        val now = SystemClock.elapsedRealtime()
        val pct = progressPercent?.coerceIn(0, 100) ?: -1
        val pctDelta = if (pct >= 0 && lastNotifiedPercent >= 0) abs(pct - lastNotifiedPercent) else 100
        if (!force &&
            statusText == lastNotifiedStatus &&
            pctDelta < 2 &&
            (now - lastNotifyAtMs) < 480L
        ) {
            return
        }
        lastNotifyAtMs = now
        lastNotifiedPercent = pct
        lastNotifiedStatus = statusText

        val subText = buildString {
            append(statusText)
            if (pct >= 0) {
                append(" · ")
                append(pct)
                append("%")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_recruittape)
            .setContentTitle("$taskHeadline · ${meetingTitle.take(36)}")
            .setContentText(subText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, if (pct >= 0) pct else 0, pct < 0)
            .setContentIntent(buildOpenMeetingIntent(meetingId, openSummaryTab))
            .build()

        try {
            NotificationManagerCompat.from(context).notify(PROGRESS_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; ignore silently without crashing background processing.
        }
    }

    override fun showCompleted(
        meetingId: Long,
        meetingTitle: String,
        headline: String,
        detail: String,
        openSummaryTab: Boolean
    ) {
        dismissProgress()
        if (!hasNotificationPermission()) return
        ensureChannels()

        val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
            .setSmallIcon(R.drawable.ic_stat_recruittape)
            .setContentTitle("$headline · ${meetingTitle.take(40)}")
            .setContentText(detail)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(buildOpenMeetingIntent(meetingId, openSummaryTab))
            .build()

        try {
            NotificationManagerCompat.from(context).notify(COMPLETE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; ignore silently without crashing background processing.
        }
    }

    override fun dismissProgress() {
        lastNotifyAtMs = 0L
        lastNotifiedPercent = -1
        lastNotifiedStatus = ""
        runCatching {
            NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
        }
    }

    companion object {
        const val CHANNEL_PROGRESS = "recruittape_processing_progress"
        const val CHANNEL_COMPLETE = "recruittape_processing_done"
        const val PROGRESS_NOTIFICATION_ID = 4101
        const val COMPLETE_NOTIFICATION_ID = 4102
        const val EXTRA_OPEN_MEETING_ID = "extra_open_meeting_id"
        const val EXTRA_OPEN_SUMMARY_TAB = "extra_open_summary_tab"
    }
}
