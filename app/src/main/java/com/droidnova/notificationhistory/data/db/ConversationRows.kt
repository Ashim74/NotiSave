package com.droidnova.notificationhistory.data.db

/** One conversation represented by its latest matching active notification. */
data class ConversationSummaryRow(
    val latestId: Long,
    val packageName: String,
    val conversationKey: String,
    val conversationName: String?,
    val latestTitle: String,
    val latestMessage: String,
    val latestReceivedAt: Long,
    val messageCount: Int
)

/** A row's saved photo / voice note, to patch lists already on screen. */
data class MediaRow(
    val id: Long,
    val mediaPath: String,
    val mediaType: String?
)

/** Cheap fingerprint of the active conversation rows, used to refresh loaded pages in place. */
data class ConversationChangeSignature(
    val activeCount: Int,
    val maxId: Long,
    val idSum: Long,
    /** Photos / voice notes attach to rows that already exist; this makes that a change too. */
    val mediaCount: Int = 0
)
