package com.droidnova.notificationhistory.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(
    tableName = "apps",
    indices = [
        Index(value = ["receivedAt"], name = "index_apps_receivedAt"),
        Index(
            value = ["packageName", "receivedAt"],
            name = "index_apps_packageName_receivedAt"
        ),
        Index(
            value = ["notificationKey", "contentFingerprint", "receivedAt"],
            name = "index_apps_notificationKey_contentFingerprint_receivedAt"
        ),
        Index(
            value = ["isTrashed", "receivedAt", "id"],
            name = "index_apps_isTrashed_receivedAt_id"
        ),
        Index(
            value = ["isTrashed", "trashedAt", "id"],
            name = "index_apps_isTrashed_trashedAt_id"
        ),
        Index(
            value = ["conversationKey", "isTrashed", "receivedAt", "id"],
            name = "index_apps_conversationKey_isTrashed_receivedAt_id"
        )
    ]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val title: String,
    val message: String,
    val receivedAt: Long,
    val notificationKey: String? = null,
    val contentFingerprint: String? = null,
    val conversationTitle: String? = null,
    @ColumnInfo(defaultValue = "0") val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    /** Package-scoped conversation identity; null for non-messaging or unclassified rows. */
    val conversationKey: String? = null,
    /** Display name of the conversation/contact/group at capture time. */
    val conversationName: String? = null,
    /** When the sender deleted this message ("This message was deleted"); null while it stands. */
    val deletedAt: Long? = null,
    /**
     * True when [deletedAt] is a best guess (a lone WhatsApp message whose notification was
     * cancelled soon after arrival, which reading the chat also does), not a sure deletion.
     */
    @ColumnInfo(defaultValue = "0") val deletedGuess: Boolean = false,
    /** Marked Important (starred) by the user: listed under Important and kept past retention. */
    @ColumnInfo(defaultValue = "0") val isArchived: Boolean = false,
    /** Pinned by the user: shown at the top of History and kept past retention. */
    @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false,
    /** File name of a saved photo / voice note under files/media (see SavedMedia); Premium only. */
    val mediaPath: String? = null,
    /** "image" or "audio" (MediaKind.storedValue) while [mediaPath] is set. */
    val mediaType: String? = null,
    /**
     * The chat message's own time as the app reports it (MessagingStyle), unchanged across
     * re-posts. [receivedAt] can differ from it (it is clamped to the post time when the
     * sender's clock runs ahead), so this is what identifies a message inside its thread.
     * Null for non-chat notifications and rows saved before v7.
     */
    val messageTime: Long? = null,
    /**
     * The text this chat message had when first saved, kept when the sender edited it (same
     * thread and time, new text). Null for messages never edited.
     */
    val originalMessage: String? = null,
    /** When the edit was noticed; null for messages never edited. */
    val editedAt: Long? = null,
    /** Removed from Deleted messages by the user; History, Trash and Photos are not affected. */
    @ColumnInfo(defaultValue = "0") val deletedHidden: Boolean = false,
    /**
     * Gone from Trash as well (always with [isTrashed]), but kept because Deleted messages or
     * Photos still lists it. Only clearing it there, or history retention, removes the row.
     */
    @ColumnInfo(defaultValue = "0") val isPurged: Boolean = false
)
