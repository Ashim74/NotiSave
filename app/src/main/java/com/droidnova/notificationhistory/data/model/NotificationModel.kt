package com.droidnova.notificationhistory.data.model

/** App icons are resolved at render time via AppInfoCache, never held per row. */
data class NotificationModel(
    val id: Long,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val receivedAt: String,
    val receivedAtEpoch: Long,
    val isTrashed: Boolean = false,
    val trashedAtEpoch: Long? = null,
    /** When the sender deleted it; null while the message stands. */
    val deletedAtEpoch: Long? = null,
    /** The deletion is a best guess ("Possibly deleted"), not a sure one. */
    val deletedGuess: Boolean = false,
    /** The chat this message belongs to; null for non-messaging notifications. */
    val conversationKey: String? = null,
    val isArchived: Boolean = false,
    val isPinned: Boolean = false,
    /** Saved photo / voice note file name (resolve with SavedMedia.file); null when none. */
    val mediaPath: String? = null,
    /** "image" or "audio" while [mediaPath] is set. */
    val mediaType: String? = null,
    /** The text before the sender edited it; null when never edited. */
    val originalText: String? = null,
    val editedAtEpoch: Long? = null
)
