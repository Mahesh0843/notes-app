package com.padnotes.app.ink

import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.Tool
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // The native ink library can be loaded into one environment only.
class PageEditorTest {
    private val saved = mutableListOf<Edit<PageStroke>>()
    private val editor = PageEditor { saved += it }
    private var canUndo = false
    private var canRedo = false

    init {
        editor.onHistoryChange = {
            canUndo = editor.canUndo
            canRedo = editor.canRedo
        }
    }

    /** What the database holds after carrying out the saved edits. */
    private fun stored(): List<String> {
        val rows = sortedMapOf<Long, String>()
        for (edit in saved) {
            edit.removed.forEach { rows.remove(it.zOrder) }
            edit.added.forEach { rows[it.zOrder] = it.id }
        }
        return rows.values.toList()
    }

    private val shown get() = editor.document.strokes.map { it.id }

    /** Horizontal lines at the given heights. */
    private fun lines(vararg heights: Float) = heights.forEach { y ->
        editor.add(listOf(Tool.PEN to testStroke("", 0) { y }.stroke))
    }

    private fun eraseAcross(y0: Float, y1: Float) {
        editor.erase(500f, y0, 500f, (y0 + y1) / 2, 5f)
        editor.erase(500f, (y0 + y1) / 2, 500f, y1, 5f)
        editor.finishErasing()
    }

    @Test
    fun `undo and redo change page and storage alike`() {
        lines(100f, 200f, 300f)
        val all = shown
        editor.undo()
        editor.undo()
        assertEquals(all.take(1), shown)
        assertEquals(shown, stored())
        editor.redo()
        assertEquals(all.take(2), shown)
        assertEquals(shown, stored())
        assertTrue(canUndo && canRedo)
        lines(400f)
        assertFalse("writing ends redo", canRedo)
        assertEquals(shown, stored())
    }

    @Test
    fun `one pass of the eraser is one action and undo restores the drawing order`() {
        lines(100f, 200f, 300f, 400f)
        val all = shown
        eraseAcross(150f, 350f)
        assertEquals(listOf(all[0], all[3]), shown)
        assertEquals(5, saved.size)
        assertEquals(shown, stored())
        editor.undo()
        assertEquals(all, shown)
        assertEquals(all, stored())
        editor.redo()
        assertEquals(listOf(all[0], all[3]), shown)
    }

    @Test
    fun `cancelled erasing puts everything back and saves nothing`() {
        lines(100f, 200f)
        val all = shown
        editor.erase(500f, 50f, 500f, 250f, 5f)
        assertTrue(shown.isEmpty())
        editor.cancelErasing()
        assertEquals(all, shown)
        assertEquals(2, saved.size)
    }

    @Test
    fun `eraser needs to touch the ink, not just the box around it`() {
        editor.add(listOf(Tool.PEN to testStroke("", 0) { 100f + it * 4 }.stroke)) // diagonal
        editor.erase(800f, 200f, 850f, 220f, 5f)
        assertEquals(1, shown.size)
        editor.erase(480f, 520f, 520f, 480f, 5f)
        assertEquals(0, shown.size)
    }

    @Test
    fun `eraser works in every direction and at its edge`() {
        val line = testStroke("a", 0) { 500f }
        for (degrees in 0 until 360 step 15) {
            val x = 200 * cos(Math.toRadians(degrees.toDouble())).toFloat()
            val y = 200 * sin(Math.toRadians(degrees.toDouble())).toFloat()
            assertTrue("$degrees", line.isTouchedBy(500f - x, 500f - y, 500f + x, 500f + y, 5f))
        }
        assertTrue("exactly down", line.isTouchedBy(500f, 300f, 500f, 700f, 5f))
        // The ink reaches from about 498.7 to 501.3.
        assertTrue(line.isTouchedBy(300f, 505f, 600f, 505f, 5f))
        assertFalse(line.isTouchedBy(300f, 507f, 600f, 507f, 5f))
        assertFalse("stops short of it", line.isTouchedBy(500f, 300f, 500f, 492f, 5f))
    }

    @Test
    fun `undo while still erasing keeps page and storage alike`() {
        lines(100f, 200f)
        val all = shown
        editor.erase(500f, 50f, 500f, 150f, 5f)
        editor.undo()
        editor.cancelErasing()
        assertEquals(all, shown)
        assertEquals(all, stored())
    }

    @Test
    fun `a tap with the eraser works`() {
        lines(100f)
        editor.erase(500f, 100f, 500f, 100f, 5f)
        editor.finishErasing()
        assertTrue(shown.isEmpty())
    }

    @Test
    fun `clearing can be undone`() {
        lines(100f, 200f)
        val all = shown
        editor.clear()
        assertTrue(shown.isEmpty() && stored().isEmpty())
        editor.undo()
        assertEquals(all, shown)
        assertEquals(all, stored())
    }

    @Test
    fun `new strokes go on top of loaded ones`() {
        editor.load(listOf(testStroke("a", 3) { 100f }, testStroke("b", 8) { 200f }))
        lines(300f)
        assertEquals(listOf(3L, 8L, 9L), editor.document.strokes.map { it.zOrder })
        assertFalse("loading is not an action", saved.any { "a" in it.added.map { s -> s.id } })
    }
}
