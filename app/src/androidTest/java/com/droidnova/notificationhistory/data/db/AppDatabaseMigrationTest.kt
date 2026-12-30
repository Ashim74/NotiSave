package com.droidnova.notificationhistory.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "migration-1-2-test"
    private var database: AppDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun migrationFrom1To2PreservesRowsAndAddsIdentitySchema() {
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { legacyDb ->
            legacyDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `apps` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `packageName` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `message` TEXT NOT NULL,
                    `receivedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                INSERT INTO `apps` (`id`, `packageName`, `title`, `message`, `receivedAt`)
                VALUES (?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any>(
                    42L,
                    "com.example.app",
                    "Original title",
                    "Original message",
                    123456789L
                )
            )
            legacyDb.version = 1
        }

        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12
            )
            .allowMainThreadQueries()
            .build()

        val migratedDb = checkNotNull(database).openHelper.writableDatabase
        migratedDb.query(
            """
            SELECT id, packageName, title, message, receivedAt,
                   notificationKey, contentFingerprint, conversationTitle
            FROM apps
            """.trimIndent()
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(42L, cursor.getLong(0))
            assertEquals("com.example.app", cursor.getString(1))
            assertEquals("Original title", cursor.getString(2))
            assertEquals("Original message", cursor.getString(3))
            assertEquals(123456789L, cursor.getLong(4))
            assertNull(cursor.getString(5))
            assertNull(cursor.getString(6))
            assertNull(cursor.getString(7))
            assertFalse(cursor.moveToNext())
        }

        val indexNames = mutableSetOf<String>()
        migratedDb.query("PRAGMA index_list(`apps`)").use { cursor ->
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) indexNames += cursor.getString(nameColumn)
        }
        assertTrue("index_apps_receivedAt" in indexNames)
        assertTrue("index_apps_packageName_receivedAt" in indexNames)
        assertTrue("index_apps_notificationKey_contentFingerprint_receivedAt" in indexNames)
    }

    @Test
    fun migrationFrom2To3PreservesRowsAndAddsTrashSchema() {
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { legacyDb ->
            legacyDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `apps` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `packageName` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `message` TEXT NOT NULL,
                    `receivedAt` INTEGER NOT NULL,
                    `notificationKey` TEXT,
                    `contentFingerprint` TEXT,
                    `conversationTitle` TEXT
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                INSERT INTO `apps` (`id`, `packageName`, `title`, `message`, `receivedAt`,
                    `notificationKey`, `contentFingerprint`, `conversationTitle`)
                VALUES (3, 'com.example.app', 'Title', 'Body', 5000, 'key', 'fp', NULL)
                """.trimIndent()
            )
            listOf(
                "CREATE INDEX `index_apps_receivedAt` ON `apps` (`receivedAt`)",
                "CREATE INDEX `index_apps_packageName_receivedAt` ON `apps` (`packageName`, `receivedAt`)",
                "CREATE INDEX `index_apps_notificationKey_contentFingerprint_receivedAt` " +
                    "ON `apps` (`notificationKey`, `contentFingerprint`, `receivedAt`)"
            ).forEach(legacyDb::execSQL)
            legacyDb.version = 2
        }

        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12
            )
            .allowMainThreadQueries()
            .build()

        val migratedDb = checkNotNull(database).openHelper.writableDatabase
        migratedDb.query(
            "SELECT id, packageName, title, message, receivedAt, isTrashed, trashedAt FROM apps"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(3L, cursor.getLong(0))
            assertEquals("com.example.app", cursor.getString(1))
            assertEquals("Title", cursor.getString(2))
            assertEquals("Body", cursor.getString(3))
            assertEquals(5000L, cursor.getLong(4))
            // Legacy rows must land as active (not trashed) with no trash timestamp.
            assertEquals(0, cursor.getInt(5))
            assertTrue(cursor.isNull(6))
            assertFalse(cursor.moveToNext())
        }

        val indexNames = mutableSetOf<String>()
        migratedDb.query("PRAGMA index_list(`apps`)").use { cursor ->
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) indexNames += cursor.getString(nameColumn)
        }
        assertTrue("index_apps_isTrashed_receivedAt_id" in indexNames)
        assertTrue("index_apps_isTrashed_trashedAt_id" in indexNames)
    }

    @Test
    fun migrationFrom3To4PreservesRowsAndLeavesThemUnclassified() {
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { legacyDb ->
            legacyDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `apps` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `packageName` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `message` TEXT NOT NULL,
                    `receivedAt` INTEGER NOT NULL,
                    `notificationKey` TEXT,
                    `contentFingerprint` TEXT,
                    `conversationTitle` TEXT,
                    `isTrashed` INTEGER NOT NULL DEFAULT 0,
                    `trashedAt` INTEGER
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                INSERT INTO `apps` (`id`, `packageName`, `title`, `message`, `receivedAt`,
                    `notificationKey`, `contentFingerprint`, `conversationTitle`,
                    `isTrashed`, `trashedAt`)
                VALUES (7, 'com.whatsapp', 'Family', 'Hello', 1000, 'key', 'fp', 'Family', 1, 2000)
                """.trimIndent()
            )
            listOf(
                "CREATE INDEX `index_apps_receivedAt` ON `apps` (`receivedAt`)",
                "CREATE INDEX `index_apps_packageName_receivedAt` ON `apps` (`packageName`, `receivedAt`)",
                "CREATE INDEX `index_apps_notificationKey_contentFingerprint_receivedAt` " +
                    "ON `apps` (`notificationKey`, `contentFingerprint`, `receivedAt`)",
                "CREATE INDEX `index_apps_isTrashed_receivedAt_id` ON `apps` (`isTrashed`, `receivedAt`, `id`)",
                "CREATE INDEX `index_apps_isTrashed_trashedAt_id` ON `apps` (`isTrashed`, `trashedAt`, `id`)"
            ).forEach(legacyDb::execSQL)
            legacyDb.version = 3
        }

        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12
            )
            .allowMainThreadQueries()
            .build()

        val migratedDb = checkNotNull(database).openHelper.writableDatabase
        migratedDb.query(
            """
            SELECT id, packageName, title, message, receivedAt, conversationTitle,
                   isTrashed, trashedAt, conversationKey, conversationName
            FROM apps
            """.trimIndent()
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
            assertEquals("com.whatsapp", cursor.getString(1))
            assertEquals("Family", cursor.getString(2))
            assertEquals("Hello", cursor.getString(3))
            assertEquals(1000L, cursor.getLong(4))
            assertEquals("Family", cursor.getString(5))
            assertEquals(1, cursor.getInt(6))
            assertEquals(2000L, cursor.getLong(7))
            assertNull(cursor.getString(8))
            assertNull(cursor.getString(9))
            assertFalse(cursor.moveToNext())
        }

        val indexNames = mutableSetOf<String>()
        migratedDb.query("PRAGMA index_list(`apps`)").use { cursor ->
            val nameColumn = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) indexNames += cursor.getString(nameColumn)
        }
        assertTrue("index_apps_conversationKey_isTrashed_receivedAt_id" in indexNames)
    }

    /** From the real v10 schema (app/schemas): Room itself checks the result against v11 on open. */
    @Test
    fun migrationFrom10To11KeepsOldTrashOutOfDeletedMessages() {
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { legacyDb ->
            listOf(
                "CREATE TABLE IF NOT EXISTS `apps` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `packageName` TEXT NOT NULL, `title` TEXT NOT NULL, `message` TEXT NOT NULL, `receivedAt` INTEGER NOT NULL, `notificationKey` TEXT, `contentFingerprint` TEXT, `conversationTitle` TEXT, `isTrashed` INTEGER NOT NULL DEFAULT 0, `trashedAt` INTEGER, `conversationKey` TEXT, `conversationName` TEXT, `deletedAt` INTEGER, `deletedGuess` INTEGER NOT NULL DEFAULT 0, `isArchived` INTEGER NOT NULL DEFAULT 0, `isPinned` INTEGER NOT NULL DEFAULT 0, `mediaPath` TEXT, `mediaType` TEXT, `messageTime` INTEGER, `originalMessage` TEXT, `editedAt` INTEGER)",
                "CREATE INDEX IF NOT EXISTS `index_apps_receivedAt` ON `apps` (`receivedAt`)",
                "CREATE INDEX IF NOT EXISTS `index_apps_packageName_receivedAt` ON `apps` (`packageName`, `receivedAt`)",
                "CREATE INDEX IF NOT EXISTS `index_apps_notificationKey_contentFingerprint_receivedAt` ON `apps` (`notificationKey`, `contentFingerprint`, `receivedAt`)",
                "CREATE INDEX IF NOT EXISTS `index_apps_isTrashed_receivedAt_id` ON `apps` (`isTrashed`, `receivedAt`, `id`)",
                "CREATE INDEX IF NOT EXISTS `index_apps_isTrashed_trashedAt_id` ON `apps` (`isTrashed`, `trashedAt`, `id`)",
                "CREATE INDEX IF NOT EXISTS `index_apps_conversationKey_isTrashed_receivedAt_id` ON `apps` (`conversationKey`, `isTrashed`, `receivedAt`, `id`)",
                "CREATE TABLE IF NOT EXISTS `deleted_messages` (`notificationKey` TEXT NOT NULL, `messageTime` INTEGER NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`notificationKey`, `messageTime`))"
            ).forEach(legacyDb::execSQL)
            legacyDb.execSQL(
                "INSERT INTO apps (id, packageName, title, message, receivedAt, isTrashed, trashedAt, deletedAt) VALUES " +
                    "(1, 'com.whatsapp', 'Ali', 'Listed', 1000, 0, NULL, 1100), " +
                    "(2, 'com.whatsapp', 'Ali', 'Trashed', 1000, 1, 1200, 1100), " +
                    "(3, 'com.whatsapp', 'Ali', 'Plain', 1000, 1, 1200, NULL)"
            )
            legacyDb.version = 10
        }

        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12)
            .allowMainThreadQueries()
            .build()
        val dao = checkNotNull(database).notificationDao()
        runBlocking {
            assertEquals(listOf("Listed"), dao.observeDeleted().first().map { it.message })
            assertEquals(setOf("Trashed", "Plain"), dao.observeTrash().first().map { it.message }.toSet())
        }
    }

    @Test
    fun migrationFrom4To5KeepsRowsStanding() {
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { legacyDb ->
            legacyDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `apps` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `packageName` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `message` TEXT NOT NULL,
                    `receivedAt` INTEGER NOT NULL,
                    `notificationKey` TEXT,
                    `contentFingerprint` TEXT,
                    `conversationTitle` TEXT,
                    `isTrashed` INTEGER NOT NULL DEFAULT 0,
                    `trashedAt` INTEGER,
                    `conversationKey` TEXT,
                    `conversationName` TEXT
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                INSERT INTO `apps` (`id`, `packageName`, `title`, `message`, `receivedAt`, `conversationKey`)
                VALUES (3, 'com.whatsapp', 'Ali', 'Hi', 1000, 'com.whatsapp|ali')
                """.trimIndent()
            )
            listOf(
                "CREATE INDEX `index_apps_receivedAt` ON `apps` (`receivedAt`)",
                "CREATE INDEX `index_apps_packageName_receivedAt` ON `apps` (`packageName`, `receivedAt`)",
                "CREATE INDEX `index_apps_notificationKey_contentFingerprint_receivedAt` " +
                    "ON `apps` (`notificationKey`, `contentFingerprint`, `receivedAt`)",
                "CREATE INDEX `index_apps_isTrashed_receivedAt_id` ON `apps` (`isTrashed`, `receivedAt`, `id`)",
                "CREATE INDEX `index_apps_isTrashed_trashedAt_id` ON `apps` (`isTrashed`, `trashedAt`, `id`)",
                "CREATE INDEX `index_apps_conversationKey_isTrashed_receivedAt_id` " +
                    "ON `apps` (`conversationKey`, `isTrashed`, `receivedAt`, `id`)"
            ).forEach(legacyDb::execSQL)
            legacyDb.version = 4
        }

        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12)
            .allowMainThreadQueries()
            .build()

        checkNotNull(database).openHelper.writableDatabase
            .query("SELECT id, message, conversationKey, deletedAt FROM apps")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(3L, cursor.getLong(0))
                assertEquals("Hi", cursor.getString(1))
                assertEquals("com.whatsapp|ali", cursor.getString(2))
                assertTrue(cursor.isNull(3))
                assertFalse(cursor.moveToNext())
            }
    }

    @Test
    fun persistentDuplicateLookupRequiresSameKeyAndFingerprintWithinWindow() = runBlocking {
        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12
            )
            .allowMainThreadQueries()
            .build()
        val dao = checkNotNull(database).notificationDao()
        val receivedAt = 1_000_000L

        dao.insertApp(
            NotificationEntity(
                packageName = "com.example.app",
                title = "Title",
                message = "Message",
                receivedAt = receivedAt,
                notificationKey = "stable-key",
                contentFingerprint = "fingerprint"
            )
        )

        assertTrue(
            dao.hasRecentDuplicate("stable-key", "fingerprint", receivedAt - 1L, receivedAt)
        )
        assertFalse(dao.hasRecentDuplicate("stable-key", "changed", receivedAt - 1L, receivedAt))
        assertFalse(
            dao.hasRecentDuplicate("different-key", "fingerprint", receivedAt - 1L, receivedAt)
        )
        assertFalse(
            dao.hasRecentDuplicate("stable-key", "fingerprint", receivedAt + 1L, receivedAt + 2L)
        )
    }
}
