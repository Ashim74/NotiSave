package com.droidnova.notificationhistory.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Schemas export to app/schemas (see room.schemaLocation in build.gradle.kts) so future
// migrations can be verified with MigrationTestHelper against the real historical schema.
@Database(
    entities = [NotificationEntity::class, DeletedMessageEntity::class, NoteEntity::class],
    version = 12,
    exportSchema = true
)
abstract class AppDatabase: RoomDatabase() {
    abstract fun notificationDao(): NotificationDao
    abstract fun noteDao(): NoteDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "notification_db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
                    .addCallback(DeletedMessageTrigger)
                    .build()
                    .also { instance = it }
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `notificationKey` TEXT")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `contentFingerprint` TEXT")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `conversationTitle` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_apps_receivedAt` " +
                        "ON `apps` (`receivedAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_apps_packageName_receivedAt` " +
                        "ON `apps` (`packageName`, `receivedAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_apps_notificationKey_contentFingerprint_receivedAt` " +
                        "ON `apps` (`notificationKey`, `contentFingerprint`, `receivedAt`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `apps` ADD COLUMN `isTrashed` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `trashedAt` INTEGER")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_apps_isTrashed_receivedAt_id` " +
                        "ON `apps` (`isTrashed`, `receivedAt`, `id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_apps_isTrashed_trashedAt_id` " +
                        "ON `apps` (`isTrashed`, `trashedAt`, `id`)"
                )
            }
        }

        /**
         * Adds nullable conversation metadata. Existing rows keep every value and stay
         * unclassified (NULL): legacy data cannot identify conversations reliably.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `conversationKey` TEXT")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `conversationName` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_apps_conversationKey_isTrashed_receivedAt_id` " +
                        "ON `apps` (`conversationKey`, `isTrashed`, `receivedAt`, `id`)"
                )
            }
        }

        /** Adds when the sender deleted a message; every existing row stands (NULL). */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `deletedAt` INTEGER")
            }
        }

        /** Adds Archive and Pin; nothing is archived or pinned yet (0). */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Adds saved photos / voice notes and each chat message's own time. Existing rows have
         * neither (NULL) and keep matching by receivedAt as before.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `mediaPath` TEXT")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `mediaType` TEXT")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `messageTime` INTEGER")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `deleted_messages` (" +
                        "`notificationKey` TEXT NOT NULL, `messageTime` INTEGER NOT NULL, " +
                        "`deletedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`notificationKey`, `messageTime`))"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `originalMessage` TEXT")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `editedAt` INTEGER")
            }
        }

        /** Tells best-guess deletions apart from sure ones; existing rows count as sure. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `deletedGuess` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Lets History, Deleted messages and Photos be cleared separately. Deleted messages now
         * in Trash were cleared under the old rule, so they stay out of that list.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `deletedHidden` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `apps` ADD COLUMN `isPurged` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `apps` SET `deletedHidden` = 1 WHERE `isTrashed` = 1 AND `deletedAt` IS NOT NULL")
            }
        }

        /** Adds sticky notes; the wall starts empty. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notes` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
                        "`author` TEXT NOT NULL, `style` TEXT NOT NULL, " +
                        "`handwriting` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
            }
        }

        /**
         * Remembers every chat message removed from `apps` (Trash emptied, history cleared,
         * retention) in `deleted_messages`. Room does not create triggers, so this one is
         * created on every open (IF NOT EXISTS): fresh installs and upgrades both get it.
         */
        const val DELETED_MESSAGE_TRIGGER = "apps_remember_deleted_message"

        internal object DeletedMessageTrigger : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `$DELETED_MESSAGE_TRIGGER` " +
                        "AFTER DELETE ON `apps` " +
                        "WHEN OLD.notificationKey IS NOT NULL AND OLD.messageTime IS NOT NULL " +
                        "BEGIN INSERT OR REPLACE INTO `deleted_messages` " +
                        "(notificationKey, messageTime, deletedAt) VALUES " +
                        "(OLD.notificationKey, OLD.messageTime, " +
                        "CAST(strftime('%s','now') AS INTEGER) * 1000); END"
                )
            }
        }
    }
}
