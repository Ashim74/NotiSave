package com.droidnova.notificationhistory.service

/**
 * Newer WhatsApp versions show a message deleted for everyone by re-posting the thread without
 * it: no "This message was deleted" line, the message is simply gone while the ones around it
 * stay. This finds those saved messages.
 *
 * When the thread shown just before is known ([previouslyShown]) and the re-post brings no new
 * message, nothing can have pushed older messages out, so every message it dropped was deleted,
 * the oldest one too. Otherwise a saved message counts as deleted only when it is newer than the
 * oldest message the thread still shows (or at that same time): older ones may just have
 * scrolled out of a full thread.
 *
 * Messages sent in the same second share a time, so they are told apart by content; an edit
 * keeps the count at that time and is never taken for a deletion.
 *
 * Nor is a message whose own time moved: a Telegram message was flagged when the next one came
 * (2026-12-19), likely because its push and the synced message carry slightly different times. A
 * posted message matching no saved row by time, with a missing row's text within [RETIMED_MS],
 * is taken to be that row.
 *
 * @param saved still-standing saved rows of this thread as (id, messageTime, contentFingerprint)
 * @param posted the messages of the re-posted thread
 * @param previouslyShown the messages of this thread's previous post, if still known
 * @return ids of the saved rows that vanished from the thread
 */
internal fun findVanishedMessageIds(
    saved: List<SavedThreadMessage>,
    posted: List<ExtractedMessage>,
    previouslyShown: List<ExtractedMessage>? = null
): List<Long> {
    // A message without its own time cannot be placed in the thread; decide nothing.
    if (posted.isEmpty() || posted.any { it.timestamp <= 0 }) return emptyList()
    if (previouslyShown != null && previouslyShown.none { it.timestamp <= 0 }) {
        droppedWithoutArrivals(saved, posted, previouslyShown)?.let { return it }
    }
    val oldestShown = posted.minOf { it.timestamp }
    val postedByTime = posted.groupBy { it.timestamp }
    val savedIdentities = saved.map { it.messageTime to it.contentFingerprint }.toSet()
    val retimed = posted.map { it.identity() }.filterNot { it in savedIdentities }.toMutableList()
    return saved
        .filter { it.messageTime >= oldestShown }
        .groupBy { it.messageTime }
        .flatMap { (time, rows) ->
            val stillShown = postedByTime[time].orEmpty()
            val missing = rows.size - stillShown.size
            if (missing <= 0) return@flatMap emptyList()
            val shownFingerprints = stillShown.map { it.fingerprint() }.toMutableList()
            // Rows whose text is still shown stay; the rest (an edit leaves none) went.
            rows.filterNot { shownFingerprints.remove(it.contentFingerprint) }
                .take(missing)
                .filterNot { row ->
                    val moved = retimed.firstOrNull { (at, fingerprint) -> row.isRetimed(at, fingerprint) }
                    moved != null && retimed.remove(moved)
                }
                .map { it.id }
        }
}

/** How far a message's own time may move between two posts of its thread. */
private const val RETIMED_MS = 60_000L

private fun SavedThreadMessage.isRetimed(time: Long, fingerprint: String): Boolean =
    contentFingerprint == fingerprint && kotlin.math.abs(messageTime - time) <= RETIMED_MS

/**
 * The saved rows of messages [previous] showed and [posted] no longer does, or null when
 * [posted] also brings a message [previous] did not have (a new or edited one), since a new
 * message can push the oldest out of a full thread.
 */
private fun droppedWithoutArrivals(
    saved: List<SavedThreadMessage>,
    posted: List<ExtractedMessage>,
    previous: List<ExtractedMessage>
): List<Long>? {
    val notYetMatched = previous.map { it.identity() }.toMutableList()
    if (posted.any { !notYetMatched.remove(it.identity()) }) return null
    // What is left in notYetMatched is what the thread dropped.
    val unclaimed = saved.toMutableList()
    return notYetMatched.mapNotNull { (time, fingerprint) ->
        unclaimed.firstOrNull { it.messageTime == time && it.contentFingerprint == fingerprint }
            ?.also { unclaimed.remove(it) }
            ?.id
    }
}

private fun ExtractedMessage.identity(): Pair<Long, String> = timestamp to fingerprint()

/**
 * True when [posted] is the one message left after others of [previous] were deleted: the thread
 * lost messages, gained none, and only this one still shows.
 */
internal fun isLoneSurvivorOfDeletion(
    previous: List<ExtractedMessage>?,
    posted: List<ExtractedMessage>
): Boolean {
    if (previous == null || posted.size != 1 || previous.size <= 1) return false
    val survivor = posted.single()
    if (survivor.timestamp <= 0) return false
    return previous.any { it.identity() == survivor.identity() }
}

/**
 * WhatsApp never re-posts a thread with no messages: when the last one left is deleted for
 * everyone, it cancels the notification instead, within about a tenth of a second of the
 * re-post that removed the one before. A thread whose last message stays keeps showing (seen
 * on a device: still there 10 s later). So a thread left with one message after a deletion and
 * cancelled by the app within [windowMs] lost that message too.
 */
internal class LoneSurvivors(private val windowMs: Long = LONE_SURVIVOR_WINDOW_MS) {

    private val entries = HashMap<String, Pair<ExtractedMessage, Long>>()

    /** Remembers [posted] when it is the lone survivor of a deletion; forgets [key] otherwise. */
    fun onPosted(key: String, previous: List<ExtractedMessage>?, posted: List<ExtractedMessage>, now: Long) {
        synchronized(entries) {
            if (isLoneSurvivorOfDeletion(previous, posted)) {
                entries[key] = posted.single() to now
            } else {
                entries.remove(key)
            }
        }
    }

    /** The lone survivor of [key] if it was left within [windowMs] of [now]; forgets [key]. */
    fun take(key: String, now: Long): ExtractedMessage? = synchronized(entries) {
        entries.remove(key)?.takeIf { (_, at) -> now - at in 0..windowMs }?.first
    }

    companion object {
        /** Seen on a device: 70–130 ms; reading the chat takes a person far longer. */
        const val LONE_SURVIVOR_WINDOW_MS = 1_000L
    }
}

/**
 * A WhatsApp thread showing a single message that is deleted for everyone is simply cancelled,
 * with no "This message was deleted" re-post and nothing left to compare (seen on a device:
 * 2.6 s and 7 s after arrival). Reading the chat cancels it the same way, so this is a best
 * guess: a lone message whose thread the app cancels within [windowMs] of its arrival counts
 * as deleted. A tap on the notification (REASON_CLICK) or a swipe never reaches here.
 */
internal class SoloMessages(private val windowMs: Long = SOLO_DELETE_WINDOW_MS) {

    private val entries = HashMap<String, Pair<ExtractedMessage, Long>>()

    /** Remembers when [posted] arrived if it is the only message shown; forgets [key] otherwise. */
    fun onPosted(key: String, posted: List<ExtractedMessage>, now: Long) {
        synchronized(entries) {
            val single = posted.singleOrNull()?.takeIf { it.timestamp > 0 }
            if (single == null) {
                entries.remove(key)
                return
            }
            // A re-post of the same message keeps its first arrival time.
            val known = entries[key]
            if (known == null || known.first.identity() != single.identity()) {
                entries[key] = single to now
            }
        }
    }

    /** A lone message and when it arrived (elapsedRealtime). */
    data class Solo(val message: ExtractedMessage, val arrivedAt: Long)

    /** The lone message of [key] if it arrived within [windowMs] of [now]; forgets [key]. */
    fun take(key: String, now: Long): Solo? = synchronized(entries) {
        entries.remove(key)?.takeIf { (_, at) -> now - at in 0..windowMs }
            ?.let { (message, at) -> Solo(message, at) }
    }

    companion object {
        /** Senders usually take back a wrong message within seconds. */
        const val SOLO_DELETE_WINDOW_MS = 60_000L

        /**
         * A lone message gone sooner than this after it arrived was not deleted: with the chat
         * open (or opened right then) WhatsApp posts and cancels it within milliseconds (16 ms
         * seen on a Vivo, 2026-12-08), and its summary goes with it just like a deletion. A
         * sender needs a long-press, Delete and Delete for everyone, which takes seconds.
         */
        const val TOO_SOON_TO_DELETE_MS = 1_500L

        /** True when a removal at [now] came too soon after [arrivedAt] to be a deletion. */
        fun tooSoonToBeDeleted(arrivedAt: Long, now: Long): Boolean =
            now - arrivedAt < TOO_SOON_TO_DELETE_MS

        /** Only WhatsApp is known to cancel a thread this way on delete-for-everyone. */
        val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
    }
}

/** A saved chat message, as compared with a re-posted thread. */
internal data class SavedThreadMessage(
    val id: Long,
    val messageTime: Long,
    val contentFingerprint: String?
)

/**
 * The messages each chat notification showed in its latest post, so the next post of the same
 * notification can be compared with it. Kept in memory only; a restart starts empty.
 */
internal class ShownThreads(private val maxSize: Int = 256) {

    private val threads = object : LinkedHashMap<String, List<ExtractedMessage>>(32, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<ExtractedMessage>>?
        ) = size > maxSize
    }

    /** Stores [messages] as what [key] now shows and returns what it showed before, if known. */
    fun swap(key: String, messages: List<ExtractedMessage>): List<ExtractedMessage>? =
        synchronized(threads) {
            if (messages.isEmpty()) threads.remove(key) else threads.put(key, messages)
        }

    fun forget(key: String) {
        synchronized(threads) { threads.remove(key) }
    }
}

/**
 * Tells a lone WhatsApp message deleted for everyone from one the user read, by when WhatsApp
 * removes the group summary relative to the chat's own notification (seen on a Vivo, Android
 * 16): a deletion takes both down together (summary -13 to +29 ms from the chat), a read or a
 * tap takes the chat first and the summary 160-420 ms later. A summary the user swiped is
 * never a deletion.
 *
 * The gap is only as good as the moment the callbacks run: on a busy or sleeping phone both
 * removals can arrive together, and a read then looks like a deletion (a 153 ms gap reached the
 * app as 85 ms on a Vivo, 2026-12-19). The order survives such a delay: a read always takes the
 * chat first. "Mark as read" on the notification does too, with the summary 10-27 ms behind (4 of
 * 4 on the Vivo, 2026-12-19), which is what users saw as wrong deletions. So only "summary first"
 * is a deletion. About a third of deletions also take the chat first; nothing tells those from
 * "Mark as read", and a missed deletion is the lesser harm.
 *
 * When other chats keep the summary up, WhatsApp may update it to "This message was deleted"
 * under the chat's name just before it cancels the chat ([onSummarySaysDeleted]). Without that
 * there is no signal, and the message is left unmarked after [waitMs].
 *
 * Times are elapsedRealtime milliseconds; reasons are NotificationListenerService.REASON_*.
 */
internal class SoloCancels(
    private val togetherMs: Long = TOGETHER_MS,
    private val waitMs: Long = SUMMARY_WAIT_MS
) {
    enum class Verdict { Deleted, NotDeleted, Wait }

    private data class Removal(val at: Long, val reason: Int)
    private data class Pending(val key: String, val title: String?, val message: ExtractedMessage, val at: Long)
    private data class Notice(val title: String, val at: Long)

    /** A lone message decided when its summary went; [key] is its chat notification. */
    data class Decided(val key: String, val message: ExtractedMessage, val verdict: Verdict)

    private val summaries = HashMap<String, Removal>()
    private val pending = HashMap<String, Pending>()
    private val notices = HashMap<String, Notice>()

    /**
     * The chat notification of [packageName] titled [title] and showing only [message] was
     * removed.
     */
    fun onThreadRemoved(
        packageName: String,
        key: String,
        message: ExtractedMessage,
        at: Long,
        reason: Int,
        title: String? = null
    ): Verdict =
        synchronized(this) {
            val notice = notices[packageName]?.takeIf { it.title == title && at - it.at in 0..NOTICE_MS }
            if (notice != null && reason == REASON_APP_CANCEL) {
                notices.remove(packageName)
                return Verdict.Deleted
            }
            val summary = summaries[packageName]?.takeIf { at - it.at in 0..waitMs }
            when (reason) {
                // Taken down with its summary: the summary's own reason decides (a swipe is not).
                REASON_GROUP_SUMMARY_CANCELED ->
                    if (summary != null && summary.reason == REASON_APP_CANCEL && at - summary.at <= togetherMs) {
                        Verdict.Deleted
                    } else {
                        Verdict.NotDeleted
                    }
                REASON_APP_CANCEL ->
                    if (summary != null && summary.reason == REASON_APP_CANCEL && at - summary.at <= togetherMs) {
                        Verdict.Deleted
                    } else {
                        pending[packageName] = Pending(key, title, message, at)
                        Verdict.Wait
                    }
                else -> Verdict.NotDeleted
            }
        }

    /**
     * The group summary of [packageName] was removed. Returns the waiting lone message with its
     * verdict, or null when none waits. The chat went first, so it was read (see the class note).
     */
    fun onSummaryRemoved(packageName: String, at: Long, reason: Int): Decided? =
        synchronized(this) {
            summaries[packageName] = Removal(at, reason)
            val waiting = pending.remove(packageName) ?: return null
            Decided(waiting.key, waiting.message, Verdict.NotDeleted)
        }

    /**
     * The summary of [packageName] now reads "This message was deleted" for the chat [title].
     * Returns that chat's waiting lone message as deleted, or null when none waits (yet).
     */
    fun onSummarySaysDeleted(packageName: String, title: String, at: Long): Decided? =
        synchronized(this) {
            val waiting = pending[packageName]?.takeIf { it.title == title && at - it.at in 0..NOTICE_MS }
            if (waiting == null) {
                notices[packageName] = Notice(title, at)
                return null
            }
            pending.remove(packageName)
            Decided(waiting.key, waiting.message, Verdict.Deleted)
        }

    /** [message] if it still waits (its summary never went): no signal came for it. */
    fun expire(packageName: String, message: ExtractedMessage): ExtractedMessage? = synchronized(this) {
        val waiting = pending[packageName]?.takeIf { it.message == message } ?: return null
        pending.remove(packageName)
        waiting.message
    }

    companion object {
        /**
         * Deletions measured within 30 ms (Vivo, 2026-11-27 and 2026-12-06: 1-27 ms), reads from
         * 128 ms (opening WhatsApp right as the message arrives: 128-251 ms). Kept well under the
         * reads, since a read taken for a deletion is the worse mistake.
         */
        const val TOGETHER_MS = 60L
        /** How close a summary saying "deleted" and its chat's removal are (7 ms on a Vivo). */
        const val NOTICE_MS = 300L
        /** How long a lone message waits for its summary before falling back to a guess. */
        const val SUMMARY_WAIT_MS = 1_500L
        // NotificationListenerService.REASON_*, kept here so this stays a plain, testable class.
        const val REASON_APP_CANCEL = 8
        const val REASON_GROUP_SUMMARY_CANCELED = 12
    }
}
