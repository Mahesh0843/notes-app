package com.padnotes.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ink.testStroke
import com.padnotes.app.pdf.PdfStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryRepositoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private var time = 1_000L
    private val scope = CoroutineScope(SupervisorJob())
    private val database = openPadDatabase(context, "library.db")
    private val library = LibraryRepository(database) { time++ }
    private val pages = PageRepository(database.pages(), scope, Dispatchers.IO) { time++ }

    @After
    fun close() {
        scope.cancel()
        database.close()
    }

    private suspend fun ids(notebook: String) = library.observePages(notebook).first().map { it.id }

    private suspend fun write(page: String, vararg strokes: String) {
        pages.save(page, Edit(added = strokes.mapIndexed { i, id -> testStroke(id, i.toLong()) { 200f + 100 * i } }))
        pages.flush()
    }

    @Test
    fun `a trashed notebook comes back with its ink`() = runBlocking {
        val id = library.createNotebook("Physics", PaperTemplate.GRID)
        val page = ids(id).single()
        write(page, "a", "b")
        library.trashNotebook(id)
        assertTrue(library.notebooks.first().isEmpty())
        assertEquals("Physics", library.trashedNotebooks.first().single().title)
        library.restoreNotebook(id)
        assertTrue(library.trashedNotebooks.first().isEmpty())
        assertEquals(listOf(page), ids(id))
        assertEquals(listOf("a", "b"), pages.load(page)!!.strokes.map { it.id })
        assertEquals(PaperTemplate.GRID, pages.load(page)!!.template)
    }

    @Test
    fun `only what is in the trash can be erased`() = runBlocking {
        val id = library.createNotebook("Keep", PaperTemplate.BLANK)
        val page = ids(id).single()
        write(page, "a")
        library.eraseNotebook(id)
        library.erasePage(page)
        assertEquals(1, pages.load(page)!!.strokes.size)
        library.trashNotebook(id)
        assertEquals(listOf(page), library.eraseNotebook(id))
        assertNull(pages.load(page))
    }

    @Test
    fun `pages are added, moved, trashed and restored in the right order`() = runBlocking {
        val notebook = library.createNotebook("Order", PaperTemplate.RULED)
        val a = ids(notebook).single()
        val c = library.addPage(a)
        val b = library.addPage(a)
        assertEquals(listOf(a, b, c), ids(notebook))
        assertEquals(PaperTemplate.RULED, pages.load(b)!!.template)
        library.movePage(c, -1)
        assertEquals(listOf(a, c, b), ids(notebook))
        library.movePage(c, 5)
        assertEquals(listOf(a, b, c), ids(notebook))
        library.trashPage(b)
        assertEquals(listOf(a, c), ids(notebook))
        assertEquals("Order", library.trashedPages.first().single().notebookTitle)
        library.restorePage(b)
        assertEquals(listOf(a, b, c), ids(notebook))
        library.restorePage(b)
        assertEquals("restoring twice changes nothing", listOf(a, b, c), ids(notebook))
    }

    @Test
    fun `a notebook always keeps a page`() = runBlocking {
        val notebook = library.createNotebook("One", PaperTemplate.DOTTED)
        val only = ids(notebook).single()
        library.trashPage(only)
        val fresh = ids(notebook).single()
        assertTrue(fresh != only)
        library.restorePage(only)
        assertEquals(setOf(fresh, only), ids(notebook).toSet())
    }

    @Test
    fun `writing on an erased page does not block saving elsewhere`() = runBlocking {
        val gone = library.createNotebook("Gone", PaperTemplate.BLANK)
        val goneId = ids(gone).single()
        val here = ids(library.createNotebook("Here", PaperTemplate.BLANK)).single()
        library.trashNotebook(gone)
        library.eraseNotebook(gone)
        write(goneId, "lost")
        write(here, "kept")
        assertEquals(SaveState.SAVED, pages.saveState.first { it != SaveState.SAVING })
        assertEquals(1, pages.load(here)!!.strokes.size)
    }

    @Test
    fun `folders hold notebooks, and deleting one keeps them`() = runBlocking {
        val folder = library.createFolder("College")
        val id = library.createNotebook("Maths", PaperTemplate.GRID, folder)
        assertEquals(folder, library.notebooks.first().single().folderId)
        library.deleteFolder(folder)
        val left = library.notebooks.first().single()
        assertEquals(id, left.id)
        assertNull(left.folderId)
    }

    @Test
    fun `writing brings a notebook to the front and changes its cover`() = runBlocking {
        val first = library.createNotebook("First", PaperTemplate.BLANK)
        library.createNotebook("Second", PaperTemplate.BLANK)
        assertEquals(listOf("Second", "First"), library.notebooks.first().map { it.title })
        val before = library.notebooks.first().first { it.id == first }.coverUpdatedAt
        write(ids(first).single(), "a")
        val after = library.notebooks.first()
        assertEquals(listOf("First", "Second"), after.map { it.title })
        assertTrue(after[0].coverUpdatedAt != before)
    }

    @Test
    fun `thumbnails show paper and ink, are kept, and can be forgotten`() = runBlocking {
        val directory = File(context.cacheDir, "t")
        val thumbnails = Thumbnails(pages, PdfStore(File(directory, "pdf"), library), directory)
        val page = ids(library.createNotebook("Look", PaperTemplate.RULED)).single()
        write(page, "a", "b")
        val updatedAt = database.pages().page(page)!!.updatedAt
        val image = thumbnails.load(page, updatedAt)!!
        File("build/screenshots").mkdirs()
        File("build/screenshots/thumbnail.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        fun darkest(y: Float) = (-2..2).minOf { Color.luminance(image.getPixel(200, (y * 0.4f).toInt() + it)) }
        assertTrue("ink", darkest(200f) < 0.4f)
        assertTrue("printed line", darkest(114f + 38f * 8) in 0.4f..0.98f)
        assertSame(image, thumbnails.load(page, updatedAt))
        assertTrue("from disk", Thumbnails(pages, PdfStore(File(directory, "pdf"), library), directory).load(page, updatedAt)!!.sameAs(image))

        write(page, "a", "b", "c")
        thumbnails.load(page, database.pages().page(page)!!.updatedAt)
        assertEquals("the old picture is removed", 1, directory.listFiles()!!.size)
        thumbnails.forget(listOf(page))
        assertEquals(0, directory.listFiles()!!.size)
    }
}
