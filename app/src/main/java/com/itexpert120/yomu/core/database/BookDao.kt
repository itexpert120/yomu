package com.itexpert120.yomu.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    /** Single-row projection used by the reader opening path. */
    @Query(
        "SELECT storagePath, locatorJson, title, progress, manualStatus FROM books WHERE id = :id",
    )
    suspend fun getReadingTarget(id: String): ReadingTargetRow?

    @Query("SELECT * FROM books ORDER BY lastOpenedAt DESC")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    fun observeBook(id: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getBook(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE id IN (:ids)")
    suspend fun getBooks(ids: List<String>): List<BookEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM books WHERE sha256 = :sha256)")
    suspend fun existsByHash(sha256: String): Boolean

    @Query("SELECT id FROM books WHERE sha256 = :sha256 LIMIT 1")
    suspend fun findIdByHash(sha256: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(book: BookEntity): Long

    @Query(
        "UPDATE books SET progress = 1.0, " +
            "startedAt = CASE WHEN startedAt = 0 THEN :now ELSE startedAt END, " +
            "finishedAt = CASE WHEN finishedAt = 0 THEN :now ELSE finishedAt END WHERE id = :id",
    )
    suspend fun markRead(id: String, now: Long)

    // Reverting to unread clears the finished mark but keeps the original start (it was started once).
    @Query(
        "UPDATE books SET progress = 0.0, totalProgression = NULL, locatorJson = NULL, syncLocatorJson = NULL, " +
            "currentChapterId = NULL, finishedAt = 0 WHERE id = :id",
    )
    suspend fun markUnread(id: String)

    @Query(
        "UPDATE books SET title = :title, subtitle = :subtitle, author = :author, " +
            "description = :description, coverImagePath = :coverImagePath, " +
            "metadataEditedAt = :editedAt WHERE id = :id",
    )
    suspend fun updateMetadata(
        id: String,
        title: String,
        subtitle: String?,
        author: String,
        description: String?,
        coverImagePath: String?,
        editedAt: Long,
    )

    @Query("UPDATE books SET series = :series, seriesNumber = :number, seriesEdited = 1 WHERE id = :id")
    suspend fun editSeries(id: String, series: String?, number: Double?)

    /** Books whose series was never read or set ([com.itexpert120.yomu.data.books.SeriesFill]). */
    @Query("SELECT id, storagePath FROM books WHERE series IS NULL AND seriesEdited = 0")
    suspend fun booksWithoutSeries(): List<BookFileRow>

    @Query("UPDATE books SET series = :series, seriesNumber = :number WHERE id = :id AND series IS NULL AND seriesEdited = 0")
    suspend fun fillSeries(id: String, series: String, number: Double?)

    /** Reading moved the book on: an unpinned manual status (To read / Reading / Finished) lapses. */
    @Query(
        "UPDATE books SET manualStatus = NULL, shelfEditedAt = :editedAt WHERE id = :id " +
            "AND manualStatus IN ('ToRead', 'Reading', 'Finished') AND progress != :progress",
    )
    suspend fun clearUnpinnedStatusOnProgress(id: String, progress: Float, editedAt: Long)

    @Query(
        "UPDATE books SET progress = :progress, totalProgression = :totalProgression, " +
            "locatorJson = :locatorJson, syncLocatorJson = :syncLocatorJson, " +
            "currentChapterId = :currentChapterId, " +
            "lastOpenedAt = :lastOpenedAt, " +
            "startedAt = CASE WHEN startedAt = 0 THEN :lastOpenedAt ELSE startedAt END, " +
            "finishedAt = CASE WHEN :completed = 1 THEN " +
            "CASE WHEN finishedAt = 0 THEN :finishedAt ELSE finishedAt END " +
            "ELSE 0 END WHERE id = :id",
    )
    suspend fun updateProgress(
        id: String,
        progress: Float,
        totalProgression: Double?,
        locatorJson: String?,
        syncLocatorJson: String?,
        currentChapterId: String?,
        completed: Boolean,
        lastOpenedAt: Long,
        finishedAt: Long,
    )

    @Query("DELETE FROM books WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    // region Chapter read-state

    @Query("SELECT chapterId FROM chapter_reads WHERE bookId = :bookId")
    fun observeReadChapters(bookId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReadChapters(rows: List<ChapterReadEntity>)

    @Query("DELETE FROM chapter_reads WHERE bookId = :bookId AND chapterId IN (:chapterIds)")
    suspend fun deleteReadChapters(bookId: String, chapterIds: List<String>)

    @Query("DELETE FROM chapter_reads WHERE bookId IN (:bookIds)")
    suspend fun deleteAllReadChapters(bookIds: List<String>)

    @Query("SELECT * FROM chapter_progress WHERE bookId = :bookId")
    fun observeChapterProgress(bookId: String): Flow<List<ChapterProgressEntity>>

    @Query("SELECT * FROM chapter_progress WHERE bookId = :bookId AND chapterId = :chapterId")
    suspend fun getChapterProgress(bookId: String, chapterId: String): ChapterProgressEntity?

    @Query(
        "INSERT INTO chapter_progress(bookId, chapterId, progress, updatedAt, manuallyRead) " +
            "VALUES(:bookId, :chapterId, :progress, :updatedAt, 0) " +
            "ON CONFLICT(bookId, chapterId) DO UPDATE SET " +
            "progress = MAX(progress, excluded.progress), updatedAt = excluded.updatedAt",
    )
    suspend fun saveHighestChapterProgress(
        bookId: String,
        chapterId: String,
        progress: Float,
        updatedAt: Long,
    )

    @Query(
        "INSERT INTO chapter_progress(bookId, chapterId, progress, updatedAt, manuallyRead) " +
            "VALUES(:bookId, :chapterId, :progress, :updatedAt, :manuallyRead) " +
            "ON CONFLICT(bookId, chapterId) DO UPDATE SET " +
            "progress = excluded.progress, updatedAt = excluded.updatedAt, " +
            "manuallyRead = excluded.manuallyRead",
    )
    suspend fun setChapterProgress(
        bookId: String,
        chapterId: String,
        progress: Float,
        updatedAt: Long,
        manuallyRead: Boolean,
    )

    @Query("DELETE FROM chapter_progress WHERE bookId IN (:bookIds)")
    suspend fun deleteAllChapterProgress(bookIds: List<String>)

    // endregion

    // region Per-book reader settings

    @Query("SELECT * FROM reader_settings WHERE bookId = :bookId")
    fun observeReaderSettings(bookId: String): Flow<ReaderSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReaderSettings(entity: ReaderSettingsEntity)

    @Query("DELETE FROM reader_settings WHERE bookId = :bookId")
    suspend fun deleteReaderSettings(bookId: String)

    @Query("DELETE FROM reader_settings WHERE bookId IN (:bookIds)")
    suspend fun deleteReaderSettingsForBooks(bookIds: List<String>)

    @Query("SELECT * FROM reader_settings")
    suspend fun getAllReaderSettings(): List<ReaderSettingsEntity>

    @Query("SELECT * FROM reader_settings WHERE bookId = :bookId")
    suspend fun getReaderSettings(bookId: String): ReaderSettingsEntity?

    // endregion

    // region Cached table of contents

    @Query("SELECT * FROM book_toc WHERE bookId = :bookId")
    suspend fun getCachedToc(bookId: String): BookTocEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertToc(entity: BookTocEntity)

    @Query("DELETE FROM book_toc WHERE bookId IN (:bookIds)")
    suspend fun deleteTocForBooks(bookIds: List<String>)

    // endregion

    // region Reading statistics

    @Query("SELECT * FROM reading_days")
    fun observeReadingDays(): Flow<List<ReadingDayEntity>>

    @Query("SELECT seconds FROM reading_days WHERE date = :date")
    suspend fun getReadingDaySeconds(date: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReadingDay(entity: ReadingDayEntity)

    @Query("SELECT * FROM chapter_reads")
    fun observeAllReadChapters(): Flow<List<ChapterReadEntity>>

    @Query("SELECT * FROM chapter_progress")
    fun observeAllChapterProgress(): Flow<List<ChapterProgressEntity>>

    @Insert
    suspend fun insertReadingSession(entity: ReadingSessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReadingWriteReceipt(receipt: ReadingWriteReceipt): Long

    @Query("SELECT * FROM reading_totals WHERE bookId = :bookId")
    suspend fun getReadingTotal(bookId: String): ReadingTotalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReadingTotal(entity: ReadingTotalEntity)

    @Query("SELECT * FROM reading_sessions ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<ReadingSessionEntity>>

    @Query(
        "SELECT COALESCE(SUM(sessionCount), 0) AS count, " +
            "COALESCE(SUM(seconds) / NULLIF(SUM(sessionCount), 0), 0) AS averageSeconds, " +
            "COALESCE(MAX(longestSeconds), 0) AS longestSeconds, " +
            "COALESCE(SUM(seconds), 0) AS seconds FROM reading_totals",
    )
    fun observeSessionAggregate(): Flow<SessionAggregate>

    @Query("SELECT COUNT(*) FROM reading_sessions")
    suspend fun countReadingSessions(): Int

    @Query(
        "DELETE FROM reading_sessions WHERE id NOT IN " +
            "(SELECT id FROM reading_sessions ORDER BY startedAt DESC LIMIT :limit)",
    )
    suspend fun pruneReadingSessions(limit: Int)

    /** Lifetime per-book reading totals, longest first. Survives book removal by design. */
    @Query("SELECT * FROM reading_totals WHERE seconds > 0 ORDER BY seconds DESC")
    fun observeReadingTotals(): Flow<List<ReadingTotalEntity>>

    /** Total seconds spent reading a single book, summed across its sessions (0 if none). */
    @Query("SELECT COALESCE(SUM(seconds), 0) FROM reading_totals WHERE bookId = :bookId")
    fun observeBookReadingSeconds(bookId: String): Flow<Long>

    @Query("DELETE FROM reading_sessions WHERE bookId IN (:bookIds)")
    suspend fun deleteSessionsForBooks(bookIds: List<String>)

    // endregion
}

data class BookFileRow(val id: String, val storagePath: String)

/** Raw Room projection for the reader's single database lookup. */
data class ReadingTargetRow(
    val storagePath: String,
    val locatorJson: String?,
    val title: String,
    val progress: Float,
    val manualStatus: String?,
)

/** Lightweight projection of a reading session: when it started and how long it lasted. */
data class SessionAggregate(
    val count: Int,
    val averageSeconds: Long,
    val longestSeconds: Long,
    val seconds: Long,
)
