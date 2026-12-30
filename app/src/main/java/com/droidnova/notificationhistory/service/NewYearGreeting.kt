package com.droidnova.notificationhistory.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.droidnova.notificationhistory.MainActivity
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.presentation.components.NewYearPictures
import com.droidnova.notificationhistory.service.NotificationLook.withAppLook
import com.droidnova.notificationhistory.utils.CrashReporter
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * "Happy New Year" on the morning of 1 January: one notification with a flower picture, once a
 * year, without the app being opened. Its tap opens the app.
 */
object NewYearGreeting {
    private const val WORK_NAME = "new_year"
    private const val PREFS = "new_year"
    private const val KEY_SHOWN = "shown_year"
    private const val CHANNEL_ID = "greetings"
    private const val NOTIFICATION_ID = 4210

    private val MORNING: LocalTime = LocalTime.of(8, 0)
    private const val EARLY_MINUTES = 30L
    private const val LAST_HOUR = 22
    /** Updated on the day itself: not in the very moment of the update. */
    private const val SAME_DAY_DELAY_MINUTES = 10L

    internal enum class Due { Early, Now, Over }

    internal fun due(now: LocalDateTime): Due = when {
        now.monthValue == 12 -> Due.Early
        now.dayOfYear != 1 || now.hour >= LAST_HOUR -> Due.Over
        now.toLocalTime() < MORNING.minusMinutes(EARLY_MINUTES) -> Due.Early
        else -> Due.Now
    }

    /** When to run next; [doneYear] is the last year already wished. */
    internal fun nextRun(now: LocalDateTime, doneYear: Int): LocalDateTime {
        val thisYear = LocalDate.of(now.year, 1, 1).atTime(MORNING)
        val stillToday = now.dayOfYear == 1 && now.hour < LAST_HOUR && doneYear != now.year
        return if (stillToday) maxOf(thisYear, now.plusMinutes(SAME_DAY_DELAY_MINUTES)) else thisYear.plusYears(1)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun doneYear(context: Context) = prefs(context).getInt(KEY_SHOWN, 0)

    /** On every process start, so an update is enough: the app need not be opened. */
    fun sync(context: Context) {
        runCatching {
            val now = LocalDateTime.now()
            val request = OneTimeWorkRequestBuilder<NewYearWorker>()
                .setInitialDelay(Duration.between(now, nextRun(now, doneYear(context))).toMillis(), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }.onFailure(CrashReporter::record)
    }

    /** Returns false when it is too early (the time zone changed) and should be tried again. */
    internal suspend fun run(context: Context): Boolean {
        val now = LocalDateTime.now()
        when (due(now)) {
            Due.Early -> return false
            Due.Over -> return true
            Due.Now -> Unit
        }
        if (doneYear(context) == now.year) return true
        if (!UserPreferences(context).onboardingComplete.first()) return true
        show(context, now.year)
        prefs(context).edit().putInt(KEY_SHOWN, now.year).apply()
        return true
    }

    private fun show(context: Context, year: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID, context.getString(R.string.new_year_channel), NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val title = "🎉 " + context.getString(R.string.new_year_wish) + " " + year + " 🦋"
        val text = context.getString(R.string.new_year_text)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .withAppLook(context)
            .setLargeIcon(NewYearPictures.badge())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(
                NotificationCompat.BigPictureStyle().bigPicture(NewYearPictures.banner(context, year)).setSummaryText(text)
            )
            .setContentIntent(
                PendingIntent.getActivity(
                    context, NOTIFICATION_ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setAutoCancel(true)
            .setTimeoutAfter(TimeUnit.DAYS.toMillis(2))
            .build()
        // Without POST_NOTIFICATIONS on API 33+ the system drops this silently.
        manager.notify(NOTIFICATION_ID, notification)
    }
}

class NewYearWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val finished = runCatching { NewYearGreeting.run(applicationContext) }
            .onFailure(CrashReporter::record)
            .getOrDefault(true)
        return if (finished) Result.success() else Result.retry()
    }
}
