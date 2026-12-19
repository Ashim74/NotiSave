package com.droidnova.notificationhistory.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.droidnova.notificationhistory.MainActivity
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.presentation.navigation.LaunchAction
import com.droidnova.notificationhistory.service.NotificationLook.withAppLook
import com.droidnova.notificationhistory.utils.CrashReporter
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * "Remind me" on one saved notification: at the chosen time it is shown again, and a tap opens
 * it in the app. An inexact alarm fires it (no exact-alarm permission, so it may come a few
 * minutes late); alarms are lost on a reboot, so a WorkManager job a minute later backs it up.
 * Whichever comes first claims the reminder, the other finds nothing to do.
 */
object NotificationReminders {

    private const val PREFS_NAME = "notification_reminders"
    private const val CHANNEL_ID = "message_reminders"
    private const val BASE_NOTIFICATION_ID = 6000
    private const val ID_RANGE = 1000L
    private const val BACKUP_DELAY_MS = 60_000L
    /** An alarm may be delivered slightly early. */
    private const val EARLY_MS = 60_000L
    private const val TONE_START_MS = 500L
    /** A broadcast may run for 10 s. */
    private const val TONE_MAX_MS = 5_000L
    internal const val KEY_ID = "id"

    private val lock = Any()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** When the reminder of row [id] is due (epoch ms), or null when it has none. */
    fun timeOf(context: Context, id: Long): Long? =
        runCatching { prefs(context).getLong(id.toString(), 0L) }.getOrDefault(0L).takeIf { it > 0L }

    /** Sets (or moves) the reminder of row [id] to [at]. */
    fun set(context: Context, id: Long, at: Long) {
        synchronized(lock) { prefs(context).edit().putLong(id.toString(), at).apply() }
        runCatching {
            context.getSystemService(AlarmManager::class.java)
                ?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context, id))
        }.onFailure(CrashReporter::record)
        runCatching {
            val delay = (at - System.currentTimeMillis()).coerceAtLeast(0L) + BACKUP_DELAY_MS
            val request = OneTimeWorkRequestBuilder<NotificationReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_ID to id))
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(workName(id), ExistingWorkPolicy.REPLACE, request)
        }.onFailure(CrashReporter::record)
    }

    fun cancel(context: Context, id: Long) {
        synchronized(lock) { prefs(context).edit().remove(id.toString()).apply() }
        runCatching {
            context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context, id))
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(id))
        }.onFailure(CrashReporter::record)
    }

    /** Shows the reminder of row [id] if it is due and the row is still there. */
    internal suspend fun fire(context: Context, id: Long) {
        val claimed = synchronized(lock) {
            val at = timeOf(context, id)
            val due = at != null && at <= System.currentTimeMillis() + EARLY_MS
            if (due) prefs(context).edit().remove(id.toString()).apply()
            due
        }
        if (!claimed) return
        val row = AppDatabase.getInstance(context).notificationDao().findById(id) ?: return
        if (row.isTrashed) return
        show(context, id, row.packageName, row.title, row.message)
    }

    private suspend fun show(context: Context, id: Long, packageName: String, title: String, message: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_reminder_channel),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                    enableVibration(true)
                }
            )
        }
        val appName = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
        val notificationId = BASE_NOTIFICATION_ID + (id % ID_RANGE).toInt()
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LaunchAction.EXTRA_OPEN, LaunchAction.OPEN_HISTORY)
            putExtra(LaunchAction.EXTRA_NOTIFICATION_ID, id)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .withAppLook(context)
            .setSubText(appName)
            .setContentTitle("⏰ " + title.ifBlank { appName })
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(
                PendingIntent.getActivity(
                    context, notificationId, open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        // Without POST_NOTIFICATIONS on API 33+ the system drops this silently.
        runCatching {
            manager.notify(notificationId, notification)
            playIfMuted(context, manager)
        }.onFailure(CrashReporter::record)
    }

    /**
     * Some phones keep a separate notification volume, often at zero, and the reminder would come
     * unheard. Then the tone is played here at the alarm volume (a channel can't: the system may
     * put its sound back on the notification volume). Silent, vibrate and Do Not Disturb are kept,
     * and so is a channel the user turned down.
     */
    private suspend fun playIfMuted(context: Context, manager: NotificationManager) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        val channel = manager.getNotificationChannel(CHANNEL_ID) ?: return
        val muted = audio.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
            audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0
        val allowed = manager.areNotificationsEnabled() &&
            channel.importance >= NotificationManager.IMPORTANCE_DEFAULT && channel.sound != null &&
            manager.currentInterruptionFilter <= NotificationManager.INTERRUPTION_FILTER_ALL
        if (!muted || !allowed) return
        val tone = RingtoneManager.getRingtone(context, channel.sound) ?: return
        tone.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        try {
            tone.play()
            // The process must stay until the tone ends; a long one is cut.
            delay(TONE_START_MS)
            withTimeoutOrNull(TONE_MAX_MS) { while (tone.isPlaying) delay(100) }
        } finally {
            tone.stop()
        }
    }

    private fun workName(id: Long) = "notification_reminder_$id"

    private fun alarmIntent(context: Context, id: Long): PendingIntent {
        // The data URI makes each row's alarm its own.
        val intent = Intent(context, NotificationReminderReceiver::class.java)
            .setData(Uri.parse("reminder:$id"))
            .putExtra(KEY_ID, id)
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** The ready-made times offered at [now]; "this evening" only while it is still well ahead. */
internal data class ReminderTimes(
    val inAnHour: LocalDateTime,
    val evening: LocalDateTime?,
    val tomorrow: LocalDateTime
)

internal fun reminderTimes(now: LocalDateTime): ReminderTimes {
    val evening = now.toLocalDate().atTime(LocalTime.of(19, 0))
    return ReminderTimes(
        inAnHour = now.plusHours(1),
        evening = evening.takeIf { now.plusHours(1).isBefore(it) },
        tomorrow = now.toLocalDate().plusDays(1).atTime(LocalTime.of(9, 0))
    )
}

class NotificationReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(NotificationReminders.KEY_ID, 0L).takeIf { it > 0L } ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationReminders.fire(context.applicationContext, id)
            } catch (t: Throwable) {
                CrashReporter.record(t)
            } finally {
                pending.finish()
            }
        }
    }
}

class NotificationReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching { NotificationReminders.fire(applicationContext, inputData.getLong(NotificationReminders.KEY_ID, 0L)) }
            .onFailure(CrashReporter::record)
        return Result.success()
    }
}
