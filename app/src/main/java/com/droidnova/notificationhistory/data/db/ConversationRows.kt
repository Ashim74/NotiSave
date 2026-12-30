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

/** Someone who wrote one-to-one, for choosing who gets the auto reply. */
data class ChatPersonRow(
    val packageName: String,
    val conversationKey: String,
    val conversationName: String,
    val latestReceivedAt: Long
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
    val mediaCount: Int = 0,
    /** Edits change a row in place; this makes them a change too. */
    val lastEditedAt: Long = 0,
    /** Marking a message deleted (or not) changes a row in place too. */
    val deletedCount: Int = 0
)

/** A saved chat message at one time of its thread, compared with a re-post to spot an edit. */
data class SavedMessageRow(
    val id: Long,
    val message: String,
    val contentFingerprint: String?,
    val deletedAt: Long?
)

/** An edited row's current text and its original, to patch lists already on screen. */
data class EditRow(
    val id: Long,
    val message: String,
    val originalMessage: String?,
    val editedAt: Long?
)
