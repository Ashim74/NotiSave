package com.droidnova.notificationhistory.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
import com.droidnova.notificationhistory.service.NotificationLook.withAppLook
import com.droidnova.notificationhistory.utils.CrashReporter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** A message waiting to go to one chat at [at] (epoch ms). */
data class ScheduledMessage(
    val text: String,
    val at: Long,
    val packageName: String,
    val chatName: String
)

internal enum class DueAction { WAIT, SEND, ASK }

/** An alarm may be delivered slightly early. */
private const val EARLY_MS = 60_000L

/** Later than this (the phone was off) the message may no longer fit, so the user decides. */
private const val MAX_LATE_MS = 30 * 60_000L

internal fun dueAction(at: Long, now: Long): DueAction = when {
    now < at - EARLY_MS -> DueAction.WAIT
    now <= at + MAX_LATE_MS -> DueAction.SEND
    else -> DueAction.ASK
}

/**
 * One message per chat, sent at a chosen time. Android only lets this app write to a chat through
 * the "Reply" action of a notification that is still shown. When there is none, a notification
 * hands the text to the chat app instead, and the user picks the chat and sends it there.
 * Fired like [NotificationReminders]: an inexact alarm, with a WorkManager job behind it.
 */
object ScheduledMessages {

    /** Messages a free user can have waiting, over all chats; more need Premium. */
    private const val FREE_LIMIT = 1

    private const val PREFS_NAME = "scheduled_messages"
    private const val CHANNEL_ID = "scheduled_messages"
    private const val NOTIFICATION_ID = 7000
    private const val BACKUP_DELAY_MS = 60_000L
    /** After a cold start the listener needs a moment to find the shown notifications again. */
    private const val TARGET_WAIT_MS = 5_000L
    internal const val KEY_CONVERSATION = "conversation"

    private val lock = Any()
    private val messages = MutableStateFlow<Map<String, ScheduledMessage>?>(null)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun load(context: Context): Map<String, ScheduledMessage> = synchronized(lock) {
        messages.value ?: prefs(context).all.mapNotNull { (key, value) ->
            runCatching {
                val json = JSONObject(value as String)
                key to ScheduledMessage(
                    text = json.getString("text"),
                    at = json.getLong("at"),
                    packageName = json.getString("package"),
                    chatName = json.getString("chat")
                )
            }.onFailure(CrashReporter::record).getOrNull()
        }.toMap().also { messages.value = it }
    }

    fun observe(context: Context, conversationKey: String): Flow<ScheduledMessage?> {
        load(context)
        return messages.map { it?.get(conversationKey) }.distinctUntilChanged()
    }

    fun canAdd(context: Context, premium: Boolean): Boolean = premium || load(context).size < FREE_LIMIT

    /** Sets the message of [conversationKey], replacing one already waiting. */
    fun set(context: Context, conversationKey: String, message: ScheduledMessage) {
        synchronized(lock) {
            val json = JSONObject()
                .put("text", message.text)
                .put("at", message.at)
                .put("package", message.packageName)
                .put("chat", message.chatName)
            val current = load(context)
            prefs(context).edit().putString(conversationKey, json.toString()).apply()
            messages.value = current + (conversationKey to message)
        }
        runCatching {
            context.getSystemService(AlarmManager::class.java)
                ?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.at, alarmIntent(context, conversationKey))
        }.onFailure(CrashReporter::record)
        runCatching {
            val delay = (message.at - System.currentTimeMillis()).coerceAtLeast(0L) + BACKUP_DELAY_MS
            val request = OneTimeWorkRequestBuilder<ScheduledMessageWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_CONVERSATION to conversationKey))
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(workName(conversationKey), ExistingWorkPolicy.REPLACE, request)
        }.onFailure(CrashReporter::record)
    }

    /** Takes back the message of [conversationKey]; null when it already went out. */
    fun cancel(context: Context, conversationKey: String): ScheduledMessage? {
        val removed = remove(context, conversationKey) { true } ?: return null
        runCatching {
            context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context, conversationKey))
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(conversationKey))
        }.onFailure(CrashReporter::record)
        return removed
    }

    private fun remove(
        context: Context,
        conversationKey: String,
        condition: (ScheduledMessage) -> Boolean
    ): ScheduledMessage? = synchronized(lock) {
        val current = load(context)
        val message = current[conversationKey]?.takeIf(condition) ?: return null
        prefs(context).edit().remove(conversationKey).apply()
        messages.value = current - conversationKey
        message
    }

    /** Sends the message of [conversationKey] if it is due. Removed first: it must never go twice. */
    internal suspend fun fire(context: Context, conversationKey: String) {
        val now = System.currentTimeMillis()
        val message = remove(context, conversationKey) { dueAction(it.at, now) != DueAction.WAIT } ?: return
        val sent = dueAction(message.at, now) == DueAction.SEND &&
            withTimeoutOrNull(TARGET_WAIT_MS) {
                ReplyTargetStore.observe(conversationKey).first { it != null }
            } != null &&
            ReplySender.send(context, conversationKey, message.text)
        if (!sent) askToSend(context, conversationKey, message)
    }

    private fun askToSend(context: Context, conversationKey: String, message: ScheduledMessage) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.schedule_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .withAppLook(context)
            .setSubText(context.getString(R.string.schedule_due_tap))
            .setContentTitle(context.getString(R.string.schedule_due_title, message.chatName))
            .setContentText(message.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
            .setContentIntent(
                PendingIntent.getActivity(
                    context, conversationKey.hashCode(), handOverIntent(context, message),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        // Without POST_NOTIFICATIONS on API 33+ the system drops this silently.
        // The tag keeps two chats' messages apart.
        runCatching { manager.notify(conversationKey, NOTIFICATION_ID, notification) }
            .onFailure(CrashReporter::record)
    }

    /** Opens the chat app with the text ready; its start screen, or this app, when it takes no text. */
    private fun handOverIntent(context: Context, message: ScheduledMessage): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .setPackage(message.packageName)
            .putExtra(Intent.EXTRA_TEXT, message.text)
        val pm = context.packageManager
        val intent = send.takeIf { it.resolveActivity(pm) != null }
            ?: pm.getLaunchIntentForPackage(message.packageName)
            ?: Intent(context, MainActivity::class.java)
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun workName(conversationKey: String) = "scheduled_message_$conversationKey"

    private fun alarmIntent(context: Context, conversationKey: String): PendingIntent {
        // The data URI makes each chat's alarm its own.
        val intent = Intent(context, ScheduledMessageReceiver::class.java)
            .setData(Uri.fromParts("scheduled", conversationKey, null))
            .putExtra(KEY_CONVERSATION, conversationKey)
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class ScheduledMessageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(ScheduledMessages.KEY_CONVERSATION) ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScheduledMessages.fire(context.applicationContext, key)
            } catch (t: Throwable) {
                CrashReporter.record(t)
            } finally {
                pending.finish()
            }
        }
    }
}

class ScheduledMessageWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val key = inputData.getString(ScheduledMessages.KEY_CONVERSATION) ?: return Result.success()
        runCatching { ScheduledMessages.fire(applicationContext, key) }.onFailure(CrashReporter::record)
        return Result.success()
    }
}
