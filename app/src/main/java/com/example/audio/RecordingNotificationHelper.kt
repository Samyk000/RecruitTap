package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

internal object RecordingNotificationHelper {
    private const val CHANNEL_ID = "recruittape_recording_channel"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.recording_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.recording_channel_description)
                setShowBadge(false)
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    fun buildNotification(
        context: Context,
        paused: Boolean,
        elapsedMs: Long,
        interrupted: Boolean = false
    ): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (paused) {
            RecordingForegroundService.ACTION_RESUME
        } else {
            RecordingForegroundService.ACTION_PAUSE
        }
        val toggleLabel = if (paused) {
            context.getString(R.string.action_resume)
        } else {
            context.getString(R.string.action_pause)
        }
        val togglePi = PendingIntent.getService(
            context,
            1,
            Intent(context, RecordingForegroundService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPi = PendingIntent.getService(
            context,
            2,
            Intent(context, RecordingForegroundService::class.java).setAction(RecordingForegroundService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            paused && interrupted -> "Recording paused (interrupted)"
            paused -> context.getString(R.string.recording_notification_paused)
            else -> context.getString(R.string.recording_notification_title)
        }
        val bodyText = when {
            paused && interrupted -> "Paused at ${formatDurationClock(elapsedMs)} · Tap Resume when ready"
            paused -> "Paused at ${formatDurationClock(elapsedMs)}"
            else -> "Elapsed ${formatDurationClock(elapsedMs)} · Recording active"
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPi)
            .addAction(0, toggleLabel, togglePi)
            .addAction(0, context.getString(R.string.action_stop), stopPi)
            .build()
    }
}
