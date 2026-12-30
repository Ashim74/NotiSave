package com.droidnova.notificationhistory.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.droidnova.notificationhistory.data.model.TimeOfDayRange
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: NotificationDao

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.Companion.DeletedMessageTrigger)
            .build()
        dao = database.notificationDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun insert(pkg: String, title: String, receivedAt: Long) {
        dao.insertApp(
            NotificationEntity(packageName = pkg, title = title, message = "m", receivedAt = receivedAt)
        )
    }

    @Test
    fun ownReplyIsFoundOnlyForKeylessRowsOfThatChat() = runBlocking {
        val chat = "com.whatsapp|s:alice"
        dao.insertApp(
            NotificationEntity(
                packageName = "com.whatsapp", title = "You", message = "On my way",
                receivedAt = 1_000, conversationKey = chat
            )
        )
        // The contact saying the same words is a captured row (with a key), never an echo.
        dao.insertApp(
            NotificationEntity(
                packageName = "com.whatsapp", title = "Alice", message = "Same here",
                receivedAt = 1_000, notificationKey = "k", conversationKey = chat
            )
        )

        assertTrue(dao.hasOwnReplyBetween(chat, "On my way", from = 900, to = 1_100))
        assertFalse(dao.hasOwnReplyBetween(chat, "On my way", from = 1_001, to = 2_000))
        assertFalse(dao.hasOwnReplyBetween("com.whatsapp|s:bob", "On my way", from = 900, to = 1_100))
        assertFalse(dao.hasOwnReplyBetween(chat, "Same here", from = 900, to = 1_100))
    }

    @Test
    fun historyPagingWalksEveryRowOnceWithTiedTimestamps() = runBlocking {
        // Several rows share a timestamp: the (receivedAt, id) cursor must not skip or repeat.
        repeat(7) { i -> insert("com.a", "t$i", receivedAt = 1_000L + (i / 3)) }

        val seen = mutableListOf<Long>()
        var cursorAt: Long? = null
        var cursorId: Long? = null
        while (true) {
            val page = dao.getHistoryPage(
                packageName = null, excludedPackages = emptyList(), searchQuery = "",
                startInclusive = Long.MIN_VALUE, endExclusive = Long.MAX_VALUE,
                cursorReceivedAt = cursorAt, cursorId = cursorId, limit = 3, archived = false
            )
            if (page.isEmpty()) break
            seen += page.map { it.id }
            cursorAt = page.last().receivedAt
            cursorId = page.last().id
        }
        assertEquals(7, seen.size)
        assertEquals(7, seen.toSet().size)
    }

    @Test
    fun historyPageAppliesPackageSearchAndDateFilters() = runBlocking {
        insert("com.a", "Hello world", 100)
        insert("com.a", "Other", 200)
        insert("com.b", "Hello again", 300)

        val page = dao.getHistoryPage(
            packageName = "com.a", excludedPackages = emptyList(), searchQuery = "hello",
            startInclusive = 50, endExclusive = 250,
            cursorReceivedAt = null, cursorId = null, limit = 10, archived = false
        )
        assertEquals(listOf("Hello world"), page.map { it.title })
    }

    @Test
    fun historyPageAppliesTimeOfDayWindowOnTheLocalClock() = runBlocking {
        // SQLite's 'localtime' and ZoneId.systemDefault() both follow the device time zone.
        val day = LocalDate.of(2026, 3, 10)
        fun localMillis(hour: Int, minute: Int) =
            day.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        insert("com.a", "morning", localMillis(9, 30))
        insert("com.a", "afternoon", localMillis(15, 0))
        insert("com.a", "late night", localMillis(23, 30))

        fun page(fromMinute: Int, toMinute: Int) = runBlocking {
            dao.getHistoryPage(
                packageName = null, excludedPackages = emptyList(), searchQuery = "",
                startInclusive = Long.MIN_VALUE, endExclusive = Long.MAX_VALUE,
                cursorReceivedAt = null, cursorId = null, limit = 10, archived = false,
                timeStartMinute = fromMinute, timeEndMinute = toMinute
            ).map { it.title }
        }

        assertEquals(listOf("afternoon"), page(14 * 60, 16 * 60))
        // Overnight window wraps past midnight.
        assertEquals(listOf("late night"), page(22 * 60, 2 * 60))
        // End is exclusive: 09:00–09:30 leaves out the 09:30 row.
        assertEquals(emptyList<String>(), page(9 * 60, 9 * 60 + 30))
        assertEquals(3, page(TimeOfDayRange.NONE, TimeOfDayRange.NONE).size)
    }

    @Test
    fun trashedRowsLeaveHistoryAndPurgeByTrashedAt() = runBlocking {
        insert("com.a", "keep", 100)
        insert("com.a", "old trash", 200)
        insert("com.a", "new trash", 300)
        val rows = dao.getAllApps().associateBy { it.title }
        dao.moveNotificationToTrash(rows.getValue("old trash").id, trashedAt = 1_000)
        dao.moveNotificationToTrash(rows.getValue("new trash").id, trashedAt = 5_000)

        assertEquals(listOf("keep"), dao.getAllApps().map { it.title })

        val purged = dao.deleteTrashedBefore(threshold = 2_000)
        assertEquals(1, purged)
        assertEquals(listOf("new trash"), dao.observeTrash().first().map { it.title })
    }

    @Test
    fun archivedFilterAndRetentionKeepsArchived() = runBlocking {
        insert("com.a", "plain", 100)
        insert("com.a", "important", 200)
        val important = dao.getAllApps().first { it.title == "important" }
        dao.setArchived(important.id, true)

        val archived = dao.getHistoryPage(
            packageName = null, excludedPackages = emptyList(), searchQuery = "",
            startInclusive = Long.MIN_VALUE, endExclusive = Long.MAX_VALUE,
            cursorReceivedAt = null, cursorId = null, limit = 10, archived = true
        )
        assertEquals(listOf("important"), archived.map { it.title })

        val main = dao.getHistoryPage(
            packageName = null, excludedPackages = emptyList(), searchQuery = "",
            startInclusive = Long.MIN_VALUE, endExclusive = Long.MAX_VALUE,
            cursorReceivedAt = null, cursorId = null, limit = 10, archived = false
        )
        assertEquals(listOf("plain"), main.map { it.title })

        dao.deleteActiveNotificationsOlderThan(threshold = 1_000)
        assertEquals(listOf("important"), dao.getAllApps().map { it.title })
    }

    @Test
    fun pinnedRowsSplitFromListStayPinnedOnArchiveAndOutliveRetention() = runBlocking {
        insert("com.a", "plain", 100)
        insert("com.a", "pinned", 200)
        val pinned = dao.getAllApps().first { it.title == "pinned" }
        dao.setPinned(pinned.id, true)

        fun page(pinnedOnly: Boolean) = runBlocking {
            dao.getHistoryPage(
                packageName = null, excludedPackages = emptyList(), searchQuery = "",
                startInclusive = Long.MIN_VALUE, endExclusive = Long.MAX_VALUE,
                cursorReceivedAt = null, cursorId = null, limit = 10, archived = false,
                pinned = pinnedOnly
            ).map { it.title }
        }
        assertEquals(listOf("pinned"), page(pinnedOnly = true))
        assertEquals(listOf("plain"), page(pinnedOnly = false))

        dao.deleteActiveNotificationsOlderThan(threshold = 1_000)
        assertEquals(listOf("pinned"), dao.getAllApps().map { it.title })

        dao.setArchived(pinned.id, true)
        assertEquals(true, dao.getAllApps().single().isPinned)
    }

    @Test
    fun activeRetentionNeverTouchesTrash() = runBlocking {
        insert("com.a", "old active", 100)
        insert("com.a", "old trashed", 100)
        val trashed = dao.getAllApps().first { it.title == "old trashed" }
        dao.moveNotificationToTrash(trashed.id, trashedAt = 150)

        dao.deleteActiveNotificationsOlderThan(threshold = 1_000)

        assertTrue(dao.getAllApps().isEmpty())
        assertEquals(1, dao.observeTrash().first().size)
    }

    @Test
    fun deleteAllRemovesActiveAndTrashedRows() = runBlocking {
        insert("com.a", "active", 100)
        insert("com.b", "trashed", 200)
        val trashed = dao.getAllApps().first { it.title == "trashed" }
        dao.moveNotificationToTrash(trashed.id, trashedAt = 300)

        assertEquals(2, dao.deleteAllNotifications())

        assertTrue(dao.getAllApps().isEmpty())
        assertTrue(dao.observeTrash().first().isEmpty())
    }

    @Test
    fun hiddenAppsLeaveHistoryAndTopApps() = runBlocking {
        insert("com.a", "visible", 100)
        insert("com.secret", "hidden", 200)
        insert("com.secret", "hidden again", 300)

        val page = dao.getHistoryPage(
            packageName = null, excludedPackages = listOf("com.secret"), searchQuery = "",
            startInclusive = Long.MIN_VALUE, endExclusive = Long.MAX_VALUE,
            cursorReceivedAt = null, cursorId = null, limit = 10, archived = false
        )
        assertEquals(listOf("visible"), page.map { it.title })
        assertEquals(
            listOf("com.a"),
            dao.observeTopApps(0, Long.MAX_VALUE, 5, listOf("com.secret")).first().map { it.packageName }
        )
    }

    @Test
    fun messagesAreIdentifiedByTheirOwnTimeNotReceivedAt() = runBlocking {
        // Sender's clock ahead: both rows were clamped to the same post time (1000).
        val photo = NotificationEntity(
            packageName = "com.whatsapp", title = "Ali", message = "📷 Photo",
            receivedAt = 1000, notificationKey = "thread", contentFingerprint = "fp", messageTime = 1500
        )
        val photoId = dao.insertApp(photo)
        val voiceId = dao.insertApp(photo.copy(message = "🎤 Voice", contentFingerprint = "fp2", messageTime = 1600))

        assertEquals(photoId, dao.findMessageMissingMedia("thread", 1500))
        assertEquals(1, dao.attachMedia(photoId, "a.jpg", "image"))
        assertEquals(true, dao.hasMediaFor("thread", 1500))
        assertEquals(false, dao.hasMediaFor("thread", 1600))
        assertEquals(voiceId, dao.findMessageMissingMedia("thread", 1600))
        assertEquals(listOf("a.jpg"), dao.allMediaPaths())

        // A second "📷 Photo" in the same thread at another time is a new message...
        assertEquals(
            false,
            dao.hasSameMessageContentBetween("com.whatsapp", "fp", 0, 5000, "thread", messageTime = 1700)
        )
        // ...but the same message re-posted, or the same text under another key, is not.
        assertEquals(
            true,
            dao.hasSameMessageContentBetween("com.whatsapp", "fp", 0, 5000, "thread", messageTime = 1500)
        )
        assertEquals(
            true,
            dao.hasSameMessageContentBetween("com.whatsapp", "fp", 0, 5000, "other", messageTime = 1700)
        )
        assertEquals(1, dao.countMessagesAt("thread", 1600))
        assertEquals(0, dao.countMessagesAt("thread", 1700))
    }

    @Test
    fun anEditKeepsTheFirstTextAsTheOriginal() = runBlocking {
        val id = dao.insertApp(
            NotificationEntity(
                packageName = "com.whatsapp", title = "Ali", message = "Edit test",
                receivedAt = 1000, notificationKey = "thread", contentFingerprint = "fp1", messageTime = 1000
            )
        )
        assertEquals(listOf(id), dao.getMessagesAt("thread", 1000).map { it.id })

        dao.markEdited(id, "Edit test changed", "fp2", editedAt = 2000)
        dao.markEdited(id, "Edit test changed again", "fp3", editedAt = 3000)

        val edit = dao.getEditsForIds(listOf(id)).single()
        assertEquals("Edit test changed again", edit.message)
        assertEquals("Edit test", edit.originalMessage)
        assertEquals(3000L, edit.editedAt)
        assertEquals("fp3", dao.getMessagesAt("thread", 1000).single().contentFingerprint)
    }

    @Test
    fun permanentlyDeletedChatMessagesAreRemembered() = runBlocking {
        val message = NotificationEntity(
            packageName = "com.whatsapp", title = "Ali", message = "Hi",
            receivedAt = 1000, notificationKey = "thread", contentFingerprint = "fp", messageTime = 1000
        )
        dao.insertApp(message)
        dao.insertApp(message.copy(message = "Same second", contentFingerprint = "fp2"))
        dao.insertApp(message.copy(notificationKey = null, messageTime = null, message = "Plain"))
        assertEquals(2, dao.countMessagesAt("thread", 1000))
        assertEquals(false, dao.wasMessageDeleted("thread", 1000))

        dao.deleteAllNotifications()

        assertEquals(0, dao.countMessagesAt("thread", 1000))
        assertEquals(true, dao.wasMessageDeleted("thread", 1000))
        assertEquals(false, dao.wasMessageDeleted("thread", 2000))
        // Old records are let go once the chat app has long dropped the thread.
        assertEquals(1, dao.forgetDeletedMessagesBefore(Long.MAX_VALUE))
        assertEquals(false, dao.wasMessageDeleted("thread", 1000))
    }

    @Test
    fun deletedMessageIsFoundByKeyAndTimeAndMarkedOnce() = runBlocking {
        dao.insertApp(
            NotificationEntity(
                packageName = "com.whatsapp", title = "Ali", message = "secret plan",
                receivedAt = 500, notificationKey = "thread"
            )
        )
        // A row from before v7 (no message time) is still found by receivedAt.
        val original = checkNotNull(dao.findStandingMessage("thread", messageTime = -1, receivedAt = 500))
        assertEquals(1, dao.markDeleted(original.id, deletedAt = 900))
        // A second re-post of the same deletion finds nothing left to mark.
        assertEquals(null, dao.findStandingMessage("thread", messageTime = -1, receivedAt = 500))
        assertEquals(0, dao.markDeleted(original.id, deletedAt = 950))

        val deleted = dao.observeDeleted().first()
        assertEquals(listOf("secret plan"), deleted.map { it.message })
        assertEquals(900L, deleted.single().deletedAt)
    }

    @Test
    fun oneToOneChatsLeaveOutGroupsAndOtherApps() = runBlocking {
        suspend fun chat(key: String, name: String, at: Long, pkg: String = "com.whatsapp", group: String? = null) =
            dao.insertApp(
                NotificationEntity(
                    packageName = pkg, title = name, message = "Hi", receivedAt = at,
                    conversationKey = "$pkg|$key", conversationName = name, conversationTitle = group
                )
            )
        chat("s:1", "Rahul", 100)
        chat("s:1", "Rahul Sharma", 300)
        chat("s:2", "Mom", 200)
        chat("s:3", "Family", 400, group = "Family")
        chat("s:3", "Family", 500) // the user's own reply to the group
        chat("s:4@g.us", "Office", 600)
        chat("s:5", "Other", 700, pkg = "org.telegram.messenger")

        assertEquals(listOf("Rahul Sharma", "Mom"), dao.oneToOneChats(listOf("com.whatsapp")).map { it.conversationName })
    }

    @Test
    fun historyDeletedMessagesAndPhotosAreClearedSeparately() = runBlocking {
        val photo = dao.insertApp(
            NotificationEntity(
                packageName = "com.whatsapp", title = "Ali", message = "Photo", receivedAt = 500,
                deletedAt = 600, mediaPath = "p.jpg", mediaType = "image"
            )
        )
        val text = dao.insertApp(
            NotificationEntity(
                packageName = "com.whatsapp", title = "Ali", message = "Text", receivedAt = 510, deletedAt = 610
            )
        )
        insert("com.a", "plain", 520)
        suspend fun deletedIds() = dao.observeDeleted().first().map { it.id }.toSet()
        suspend fun photoIds() = dao.observeSavedMedia().first().map { it.id }

        // Clearing History, then Trash, leaves the other two lists alone.
        dao.moveNotificationsToTrash(dao.activeIdsForPackages(listOf("com.whatsapp", "com.a")), trashedAt = 700)
        assertEquals(setOf(photo, text), deletedIds())
        assertEquals(3, dao.emptyTrash())
        assertTrue(dao.observeTrash().first().isEmpty())
        assertEquals(0, dao.restoreAllNotifications())
        assertEquals(setOf(photo, text), deletedIds())
        assertEquals(listOf(photo), photoIds())

        // Clearing Deleted messages keeps the photo; the text was listed nowhere else.
        dao.hideFromDeleted(listOf(photo, text))
        assertEquals(1, dao.deletePurgedLeftovers())
        assertTrue(deletedIds().isEmpty())
        assertEquals(listOf(photo), photoIds())

        dao.clearMediaForIds(listOf(photo))
        assertEquals(1, dao.deletePurgedLeftovers())
        assertEquals(null, dao.findById(photo))
    }

    @Test
    fun clearingDeletedMessagesKeepsHistoryAndRetentionRemovesPurgedRows() = runBlocking {
        val row = NotificationEntity(
            packageName = "com.whatsapp", title = "Ali", message = "Text", receivedAt = 500, deletedAt = 600
        )
        val kept = dao.insertApp(row)
        dao.hideFromDeleted(listOf(kept))
        assertEquals(0, dao.deletePurgedLeftovers())
        assertEquals(listOf(kept), dao.activeIdsForPackages(listOf("com.whatsapp")))

        val purged = dao.insertApp(row.copy(message = "Other"))
        dao.moveNotificationToTrash(purged, trashedAt = 700)
        dao.permanentlyDeleteNotification(purged)
        assertEquals(listOf(purged), dao.observeDeleted().first().map { it.id })
        assertEquals(2, dao.deleteActiveNotificationsOlderThan(1_000))
        assertTrue(dao.observeDeleted().first().isEmpty())
    }
}
