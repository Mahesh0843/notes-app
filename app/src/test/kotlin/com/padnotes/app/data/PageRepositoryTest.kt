package com.padnotes.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View.MeasureSpec
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.Move
import com.padnotes.app.editor.Nib
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
import com.padnotes.app.editor.Viewport
import com.padnotes.app.editor.ViewportLimits
import com.padnotes.app.ink.DryInkView
import com.padnotes.app.ink.PageDocument
import com.padnotes.app.ink.PageStroke
import com.padnotes.app.ink.testStroke
import kotlin.math.abs
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Uses a real database file, closed and opened again, as after the app was ended. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageRepositoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private var scope = CoroutineScope(SupervisorJob())
    private var database = open()

    private fun open() = openPadDatabase(context, "test.db")

    private fun repository(dao: PageDao = database.pages()) = PageRepository(dao, scope, Dispatchers.IO)

    private fun restart(): PageRepository {
        scope.cancel()
        database.close()
        scope = CoroutineScope(SupervisorJob())
        database = open()
        return repository()
    }

    private suspend fun firstPage(repository: PageRepository): LoadedPage {
        val library = LibraryRepository(database)
        val notebook = library.notebooks.first().firstOrNull()?.id ?: library.createNotebook("Test", PaperTemplate.BLANK)
        return repository.load(library.observePages(notebook).first().single().id)!!
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30.seconds) { block() } }

    @After
    fun close() {
        scope.cancel()
        database.close()
    }

    @Test
    fun `strokes come back looking the same after a restart`() = test {
        val pen = testStroke("a", 0, ToolState().withStyle { copy(size = 4.5f) }, pressure = 0.9f) { 300f + 90 * sin(it / 9f) }
        val highlight = testStroke("b", 1, ToolState(Tool.HIGHLIGHTER)) { 300f }
        val before = repository()
        val page = firstPage(before)
        before.save(page.id, Edit(added = listOf(pen, highlight)))
        before.flush()

        val after = firstPage(restart())
        assertEquals(page.id, after.id)
        assertEquals(listOf("a", "b"), after.strokes.map { it.id })
        assertEquals(listOf(Tool.PEN, Tool.HIGHLIGHTER), after.strokes.map { it.nib.tool })
        // The ink library stores positions in 1/8192 of the stroke's size, here 0.1 of a page unit.
        val written = pen.stroke.inputs
        val read = after.strokes[0].stroke.inputs
        assertEquals(written.size, read.size)
        for (i in 0 until written.size) {
            assertEquals(written.get(i).x, read.get(i).x, 0.1f)
            assertEquals(written.get(i).y, read.get(i).y, 0.1f)
            assertEquals(written.get(i).pressure, read.get(i).pressure, 0.001f)
            assertEquals(written.get(i).elapsedTimeMillis.toFloat(), read.get(i).elapsedTimeMillis.toFloat(), 1f)
        }
        assertEquals(pen.stroke.brush, after.strokes[0].stroke.brush)
        assertEquals(highlight.stroke.brush, after.strokes[1].stroke.brush)
        // Edges are anti-aliased, so half of the range means that an outline moved by half a pixel.
        val pixels = { page: List<PageStroke> -> IntArray(1_000_000).also { render(page).getPixels(it, 0, 1_000, 0, 0, 1_000, 1_000) } }
        val old = pixels(listOf(pen, highlight))
        val new = pixels(after.strokes)
        val worst = old.indices.maxOf { i -> listOf(0, 8, 16).maxOf { abs((old[i] shr it and 255) - (new[i] shr it and 255)) } }
        assertTrue("worst difference $worst of 255", worst < 128)
    }

    @Test
    fun `edits are stored in the order they were made`() = test {
        val before = repository()
        val page = firstPage(before)
        val strokes = List(20) { i -> testStroke("s$i", i.toLong()) { 100f + i * 20 } }
        strokes.forEach { before.save(page.id, Edit(added = listOf(it))) }
        before.save(page.id, Edit(removed = strokes.subList(5, 10)))
        before.save(page.id, Edit(added = strokes.subList(5, 7)))
        before.flush()
        assertEquals(SaveState.SAVED, before.saveState.first { it != SaveState.SAVING })
        val expected = strokes.map { it.id } - setOf("s7", "s8", "s9")
        assertEquals(expected, firstPage(restart()).strokes.map { it.id })
    }

    @Test
    fun `a failed save is reported, kept and tried again`() = test {
        val real = database.pages()
        var broken = true
        val failing = object : PageDao by real {
            override suspend fun change(pageId: String, removed: List<String>, added: List<StrokeEntity>, time: Long) {
                if (broken) error("disk full")
                real.change(pageId, removed, added, time)
            }
        }
        val repository = repository(failing)
        val page = firstPage(repository)
        repository.save(page.id, Edit(added = listOf(testStroke("a", 0) { 100f })))
        repository.saveState.first { it == SaveState.FAILED }
        repository.save(page.id, Edit(added = listOf(testStroke("b", 1) { 200f })))
        assertEquals("still a problem", SaveState.FAILED, repository.saveState.value)
        broken = false
        repository.flush()
        assertEquals(listOf("a", "b"), firstPage(restart()).strokes.map { it.id })
    }

    @Test
    fun `an unreadable stroke is skipped but kept`() = test {
        val before = repository()
        val page = firstPage(before)
        before.save(page.id, Edit(added = listOf(testStroke("good", 0) { 100f }, testStroke("bad", 1) { 200f }, testStroke("newer", 2) { 300f })))
        before.flush()
        database.openHelper.writableDatabase.apply {
            execSQL("UPDATE stroke SET points = x'00FF13' WHERE id = 'bad'")
            execSQL("UPDATE stroke SET formatVersion = 99 WHERE id = 'newer'")
        }
        val after = firstPage(restart())
        assertEquals(listOf("good"), after.strokes.map { it.id })
        assertEquals(2, after.unreadable)
        assertEquals(3, database.pages().strokeIds(page.id).size)
    }

    @Test
    fun `a page of 2000 strokes loads completely`() = test {
        val before = repository()
        val page = firstPage(before)
        val strokes = List(2_000) { i ->
            testStroke("s$i", i.toLong(), endX = 140f) { 100f + i % 100 * 12 + 5 * sin(it / 5f) }
        }
        before.save(page.id, Edit(added = strokes))
        before.flush()
        val (after, time) = measureTimedValue { firstPage(restart()) }
        println("Loading 2000 strokes took $time on this computer")
        assertEquals(2_000, after.strokes.size)
    }

    private fun render(strokes: List<PageStroke>): Bitmap {
        val document = PageDocument().apply { apply(Edit(added = strokes)) }
        val view = DryInkView(context, document)
        val size = MeasureSpec.makeMeasureSpec(1_000, MeasureSpec.EXACTLY)
        view.measure(size, size)
        view.layout(0, 0, 1_000, 1_000)
        view.show(Viewport(1f, 0f, 0f), ViewportLimits(1_000f, 1_000f, 0f, PageSize.A4), moving = false)
        return Bitmap.createBitmap(1_000, 1_000, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    @Test
    fun `every kind of pen is stored`() = runBlocking {
        val repository = repository()
        val page = firstPage(repository)
        val strokes = Nib.entries.mapIndexed { i, nib -> testStroke("$nib", i.toLong(), nib = nib) { 100f + i * 50 } }
        repository.save(page.id, Edit(added = strokes))
        repository.flush()
        val after = checkNotNull(restart().load(page.id))
        assertEquals(Nib.entries.toList(), after.strokes.map { it.nib })
        assertEquals(listOf("pen", "pen-even", "pen-low", "pen-medium", "pen-high", "highlighter"), Nib.entries.map { it.key })
    }

    @Test
    fun `a moved stroke replaces the stored one`() = runBlocking {
        val repository = repository()
        val page = firstPage(repository)
        val stroke = testStroke("a", 0) { 100f }
        val moved = stroke.moved(Move(0.5f, 0f, 300f))
        repository.save(page.id, Edit(added = listOf(stroke)))
        repository.save(page.id, Edit(added = listOf(moved), removed = listOf(stroke)))
        repository.flush()
        val after = checkNotNull(restart().load(page.id)).strokes.single()
        assertEquals(moved.bounds!!.top, after.bounds!!.top, 0.2f)
        assertEquals(moved.stroke.brush.size, after.stroke.brush.size, 0f)
    }
}
