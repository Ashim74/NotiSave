package com.droidnova.notificationhistory.service

import com.droidnova.notificationhistory.service.NotificationLook.withAppLook
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.droidnova.notificationhistory.MainActivity
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.core.permission.NotificationAccessChecker
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.presentation.navigation.LaunchAction
import com.droidnova.notificationhistory.utils.Analytics
import com.droidnova.notificationhistory.utils.CrashReporter
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Daily reminder: if the user hasn't opened the app that day, one notification around the
 * time they chose (8:00 PM by default) says how many notifications were saved today and opens
 * History.
 *
 * On by default, switchable in Settings. One short WorkManager job a day, no service. It stays
 * quiet when the app was opened today, when nothing was saved today, or without notification
 * access (there is nothing to show then).
 */
object DailyReminder {

    private const val WORK_NAME = "daily_reminder"
    private const val PREFS_NAME = "daily_reminder"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_OPENED_AT = "last_opened_at"
    private const val KEY_LAST_SHOWN_DAY = "last_shown_day"
    private const val CHANNEL_ID = "daily_reminder"
    private const val NOTIFICATION_ID = 4201

    private const val KEY_HOUR = "hour"
    private const val KEY_MINUTE = "minute"

    /** Default reminder time; the user can change it in Settings. */
    private const val DEFAULT_HOUR = 20
    private const val DEFAULT_MINUTE = 0

    /** A run that comes earlier than this before the chosen time waits for the next one. */
    private const val EARLY_MINUTES = 30L
    /** A run held back longer than this (Doze) skips the day instead of buzzing late. */
    private const val LATE_MINUTES = 150L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** The chosen reminder time, 8:00 PM unless the user changed it. */
    fun reminderTime(context: Context): LocalTime = runCatching {
        val prefs = prefs(context)
        LocalTime.of(prefs.getInt(KEY_HOUR, DEFAULT_HOUR), prefs.getInt(KEY_MINUTE, DEFAULT_MINUTE))
    }.getOrDefault(LocalTime.of(DEFAULT_HOUR, DEFAULT_MINUTE))

    /** Saves a new time and moves the daily job to it. */
    fun setReminderTime(context: Context, hour: Int, minute: Int) {
        val appContext = context.applicationContext
        runCatching {
            prefs(appContext).edit().putInt(KEY_HOUR, hour).putInt(KEY_MINUTE, minute).apply()
        }.onFailure(CrashReporter::record)
        if (isEnabled(appContext)) schedule(appContext, reschedule = true)
        Analytics.log(
            appContext,
            Analytics.DAILY_REMINDER_TIME_CHANGED,
            android.os.Bundle().apply { putLong(Analytics.PARAM_HOUR, hour.toLong()) }
        )
    }

    fun isEnabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_ENABLED, true) }.getOrDefault(true)

    fun setEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        runCatching { prefs(appContext).edit().putBoolean(KEY_ENABLED, enabled).apply() }
            .onFailure(CrashReporter::record)
        if (enabled) {
            schedule(appContext)
        } else {
            runCatching { WorkManager.getInstance(appContext).cancelUniqueWork(WORK_NAME) }
                .onFailure(CrashReporter::record)
            cancelShown(appContext)
        }
        Analytics.log(
            appContext,
            Analytics.DAILY_REMINDER_TOGGLED,
            android.os.Bundle().apply { putLong(Analytics.PARAM_ENABLED, if (enabled) 1L else 0L) }
        )
    }

    /** On every process start: keeps the daily job in line with the switch. */
    fun sync(context: Context) {
        if (isEnabled(context)) schedule(context) else {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME) }
                .onFailure(CrashReporter::record)
        }
    }

    /** The user opened the app: no reminder today, and an unread one goes away. */
    fun markOpened(context: Context) {
        runCatching {
            prefs(context).edit().putLong(KEY_LAST_OPENED_AT, System.currentTimeMillis()).apply()
        }.onFailure(CrashReporter::record)
        cancelShown(context)
    }

    /**
     * First run lands at the next reminder time. Normally an existing schedule keeps its timing;
     * [reschedule] (a new time) replaces it so the job moves to the new time.
     */
    private fun schedule(context: Context, reschedule: Boolean = false) {
        runCatching {
            val delay = delayUntilNextReminder(reminderTime(context))
            val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                if (reschedule) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }.onFailure(CrashReporter::record)
    }

    private fun delayUntilNextReminder(
        time: LocalTime,
        now: LocalDateTime = LocalDateTime.now()
    ): Duration {
        var next = now.toLocalDate().atTime(time)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }

    internal suspend fun runCheck(context: Context) {
        if (!isEnabled(context)) return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val prefs = prefs(context)
        // Periodic work drifts (and Doze can hold it for hours): remind only close to the
        // chosen time, never hours later, and never twice on one day.
        if (!isNearReminderTime(LocalDateTime.now(zone), reminderTime(context))) return
        if (prefs.getLong(KEY_LAST_SHOWN_DAY, -1L) == today.toEpochDay()) return
        val lastOpened = prefs.getLong(KEY_LAST_OPENED_AT, 0L)
        val startOfToday = today.atStartOfDay(zone).toInstant().toEpochMilli()
        if (lastOpened >= startOfToday) return
        if (!NotificationAccessChecker.hasNotificationAccessPermission(context)) return

        val endOfToday = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val savedToday = AppDatabase.getInstance(context).notificationDao()
            .countActiveBetween(startOfToday, endOfToday)
        if (savedToday <= 0) return

        show(context, savedToday)
        prefs.edit().putLong(KEY_LAST_SHOWN_DAY, today.toEpochDay()).apply()
    }

    /**
     * Whether [now] is within the window around today's [time]: from [EARLY_MINUTES] before to
     * [LATE_MINUTES] after, kept inside the same day so a late run never spills past midnight.
     */
    internal fun isNearReminderTime(now: LocalDateTime, time: LocalTime): Boolean {
        val target = now.toLocalDate().atTime(time)
        val windowStart = target.minusMinutes(EARLY_MINUTES)
        val endOfDay = now.toLocalDate().atTime(LocalTime.MAX)
        val windowEnd = target.plusMinutes(LATE_MINUTES).let { if (it.isAfter(endOfDay)) endOfDay else it }
        return !now.isBefore(windowStart) && !now.isAfter(windowEnd)
    }

    private fun show(context: Context, count: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context, manager)
        val openHistory = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LaunchAction.EXTRA_OPEN, LaunchAction.OPEN_HISTORY)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openHistory,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = context.resources.getQuantityString(R.plurals.daily_reminder_text, count, count)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .withAppLook(context)
            .setContentTitle(context.getString(R.string.daily_reminder_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        // Without POST_NOTIFICATIONS on API 33+ the system drops this silently.
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
            .onSuccess { Analytics.log(context, Analytics.DAILY_REMINDER_SHOWN) }
            .onFailure(CrashReporter::record)
    }

    private fun cancelShown(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    private fun ensureChannel(context: Context, manager: NotificationManager) {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.daily_reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.daily_reminder_channel_description)
        }
        manager.createNotificationChannel(channel)
    }
}

class DailyReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Never retry or fail: tomorrow's run is the retry.
        runCatching { DailyReminder.runCheck(applicationContext) }
            .onFailure(CrashReporter::record)
        return Result.success()
    }
}
