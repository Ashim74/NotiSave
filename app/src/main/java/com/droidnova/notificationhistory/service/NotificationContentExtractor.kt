package com.droidnova.notificationhistory.service

import com.droidnova.notificationhistory.utils.MAX_TITLE_LENGTH
import com.droidnova.notificationhistory.utils.limitedTo
import android.app.Notification
import android.os.Build
import android.os.Bundle

internal object NotificationContentExtractor {

    fun extract(notification: Notification): ExtractedNotificationContent {
        val extras = runCatching { notification.extras }.getOrNull()
        val conversationTitle =
            sanitizeNotificationText(extras.safeText(Notification.EXTRA_CONVERSATION_TITLE)).limitedTo(MAX_TITLE_LENGTH)
        val title = chooseMeaningfulTitle(
            conversationTitle = conversationTitle,
            title = extras.safeText(Notification.EXTRA_TITLE),
            bigTitle = extras.safeText(Notification.EXTRA_TITLE_BIG),
            subText = extras.safeText(Notification.EXTRA_SUB_TEXT)
        )

        val message = combineMeaningfulText(
            sourcesInPriorityOrder = listOf(
                extractMessagingStyleMessages(notification),
                listOf(extras.safeText(Notification.EXTRA_BIG_TEXT)),
                extras.safeTextArray(Notification.EXTRA_TEXT_LINES),
                listOf(extras.safeText(Notification.EXTRA_TEXT)),
                listOf(extras.safeText(Notification.EXTRA_SUMMARY_TEXT))
            ),
            title = title
        )

        return ExtractedNotificationContent(
            title = title,
            message = message,
            conversationTitle = conversationTitle.ifEmpty { null }
        )
    }

    /**
     * The individual chat messages of a MessagingStyle notification, oldest first. Messages
     * the user sent (their own name, or a null sender) are dropped, unless the app leaves every
     * sender null.
     */
    fun extractMessages(notification: Notification): List<ExtractedMessage> = runCatching {
        val messages = readMessagingStyleMessages(notification.extras)
        val hasAnySender = messages.any { it.sender != null }
        messages.mapNotNull { message ->
            if (message.isOwn) return@mapNotNull null
            val sender = message.sender
            if (hasAnySender && sender == null) return@mapNotNull null
            val text = sanitizeNotificationText(message.text)
            if (text.isEmpty()) return@mapNotNull null
            ExtractedMessage(
                sender = sanitizeNotificationText(sender).limitedTo(MAX_TITLE_LENGTH),
                text = text,
                timestamp = message.timestamp
            )
        }
    }.getOrDefault(emptyList())

    /**
     * True when the thread shows a message of the user's own (their name, or no sender), as
     * WhatsApp re-posts it after a reply typed in the notification. [extractMessages] drops it.
     */
    fun hasOwnMessage(notification: Notification): Boolean = runCatching {
        val messages = readMessagingStyleMessages(notification.extras)
        messages.any { it.isOwn } ||
            (messages.any { it.sender != null } && messages.any { it.sender == null })
    }.getOrDefault(false)

    /** Time of the user's own newest message in the thread (see [hasOwnMessage]); null when none. */
    fun lastOwnMessageAt(notification: Notification): Long? = runCatching {
        val messages = readMessagingStyleMessages(notification.extras)
        val hasAnySender = messages.any { it.sender != null }
        messages.filter { it.isOwn || (hasAnySender && it.sender == null) }.maxOfOrNull { it.timestamp }
    }.getOrNull()

    /**
     * Photos and voice notes attached to the thread's messages, keyed by message time. Uses the
     * same sender rule as [extractMessages], so media is only collected for messages that get
     * saved as rows (never the user's own sent photos).
     */
    fun extractMedia(notification: Notification): List<ExtractedMedia> = runCatching {
        val messages = readMessagingStyleMessages(notification.extras)
        val hasAnySender = messages.any { it.sender != null }
        messages.mapNotNull { message ->
            if (message.isOwn || (hasAnySender && message.sender == null)) return@mapNotNull null
            val uri = message.dataUri ?: return@mapNotNull null
            val kind = MediaKind.fromMimeType(message.dataMimeType) ?: return@mapNotNull null
            ExtractedMedia(
                timestamp = message.timestamp,
                uri = uri,
                mimeType = message.dataMimeType.orEmpty(),
                kind = kind
            )
        }
    }.getOrDefault(emptyList())

    private fun extractMessagingStyleMessages(notification: Notification): List<CharSequence?> =
        readMessagingStyleMessages(notification.extras).map { it.text }

    private fun Bundle?.safeText(key: String): CharSequence? {
        if (this == null) return null
        return runCatching { getCharSequence(key) }.getOrNull()
    }

    private fun Bundle?.safeTextArray(key: String): List<CharSequence?> {
        if (this == null) return emptyList()
        return runCatching { getCharSequenceArray(key)?.toList().orEmpty() }
            .getOrDefault(emptyList())
    }
}
