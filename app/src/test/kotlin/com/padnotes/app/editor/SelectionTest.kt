package com.padnotes.app.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionTest {
    private val page = PageSize(1_000f, 1_000f)
    private val frame = SelectionFrame(Area(200f, 200f, 400f, 300f), padding = 10f, minSide = 48f)

    private fun assertArea(expected: Area, actual: Area) {
        assertEquals(expected.left, actual.left, 0.01f)
        assertEquals(expected.top, actual.top, 0.01f)
        assertEquals(expected.right, actual.right, 0.01f)
        assertEquals(expected.bottom, actual.bottom, 0.01f)
    }

    @Test
    fun `corners resize, the inside moves, the outside does nothing`() {
        assertEquals(Grip.TOP_LEFT, frame.gripAt(185f, 195f, 16f))
        assertEquals(Grip.BOTTOM_RIGHT, frame.gripAt(412f, 312f, 16f))
        assertEquals(Grip.INSIDE, frame.gripAt(300f, 250f, 16f))
        assertNull(frame.gripAt(300f, 340f, 16f))
    }

    @Test
    fun `even a dot can be grabbed and moved`() {
        val dot = SelectionFrame(Area(500f, 500f, 501f, 501f), padding = 8f, minSide = 48f)
        assertEquals(Grip.INSIDE, dot.gripAt(500f, 500f, 16f))
        assertEquals(Grip.BOTTOM_RIGHT, dot.gripAt(525f, 525f, 16f))
    }

    @Test
    fun `moving stops at the edge of the page`() {
        assertArea(Area(250f, 150f, 450f, 250f), frame.drag(Grip.INSIDE, 50f, -50f, page, 0.1f).of(frame.ink))
        assertArea(Area(0f, 900f, 200f, 1_000f), frame.drag(Grip.INSIDE, -900f, 900f, page, 0.1f).of(frame.ink))
    }

    @Test
    fun `ink beyond the edge can be moved back but not further out`() {
        val out = Area(-50f, 100f, 20f, 200f)
        assertArea(out, moveWithin(out, -30f, 0f, page).of(out))
        assertArea(Area(-20f, 100f, 50f, 200f), moveWithin(out, 30f, 0f, page).of(out))
    }

    @Test
    fun `resizing follows the corner and leaves the opposite one in place`() {
        for (grip in SelectionFrame.CORNERS) {
            val right = grip == Grip.TOP_RIGHT || grip == Grip.BOTTOM_RIGHT
            val bottom = grip == Grip.BOTTOM_LEFT || grip == Grip.BOTTOM_RIGHT
            // Half as large again, along the diagonal of the frame, which is 220 x 120.
            val move = frame.drag(grip, if (right) 110f else -110f, if (bottom) 60f else -60f, page, 0.1f)
            assertEquals(1.5f, move.scale, 0.001f)
            val after = move.of(frame.frame)
            assertEquals(if (right) 190f else 410f, if (right) after.left else after.right, 0.01f)
            assertEquals(if (bottom) 190f else 310f, if (bottom) after.top else after.bottom, 0.01f)
        }
    }

    @Test
    fun `resizing stays on the page and above the smallest size`() {
        val large = frame.drag(Grip.BOTTOM_RIGHT, 5_000f, 5_000f, page, 0.1f).of(frame.ink)
        assertEquals(1_000f, large.right, 0.01f)
        assertTrue(large.bottom <= 1_000f)
        assertEquals(0.3f, frame.drag(Grip.BOTTOM_RIGHT, -5_000f, -5_000f, page, 0.3f).scale, 0f)
        // Already smaller than the smallest size: it can still be made larger, but not smaller.
        assertEquals(1f, frame.drag(Grip.BOTTOM_RIGHT, -50f, -50f, page, 3f).scale, 0f)
    }

    @Test
    fun `a loop contains what it surrounds, also when it is hollow`() {
        // The letter U.
        val loop = Loop()
        for ((x, y) in listOf(0 to 0, 30 to 0, 30 to 70, 70 to 70, 70 to 0, 100 to 0, 100 to 100, 0 to 100)) {
            loop.add(x.toFloat(), y.toFloat(), 1f)
        }
        assertTrue(loop.contains(15f, 50f))
        assertTrue(loop.contains(50f, 85f))
        assertFalse(loop.contains(50f, 30f))
        assertFalse(loop.contains(150f, 50f))
        loop.add(0.2f, 100f, 1f)
        assertEquals("too close to add anything", 8, loop.size)
    }
}
