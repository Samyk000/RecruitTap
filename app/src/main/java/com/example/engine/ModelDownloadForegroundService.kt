package com.example.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.RecruitTapeApp
import com.example.audio.formatFileSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class DownloadNotificationState(
    val modelId: String,
    val modelName: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val phaseLabel: String,
    val indeterminate: Boolean = false
)

/**
 * Foreground service (dataSync) keeping on-device AI model downloads alive in the background
 * with real-time progress bar notifications in the Android status bar.
 */
class ModelDownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeNotifications = ConcurrentHashMap<String, DownloadNotificationState>()
    private var isForegroundStarted = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val modelId = intent.getStringExtra(EXTRA_MODEL_ID) ?: return START_NOT_STICKY
        val container = (application as RecruitTapeApp).container

        when (action) {
            ACTION_START_DOWNLOAD -> {
                val modelName = intent.getStringExtra(EXTRA_MODEL_NAME) ?: "AI Model"
                activeNotifications[modelId] = DownloadNotificationState(
                    modelId = modelId,
                    modelName = modelName,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    phaseLabel = "Connecting…",
                    indeterminate = true
                )
                ensureForegroundNotification()

                serviceScope.launch {
                    val model = container.repository.getModelById(modelId)
                    if (model == null) {
                        removeActiveAndCheckStop(modelId)
                        return@launch
                    }
                    container.modelDownloadManager.executeDownload(
                        model = model,
                        onProgress = { downloaded, total, phase, indeterminate ->
                            activeNotifications[modelId] = DownloadNotificationState(
                                modelId = modelId,
                                modelName = model.name,
                                downloadedBytes = downloaded,
                                totalBytes = total,
                                phaseLabel = phase,
                                indeterminate = indeterminate
                            )
                            refreshOngoingNotification()
                        },
                        onFinished = { success, message ->
                            removeActiveAndCheckStop(modelId)
                            if (success) {
                                postCompletionNotification(
                                    title = "${model.name} Ready",
                                    body = message ?: "Downloaded, verified & ready for offline use."
                                )
                            } else if (!message.isNullOrBlank()) {
                                postCompletionNotification(
                                    title = "${model.name} Download Failed",
                                    body = message
                                )
                            }
                        }
                    )
                }
            }

            ACTION_PAUSE_DOWNLOAD -> {
                container.modelDownloadManager.cancelActiveJob(modelId)
                removeActiveAndCheckStop(modelId)
            }
        }

        return START_NOT_STICKY
    }

    private fun ensureForegroundNotification() {
        val notification = buildOngoingNotification()
        if (!isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    ONGOING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(ONGOING_NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        } else {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(ONGOING_NOTIFICATION_ID, notification)
        }
    }

    private fun refreshOngoingNotification() {
        if (activeNotifications.isEmpty()) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(ONGOING_NOTIFICATION_ID, buildOngoingNotification())
    }

    private fun removeActiveAndCheckStop(modelId: String) {
        activeNotifications.remove(modelId)
        if (activeNotifications.isEmpty()) {
            isForegroundStarted = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            refreshOngoingNotification()
        }
    }

    private fun buildOngoingNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val entries = activeNotifications.values.toList()
        val primary = entries.firstOrNull()
        val count = entries.size

        val title = when {
            primary == null -> "Downloading AI model…"
            count == 1 -> "Downloading ${primary.modelName}"
            else -> "Downloading $count models · ${primary.modelName}"
        }

        val totalBytes = entries.sumOf { it.totalBytes.coerceAtLeast(0L) }
        val downloadedBytes = entries.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
        val allIndeterminate = entries.isEmpty() || entries.all { it.indeterminate } || totalBytes <= 0L
        val pct = if (!allIndeterminate && totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val detailText = when {
            primary == null -> "Preparing download…"
            primary.indeterminate -> primary.phaseLabel
            totalBytes > 0L -> "$pct% · ${formatFileSize(downloadedBytes)} / ${formatFileSize(totalBytes)}"
            else -> primary.phaseLabel
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(detailText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPi)
            .setProgress(100, pct, allIndeterminate)

        if (primary != null) {
            val pausePi = PendingIntent.getService(
                this,
                primary.modelId.hashCode(),
                Intent(this, ModelDownloadForegroundService::class.java).apply {
                    action = ACTION_PAUSE_DOWNLOAD
                    putExtra(EXTRA_MODEL_ID, primary.modelId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Pause", pausePi)
        }

        return builder.build()
    }

    private fun postCompletionNotification(title: String, body: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Model Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows background progress while downloading local Voice and LLM models."
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "recruittape_model_downloads"
        private const val ONGOING_NOTIFICATION_ID = 4082

        const val ACTION_START_DOWNLOAD = "com.example.action.START_MODEL_DOWNLOAD"
        const val ACTION_PAUSE_DOWNLOAD = "com.example.action.PAUSE_MODEL_DOWNLOAD"
        const val EXTRA_MODEL_ID = "extra_model_id"
        const val EXTRA_MODEL_NAME = "extra_model_name"

        fun startDownload(context: Context, modelId: String, modelName: String) {
            val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_MODEL_ID, modelId)
                putExtra(EXTRA_MODEL_NAME, modelName)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseDownload(context: Context, modelId: String) {
            val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                action = ACTION_PAUSE_DOWNLOAD
                putExtra(EXTRA_MODEL_ID, modelId)
            }
            runCatching { context.startService(intent) }
        }
    }
}
