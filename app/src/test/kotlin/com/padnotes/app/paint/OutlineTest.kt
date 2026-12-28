package com.padnotes.app.paint

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlineTest {
    private val w = 600
    private val h = 400
    private val black = 0xFF000000.toInt()

    private fun image(color: (x: Int, y: Int) -> Int) = Pixels(w, h, IntArray(w * h) { color(it % w, it / w) })
    private fun Pixels.lines(detail: OutlineDetail = OutlineDetail.NORMAL) = outline(detail, black)
    private fun Pixels.ink(x: Int, y: Int) = argb[y * width + x] ushr 24
    private fun Pixels.count() = argb.count { it ushr 24 > 127 }

    /** How many separate lines a row of pixels crosses. */
    private fun Pixels.crossings(y: Int) = (1 until width).count { ink(it, y) > 127 && ink(it - 1, y) <= 127 }

    @Test
    fun `an area gets one closed line around it`() {
        val lines = image { x, y -> if (x in 200..400 && y in 100..300) 0xFF203040.toInt() else 0xFFE0D0C0.toInt() }.lines()
        for (y in 120..280) assertEquals("row $y", 2, lines.crossings(y))
        assertEquals(0, lines.ink(300, 200))
        assertTrue((197..203).any { lines.ink(it, 200) > 200 })
        assertTrue((97..103).any { lines.ink(300, it) > 200 })
    }

    @Test
    fun `colours of the same brightness are told apart`() {
        val red = 0xFFDC0000.toInt()
        val green = 0xFF006F00.toInt()
        assertTrue(abs(Pixels.luminance(red) - Pixels.luminance(green)) <= 2)
        assertEquals(1, image { x, _ -> if (x < 300) red else green }.lines().crossings(200))
    }

    @Test
    fun `fine texture and plain areas stay empty`() {
        val random = Random(1)
        assertEquals(0, image { _, _ -> (128 + random.nextInt(-9, 10)).let { Pixels.argb(255, it, it, it) } }.lines().count())
        assertEquals(0, image { _, _ -> -1 }.lines().count())
        assertEquals(0, image { _, _ -> 0 }.lines().count())
    }

    @Test
    fun `the border of a photo is not a line`() {
        val photo = image { x, y -> if (x !in 150..449) 0 else if (y < 200) 0xFF80B0E0.toInt() else 0xFF305020.toInt() }
        val lines = photo.lines()
        assertEquals(0, lines.crossings(100))
        assertTrue((197..203).any { lines.ink(300, it) > 200 })
    }

    @Test
    fun `a drawing keeps one line for every line`() {
        val lines = image { x, y -> if (abs(hypot(x - 300f, y - 200f) - 120) < 4) black else -1 }.lines()
        assertEquals(2, lines.crossings(200))
        for (y in 120..280 step 20) assertEquals("row $y", 2, lines.crossings(y))
    }

    @Test
    fun `more detail shows more, also in a pale photo`() {
        for (contrast in listOf(60, 12)) {
            val photo = image { x, y -> (130 + if ((x / 30 + y / 30) % 2 == 0) contrast else if (x in 200..400) -contrast else 0).let { Pixels.argb(255, it, it, it) } }
            assertTrue(photo.lines(OutlineDetail.FINE).count() >= photo.lines(OutlineDetail.SIMPLE).count())
            assertTrue(photo.lines(OutlineDetail.FINE).count() > 1_000)
        }
    }
}
