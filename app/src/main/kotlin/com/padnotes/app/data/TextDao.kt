package com.padnotes.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** That the handwriting on a page was read, by which [reader], and in which state the page was then. */
@Entity(
    tableName = "page_text",
    foreignKeys = [ForeignKey(PageEntity::class, ["id"], ["pageId"], onDelete = ForeignKey.CASCADE)],
)
data class PageTextEntity(@PrimaryKey val pageId: String, val reader: String, val sourceUpdatedAt: Long)

/**
 * A line of handwriting as text, with its place on the page. [searchable] holds all likely readings. The same strokes
 * have the same [inkKey], so that they need not be read twice.
 */
@Entity(
    tableName = "text_line",
    foreignKeys = [ForeignKey(PageTextEntity::class, ["pageId"], ["pageId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("pageId")],
)
data class TextLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageId: String,
    val inkKey: Long,
    val text: String,
    val searchable: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class UnreadPage(val id: String, val updatedAt: Long)

data class FoundLine(
    val id: Long,
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val pageId: String,
    val pageNumber: Int,
    val pageUpdatedAt: Long,
    val pageWidth: Float,
    val notebookId: String,
    val notebookTitle: String,
    val notebookUpdatedAt: Long,
)

/** What was read from the ink. All of it can be made anew at any time. */
@Dao
interface TextDao {
    /** Pages that changed since they were read, or were never read by [reader]. The latest first. */
    @Query(
        "SELECT p.id, p.updatedAt FROM page p JOIN notebook n ON n.id = p.notebookId LEFT JOIN page_text t ON t.pageId = p.id " +
            "WHERE p.deletedAt IS NULL AND n.deletedAt IS NULL " +
            "AND (t.pageId IS NULL OR t.sourceUpdatedAt <> p.updatedAt OR t.reader <> :reader) ORDER BY p.updatedAt DESC, p.id",
    )
    fun observeUnread(reader: String): Flow<List<UnreadPage>>

    @Query("SELECT reader FROM page_text WHERE pageId = :pageId")
    suspend fun readerOf(pageId: String): String?

    @Query("SELECT * FROM text_line WHERE pageId = :pageId ORDER BY id")
    suspend fun lines(pageId: String): List<TextLineEntity>

    /** [pattern] is for LIKE, with a backslash before signs that have a meaning there. */
    @Query(
        "SELECT l.id, l.text, l.`left`, l.top, l.`right`, l.bottom, p.id AS pageId, " +
            "(SELECT COUNT(*) FROM page q WHERE q.notebookId = p.notebookId AND q.deletedAt IS NULL AND q.position <= p.position) AS pageNumber, " +
            "p.updatedAt AS pageUpdatedAt, p.width AS pageWidth, n.id AS notebookId, n.title AS notebookTitle, n.updatedAt AS notebookUpdatedAt " +
            "FROM text_line l JOIN page p ON p.id = l.pageId JOIN notebook n ON n.id = p.notebookId " +
            "WHERE l.searchable LIKE :pattern ESCAPE '\\' AND p.deletedAt IS NULL AND n.deletedAt IS NULL",
    )
    fun observeLinesWith(pattern: String): Flow<List<FoundLine>>

    @Query("SELECT COUNT(*) FROM page WHERE id = :pageId")
    suspend fun pagesWith(pageId: String): Int

    @Query("DELETE FROM page_text WHERE pageId = :pageId")
    suspend fun forget(pageId: String)

    /** The lines go with it. */
    @Query("DELETE FROM page_text")
    suspend fun forgetAll()

    @Insert
    suspend fun insertPageText(page: PageTextEntity)

    @Insert
    suspend fun insertLines(lines: List<TextLineEntity>)

    /** Replaces what was read on this page before. */
    @Transaction
    suspend fun store(page: PageTextEntity, lines: List<TextLineEntity>) {
        if (pagesWith(page.pageId) == 0) return // Erased in the meantime.
        forget(page.pageId)
        insertPageText(page)
        insertLines(lines)
    }
}
