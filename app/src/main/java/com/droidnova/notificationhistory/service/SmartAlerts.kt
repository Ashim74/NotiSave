package com.droidnova.notificationhistory.service

import com.droidnova.notificationhistory.service.NotificationLook.withAppLook
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.droidnova.notificationhistory.MainActivity
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.presentation.navigation.LaunchAction
import com.droidnova.notificationhistory.utils.CrashReporter
import java.util.concurrent.atomic.AtomicInteger

/**
 * Premium alerts the listener raises about saved notifications: a recovered deleted message, or
 * a keyword match. Both share one channel the user can tune in system settings; keywords marked
 * important get a second, louder one.
 */
object SmartAlerts {

    private const val CHANNEL_ID = "smart_alerts"
    private const val IMPORTANT_CHANNEL_ID = "keyword_important"
    private const val BASE_ID = 5200
    private const val MAX_VISIBLE = 20
    /** More matches from one chat within this time update its alert instead of adding one. */
    private const val GROUP_WINDOW_MS = 15 * 60 * 1000L
    private const val MAX_LINES = 5
    const val SNOOZE_MS = 60 * 60 * 1000L

    private val nextId = AtomicInteger(0)

    /** The alert currently showing for one chat: its id, how many matches, the latest lines. */
    private class ChatAlert(val id: Int, var count: Int, val lines: ArrayDeque<String>, var lastAt: Long)
    private val chatAlerts = HashMap<String, ChatAlert>()

    /** [possibly]: a best-guess deletion, worded as "may have deleted". */
    fun showDeletedMessage(
        context: Context,
        appName: String,
        sender: String,
        original: String,
        possibly: Boolean = false
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val id = newId()
        val builder = baseBuilder(context, manager, CHANNEL_ID, id, LaunchAction.OPEN_DELETED, notificationId = null)
            .setContentTitle(
                context.getString(
                    if (possibly) R.string.alert_possibly_deleted_title else R.string.alert_deleted_title,
                    sender.ifBlank { appName }
                )
            )
            .setContentText(original)
            .setSubText(appName)
            .setStyle(NotificationCompat.BigTextStyle().bigText(original))
        notify(manager, id, builder)
    }

    /**
     * A keyword alert. Tapping opens the saved message ([notificationId]) in the app. Buttons:
     * copy (just the code when the message carries one, like an OTP), open the source app through
     * its own notification's tap action ([sourceIntent]) so a chat opens at the chat, and mute the
     * keyword for an hour. More matches from the same chat ([chatKey]) soon after update this
     * alert quietly instead of buzzing again. [quiet]: quiet hours, so no sound unless important.
     */
    fun showKeyword(
        context: Context,
        match: KeywordMatch,
        appName: String,
        sender: String,
        message: String,
        notificationId: Long,
        packageName: String,
        chatKey: String,
        sourceIntent: PendingIntent?,
        quiet: Boolean
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val from = sender.ifBlank { appName }
        val chat = synchronized(chatAlerts) {
            val key = "$packageName|$chatKey"
            val existing = chatAlerts[key]?.takeIf {
                now - it.lastAt < GROUP_WINDOW_MS && isShowing(manager, it.id)
            }
            val alert = existing ?: newId().let { id ->
                // A rolling id may still be held by an old chat; that chat starts fresh next time.
                chatAlerts.values.removeAll { it.id == id }
                ChatAlert(id, 0, ArrayDeque(), now).also { chatAlerts[key] = it }
            }
            alert.count++
            alert.lastAt = now
            alert.lines.addLast(message)
            while (alert.lines.size > MAX_LINES) alert.lines.removeFirst()
            alert
        }
        val id = chat.id
        val important = match.rule.important
        val builder = baseBuilder(
            context, manager,
            if (important) IMPORTANT_CHANNEL_ID else CHANNEL_ID,
            id, LaunchAction.OPEN_HISTORY, notificationId
        )
            .setSubText(appName)
            .setContentText(message)
            // An update of the same chat's alert stays silent; only the first one sounds.
            .setOnlyAlertOnce(true)
        if (chat.count == 1) {
            builder.setContentTitle(context.getString(R.string.alert_keyword_title, match.word, from))
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
        } else {
            val title = context.resources.getQuantityString(
                R.plurals.alert_keyword_title_many, chat.count, chat.count, match.word, from
            )
            builder.setContentTitle(title)
                .setNumber(chat.count)
                .setStyle(
                    NotificationCompat.InboxStyle().setBigContentTitle(title).also { style ->
                        synchronized(chatAlerts) { chat.lines.toList() }.forEach(style::addLine)
                    }
                )
        }
        if (quiet && !important) builder.setSilent(true)

        val code = findCode(message)
        val copy = Intent(context, AlertActionReceiver::class.java).apply {
            action = AlertActionReceiver.ACTION_COPY
            putExtra(AlertActionReceiver.EXTRA_TEXT, code ?: message)
            putExtra(AlertActionReceiver.EXTRA_ALERT_ID, id)
        }
        builder.addAction(
            0,
            if (code != null) context.getString(R.string.alert_action_copy_code, code)
            else context.getString(R.string.alert_action_copy),
            PendingIntent.getBroadcast(context, id, copy, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
        val openSource = sourceIntent ?: context.packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        if (openSource != null) {
            builder.addAction(0, context.getString(R.string.alert_action_open_app, appName), openSource)
        }
        val snooze = Intent(context, AlertActionReceiver::class.java).apply {
            action = AlertActionReceiver.ACTION_SNOOZE
            putExtra(AlertActionReceiver.EXTRA_ENTRY, match.rule.entry)
            putExtra(AlertActionReceiver.EXTRA_ALERT_ID, id)
        }
        builder.addAction(
            0,
            context.getString(R.string.alert_action_snooze),
            // Its own request code: the copy broadcast already uses [id].
            PendingIntent.getBroadcast(
                context, id + MAX_VISIBLE, snooze,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        notify(manager, id, builder)
    }

    /** Cancels one alert, after one of its buttons was used. */
    fun dismiss(context: Context, alertId: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(alertId)
        synchronized(chatAlerts) { chatAlerts.values.removeAll { it.id == alertId } }
    }

    private fun newId(): Int = BASE_ID + nextId.getAndIncrement() % MAX_VISIBLE

    private fun isShowing(manager: NotificationManager, id: Int): Boolean =
        runCatching { manager.activeNotifications.any { it.id == id } }.getOrDefault(false)

    private fun baseBuilder(
        context: Context,
        manager: NotificationManager,
        channelId: String,
        id: Int,
        open: String,
        notificationId: Long?
    ): NotificationCompat.Builder {
        ensureChannels(context, manager)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LaunchAction.EXTRA_OPEN, open)
            if (notificationId != null) putExtra(LaunchAction.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, channelId)
            .withAppLook(context)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
    }

    private fun notify(manager: NotificationManager, id: Int, builder: NotificationCompat.Builder) {
        // Without POST_NOTIFICATIONS on API 33+ the system drops this silently.
        runCatching { manager.notify(id, builder.build()) }.onFailure(CrashReporter::record)
    }

    private fun ensureChannels(context: Context, manager: NotificationManager) {
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.smart_alert_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = context.getString(R.string.smart_alert_channel_description) }
            )
        }
        if (manager.getNotificationChannel(IMPORTANT_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    IMPORTANT_CHANNEL_ID,
                    context.getString(R.string.keyword_important_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.keyword_important_channel_description)
                    // Played as an alarm, which most phones still sound with the ringer on silent.
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                    // Only takes effect once the user lets it through Do Not Disturb.
                    setBypassDnd(true)
                }
            )
        }
    }
}

private val codePattern = Regex("(?<![\\p{L}\\p{N}])\\d{4,8}(?![\\p{L}\\p{N}])")
private val codeWords = Regex(
    "otp|code|pin|passcode|verification|verify|one.time|कोड|ओटीपी|código|codigo|code de|kode|コード|인증|код",
    RegexOption.IGNORE_CASE
)

/**
 * The one-time code in [message] ("Your OTP is 482913"), or null. Needs a word like "OTP" or
 * "code" nearby and exactly one 4–8 digit number, so an amount or a phone number isn't copied.
 */
internal fun findCode(message: String): String? {
    if (!codeWords.containsMatchIn(message)) return null
    val codes = codePattern.findAll(message).map { it.value }.distinct().toList()
    return codes.singleOrNull()
}
