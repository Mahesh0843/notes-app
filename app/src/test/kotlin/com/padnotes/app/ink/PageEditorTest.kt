package com.padnotes.app.ink

import com.padnotes.app.editor.Area
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.Loop
import com.padnotes.app.editor.Move
import com.padnotes.app.editor.Nib
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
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
        editor.add(listOf(Nib.PEN_MEDIUM to testStroke("", 0) { y }.stroke))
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
        editor.add(listOf(Nib.PEN_MEDIUM to testStroke("", 0) { 100f + it * 4 }.stroke)) // diagonal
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

    private fun loop(left: Float, top: Float, right: Float, bottom: Float) = Loop().apply {
        add(left, top, 0f); add(right, top, 0f); add(right, bottom, 0f); add(left, bottom, 0f)
    }

    private val selected get() = editor.selection.value.map { it.id }

    @Test
    fun `the lasso takes strokes that are mostly inside`() {
        lines(100f, 200f, 300f) // Each from x = 100 to 900.
        editor.selectInside(loop(50f, 50f, 950f, 250f))
        assertEquals(shown.take(2), selected)
        editor.selectInside(loop(50f, 50f, 600f, 250f))
        assertEquals("more than half", shown.take(2), selected)
        editor.selectInside(loop(50f, 50f, 400f, 250f))
        assertTrue("less than half", selected.isEmpty())
        editor.selectAt(500f, 304f, 5f)
        assertEquals(shown.takeLast(1), selected)
        editor.selectAt(500f, 350f, 5f)
        assertTrue(selected.isEmpty())
    }

    @Test
    fun `moving and resizing keep the drawing order and can be undone`() {
        lines(100f, 200f, 300f)
        val all = shown
        val before = editor.document.strokes[1]
        editor.selectAt(500f, 200f, 5f)
        editor.moveSelection(Move(2f, 10f, 20f))
        assertEquals(all, shown)
        assertEquals(all, stored())
        val after = editor.selection.value.single()
        assertEquals(before.bounds!!.left * 2 + 10, after.bounds!!.left, 0.3f)
        assertEquals(before.bounds!!.right * 2 + 10, after.bounds!!.right, 0.3f)
        assertEquals(before.bounds!!.top * 2 + 20, after.bounds!!.top, 0.3f)
        assertEquals(before.bounds!!.bottom * 2 + 20, after.bounds!!.bottom, 0.3f)
        assertEquals(before.stroke.brush.size * 2, after.stroke.brush.size, 0.001f)
        editor.undo()
        assertEquals("selection follows the undone move", listOf(before), editor.selection.value)
        editor.redo()
        assertEquals(listOf(after), editor.selection.value)
        assertEquals(all, stored())
    }

    @Test
    fun `resized writing keeps its shape`() {
        val wave = testStroke("a", 0) { 500f + 60 * sin(it / 8f) }
        val back = wave.moved(Move(0.25f, 30f, 40f)).moved(Move(4f, -120f, -160f))
        for ((a, b) in listOf(
            wave.bounds!!.left to back.bounds!!.left, wave.bounds!!.top to back.bounds!!.top,
            wave.bounds!!.right to back.bounds!!.right, wave.bounds!!.bottom to back.bounds!!.bottom,
        )) assertEquals(a, b, 0.3f)
    }

    @Test
    fun `recolouring leaves highlights alone`() {
        lines(100f)
        val yellow = testStroke("", 0, ToolState(Tool.HIGHLIGHTER)) { 100f }.stroke
        editor.add(listOf(Nib.HIGHLIGHTER to yellow))
        editor.selectInside(loop(50f, 50f, 950f, 250f))
        editor.recolorSelection(Tool.PEN, 0xFFB3261E.toInt())
        assertEquals(
            listOf(0xFFB3261E.toInt(), yellow.brush.colorIntArgb),
            editor.document.strokes.map { it.stroke.brush.colorIntArgb },
        )
        assertEquals(2, selected.size)
        val saves = saved.size
        editor.recolorSelection(Tool.PEN, 0xFFB3261E.toInt())
        assertEquals("nothing left to change", saves, saved.size)
    }

    @Test
    fun `deleted strokes leave the selection and come back with undo`() {
        lines(100f, 200f, 300f)
        val all = shown
        editor.selectInside(loop(50f, 50f, 950f, 250f))
        editor.deleteSelection()
        assertEquals(all.takeLast(1), shown)
        assertTrue(selected.isEmpty())
        editor.undo()
        assertEquals(all, shown)
        assertEquals(all, stored())
    }

    @Test
    fun `erasing a selected stroke takes it out of the selection`() {
        lines(100f, 200f)
        editor.selectInside(loop(50f, 50f, 950f, 250f))
        eraseAcross(50f, 150f)
        assertEquals(shown, selected)
        assertEquals(1, selected.size)
    }

    @Test
    fun `pasted copies are shifted beside the originals and kept in place elsewhere`() {
        lines(100f, 200f)
        editor.selectInside(loop(50f, 50f, 950f, 250f))
        val copied = editor.selection.value
        editor.paste(copied, visible = null)
        assertEquals(4, shown.size)
        assertEquals(4, shown.toSet().size)
        assertEquals(shown.takeLast(2), selected)
        assertEquals(copied[0].bounds!!.top + 16, editor.selection.value[0].bounds!!.top, 0.3f)
        assertEquals(shown, stored())

        val other = PageEditor { }
        other.paste(copied, visible = null)
        assertEquals(copied[0].bounds!!.top, other.selection.value[0].bounds!!.top, 0.3f)

        // The original place is off screen: into the middle of what is visible.
        val third = PageEditor { }
        third.paste(copied, Area(0f, 800f, 1000f, 1200f))
        val pasted = boundsOf(third.selection.value)!!
        assertEquals(1000f, (pasted.top + pasted.bottom) / 2, 1f)
    }
}
