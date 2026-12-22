package com.padnotes.app.paint

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokePathTest {
    private val dabs = ArrayList<Dab>()
    private fun path(steadiness: Float = 0f, spacing: Float = 5f) = StrokePath(steadiness, { spacing }) { dabs += it }

    @Test
    fun `marks are evenly spaced whatever the speed of the pen`() {
        path().run {
            start(0f, 0f, 1f)
            for (x in listOf(3f, 4f, 40f, 41f, 200f, 203f, 300f)) move(x, 0f, 1f)
            finish()
        }
        dabs.zipWithNext { a, b -> assertEquals(5f, hypot(b.x - a.x, b.y - a.y), 0.05f) }
        assertEquals(300f, dabs.last().x, 5f)
        assertEquals(300f, dabs.last().travelled, 5f)
    }

    @Test
    fun `a steady hand removes shaking but still arrives`() {
        fun shaky(steadiness: Float): Float {
            dabs.clear()
            path(steadiness).run {
                start(0f, 0f, 1f)
                for (i in 1..200) move(i * 3f, if (i % 2 == 0) 6f else -6f, 1f)
                move(600f, 0f, 1f)
                finish()
            }
            assertTrue(hypot(dabs.last().x - 600f, dabs.last().y) < 6f)
            return dabs.drop(20).dropLast(30).maxOf { abs(it.y) }
        }
        assertTrue(shaky(1f) < shaky(0f) / 3)
    }

    @Test
    fun `a tap leaves one mark`() {
        path().run {
            start(10f, 20f, 0.5f)
            finish()
        }
        assertEquals(1, dabs.size)
    }
}
