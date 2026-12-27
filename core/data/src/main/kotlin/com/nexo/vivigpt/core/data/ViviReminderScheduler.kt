package com.nexo.vivigpt.core.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.AlarmClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nexo.vivigpt.core.common.ReminderTimeResolver
import com.nexo.vivigpt.core.model.ReminderRecord
import com.nexo.vivigpt.core.model.ReminderRepeat
import java.util.concurrent.TimeUnit

/**
 * Play-Policy-compliant reminder scheduler using WorkManager + NotificationManager.
 * No SCHEDULE_EXACT_ALARM permission required. Supports one-time, daily, and weekly reminders.
 */
object ViviReminderScheduler {
    const val CHANNEL_ID = "vivi_reminders"
    const val EXTRA_REMINDER_AI_PROMPT = "vivi_extra_reminder_ai_prompt"
    const val EXTRA_REMINDER_TEXT = "vivi_extra_reminder_text"
    internal const val KEY_ID = "reminder_id"
    internal const val KEY_TEXT = "reminder_text"
    internal const val KEY_REPEAT = "reminder_repeat"
    internal const val KEY_TRIGGER_MS = "reminder_trigger_ms"
    internal const val KEY_AI_PROMPT = "reminder_ai_prompt"

    private fun workName(id: String): String = "vivi_reminder_$id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Reminders",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Scheduled reminders from ViviGPT"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun notificationsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun schedule(context: Context, record: ReminderRecord) {
        if (!record.enabled) {
            cancel(context, record.id)
            return
        }
        ensureChannel(context)
        val delayMs = (record.triggerAtMs - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val data = Data.Builder()
            .putString(KEY_ID, record.id)
            .putString(KEY_TEXT, record.text)
            .putString(KEY_REPEAT, record.repeat.name)
            .putLong(KEY_TRIGGER_MS, record.triggerAtMs)
            .putString(KEY_AI_PROMPT, record.aiPrompt)
            .build()
        val request = OneTimeWorkRequestBuilder<ReminderNotificationWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag("vivi_reminder")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(workName(record.id), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
    }

    fun syncAll(context: Context, reminders: List<ReminderRecord>) {
        val now = System.currentTimeMillis()
        reminders.forEach { r ->
            if (r.enabled && (r.triggerAtMs > now || r.repeat != ReminderRepeat.NONE)) {
                val effective = if (r.triggerAtMs <= now) {
                    val next = ReminderTimeResolver.nextTriggerAfter(r, now) ?: return@forEach
                    r.copy(triggerAtMs = next)
                } else {
                    r
                }
                schedule(context, effective)
            } else {
                cancel(context, r.id)
            }
        }
    }
}

class ReminderNotificationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(ViviReminderScheduler.KEY_ID) ?: return Result.failure()
        val text = inputData.getString(ViviReminderScheduler.KEY_TEXT) ?: "Reminder"
        val repeat = inputData.getString(ViviReminderScheduler.KEY_REPEAT)
            ?.let { runCatching { ReminderRepeat.valueOf(it) }.getOrNull() }
            ?: ReminderRepeat.NONE
        val triggerMs = inputData.getLong(ViviReminderScheduler.KEY_TRIGGER_MS, System.currentTimeMillis())
        val aiPrompt = inputData.getString(ViviReminderScheduler.KEY_AI_PROMPT).orEmpty().trim()

        ViviReminderScheduler.ensureChannel(applicationContext)
        if (ViviReminderScheduler.notificationsAllowed(applicationContext)) {
            val launchIntent = applicationContext.packageManager
                .getLaunchIntentForPackage(applicationContext.packageName)
                ?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    if (aiPrompt.isNotBlank()) {
                        putExtra(ViviReminderScheduler.EXTRA_REMINDER_AI_PROMPT, aiPrompt)
                        putExtra(ViviReminderScheduler.EXTRA_REMINDER_TEXT, text)
                    }
                }
            val contentIntent = launchIntent?.let {
                PendingIntent.getActivity(
                    applicationContext,
                    id.hashCode(),
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val bigText = if (aiPrompt.isNotBlank()) "$text\n\nAI: $aiPrompt" else text
            val notification = NotificationCompat.Builder(
                applicationContext,
                ViviReminderScheduler.CHANNEL_ID,
            )
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("ViviGPT")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .apply {
                    if (contentIntent != null) setContentIntent(contentIntent)
                }
                .build()
            runCatching {
                NotificationManagerCompat.from(applicationContext).notify(id.hashCode(), notification)
            }
        }

        if (repeat != ReminderRepeat.NONE) {
            val record = ReminderRecord(
                id = id,
                text = text,
                triggerAtMs = triggerMs,
                repeat = repeat,
                enabled = true,
                aiPrompt = aiPrompt,
            )
            ReminderTimeResolver.nextTriggerAfter(record, System.currentTimeMillis() + 5_000L)?.let { nextMs ->
                ViviReminderScheduler.schedule(applicationContext, record.copy(triggerAtMs = nextMs))
            }
        }
        return Result.success()
    }
}

/** Safe Clock app intents for alarms and timers (adapted from ReminderTools.kt). */
object ViviClockIntents {
    fun setAlarm(context: Context, hour: Int, minute: Int, label: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.take(80))
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun setTimer(context: Context, seconds: Int, label: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.take(80))
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }
}
