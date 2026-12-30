package com.droidnova.notificationhistory.service

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import com.droidnova.notificationhistory.BuildConfig
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** When someone who already got the auto reply gets it again. */
enum class AutoReplyRepeat { AFTER_HOUR, AFTER_DAY, NEVER }

/** When auto reply answers at all; a message that arrives at another time gets no reply. */
enum class AutoReplyWhen { ALWAYS, PHONE_LOCKED, SET_TIME }

/** People a free user can choose; more, and other times than Always, need Premium. */
const val FREE_AUTO_REPLY_PEOPLE = 1

/** WhatsApp auto reply: off until the user turns it on. A blank [message] means the ready-made one. */
data class AutoReplySettings(
    val enabled: Boolean = false,
    val message: String = "",
    /** The only chats answered, conversationKey to its name; nobody chosen, nobody answered. */
    val chosen: Map<String, String> = emptyMap(),
    val repeat: AutoReplyRepeat = AutoReplyRepeat.AFTER_HOUR,
    val answerWhen: AutoReplyWhen = AutoReplyWhen.ALWAYS,
    /** The hours of [AutoReplyWhen.SET_TIME]. */
    val hours: TimeOfDayRange = DEFAULT_HOURS,
    /** When auto reply was last turned on; [AutoReplyRepeat.NEVER] starts over from here. */
    val onSince: Long = 0
) {
    /**
     * What the user's plan allows: free, only [FREE_AUTO_REPLY_PEOPLE] of the chosen are answered.
     * The chosen hours stay in force, so a lapsed Premium never replies at an unwanted time.
     */
    fun forPlan(premium: Boolean): AutoReplySettings =
        if (premium || chosen.size <= FREE_AUTO_REPLY_PEOPLE) this
        else copy(chosen = chosen.toSortedMap().entries.take(FREE_AUTO_REPLY_PEOPLE).associate { it.key to it.value })

    fun allows(conversationKey: String): Boolean = conversationKey in chosen

    fun isActive(minuteOfDay: Int, phoneLocked: Boolean): Boolean = when (answerWhen) {
        AutoReplyWhen.ALWAYS -> true
        AutoReplyWhen.PHONE_LOCKED -> phoneLocked
        AutoReplyWhen.SET_TIME -> minuteOfDay in hours
    }

    fun isActiveNow(context: Context): Boolean {
        val now = LocalTime.now()
        // The screen off counts too: many phones lock only some seconds later.
        val locked = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
            !context.getSystemService(PowerManager::class.java).isInteractive
        return isActive(now.hour * 60 + now.minute, locked)
    }

    /** False while a chat answered at [lastAutoReplyAt] must not be answered again. */
    fun mayRepeat(lastAutoReplyAt: Long?, now: Long): Boolean = lastAutoReplyAt == null || when (repeat) {
        AutoReplyRepeat.AFTER_HOUR -> now - lastAutoReplyAt >= AutoReply.COOLDOWN_MS
        AutoReplyRepeat.AFTER_DAY -> now - lastAutoReplyAt >= TimeUnit.DAYS.toMillis(1)
        AutoReplyRepeat.NEVER -> lastAutoReplyAt < onSince
    }

    companion object {
        /** The night, until the user picks other hours. */
        val DEFAULT_HOURS = TimeOfDayRange(22 * 60, 7 * 60)
    }
}

/**
 * When a new message is answered automatically. Only one-to-one WhatsApp chats, and a chat at
 * most once per [COOLDOWN_MS], or less often ([AutoReplyRepeat]): two phones that both auto reply must not answer each other forever.
 */
internal object AutoReply {

    val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    /** Debug builds also answer the FakeChat test app, so testing never messages a real person. */
    private const val TEST_PACKAGE = "com.example.fakechat"

    val COOLDOWN_MS = TimeUnit.HOURS.toMillis(1)

    /** Older messages (delivered late, or re-posted after a restart) are not answered. */
    val MAX_MESSAGE_AGE_MS = TimeUnit.MINUTES.toMillis(2)

    /** Leaves the user time to open the chat; its notification is then gone and nothing is sent. */
    const val DELAY_MS = 5_000L

    const val MAX_MESSAGE_LENGTH = 300

    val ANSWERED_PACKAGES = if (BuildConfig.DEBUG) WHATSAPP_PACKAGES + TEST_PACKAGE else WHATSAPP_PACKAGES

    fun shouldAnswer(
        settings: AutoReplySettings,
        packageName: String,
        conversationKey: String,
        isGroup: Boolean,
        messageAt: Long,
        /** The user's own newest message shown in the thread, typed or automatic. */
        lastOwnMessageAt: Long?,
        /** The last automatic reply to this chat (see [AutoReplyLog]). */
        lastAutoReplyAt: Long?,
        now: Long
    ): Boolean = settings.enabled &&
        packageName in ANSWERED_PACKAGES &&
        settings.allows(conversationKey) &&
        !isGroup &&
        now - messageAt <= MAX_MESSAGE_AGE_MS &&
        (lastOwnMessageAt == null || now - lastOwnMessageAt >= COOLDOWN_MS) &&
        settings.mayRepeat(lastAutoReplyAt, now)
}

/** When each chat last got the automatic reply; kept apart from History, which the user may clear. */
internal object AutoReplyLog {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("auto_reply_sent", Context.MODE_PRIVATE)

    fun lastSentAt(context: Context, conversationKey: String): Long? =
        prefs(context).getLong(conversationKey, 0L).takeIf { it > 0 }

    fun sent(context: Context, conversationKey: String, at: Long) =
        prefs(context).edit().putLong(conversationKey, at).apply()
}

/** Lets one automatic reply per chat through at a time, then holds the chat for the cooldown. */
internal class AutoReplyGate(private val cooldownMs: Long = AutoReply.COOLDOWN_MS) {
    private val takenAt = HashMap<String, Long>()

    @Synchronized
    fun tryTake(conversationKey: String, now: Long): Boolean {
        takenAt.values.removeAll { now - it >= cooldownMs }
        if (conversationKey in takenAt) return false
        takenAt[conversationKey] = now
        return true
    }

    /** Nothing was sent after all, so the chat's next message may be answered. */
    @Synchronized
    fun release(conversationKey: String) {
        takenAt.remove(conversationKey)
    }
}
