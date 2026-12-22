package com.padnotes.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A notebook as the library shows it. The cover is its first page. */
data class NotebookSummary(
    val id: String,
    val folderId: String?,
    val title: String,
    val favorite: Boolean,
    val updatedAt: Long,
    val pageCount: Int,
    val coverPageId: String?,
    val coverUpdatedAt: Long?,
)

data class TrashedPage(val id: String, val notebookTitle: String, val updatedAt: Long, val deletedAt: Long)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM folder ORDER BY name COLLATE NOCASE")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("$SUMMARY WHERE n.deletedAt IS NULL ORDER BY n.updatedAt DESC, n.id")
    fun observeNotebooks(): Flow<List<NotebookSummary>>

    @Query("$SUMMARY WHERE n.deletedAt IS NOT NULL ORDER BY n.deletedAt DESC, n.id")
    fun observeTrashedNotebooks(): Flow<List<NotebookSummary>>

    /** Pages of a trashed notebook are not listed; they come back with it. */
    @Query(
        "SELECT p.id, n.title AS notebookTitle, p.updatedAt, p.deletedAt FROM page p JOIN notebook n ON n.id = p.notebookId " +
            "WHERE p.deletedAt IS NOT NULL AND n.deletedAt IS NULL ORDER BY p.deletedAt DESC, p.id",
    )
    fun observeTrashedPages(): Flow<List<TrashedPage>>

    @Query(PAGES)
    fun observePages(notebookId: String): Flow<List<PageEntity>>

    @Query(PAGES)
    suspend fun pages(notebookId: String): List<PageEntity>

    @Query("SELECT * FROM page WHERE id = :id")
    suspend fun page(id: String): PageEntity?

    @Query("SELECT * FROM notebook WHERE id = :id")
    suspend fun notebook(id: String): NotebookEntity?

    @Insert
    suspend fun insertFolder(folder: FolderEntity)

    @Insert
    suspend fun insertNotebook(notebook: NotebookEntity)

    @Insert
    suspend fun insertPage(page: PageEntity)

    @Insert
    suspend fun insertPages(pages: List<PageEntity>)

    @Insert
    suspend fun insertAsset(asset: AssetEntity)

    @Query("SELECT * FROM asset WHERE id = :id")
    suspend fun asset(id: String): AssetEntity?

    @Query("SELECT * FROM asset WHERE sha256 = :sha256")
    suspend fun assetWith(sha256: String): AssetEntity?

    /** Pages in the trash still need theirs. */
    @Query("SELECT * FROM asset WHERE id NOT IN (SELECT pdfAssetId FROM page WHERE pdfAssetId IS NOT NULL)")
    suspend fun unusedAssets(): List<AssetEntity>

    @Query("DELETE FROM asset WHERE id = :id")
    suspend fun deleteAsset(id: String)

    @Query("UPDATE folder SET name = :name, updatedAt = :time WHERE id = :id")
    suspend fun renameFolder(id: String, name: String, time: Long)

    /** The notebooks in it stay, outside of any folder. */
    @Query("DELETE FROM folder WHERE id = :id")
    suspend fun deleteFolder(id: String)

    @Query("UPDATE notebook SET title = :title WHERE id = :id")
    suspend fun renameNotebook(id: String, title: String)

    @Query("UPDATE notebook SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE notebook SET folderId = :folderId WHERE id = :id")
    suspend fun setFolder(id: String, folderId: String?)

    @Query("UPDATE notebook SET lastPageId = :pageId WHERE id = :id")
    suspend fun setLastPage(id: String, pageId: String)

    @Query("UPDATE notebook SET deletedAt = :time WHERE id = :id")
    suspend fun setNotebookDeleted(id: String, time: Long?)

    @Query("UPDATE notebook SET updatedAt = :time WHERE id = :id")
    suspend fun touchNotebook(id: String, time: Long)

    @Query("UPDATE page SET deletedAt = :time WHERE id = :id")
    suspend fun setPageDeleted(id: String, time: Long?)

    @Query("UPDATE page SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("UPDATE page SET template = :template, updatedAt = :time WHERE id = :id")
    suspend fun setTemplate(id: String, template: String, time: Long)

    /** Only from the trash, so that a mistake elsewhere can never erase a live notebook. */
    @Query("DELETE FROM notebook WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun eraseNotebook(id: String)

    @Query("DELETE FROM page WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun erasePage(id: String)

    @Query("SELECT id FROM page WHERE notebookId = :notebookId")
    suspend fun allPageIds(notebookId: String): List<String>

    private companion object {
        const val PAGES = "SELECT * FROM page WHERE notebookId = :notebookId AND deletedAt IS NULL ORDER BY position, createdAt"
        const val COVER = "FROM page p WHERE p.notebookId = n.id AND p.deletedAt IS NULL"
        const val SUMMARY = "SELECT n.id, n.folderId, n.title, n.favorite, n.updatedAt, " +
            "(SELECT COUNT(*) $COVER) AS pageCount, " +
            "(SELECT p.id $COVER ORDER BY p.position, p.createdAt LIMIT 1) AS coverPageId, " +
            "(SELECT p.updatedAt $COVER ORDER BY p.position, p.createdAt LIMIT 1) AS coverUpdatedAt " +
            "FROM notebook n"
    }
}
