package com.padnotes.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.padnotes.app.pdf.PdfRef

@Entity(tableName = "folder")
data class FolderEntity(@PrimaryKey val id: String, val name: String, val createdAt: Long, val updatedAt: Long)

/** A notebook with a [deletedAt] is in the trash. */
@Entity(
    tableName = "notebook",
    foreignKeys = [ForeignKey(FolderEntity::class, ["id"], ["folderId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("folderId")],
)
data class NotebookEntity(
    @PrimaryKey val id: String,
    val folderId: String?,
    val title: String,
    val favorite: Boolean,
    /** The page to open the notebook at. It may no longer exist. */
    val lastPageId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
)

/** A file that pages refer to. [com.padnotes.app.pdf.PdfStore] keeps it, named after its [sha256]. */
@Entity(tableName = "asset", indices = [Index("sha256", unique = true)])
data class AssetEntity(
    @PrimaryKey val id: String,
    val sha256: String,
    val mimeType: String,
    val fileName: String,
    val byteSize: Long,
    val createdAt: Long,
)

/** A page with a [deletedAt] is in the trash. [updatedAt] changes whenever the page looks different. */
@Entity(
    tableName = "page",
    foreignKeys = [
        ForeignKey(NotebookEntity::class, ["id"], ["notebookId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(AssetEntity::class, ["id"], ["pdfAssetId"]),
    ],
    indices = [Index("notebookId", "position"), Index("pdfAssetId")],
)
data class PageEntity(
    @PrimaryKey val id: String,
    val notebookId: String,
    val position: Int,
    val width: Float,
    val height: Float,
    val template: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    /** The page of a PDF that is printed on this one. */
    val pdfAssetId: String? = null,
    val pdfPageIndex: Int? = null,
) {
    val pdf get() = if (pdfAssetId != null && pdfPageIndex != null) PdfRef(pdfAssetId, pdfPageIndex) else null
}

/** One finished stroke. [points] holds the pen input, encoded as [formatVersion] says. */
@Entity(
    tableName = "stroke",
    foreignKeys = [ForeignKey(PageEntity::class, ["id"], ["pageId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("pageId", "zOrder")],
)
class StrokeEntity(
    @PrimaryKey val id: String,
    val pageId: String,
    val zOrder: Long,
    val brushFamily: String,
    val colorArgb: Int,
    val size: Float,
    val epsilon: Float,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val points: ByteArray,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val formatVersion: Int,
    val createdAt: Long,
)

/** The ink on pages. */
@Dao
interface PageDao {
    @Query("SELECT * FROM page WHERE id = :pageId")
    suspend fun page(pageId: String): PageEntity?

    @Query("SELECT id FROM stroke WHERE pageId = :pageId ORDER BY zOrder")
    suspend fun strokeIds(pageId: String): List<String>

    /** In parts, because Android reads query results through a window of about 2 MB. */
    @Query("SELECT * FROM stroke WHERE id IN (:ids) ORDER BY zOrder")
    suspend fun strokes(ids: List<String>): List<StrokeEntity>

    /** Replacing makes a repeated write harmless; a conflict here would block all later saving. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStrokes(strokes: List<StrokeEntity>)

    @Query("DELETE FROM stroke WHERE id = :id")
    suspend fun deleteStroke(id: String)

    @Query("UPDATE page SET updatedAt = :time WHERE id = :pageId")
    suspend fun touchPage(pageId: String, time: Long)

    @Query("UPDATE notebook SET updatedAt = :time WHERE id = (SELECT notebookId FROM page WHERE id = :pageId)")
    suspend fun touchNotebookOf(pageId: String, time: Long)

    /** All or nothing, so that a crash can never leave half an action behind. */
    @Transaction
    suspend fun change(pageId: String, removed: List<String>, added: List<StrokeEntity>, time: Long) {
        // Deleted forever in the meantime. Failing here would block the saving of all other pages.
        if (page(pageId) == null) return
        removed.forEach { deleteStroke(it) }
        insertStrokes(added)
        touchPage(pageId, time)
        touchNotebookOf(pageId, time)
    }
}

/** Every change of the tables needs a new version and a tested migration. Never a destructive one. */
@Database(
    entities = [
        FolderEntity::class, NotebookEntity::class, AssetEntity::class, PageEntity::class, StrokeEntity::class,
        PageTextEntity::class, TextLineEntity::class,
    ],
    version = 4,
)
abstract class PadDatabase : RoomDatabase() {
    abstract fun pages(): PageDao
    abstract fun library(): LibraryDao
    abstract fun texts(): TextDao

    companion object {
        const val FILE = "padnotes.db"
    }
}
