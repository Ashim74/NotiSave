package com.droidnova.notificationhistory.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.droidnova.notificationhistory.MainActivity
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import com.droidnova.notificationhistory.presentation.navigation.LaunchAction
import com.droidnova.notificationhistory.service.NotificationLook.withAppLook
import com.droidnova.notificationhistory.utils.CrashReporter
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * Follow up (Premium): chats and missed calls the user swiped away without opening are kept,
 * and one quiet notification at 7 PM lists them. Opening the chat later (a tap, or the app
 * clearing it once read) or replying from the notification takes it off the list.
 *
 * Whether a missed call was returned can't be known: reading the call log is reserved for
 * dialer apps on Play. A missed call the user opened counts as seen.
 */
object FollowUps {

    /** A chat or missed call to come back to. [at] is when it was swiped away (wall clock). */
    data class Item(
        val packageName: String,
        val title: String,
        val text: String,
        val at: Long,
        val call: Boolean
    )

    private const val PREFS_NAME = "follow_ups"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ITEMS = "items"
    private const val KEY_LAST_SHOWN_DAY = "last_shown_day"
    private const val WORK_NAME = "follow_up_reminder"
    private const val CHANNEL_ID = "follow_up_reminder"
    private const val NOTIFICATION_ID = 4202

    private val REMINDER_TIME: LocalTime = LocalTime.of(19, 0)
    private const val MAX_ITEMS = 30
    private val KEEP_MS = TimeUnit.DAYS.toMillis(2)
    private val REMIND_WINDOW_MS = TimeUnit.DAYS.toMillis(1)
    /** Children of a swiped summary go within milliseconds of it. */
    private const val GROUP_SWIPE_MS = 2_000L
    private const val CATEGORY_MISSED_CALL = "missed_call"

    private val summarySwipedAt = HashMap<String, Long>()
    private val lock = Any()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_ENABLED, true) }.getOrDefault(true)

    fun setEnabled(context: Context, enabled: Boolean) {
        runCatching { prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply() }
            .onFailure(CrashReporter::record)
        if (enabled) sync(context) else {
            cancelWork(context)
            clear(context)
        }
    }

    /** On every process start: keeps the evening job in line with the switch. */
    fun sync(context: Context) {
        if (!isEnabled(context)) {
            cancelWork(context)
            return
        }
        runCatching {
            val now = LocalDateTime.now()
            var next = now.toLocalDate().atTime(REMINDER_TIME)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val request = PeriodicWorkRequestBuilder<FollowUpWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }.onFailure(CrashReporter::record)
    }

    private fun cancelWork(context: Context) {
        runCatching { WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME) }
            .onFailure(CrashReporter::record)
    }

    /** Newest first, without ones older than two days. */
    fun items(context: Context): List<Item> = synchronized(lock) {
        val now = System.currentTimeMillis()
        read(context).filter { now - it.at in 0..KEEP_MS }.sortedByDescending { it.at }
    }

    fun remove(context: Context, packageName: String, title: String) = synchronized(lock) {
        val items = read(context)
        val left = items.filterNot { it.packageName == packageName && it.title == title }
        if (left.size != items.size) write(context, left)
    }

    fun clear(context: Context) = synchronized(lock) {
        write(context, emptyList())
        cancelShown(context)
    }

    /**
     * A notification of a tracked app went away. Swiped (or cleared) chats and missed calls go
     * on the list; one the user opened, or the app cleared after it was read, comes off it.
     */
    fun onRemoved(context: Context, sbn: StatusBarNotification, reason: Int) {
        runCatching {
            val notification = sbn.notification ?: return
            val packageName = sbn.packageName ?: return
            val swiped = reason == NotificationListenerService.REASON_CANCEL ||
                reason == NotificationListenerService.REASON_CANCEL_ALL
            if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
                if (swiped) synchronized(lock) { summarySwipedAt[packageName] = System.currentTimeMillis() }
                return
            }
            val item = itemOf(packageName, notification) ?: return
            val swipedWithSummary = reason == NotificationListenerService.REASON_GROUP_SUMMARY_CANCELED &&
                synchronized(lock) { summarySwipedAt[packageName] }
                    ?.let { System.currentTimeMillis() - it in 0..GROUP_SWIPE_MS } == true
            when {
                swiped || swipedWithSummary -> add(context, item)
                reason == NotificationListenerService.REASON_CLICK ||
                    reason == NotificationListenerService.REASON_APP_CANCEL ->
                    remove(context, packageName, item.title)
            }
        }.onFailure(CrashReporter::record)
    }

    /** The user replied from the chat's notification: nothing to follow up. */
    fun onReplied(context: Context, packageName: String, notification: Notification) {
        runCatching {
            itemOf(packageName, notification)?.let { remove(context, packageName, it.title) }
        }.onFailure(CrashReporter::record)
    }

    /** A chat or a missed call, or null for any other notification. */
    private fun itemOf(packageName: String, notification: Notification): Item? {
        val extras = notification.extras
        val title = (extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (isMissedCall(packageName, notification, title, text)) {
            // "Missed call" is often the title, with the caller as the text.
            val caller = if (title.contains("missed", ignoreCase = true) && text.isNotEmpty()) text else title
            if (caller.isEmpty()) return null
            return Item(packageName, caller, "", System.currentTimeMillis(), call = true)
        }
        val messages = NotificationContentExtractor.extractMessages(notification)
        val chat = messages.isNotEmpty() || notification.category == Notification.CATEGORY_MESSAGE
        if (!chat || title.isEmpty()) return null
        val last = messages.lastOrNull()?.text ?: text
        return Item(packageName, title, last.lineSequence().firstOrNull().orEmpty(), System.currentTimeMillis(), call = false)
    }

    private fun isMissedCall(packageName: String, notification: Notification, title: String, text: String): Boolean {
        if (notification.category == CATEGORY_MISSED_CALL) return true
        val phoneApp = notification.category == Notification.CATEGORY_CALL ||
            listOf("dialer", "incallui", "telecom", "contacts", "phone").any {
                packageName.lowercase(Locale.ROOT).contains(it)
            }
        return phoneApp && (title.contains("missed call", true) || text.contains("missed call", true))
    }

    private fun add(context: Context, item: Item) = synchronized(lock) {
        val items = read(context).filterNot { it.packageName == item.packageName && it.title == item.title }
        write(context, (listOf(item) + items).take(MAX_ITEMS))
    }

    private fun read(context: Context): List<Item> = runCatching {
        val array = JSONArray(prefs(context).getString(KEY_ITEMS, null) ?: return emptyList())
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Item(o.getString("p"), o.getString("t"), o.optString("x"), o.getLong("a"), o.optBoolean("c"))
        }
    }.getOrDefault(emptyList())

    private fun write(context: Context, items: List<Item>) {
        val array = JSONArray()
        items.forEach {
            array.put(JSONObject().put("p", it.packageName).put("t", it.title).put("x", it.text).put("a", it.at).put("c", it.call))
        }
        runCatching { prefs(context).edit().putString(KEY_ITEMS, array.toString()).apply() }
            .onFailure(CrashReporter::record)
    }

    internal suspend fun runCheck(context: Context) {
        if (!isEnabled(context)) return
        if (!UserPreferences(context).isPremium.first()) return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = LocalDateTime.now(zone)
        // Periodic work drifts: only near 7 PM, and once a day.
        if (!DailyReminder.isNearReminderTime(now, REMINDER_TIME)) return
        val prefs = prefs(context)
        if (prefs.getLong(KEY_LAST_SHOWN_DAY, -1L) == today.toEpochDay()) return
        val nowMs = System.currentTimeMillis()
        val due = items(context).filter { nowMs - it.at <= REMIND_WINDOW_MS }
        if (due.isEmpty()) return
        show(context, due)
        prefs.edit().putLong(KEY_LAST_SHOWN_DAY, today.toEpochDay()).apply()
    }

    private fun show(context: Context, items: List<Item>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.settings_follow_up),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LaunchAction.EXTRA_OPEN, LaunchAction.OPEN_FOLLOW_UP)
        }
        val pendingIntent = PendingIntent.getActivity(
            context, NOTIFICATION_ID, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val names = items.map { it.title }.distinct()
        val style = NotificationCompat.InboxStyle()
        items.take(5).forEach { item ->
            style.addLine(
                if (item.call) "${item.title} · ${context.getString(R.string.follow_up_missed_call)}"
                else "${item.title} · ${item.text}"
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .withAppLook(context)
            .setContentTitle(context.getString(R.string.follow_up_title))
            .setContentText(names.take(3).joinToString(", "))
            .setStyle(style)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }.onFailure(CrashReporter::record)
    }

    private fun cancelShown(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
    }
}

class FollowUpWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Never retry or fail: tomorrow's run is the retry.
        runCatching { FollowUps.runCheck(applicationContext) }.onFailure(CrashReporter::record)
        return Result.success()
    }
}
