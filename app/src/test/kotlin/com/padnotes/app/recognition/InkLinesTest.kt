package com.padnotes.app.recognition

import com.padnotes.app.HandLetters
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InkLinesTest {
    private var count = 0

    /** The strokes of a text, named after it, so that a line can say what it consists of. */
    private fun write(text: String, x: Float = 100f, line: Float, height: Float = 14f, turn: (Float, Float) -> Float = { _, y -> y }) =
        HandLetters.write(text, x, line, height).map { (xs, ys) ->
            PenPath("$text#${count++}", xs, FloatArray(ys.size) { turn(xs[it], ys[it]) })
        }

    private fun drawn(name: String, vararg points: Pair<Float, Float>): PenPath {
        val way = points.toList().zipWithNext().flatMap { (a, b) ->
            List(20) { i -> (a.first + (b.first - a.first) * i / 20) to (a.second + (b.second - a.second) * i / 20) }
        } + points.last()
        return PenPath("$name#${count++}", FloatArray(way.size) { way[it].first }, FloatArray(way.size) { way[it].second })
    }

    private fun textsOf(lines: List<InkLine>) = lines.map { line -> line.strokes.map { it.id.substringBefore('#') }.distinct() }

    private val first = "the energy of light"
    private val second = "depends only on its hue"
    private val third = "good things happen slowly"

    @Test
    fun `lines on ruled paper are told apart`() {
        // 38 units apart, as printed on the paper, with letters that reach far up and down.
        val strokes = write(first, line = 200f, height = 15f) + write(second, line = 238f, height = 15f) + write(third, line = 276f, height = 15f)
        val lines = findLines(strokes)
        assertEquals(listOf(listOf(first), listOf(second), listOf(third)), textsOf(lines))
        assertEquals(strokes.size, lines.sumOf { it.strokes.size })
    }

    @Test
    fun `writing that climbs or falls stays in its lines`() {
        for (slope in listOf(-0.12f, -0.06f, 0.06f, 0.12f)) {
            val strokes = listOf(first to 300f, second to 345f, third to 390f).flatMap { (text, y) ->
                write(text, line = y, height = 13f) { x, old -> old + x * slope }
            }
            assertEquals(listOf(listOf(first), listOf(second), listOf(third)), textsOf(findLines(strokes)))
        }
    }

    @Test
    fun `dots and crossbars that are added later belong to their line`() {
        val written = write("this is it", line = 200f) + write("in time it is", line = 245f)
        val late = written.filter { it.height < 3f || (it.xs.size == 7 && it.height < 4f) }
        assertTrue(late.size >= 5)
        val lines = findLines(written - late.toSet() + late)
        assertEquals(listOf(listOf("this is it"), listOf("in time it is")), textsOf(lines))
    }

    @Test
    fun `a word that is added in the middle is read there`() {
        val lines = findLines(write("we", x = 100f, line = 200f) + write("learn", x = 230f, line = 200f) + write("all", x = 150f, line = 200f))
        assertEquals(listOf(listOf("we", "all", "learn")), textsOf(lines))
    }

    @Test
    fun `columns are read one by one`() {
        val strokes = listOf(200f, 240f).flatMap { y -> write("left side", line = y) + write("right side", x = 600f, line = y) }
        assertEquals(4, findLines(strokes).size)
    }

    @Test
    fun `underlines, frames and drawings are left out`() {
        val text = write(first, line = 200f)
        val extra = listOf(
            drawn("underline", 100f to 212f, 330f to 210f),
            drawn("frame", 80f to 160f, 380f to 162f, 380f to 230f, 78f to 228f, 80f to 160f),
            drawn("arrow", 500f to 100f, 700f to 420f),
            PenPath("sun#1", FloatArray(60) { 700 + 90 * cos(it / 9f) }, FloatArray(60) { 600 + 90 * sin(it / 9f) }),
        )
        assertEquals(listOf(listOf(first)), textsOf(findLines(extra + text)))
        assertEquals(listOf(listOf(first)), textsOf(findLines(text + extra)))
    }

    @Test
    fun `a large heading is kept beside small notes`() {
        val lines = findLines(write("light", line = 150f, height = 38f) + write(first, line = 230f, height = 12f) + write(second, line = 265f, height = 12f))
        assertEquals(listOf(listOf("light"), listOf(first), listOf(second)), textsOf(lines))
    }

    @Test
    fun `a line is known again until something in it changes`() {
        val strokes = write(first, line = 200f)
        val key = findLines(strokes).single().key
        assertEquals(key, findLines(strokes + write(second, line = 300f)).first().key)
        assertNotEquals(key, findLines(strokes.dropLast(1)).single().key)
        val moved = strokes.map { s -> PenPath(s.id, s.xs, FloatArray(s.ys.size) { s.ys[it] + 5 }) }
        assertNotEquals(key, findLines(moved).single().key)
    }

    @Test
    fun `full pages of uneven writing are split correctly`() {
        val words = "the energy of light depends only on its hue good things happen slowly we all learn by reading then writing it down again".split(' ')
        var right = 0
        var all = 0
        for (page in 1..20) {
            val random = Random(page)
            val height = 11 + random.nextFloat() * 5
            val spacing = height * (2.4f + random.nextFloat() * 0.6f)
            val slope = random.nextFloat() * 0.08f - 0.04f
            val written = List(25) { row ->
                val text = "$row " + List(9) { words.random(random) }.joinToString(" ")
                HandLetters.write(text.substringAfter(' '), 80 + random.nextFloat() * 30, 150 + row * spacing, height).mapIndexed { i, (xs, ys) ->
                    PenPath("$row#$i", xs, FloatArray(ys.size) { ys[it] + xs[it] * slope + 2 * sin(xs[it] / 90 + row) })
                }
            }
            val found = findLines(written.flatten()).map { line -> line.strokes.map { it.id }.toSet() }.toSet()
            all += written.size
            right += written.count { line -> line.map { it.id }.toSet() in found }
        }
        println("$right of $all lines")
        assertTrue("$right of $all", right > all * 0.95)
    }

    @Test
    fun `nothing and scribbles do no harm`() {
        assertTrue(findLines(emptyList()).isEmpty())
        assertTrue(findLines(listOf(PenPath("dot", floatArrayOf(5f), floatArrayOf(5f)))).isEmpty())
        val random = Random(1)
        val many = List(3_000) { i ->
            val x = random.nextFloat() * 1000
            val y = random.nextFloat() * 1414
            PenPath("s$i", FloatArray(20) { x + random.nextFloat() * 30 }, FloatArray(20) { y + random.nextFloat() * 30 })
        }
        val start = System.nanoTime()
        findLines(many)
        val time = (System.nanoTime() - start) / 1_000_000
        println("3000 strokes took $time ms")
        assertTrue("$time ms", time < 5_000)
    }

    @Test
    fun `points that lie close together are thinned`() {
        val (xs, ys) = thinned(FloatArray(1_000) { it / 100f }, FloatArray(1_000))
        assertTrue("${xs.size}", xs.size in 15..25)
        assertEquals(9.99f, xs.last(), 0f)
        assertEquals(xs.size, ys.size)
    }
}
