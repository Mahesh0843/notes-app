package com.padnotes.app.data

import androidx.room.withTransaction
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import java.util.UUID

/** Folders, notebooks and the pages in them. The ink itself is in [PageRepository]. */
class LibraryRepository(private val database: PadDatabase, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = database.library()

    val folders = dao.observeFolders()
    val notebooks = dao.observeNotebooks()
    val trashedNotebooks = dao.observeTrashedNotebooks()
    val trashedPages = dao.observeTrashedPages()

    fun observePages(notebookId: String) = dao.observePages(notebookId)

    suspend fun notebook(id: String) = dao.notebook(id)

    // Folders

    suspend fun createFolder(name: String): String {
        val id = newId()
        dao.insertFolder(FolderEntity(id, name, createdAt = now(), updatedAt = now()))
        return id
    }

    suspend fun renameFolder(id: String, name: String) = dao.renameFolder(id, name, now())

    suspend fun deleteFolder(id: String) = dao.deleteFolder(id)

    // Notebooks

    /** Creates a notebook with one page and returns its ID. */
    suspend fun createNotebook(
        title: String,
        template: PaperTemplate,
        folderId: String? = null,
        favorite: Boolean = false,
    ): String = database.withTransaction {
        val id = newId()
        dao.insertNotebook(
            NotebookEntity(id, folderId, title, favorite, lastPageId = null, createdAt = now(), updatedAt = now(), deletedAt = null),
        )
        insertPage(id, position = 0, template.key, PageSize.A4)
        id
    }

    /**
     * Creates a notebook with a page of the given size for each page of a PDF and returns its ID. The [file]
     * may be known already, if the same PDF was added before.
     */
    suspend fun createPdfNotebook(
        title: String,
        file: AssetEntity,
        sizes: List<PageSize>,
        folderId: String? = null,
        favorite: Boolean = false,
    ): String = database.withTransaction {
        val asset = dao.assetWith(file.sha256) ?: file.also { dao.insertAsset(it) }
        val id = newId()
        dao.insertNotebook(
            NotebookEntity(id, folderId, title, favorite, lastPageId = null, createdAt = now(), updatedAt = now(), deletedAt = null),
        )
        dao.insertPages(
            sizes.mapIndexed { i, size ->
                PageEntity(
                    newId(), id, position = i, size.width, size.height, PaperTemplate.BLANK.key,
                    createdAt = now(), updatedAt = now(), deletedAt = null, pdfAssetId = asset.id, pdfPageIndex = i,
                )
            },
        )
        id
    }

    /** The pages of a notebook in order, without those in the trash. */
    suspend fun pages(notebookId: String): List<PageEntity> = dao.pages(notebookId)

    suspend fun asset(id: String) = dao.asset(id)

    /** Forgets files that no page needs any more, and returns them. */
    suspend fun forgetUnusedAssets(): List<AssetEntity> = database.withTransaction {
        dao.unusedAssets().onEach { dao.deleteAsset(it.id) }
    }

    suspend fun renameNotebook(id: String, title: String) = dao.renameNotebook(id, title)

    suspend fun setFavorite(id: String, favorite: Boolean) = dao.setFavorite(id, favorite)

    suspend fun moveToFolder(id: String, folderId: String?) = dao.setFolder(id, folderId)

    suspend fun setLastPage(id: String, pageId: String) = dao.setLastPage(id, pageId)

    suspend fun trashNotebook(id: String) = dao.setNotebookDeleted(id, now())

    suspend fun restoreNotebook(id: String) = dao.setNotebookDeleted(id, null)

    /** Erases a notebook in the trash for good. Returns the IDs of its pages. */
    suspend fun eraseNotebook(id: String): List<String> = database.withTransaction {
        dao.allPageIds(id).also { dao.eraseNotebook(id) }
    }

    // Pages

    /** Adds an empty page of the same size and paper after the given one and returns its ID. */
    suspend fun addPage(afterId: String): String = database.withTransaction {
        val after = checkNotNull(dao.page(afterId))
        val order = dao.pages(after.notebookId).map { it.id }.toMutableList()
        val id = insertPage(after.notebookId, position = order.size, after.template, PageSize(after.width, after.height))
        order.add(order.indexOf(afterId) + 1, id)
        saveOrder(after.notebookId, order)
        id
    }

    /** Moves a page [by] places, stopping at the first and last place. */
    suspend fun movePage(id: String, by: Int) = database.withTransaction {
        val notebookId = checkNotNull(dao.page(id)).notebookId
        val order = dao.pages(notebookId).map { it.id }.toMutableList()
        val from = order.indexOf(id)
        if (from < 0) return@withTransaction
        order.removeAt(from)
        order.add((from + by).coerceIn(0, order.size), id)
        saveOrder(notebookId, order)
    }

    suspend fun setTemplate(pageId: String, template: PaperTemplate) = dao.setTemplate(pageId, template.key, now())

    /** A notebook always keeps at least one page: an empty one replaces the last. */
    suspend fun trashPage(id: String) = database.withTransaction {
        val page = checkNotNull(dao.page(id))
        dao.setPageDeleted(id, now())
        val left = dao.pages(page.notebookId).map { it.id }
        if (left.isEmpty()) insertPage(page.notebookId, position = 0, page.template, PageSize(page.width, page.height))
        dao.touchNotebook(page.notebookId, now())
    }

    /** Puts a page back where it was, as far as the pages around it still exist. */
    suspend fun restorePage(id: String) = database.withTransaction {
        val page = checkNotNull(dao.page(id))
        val order = dao.pages(page.notebookId).map { it.id }.toMutableList()
        if (id in order) return@withTransaction
        dao.setPageDeleted(id, null)
        order.add(page.position.coerceAtMost(order.size), id)
        saveOrder(page.notebookId, order)
    }

    suspend fun erasePage(id: String) = dao.erasePage(id)

    private suspend fun insertPage(notebookId: String, position: Int, template: String, size: PageSize): String {
        val id = newId()
        dao.insertPage(
            PageEntity(
                id, notebookId, position, size.width, size.height, template,
                createdAt = now(), updatedAt = now(), deletedAt = null,
            ),
        )
        return id
    }

    private suspend fun saveOrder(notebookId: String, ids: List<String>) {
        ids.forEachIndexed { position, id -> dao.setPosition(id, position) }
        dao.touchNotebook(notebookId, now())
    }

    private fun newId() = UUID.randomUUID().toString()
}
