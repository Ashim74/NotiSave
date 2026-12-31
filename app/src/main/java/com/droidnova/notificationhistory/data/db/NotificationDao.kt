package com.droidnova.notificationhistory.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.RawQuery
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM apps WHERE packageName = :packageName AND isTrashed = 0 LIMIT 1")
    suspend fun getAppByPackage(packageName: String): NotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApp(app: NotificationEntity): Long

    /** Removes a row outright; used to undo a reply that was saved but could not be sent. */
    @Query("DELETE FROM apps WHERE id = :notificationId")
    suspend fun deleteById(notificationId: Long): Int

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM apps
            WHERE notificationKey = :notificationKey
              AND contentFingerprint = :contentFingerprint
              AND isTrashed = 0
              AND receivedAt BETWEEN :since AND :until
            LIMIT 1
        )
        """
    )
    suspend fun hasRecentDuplicate(
        notificationKey: String,
        contentFingerprint: String,
        since: Long,
        until: Long
    ): Boolean

    /** Content of the newest row saved for [notificationKey] (trashed rows included). */
    @Query(
        """
        SELECT contentFingerprint FROM apps
        WHERE notificationKey = :notificationKey AND receivedAt >= :since
        ORDER BY receivedAt DESC, id DESC
        LIMIT 1
        """
    )
    suspend fun latestFingerprintForKey(notificationKey: String, since: Long): String?

    /** Newest saved time under [notificationKey] (trashed rows included), or null. */
    @Query("SELECT MAX(receivedAt) FROM apps WHERE notificationKey = :notificationKey AND receivedAt >= :since")
    suspend fun latestReceivedAtForKey(notificationKey: String, since: Long): Long?

    /** Same text from the same app under any key, e.g. a group summary echoing its child. */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM apps
            WHERE packageName = :packageName
              AND contentFingerprint = :contentFingerprint
              AND receivedAt BETWEEN :from AND :to
            LIMIT 1
        )
        """
    )
    suspend fun hasSameContentBetween(
        packageName: String,
        contentFingerprint: String,
        from: Long,
        to: Long
    ): Boolean

    /**
     * [hasSameContentBetween] for one chat message: a row of the same thread with a different
     * message time is a different message that happens to say the same ("ok", or two
     * "📷 Photo"s), so it does not count. Rows without a message time count as before.
     */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM apps
            WHERE packageName = :packageName
              AND contentFingerprint = :contentFingerprint
              AND receivedAt BETWEEN :from AND :to
              AND NOT (
                  notificationKey = :notificationKey
                  AND messageTime IS NOT NULL
                  AND messageTime != :messageTime
              )
            LIMIT 1
        )
        """
    )
    suspend fun hasSameMessageContentBetween(
        packageName: String,
        contentFingerprint: String,
        from: Long,
        to: Long,
        notificationKey: String,
        messageTime: Long
    ): Boolean

    /**
     * Saved rows (any state) at this time of the thread. Two messages sent in the same second
     * share a time, so the caller compares this with how many the re-posted thread has.
     */
    @Query("SELECT COUNT(*) FROM apps WHERE notificationKey = :notificationKey AND messageTime = :messageTime")
    suspend fun countMessagesAt(notificationKey: String, messageTime: Long): Int

    /** Saved rows (any state) at this time of the thread, oldest first, to spot an edit. */
    @Query(
        "SELECT id, message, contentFingerprint, deletedAt FROM apps " +
            "WHERE notificationKey = :notificationKey AND messageTime = :messageTime ORDER BY id"
    )
    suspend fun getMessagesAt(notificationKey: String, messageTime: Long): List<SavedMessageRow>

    /**
     * The sender edited this message: show the new text, keep the first one. A second edit
     * keeps the very first text as the original.
     */
    @Query(
        "UPDATE apps SET originalMessage = COALESCE(originalMessage, message), " +
            "message = :message, contentFingerprint = :contentFingerprint, editedAt = :editedAt " +
            "WHERE id = :id"
    )
    suspend fun markEdited(id: Long, message: String, contentFingerprint: String, editedAt: Long): Int

    /** The user deleted this message for good; a re-post of its thread must not bring it back. */
    @Query("SELECT EXISTS(SELECT 1 FROM deleted_messages WHERE notificationKey = :notificationKey AND messageTime = :messageTime)")
    suspend fun wasMessageDeleted(notificationKey: String, messageTime: Long): Boolean

    /** Chat apps drop a thread from their notification once it is read; old records can go. */
    @Query("DELETE FROM deleted_messages WHERE deletedAt < :threshold")
    suspend fun forgetDeletedMessagesBefore(threshold: Long): Int

    /**
     * A reply sent from the conversation screen (saved without a key) with this text. Chat apps
     * echo a sent reply back in their re-posted thread; that echo must not be saved twice.
     */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM apps
            WHERE conversationKey = :conversationKey
              AND notificationKey IS NULL
              AND message = :message
              AND receivedAt BETWEEN :from AND :to
            LIMIT 1
        )
        """
    )
    suspend fun hasOwnReplyBetween(
        conversationKey: String,
        message: String,
        from: Long,
        to: Long
    ): Boolean

    /** True when this app sent a reply, typed or automatic, into the chat since [from]. */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM apps
            WHERE conversationKey = :conversationKey
              AND notificationKey IS NULL
              AND receivedAt >= :from
            LIMIT 1
        )
        """
    )
    suspend fun hasOwnReplySince(conversationKey: String, from: Long): Boolean

    @Query("SELECT * FROM apps WHERE isTrashed = 0 ORDER BY receivedAt DESC")
    suspend fun getAllApps(): List<NotificationEntity>

    @Query(
        """
        SELECT * FROM apps
        WHERE isTrashed = 0
          AND (:packageName IS NULL OR packageName = :packageName)
          AND packageName NOT IN (:excludedPackages)
          AND (
              :searchQuery = ''
              OR title LIKE '%' || :searchQuery || '%' COLLATE NOCASE
              OR message LIKE '%' || :searchQuery || '%' COLLATE NOCASE
              OR packageName LIKE '%' || :searchQuery || '%' COLLATE NOCASE
          )
          AND receivedAt >= :startInclusive
          AND receivedAt < :endExclusive
          AND (
              :timeStartMinute < 0
              OR ((strftime('%H', receivedAt / 1000, 'unixepoch', 'localtime') * 60
                  + strftime('%M', receivedAt / 1000, 'unixepoch', 'localtime'))
                  - :timeStartMinute + 1440) % 1440
                  < (:timeEndMinute - :timeStartMinute + 1440) % 1440
          )
          AND (:archived IS NULL OR isArchived = :archived)
          AND (:pinned IS NULL OR isPinned = :pinned)
          AND (
              :cursorReceivedAt IS NULL
              OR receivedAt < :cursorReceivedAt
              OR (receivedAt = :cursorReceivedAt AND id < :cursorId)
          )
        ORDER BY receivedAt DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getHistoryPage(
        packageName: String?,
        /** Hidden apps; an empty list excludes nothing. */
        excludedPackages: List<String>,
        searchQuery: String,
        startInclusive: Long,
        endExclusive: Long,
        cursorReceivedAt: Long?,
        cursorId: Long?,
        limit: Int,
        /** true: only archived rows (Archived chip); false: only unarchived (History list); null: both. */
        archived: Boolean?,
        /** true: only pinned rows (History's Pinned section); false: only unpinned; null: both. */
        pinned: Boolean? = null,
        /** Time-of-day window in minutes after local midnight ([TimeOfDayRange]); -1 = any time. */
        timeStartMinute: Int = TimeOfDayRange.NONE,
        timeEndMinute: Int = TimeOfDayRange.NONE
    ): List<NotificationEntity>

    /** Active notifications saved in [startInclusive, endExclusive), e.g. today for the reminder. */
    @Query("SELECT COUNT(*) FROM apps WHERE isTrashed = 0 AND receivedAt >= :startInclusive AND receivedAt < :endExclusive")
    suspend fun countActiveBetween(startInclusive: Long, endExclusive: Long): Int

    // Important (isArchived) is a star: it leaves the pin as it is.
    @Query("UPDATE apps SET isArchived = :archived WHERE id = :notificationId")
    suspend fun setArchived(notificationId: Long, archived: Boolean): Int

    @Query("UPDATE apps SET isPinned = :pinned WHERE id = :notificationId")
    suspend fun setPinned(notificationId: Long, pinned: Boolean): Int

    // Fetch notifications for a specific package, newest first
    @Query("SELECT * FROM apps WHERE packageName = :packageName AND isTrashed = 0 ORDER BY receivedAt DESC")
    suspend fun getNotificationsByPackage(packageName: String): List<NotificationEntity>

    @Query("SELECT * FROM apps WHERE packageName = :packageName AND isTrashed = 0 ORDER BY receivedAt DESC")
    fun observeNotificationsByPackage(packageName: String): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM apps WHERE isTrashed = 0 ORDER BY receivedAt DESC, id DESC LIMIT 1")
    fun observeLatestNotification(): Flow<NotificationEntity?>

    @Query(
        """
        SELECT * FROM apps AS summary
        WHERE isTrashed = 0
          AND id = (
            SELECT id FROM apps
            WHERE packageName = summary.packageName
              AND isTrashed = 0
            ORDER BY receivedAt DESC, id DESC
            LIMIT 1
        )
        ORDER BY receivedAt DESC, id DESC
        """
    )
    fun observeLatestNotificationsByApp(): Flow<List<NotificationEntity>>

    @Query(
        "UPDATE apps SET isTrashed = 1, trashedAt = :trashedAt " +
            "WHERE id = :notificationId AND isTrashed = 0"
    )
    suspend fun moveNotificationToTrash(notificationId: Long, trashedAt: Long): Int

    /** Callers chunk [notificationIds] to stay under SQLite's bound-variable limit. */
    @Query(
        "UPDATE apps SET isTrashed = 1, trashedAt = :trashedAt " +
            "WHERE id IN (:notificationIds) AND isTrashed = 0"
    )
    suspend fun moveNotificationsToTrash(notificationIds: List<Long>, trashedAt: Long): Int

    /** Every active (not trashed) row of one chat, for clearing it. */
    @Query("SELECT id FROM apps WHERE conversationKey = :conversationKey AND isTrashed = 0")
    suspend fun activeIdsForConversation(conversationKey: String): List<Long>

    /** Every chat of [packageName] with an active message, also those no list has loaded yet. */
    @Query(
        "SELECT DISTINCT conversationKey FROM apps " +
            "WHERE packageName = :packageName AND isTrashed = 0 AND conversationKey IS NOT NULL"
    )
    suspend fun conversationKeys(packageName: String): List<String>

    /** One chat's active messages containing [text] (its %, _ and \ escaped with \), newest first. */
    @Query(
        """
        SELECT * FROM apps
        WHERE conversationKey = :conversationKey
          AND isTrashed = 0
          AND message LIKE '%' || :text || '%' ESCAPE '\'
        ORDER BY receivedAt DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun searchConversation(conversationKey: String, text: String, limit: Int): List<NotificationEntity>

    /** Every active (not trashed) row of [packageNames], for deleting whole apps from History. */
    @Query("SELECT id FROM apps WHERE packageName IN (:packageNames) AND isTrashed = 0")
    suspend fun activeIdsForPackages(packageNames: List<String>): List<Long>

    /**
     * Retention cleanup. Archived and pinned rows are kept: the user chose to keep them. Rows
     * only Deleted messages or Photos still lists ([NotificationEntity.isPurged]) age out too.
     */
    @Query(
        "DELETE FROM apps WHERE receivedAt < :threshold AND " +
            "((isTrashed = 0 AND isArchived = 0 AND isPinned = 0) OR isPurged = 1)"
    )
    suspend fun deleteActiveNotificationsOlderThan(threshold: Long): Int

    @Query("SELECT * FROM apps WHERE isTrashed = 1 AND isPurged = 0 ORDER BY trashedAt DESC, id DESC")
    fun observeTrash(): Flow<List<NotificationEntity>>

    @Query("UPDATE apps SET isTrashed = 0, trashedAt = NULL WHERE id = :notificationId AND isTrashed = 1 AND isPurged = 0")
    suspend fun restoreNotification(notificationId: Long): Int

    @Query("UPDATE apps SET isTrashed = 0, trashedAt = NULL WHERE isTrashed = 1 AND isPurged = 0")
    suspend fun restoreAllNotifications(): Int

    // Leaving Trash for good must not empty Deleted messages or Photos: rows those screens still
    // list are only marked purged, the rest are deleted. Returns how many left Trash.

    @Query(
        "UPDATE apps SET isPurged = 1 WHERE isTrashed = 1 AND isPurged = 0 " +
            "AND (:id IS NULL OR id = :id) AND (:before IS NULL OR trashedAt < :before) " +
            "AND deletedAt IS NOT NULL AND (deletedHidden = 0 OR mediaPath IS NOT NULL)"
    )
    suspend fun purgeListedElsewhere(id: Long?, before: Long?): Int

    @Query(
        "DELETE FROM apps WHERE isTrashed = 1 AND isPurged = 0 " +
            "AND (:id IS NULL OR id = :id) AND (:before IS NULL OR trashedAt < :before)"
    )
    suspend fun deleteFromTrash(id: Long?, before: Long?): Int

    @Transaction
    suspend fun permanentlyDeleteNotification(notificationId: Long): Int =
        purgeListedElsewhere(notificationId, null) + deleteFromTrash(notificationId, null)

    /** Clears [ids] from Deleted messages only. Callers chunk, then call [deletePurgedLeftovers]. */
    @Query("UPDATE apps SET deletedHidden = 1 WHERE id IN (:ids) AND deletedAt IS NOT NULL")
    suspend fun hideFromDeleted(ids: List<Long>): Int

    /** Deletes purged rows no screen lists any more. */
    @Query("DELETE FROM apps WHERE isPurged = 1 AND NOT (deletedAt IS NOT NULL AND (deletedHidden = 0 OR mediaPath IS NOT NULL))")
    suspend fun deletePurgedLeftovers(): Int

    // App-lock "erase and reset": active history and trash, everything.
    @Query("DELETE FROM apps")
    suspend fun deleteAllNotifications(): Int

    @Transaction
    suspend fun emptyTrash(): Int = purgeListedElsewhere(null, null) + deleteFromTrash(null, null)

    /** Auto-purge: rows moved to Trash before [threshold] are gone for good. */
    @Transaction
    suspend fun deleteTrashedBefore(threshold: Long): Int =
        purgeListedElsewhere(null, threshold) + deleteFromTrash(null, threshold)

    /** Every row of [packageName], active and trashed. */
    @Query("DELETE FROM apps WHERE packageName = :packageName")
    suspend fun deleteAllForPackage(packageName: String): Int

    // Observe all rows, newest first
    @Query("SELECT * FROM apps WHERE isTrashed = 0 ORDER BY receivedAt DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    /**
     * One-to-one chats of [packages], latest first. Groups are left out: only they carry a chat
     * title, and WhatsApp's group ids end in @g.us.
     */
    @Query(
        """
        SELECT packageName, conversationKey, conversationName, MAX(receivedAt) AS latestReceivedAt
        FROM apps
        WHERE isTrashed = 0
          AND packageName IN (:packages)
          AND conversationKey IS NOT NULL
          AND conversationKey NOT LIKE '%@g.us'
          AND conversationName IS NOT NULL
        GROUP BY conversationKey
        HAVING SUM(conversationTitle IS NOT NULL) = 0
        ORDER BY latestReceivedAt DESC
        """
    )
    suspend fun oneToOneChats(packages: Collection<String>): List<ChatPersonRow>

    /**
     * Keyset page of conversations, newest first. Each conversation is represented by its
     * latest active notification matching the filters; count covers the same filters.
     */
    @Query(
        """
        SELECT latest.id AS latestId,
               latest.packageName AS packageName,
               latest.conversationKey AS conversationKey,
               latest.conversationName AS conversationName,
               latest.title AS latestTitle,
               latest.message AS latestMessage,
               latest.receivedAt AS latestReceivedAt,
               (
                   SELECT COUNT(*) FROM apps AS counted
                   WHERE counted.conversationKey = latest.conversationKey
                     AND counted.packageName = latest.packageName
                     AND counted.isTrashed = 0
                     AND counted.receivedAt >= :startInclusive
                     AND counted.receivedAt < :endExclusive
                     AND (
                         :timeStartMinute < 0
                         OR ((strftime('%H', counted.receivedAt / 1000, 'unixepoch', 'localtime') * 60
                             + strftime('%M', counted.receivedAt / 1000, 'unixepoch', 'localtime'))
                             - :timeStartMinute + 1440) % 1440
                             < (:timeEndMinute - :timeStartMinute + 1440) % 1440
                     )
                     AND (
                         :searchQuery = ''
                         OR counted.title LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                         OR counted.message LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                         OR counted.packageName LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                         OR counted.conversationName LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                     )
               ) AS messageCount
        FROM apps AS latest
        WHERE latest.isTrashed = 0
          AND latest.conversationKey IS NOT NULL
          AND (:packageName IS NULL OR latest.packageName = :packageName)
          AND latest.packageName NOT IN (:excludedPackages)
          AND latest.receivedAt >= :startInclusive
          AND latest.receivedAt < :endExclusive
          AND (
              :timeStartMinute < 0
              OR ((strftime('%H', latest.receivedAt / 1000, 'unixepoch', 'localtime') * 60
                  + strftime('%M', latest.receivedAt / 1000, 'unixepoch', 'localtime'))
                  - :timeStartMinute + 1440) % 1440
                  < (:timeEndMinute - :timeStartMinute + 1440) % 1440
          )
          AND (
              :searchQuery = ''
              OR latest.title LIKE '%' || :searchQuery || '%' COLLATE NOCASE
              OR latest.message LIKE '%' || :searchQuery || '%' COLLATE NOCASE
              OR latest.packageName LIKE '%' || :searchQuery || '%' COLLATE NOCASE
              OR latest.conversationName LIKE '%' || :searchQuery || '%' COLLATE NOCASE
          )
          AND (
              :cursorReceivedAt IS NULL
              OR latest.receivedAt < :cursorReceivedAt
              OR (latest.receivedAt = :cursorReceivedAt AND latest.id < :cursorId)
          )
          AND latest.id = (
              SELECT newest.id FROM apps AS newest
              WHERE newest.conversationKey = latest.conversationKey
                AND newest.packageName = latest.packageName
                AND newest.isTrashed = 0
                AND newest.receivedAt >= :startInclusive
                AND newest.receivedAt < :endExclusive
                AND (
                    :timeStartMinute < 0
                    OR ((strftime('%H', newest.receivedAt / 1000, 'unixepoch', 'localtime') * 60
                        + strftime('%M', newest.receivedAt / 1000, 'unixepoch', 'localtime'))
                        - :timeStartMinute + 1440) % 1440
                        < (:timeEndMinute - :timeStartMinute + 1440) % 1440
                )
                AND (
                    :searchQuery = ''
                    OR newest.title LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                    OR newest.message LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                    OR newest.packageName LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                    OR newest.conversationName LIKE '%' || :searchQuery || '%' COLLATE NOCASE
                )
              ORDER BY newest.receivedAt DESC, newest.id DESC
              LIMIT 1
          )
        ORDER BY latest.receivedAt DESC, latest.id DESC
        LIMIT :limit
        """
    )
    suspend fun getConversationPage(
        packageName: String?,
        /** Hidden apps; an empty list excludes nothing. */
        excludedPackages: List<String>,
        searchQuery: String,
        startInclusive: Long,
        endExclusive: Long,
        cursorReceivedAt: Long?,
        cursorId: Long?,
        limit: Int,
        /** Time-of-day window in minutes after local midnight ([TimeOfDayRange]); -1 = any time. */
        timeStartMinute: Int = TimeOfDayRange.NONE,
        timeEndMinute: Int = TimeOfDayRange.NONE
    ): List<ConversationSummaryRow>

    /** Keyset page of one conversation's active notifications, newest first. */
    @Query(
        """
        SELECT * FROM apps
        WHERE conversationKey = :conversationKey
          AND isTrashed = 0
          AND (
              :cursorReceivedAt IS NULL
              OR receivedAt < :cursorReceivedAt
              OR (receivedAt = :cursorReceivedAt AND id < :cursorId)
          )
        ORDER BY receivedAt DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getConversationMessagesPage(
        conversationKey: String,
        cursorReceivedAt: Long?,
        cursorId: Long?,
        limit: Int
    ): List<NotificationEntity>

    @Query(
        """
        SELECT COUNT(*) AS activeCount,
               COALESCE(MAX(id), 0) AS maxId,
               COALESCE(SUM(id), 0) AS idSum,
               COUNT(mediaPath) AS mediaCount,
               COALESCE(MAX(editedAt), 0) AS lastEditedAt,
               COUNT(deletedAt) AS deletedCount
        FROM apps
        WHERE conversationKey IS NOT NULL AND isTrashed = 0
        """
    )
    fun observeConversationsSignature(): Flow<ConversationChangeSignature>

    @Query(
        """
        SELECT COUNT(*) AS activeCount,
               COALESCE(MAX(id), 0) AS maxId,
               COALESCE(SUM(id), 0) AS idSum,
               COUNT(mediaPath) AS mediaCount,
               COALESCE(MAX(editedAt), 0) AS lastEditedAt,
               COUNT(deletedAt) AS deletedCount
        FROM apps
        WHERE conversationKey = :conversationKey AND isTrashed = 0
        """
    )
    fun observeConversationSignature(conversationKey: String): Flow<ConversationChangeSignature>

    // ---- Insights (M7): every query counts each active row exactly once. ----

    @Query("SELECT MIN(receivedAt) FROM apps WHERE isTrashed = 0")
    fun observeEarliestActiveTimestamp(): Flow<Long?>

    @Query(
        """
        SELECT COUNT(*) AS total, COUNT(DISTINCT packageName) AS activeApps
        FROM apps
        WHERE isTrashed = 0
          AND receivedAt >= :startInclusive
          AND receivedAt < :endExclusive
        """
    )
    fun observeInsightsSummary(startInclusive: Long, endExclusive: Long): Flow<InsightsSummaryRow>

    @Query(
        """
        SELECT packageName, COUNT(*) AS count
        FROM apps
        WHERE isTrashed = 0
          AND receivedAt >= :startInclusive
          AND receivedAt < :endExclusive
          AND packageName NOT IN (:excludedPackages)
        GROUP BY packageName
        ORDER BY count DESC, packageName ASC
        LIMIT :limit
        """
    )
    fun observeTopApps(
        startInclusive: Long,
        endExclusive: Long,
        limit: Int,
        excludedPackages: List<String> = emptyList()
    ): Flow<List<AppCountRow>>

    // ---- Deleted-message recovery ----

    /**
     * The saved message a chat app re-rendered as "deleted": same thread key and message time.
     * Rows from before v7 have no message time and match by [receivedAt] as they always did.
     */
    @Query(
        """
        SELECT * FROM apps
        WHERE notificationKey = :notificationKey
          AND (messageTime = :messageTime OR (messageTime IS NULL AND receivedAt = :receivedAt))
          AND deletedAt IS NULL AND isTrashed = 0
        ORDER BY id DESC
        LIMIT 1
        """
    )
    suspend fun findStandingMessage(
        notificationKey: String,
        messageTime: Long,
        receivedAt: Long
    ): NotificationEntity?

    /** Newest still-standing rows of one notification, for deletions without a timestamp. */
    @Query(
        """
        SELECT * FROM apps
        WHERE notificationKey = :notificationKey AND receivedAt >= :since
          AND deletedAt IS NULL AND isTrashed = 0
        ORDER BY receivedAt DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun recentStandingForKey(notificationKey: String, since: Long, limit: Int): List<NotificationEntity>

    /** Still-standing messages of one chat thread from [fromMessageTime] on, to spot ones that vanished. */
    @Query(
        """
        SELECT * FROM apps
        WHERE notificationKey = :notificationKey AND messageTime >= :fromMessageTime
          AND deletedAt IS NULL AND isTrashed = 0
        ORDER BY messageTime, id
        """
    )
    suspend fun standingMessagesFrom(notificationKey: String, fromMessageTime: Long): List<NotificationEntity>

    @Query("UPDATE apps SET deletedAt = :deletedAt, deletedGuess = :guess WHERE id = :id AND deletedAt IS NULL")
    suspend fun markDeleted(id: Long, deletedAt: Long, guess: Boolean = false): Int

    /** The user says this message was never deleted: it stands again, out of Deleted messages. */
    @Query("UPDATE apps SET deletedAt = NULL, deletedGuess = 0, deletedHidden = 0 WHERE id = :id")
    suspend fun clearDeleted(id: Long): Int

    @Query("SELECT * FROM apps WHERE id = :id")
    suspend fun findById(id: Long): NotificationEntity?

    /** Newest saved (not trashed) rows since [since]; keyword matches are found among these. */
    @Query("SELECT * FROM apps WHERE isTrashed = 0 AND receivedAt >= :since ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun activeSince(since: Long, limit: Int): List<NotificationEntity>

    // ---- Saved photos / voice notes ----

    /** True when the message at this thread position already has its media saved. */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM apps
            WHERE notificationKey = :notificationKey AND messageTime = :messageTime
              AND mediaPath IS NOT NULL
        )
        """
    )
    suspend fun hasMediaFor(notificationKey: String, messageTime: Long): Boolean

    /**
     * The saved message a chat attachment belongs to: same thread key and message time, no
     * media yet. Matched by the message's own time, never receivedAt, which may be a post time
     * shared with a newer message. Deleted messages qualify: that is when the photo matters most.
     */
    @Query(
        """
        SELECT id FROM apps
        WHERE notificationKey = :notificationKey AND messageTime = :messageTime
          AND mediaPath IS NULL AND isTrashed = 0
        ORDER BY id DESC
        LIMIT 1
        """
    )
    suspend fun findMessageMissingMedia(notificationKey: String, messageTime: Long): Long?

    @Query("UPDATE apps SET mediaPath = :mediaPath, mediaType = :mediaType WHERE id = :id AND mediaPath IS NULL")
    suspend fun attachMedia(id: Long, mediaPath: String, mediaType: String): Int

    /** Changes whenever media is attached or cleared, so loaded lists can pick it up. */
    @Query("SELECT COUNT(mediaPath) FROM apps")
    fun observeMediaCount(): Flow<Int>

    /** Current media of these rows (only those that have some). */
    @Query("SELECT id, mediaPath, mediaType FROM apps WHERE id IN (:ids) AND mediaPath IS NOT NULL")
    suspend fun getMediaForIds(ids: List<Long>): List<MediaRow>

    /** Changes whenever a sender edits a saved message, so loaded lists can pick it up. */
    @Query("SELECT COALESCE(MAX(editedAt), 0) FROM apps")
    fun observeLatestEdit(): Flow<Long>

    /** Current text and original of these rows (only edited ones). */
    @Query("SELECT id, message, originalMessage, editedAt FROM apps WHERE id IN (:ids) AND editedAt IS NOT NULL")
    suspend fun getEditsForIds(ids: List<Long>): List<EditRow>

    /** "Delete photos": every message keeps its text, only the saved media goes. */
    @Query("UPDATE apps SET mediaPath = NULL, mediaType = NULL WHERE mediaPath IS NOT NULL")
    suspend fun clearAllMedia(): Int

    /** Detaches the photo / voice note of [ids]; the messages stay. */
    @Query("UPDATE apps SET mediaPath = NULL, mediaType = NULL WHERE id IN (:ids)")
    suspend fun clearMediaForIds(ids: List<Long>): Int

    /** Every file name still referenced, so the sweep can delete the rest. */
    @Query("SELECT mediaPath FROM apps WHERE mediaPath IS NOT NULL")
    suspend fun allMediaPaths(): List<String>

    /** Deleted messages, also those trashed or purged from History: only this list clears them. */
    @Query("SELECT * FROM apps WHERE deletedAt IS NOT NULL AND deletedHidden = 0 ORDER BY deletedAt DESC, id DESC")
    fun observeDeleted(): Flow<List<NotificationEntity>>

    /**
     * Saved photos and voice notes of deleted messages (Premium), newest first, for the gallery.
     * Clearing History or Deleted messages leaves them here.
     * Media of other messages is only held until their notification goes (see [standingMediaOfKey]).
     */
    @Query(
        """
        SELECT * FROM apps
        WHERE mediaPath IS NOT NULL AND deletedAt IS NOT NULL
        ORDER BY receivedAt DESC, id DESC
        """
    )
    fun observeSavedMedia(): Flow<List<NotificationEntity>>

    /**
     * Media of messages of [notificationKey] saved up to [receivedBefore] and never deleted:
     * once their notification is gone they can no longer be found deleted, so it is dropped.
     */
    @Query(
        """
        SELECT id, mediaPath, mediaType FROM apps
        WHERE notificationKey = :notificationKey AND mediaPath IS NOT NULL
          AND deletedAt IS NULL AND receivedAt <= :receivedBefore
        """
    )
    suspend fun standingMediaOfKey(notificationKey: String, receivedBefore: Long): List<MediaRow>

    /** Media of never-deleted messages received in [from]..[to], with their notification key. */
    @Query(
        """
        SELECT * FROM apps
        WHERE mediaPath IS NOT NULL AND deletedAt IS NULL
          AND receivedAt BETWEEN :from AND :to
        """
    )
    suspend fun standingMediaBetween(from: Long, to: Long): List<NotificationEntity>

    // ---- Backup / export ----

    /** Keyset chunk of active rows in insertion order, for streaming exports. */
    @Query("SELECT * FROM apps WHERE isTrashed = 0 AND id > :afterId ORDER BY id LIMIT :limit")
    suspend fun getActiveChunk(afterId: Long, limit: Int): List<NotificationEntity>

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM apps
            WHERE packageName = :packageName AND receivedAt = :receivedAt
              AND title = :title AND message = :message
        )
        """
    )
    suspend fun hasExactRow(packageName: String, receivedAt: Long, title: String, message: String): Boolean

    /** Restoring a backup brings a message only Deleted messages or Photos kept back to History. */
    @Query(
        "UPDATE apps SET isTrashed = 0, isPurged = 0, trashedAt = NULL WHERE isPurged = 1 " +
            "AND packageName = :packageName AND receivedAt = :receivedAt AND title = :title AND message = :message"
    )
    suspend fun unpurgeExactRow(packageName: String, receivedAt: Long, title: String, message: String): Int

    /** One transaction for a whole restored batch. */
    @Insert
    suspend fun insertAll(rows: List<NotificationEntity>)

    /**
     * Bucket boundaries and local-time offsets depend on the zone rules, so the SQL is built
     * by [com.droidnova.notificationhistory.data.insights.InsightsQueries] and passed raw.
     */
    @RawQuery(observedEntities = [NotificationEntity::class])
    fun observeBucketCounts(query: SupportSQLiteQuery): Flow<List<BucketCountRow>>

    @RawQuery(observedEntities = [NotificationEntity::class])
    fun observeBusiestHour(query: SupportSQLiteQuery): Flow<List<HourCountRow>>

}
