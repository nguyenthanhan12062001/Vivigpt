package com.nexo.vivigpt.feature.chat.impl

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nexo.vivigpt.core.designsystem.R

/**
 * Foreground keepalive service during active streaming AI responses so Android
 * does not suspend long network generation streams when the app is backgrounded.
 */
class ChatGenerationService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val modelLabel = intent?.getStringExtra(EXTRA_MODEL_LABEL).orEmpty()
        ensureNotificationChannel()
        val notification = buildNotification(modelLabel)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_generation_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(modelLabel: String): Notification {
        val title = if (modelLabel.isNotBlank()) {
            "$modelLabel · ${getString(R.string.notif_generation_title)}"
        } else {
            getString(R.string.notif_generation_title)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(getString(R.string.notif_generation_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "vivi_generation"
        private const val NOTIFICATION_ID = 4107
        private const val ACTION_START = "com.nexo.vivigpt.action.START_KEEPALIVE"
        private const val ACTION_STOP = "com.nexo.vivigpt.action.STOP_KEEPALIVE"
        private const val EXTRA_MODEL_LABEL = "extra_model_label"

        fun start(context: Context?, modelLabel: String) {
            if (context == null) return
            val intent = Intent(context, ChatGenerationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODEL_LABEL, modelLabel)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context?) {
            if (context == null) return
            val intent = Intent(context, ChatGenerationService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
