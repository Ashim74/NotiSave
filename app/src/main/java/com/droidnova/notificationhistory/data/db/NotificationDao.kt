package com.droidnova.notificationhistory.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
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
        pinned: Boolean? = null
    ): List<NotificationEntity>

    /** Active notifications saved in [startInclusive, endExclusive), e.g. today for the reminder. */
    @Query("SELECT COUNT(*) FROM apps WHERE isTrashed = 0 AND receivedAt >= :startInclusive AND receivedAt < :endExclusive")
    suspend fun countActiveBetween(startInclusive: Long, endExclusive: Long): Int

    // Archiving unpins, WhatsApp style: an archived message has no place at the top of History.
    @Query(
        "UPDATE apps SET isArchived = :archived, " +
            "isPinned = CASE WHEN :archived THEN 0 ELSE isPinned END WHERE id = :notificationId"
    )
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

    @Query("UPDATE apps SET isTrashed = 1, trashedAt = :trashedAt WHERE isTrashed = 0")
    suspend fun moveAllActiveToTrash(trashedAt: Long): Int

    /** Retention cleanup. Archived and pinned rows are kept: the user chose to keep them. */
    @Query("DELETE FROM apps WHERE isTrashed = 0 AND isArchived = 0 AND isPinned = 0 AND receivedAt < :threshold")
    suspend fun deleteActiveNotificationsOlderThan(threshold: Long): Int

    @Query("SELECT * FROM apps WHERE isTrashed = 1 ORDER BY trashedAt DESC, id DESC")
    fun observeTrash(): Flow<List<NotificationEntity>>

    @Query("UPDATE apps SET isTrashed = 0, trashedAt = NULL WHERE id = :notificationId AND isTrashed = 1")
    suspend fun restoreNotification(notificationId: Long): Int

    @Query("UPDATE apps SET isTrashed = 0, trashedAt = NULL WHERE isTrashed = 1")
    suspend fun restoreAllNotifications(): Int

    @Query("DELETE FROM apps WHERE id = :notificationId AND isTrashed = 1")
    suspend fun permanentlyDeleteNotification(notificationId: Long): Int

    // App-lock "erase and reset": active history and trash, everything.
    @Query("DELETE FROM apps")
    suspend fun deleteAllNotifications(): Int

    @Query("DELETE FROM apps WHERE isTrashed = 1")
    suspend fun emptyTrash(): Int

    /** Auto-purge: rows moved to Trash before [threshold] are gone for good. */
    @Query("DELETE FROM apps WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :threshold")
    suspend fun deleteTrashedBefore(threshold: Long): Int

    /** Every row of [packageName], active and trashed. */
    @Query("DELETE FROM apps WHERE packageName = :packageName")
    suspend fun deleteAllForPackage(packageName: String): Int

    // Observe all rows, newest first
    @Query("SELECT * FROM apps WHERE isTrashed = 0 ORDER BY receivedAt DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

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
        limit: Int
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
               COALESCE(SUM(id), 0) AS idSum
        FROM apps
        WHERE conversationKey IS NOT NULL AND isTrashed = 0
        """
    )
    fun observeConversationsSignature(): Flow<ConversationChangeSignature>

    @Query(
        """
        SELECT COUNT(*) AS activeCount,
               COALESCE(MAX(id), 0) AS maxId,
               COALESCE(SUM(id), 0) AS idSum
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

    /** The saved message a chat app re-rendered as "deleted": same thread key and timestamp. */
    @Query(
        """
        SELECT * FROM apps
        WHERE notificationKey = :notificationKey AND receivedAt = :receivedAt
          AND deletedAt IS NULL AND isTrashed = 0
        ORDER BY id DESC
        LIMIT 1
        """
    )
    suspend fun findStandingMessage(notificationKey: String, receivedAt: Long): NotificationEntity?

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

    @Query("UPDATE apps SET deletedAt = :deletedAt WHERE id = :id AND deletedAt IS NULL")
    suspend fun markDeleted(id: Long, deletedAt: Long): Int

    @Query("SELECT * FROM apps WHERE deletedAt IS NOT NULL AND isTrashed = 0 ORDER BY deletedAt DESC, id DESC")
    fun observeDeleted(): Flow<List<NotificationEntity>>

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
