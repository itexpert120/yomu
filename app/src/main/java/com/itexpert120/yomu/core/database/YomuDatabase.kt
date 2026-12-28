package com.itexpert120.yomu.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        ChapterReadEntity::class,
        ChapterProgressEntity::class,
        ReaderSettingsEntity::class,
        BookTocEntity::class,
        ReadingDayEntity::class,
        ReadingSessionEntity::class,
        ReadingTotalEntity::class,
        ReadingWriteReceipt::class,
        HighlightEntity::class,
        BookmarkEntity::class,
        CollectionEntity::class,
        BookCollectionEntity::class,
        SyncMetadataEntity::class,
        SyncLedgerEntity::class,
    ],
    version = YomuDatabase.VERSION,
    exportSchema = true,
)
abstract class YomuDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun highlightDao(): HighlightDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun syncDao(): SyncDao
    abstract fun collectionDao(): CollectionDao

    companion object {
        const val VERSION = 21

        /** v21 numbers a book in its series, and marks a series set by hand. */
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `seriesNumber` REAL")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `seriesEdited` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v20 counts the pages read in a session; earlier sessions only know their time. */
        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `reading_sessions` ADD COLUMN `pages` REAL")
            }
        }

        /** v19 gives highlights a note, a drawing style and a last-edited time. */
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `highlights` ADD COLUMN `note` TEXT")
                db.execSQL("ALTER TABLE `highlights` ADD COLUMN `style` TEXT NOT NULL DEFAULT '$DEFAULT_HIGHLIGHT_STYLE'")
                db.execSQL("ALTER TABLE `highlights` ADD COLUMN `modifiedAt` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v18 adds user collections, book memberships, and a manual reading status per book. */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collections` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_collections` (`bookId` TEXT NOT NULL, " +
                        "`collectionId` TEXT NOT NULL, PRIMARY KEY(`bookId`, `collectionId`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_book_collections_collectionId` ON `book_collections` (`collectionId`)",
                )
                db.execSQL("ALTER TABLE `books` ADD COLUMN `manualStatus` TEXT")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `shelfEditedAt` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v17 activates sync: books gain a portable (layout-independent) locator and a metadata-edit
         * time; reading sessions gain a global id and their book's content hash so they can sync and
         * outlive the local book. Leftovers from the experimental v13 sync are discarded.
         */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `syncLocatorJson` TEXT")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `metadataEditedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `reading_sessions` ADD COLUMN `uuid` TEXT")
                db.execSQL("ALTER TABLE `reading_sessions` ADD COLUMN `bookSha256` TEXT")
                db.execSQL(
                    "UPDATE `reading_sessions` SET `uuid` = lower(hex(randomblob(16))), " +
                        "`bookSha256` = (SELECT `sha256` FROM `books` WHERE `books`.`id` = `reading_sessions`.`bookId`)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_sessions_uuid` ON `reading_sessions` (`uuid`)")
                db.execSQL("DELETE FROM `sync_records`")
                db.execSQL("DELETE FROM `sync_metadata`")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS reading_write_receipts (id TEXT NOT NULL PRIMARY KEY)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS reading_totals (bookId TEXT NOT NULL PRIMARY KEY, " +
                        "seconds INTEGER NOT NULL, sessionCount INTEGER NOT NULL, longestSeconds INTEGER NOT NULL)",
                )
                db.execSQL(
                    "INSERT INTO reading_totals SELECT bookId, SUM(seconds), COUNT(*), MAX(seconds) " +
                        "FROM reading_sessions GROUP BY bookId",
                )
            }
        }

        /** v2 adds chapter read-state tracking; books are preserved. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapter_reads` (" +
                        "`bookId` TEXT NOT NULL, `chapterId` TEXT NOT NULL, " +
                        "PRIMARY KEY(`bookId`, `chapterId`))",
                )
            }
        }

        /** v3 adds per-book reader settings overrides. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reader_settings` (" +
                        "`bookId` TEXT NOT NULL, `json` TEXT NOT NULL, " +
                        "PRIMARY KEY(`bookId`))",
                )
            }
        }

        /** v4 adds the cached table of contents. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_toc` (" +
                        "`bookId` TEXT NOT NULL, `json` TEXT NOT NULL, " +
                        "PRIMARY KEY(`bookId`))",
                )
            }
        }

        /** v5 adds per-day reading-time tracking for statistics. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_days` (" +
                        "`date` TEXT NOT NULL, `seconds` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`date`))",
                )
            }
        }

        /** v6 adds the reading-session history log. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bookId` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, " +
                        "`seconds` INTEGER NOT NULL)",
                )
            }
        }

        /** v7 adds user text highlights. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `highlights` (" +
                        "`id` TEXT NOT NULL, `bookId` TEXT NOT NULL, " +
                        "`locatorJson` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                        "`colorArgb` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_highlights_bookId` " +
                        "ON `highlights` (`bookId`)",
                )
            }
        }

        /**
         * v8 adds reading-timeline columns (started/finished) to books, backfilled from existing
         * data: started from the earliest logged session (or last-opened as a fallback), finished
         * from last-opened for books already at 100%.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `startedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `finishedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE books SET startedAt = COALESCE(" +
                        "(SELECT MIN(startedAt) FROM reading_sessions " +
                        "WHERE reading_sessions.bookId = books.id), 0)",
                )
                db.execSQL(
                    "UPDATE books SET startedAt = lastOpenedAt " +
                        "WHERE startedAt = 0 AND lastOpenedAt > 0",
                )
                db.execSQL(
                    "UPDATE books SET finishedAt = lastOpenedAt " +
                        "WHERE progress >= 0.999 AND lastOpenedAt > 0",
                )
            }
        }

        /** v9 adds user reading-position bookmarks. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                        "`id` TEXT NOT NULL, `bookId` TEXT NOT NULL, " +
                        "`locatorJson` TEXT NOT NULL, `href` TEXT, `chapterTitle` TEXT, " +
                        "`progression` REAL NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` " +
                        "ON `bookmarks` (`bookId`)",
                )
            }
        }

        /** v10 stores progress for logical TOC sections and the active section on each book. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `currentChapterId` TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapter_progress` (" +
                        "`bookId` TEXT NOT NULL, `chapterId` TEXT NOT NULL, " +
                        "`progress` REAL NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bookId`, `chapterId`))",
                )
                // Cached v9 TOCs keyed rows only by resource href. Rebuild them with fragment-safe
                // logical section ids on next access.
                db.execSQL("DELETE FROM `book_toc`")
            }
        }

        /** v11 distinguishes explicit manual read overrides from automatically reached progress. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `chapter_progress` ADD COLUMN " +
                        "`manuallyRead` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /** v12 caches per-resource weights alongside the existing flattened TOC. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `book_toc` ADD COLUMN `resourceWeightsJson` TEXT",
                )
            }
        }

        /**
         * v13 reserves the schema version used by prior development builds. The durable schema is
         * unchanged from v12, so advancing the version preserves both v12 and existing v13 data.
         */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        /**
         * v14 accepts the v13 schema shipped by an earlier development build, which added the sync
         * tables. They were dormant until v17 reused them for the current sync design.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_metadata` (
                        `key` TEXT NOT NULL,
                        `value` TEXT NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_records` (
                        `recordKey` TEXT NOT NULL,
                        `bookSha256` TEXT,
                        `kind` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `payloadJson` TEXT,
                        `deleted` INTEGER NOT NULL,
                        `physicalTime` INTEGER NOT NULL,
                        `logicalCounter` INTEGER NOT NULL,
                        `originDeviceId` TEXT NOT NULL,
                        `dirty` INTEGER NOT NULL,
                        PRIMARY KEY(`recordKey`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sync_records_bookSha256` " +
                        "ON `sync_records` (`bookSha256`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sync_records_dirty` " +
                        "ON `sync_records` (`dirty`)",
                )
            }
        }
    }
}
