package com.droidnova.notificationhistory.data.db

import androidx.room.Entity

/**
 * A chat message the user deleted for good. Chat apps keep unread messages in their
 * notification and re-post all of them with every new message; without this record a deleted
 * message would be saved again the next time its thread is re-posted.
 *
 * Rows are written by the [AppDatabase.DELETED_MESSAGE_TRIGGER] trigger on every delete from
 * `apps`, so no delete path can forget to add one.
 */
@Entity(tableName = "deleted_messages", primaryKeys = ["notificationKey", "messageTime"])
data class DeletedMessageEntity(
    val notificationKey: String,
    val messageTime: Long,
    val deletedAt: Long
)
