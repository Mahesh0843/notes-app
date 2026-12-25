package com.padnotes.app.recognition

import com.padnotes.app.editor.Area
import kotlin.math.abs
import kotlin.math.hypot

/** Where the pen went in one stroke, in page units. */
class PenPath(val id: String, val xs: FloatArray, val ys: FloatArray) {
    init {
        require(xs.isNotEmpty() && xs.size == ys.size)
    }

    val area = Area(xs.min(), ys.min(), xs.max(), ys.max())
    val height get() = area.height
    val centerX get() = (area.left + area.right) / 2
    val centerY get() = (area.top + area.bottom) / 2

    /** The way from the first to the last point, compared with the way the pen took. 1 is a straight line. */
    val straightness: Float by lazy {
        val length = (1 until xs.size).sumOf { hypot(xs[it] - xs[it - 1], ys[it] - ys[it - 1]).toDouble() }.toFloat()
        if (length == 0f) 1f else hypot(xs.last() - xs.first(), ys.last() - ys.first()) / length
    }
}

/** Strokes that were written next to each other, in reading order. */
class InkLine(val strokes: List<PenPath>) {
    val area = strokes.map { it.area }.reduce { a, b ->
        Area(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
    }

    /** Changes when a stroke is added, removed or moved. */
    val key: Long = strokes.fold(17L) { key, s -> (key * 31 + s.id.hashCode()) * 31 + s.area.hashCode() }
}

/**
 * Finds the lines of writing among the strokes of a page, given in the order they were drawn. The text
 * recognition can only read a single line. Large gaps, as between columns, separate lines too. What is clearly a
 * drawing, a frame or an underline is left out. Lines are returned from top to bottom.
 */
fun findLines(strokes: List<PenPath>): List<InkLine> {
    val size = letterSize(strokes)
    val lines = ArrayList<MutableList<PenPath>>()
    val order = HashMap<PenPath, Int>()
    var current: MutableList<PenPath>? = null
    for (stroke in strokes.filterNot { isDrawing(it, strokes, size) }) {
        order[stroke] = order.size
        // In doubt it belongs to what was written just before.
        current = lines.map { it to misfit(stroke, it, size) }.filter { it.second < 1f }
            .minByOrNull { (line, misfit) -> if (line === current) misfit - 0.3f else misfit }?.first
            ?: mutableListOf<PenPath>().also { lines.add(it) }
        current.add(stroke)
    }
    joinNeighbours(lines, size)
    for (line in lines) line.sortBy { order.getValue(it) }
    return lines.filter { line -> line.size <= MOST_STROKES && line.any { it.height >= size * SMALL } }
        .map { InkLine(inReadingOrder(it, size)) }
        .sortedWith(compareBy({ it.area.top }, { it.area.left }))
}

/** The height of an ordinary stroke of a letter or, in joined writing, of a word. */
private fun letterSize(strokes: List<PenPath>): Float {
    val heights = strokes.map { it.height }.filter { it >= SMALLEST_LETTER }.sorted()
    return if (heights.isEmpty()) SMALLEST_LETTER else heights[heights.size / 2]
}

private fun isDrawing(stroke: PenPath, all: List<PenPath>, size: Float): Boolean {
    val area = stroke.area
    if (area.height > maxOf(size * 6, LARGEST_LETTER)) return true
    if (stroke.straightness > 0.95f) {
        if (area.height < area.width * 0.2f && area.width > size * 3) return true
        if (hypot(area.width, area.height) > size * 8) return true
    }
    // A frame around writing. Dots and crossbars also lie within a stroke, but are much smaller.
    return area.height > size * 2.5f && all.count {
        it !== stroke && it.height > size * SMALL && it.height < area.height / 2 &&
            it.centerX in area.left..area.right && it.centerY in area.top..area.bottom
    } >= 2
}

/** Two parts of a line only turn out to be one when the space between them is filled. */
private fun joinNeighbours(lines: MutableList<MutableList<PenPath>>, size: Float) {
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val other = lines.indices.firstOrNull { k -> k > i && belongTogether(line, lines[k], size) }
        if (other == null) i++ else {
            line += lines.removeAt(other)
            i = 0
        }
    }
}

private fun belongTogether(a: List<PenPath>, b: List<PenPath>, size: Float): Boolean {
    val (left, right) = if (a.minOf { it.area.left } <= b.minOf { it.area.left }) a to b else b to a
    val end = left.maxOf { it.area.right }
    val start = right.minOf { it.area.left }
    if (start - end >= size * WIDEST_GAP) return false
    val before = left.sortedByDescending { it.area.right }.take(NEIGHBOURS).map { it.area }
    val after = right.sortedBy { it.area.left }.take(NEIGHBOURS).map { it.area }
    val top = maxOf(before.minOf { it.top }, after.minOf { it.top })
    val bottom = minOf(before.maxOf { it.bottom }, after.maxOf { it.bottom })
    val smaller = minOf(before.maxOf { it.bottom } - before.minOf { it.top }, after.maxOf { it.bottom } - after.minOf { it.top })
    // Not if one lies above the other, as two lines that are close do.
    return bottom - top > smaller / 2 && end - start < size * 2
}

/** How badly a stroke fits into a line. From 1 on it does not belong there. */
private fun misfit(stroke: PenPath, line: List<PenPath>, size: Float): Float {
    // Only its neighbours count, as the writing may rise or fall along the line.
    val near = line.map { it to gap(it.area.left, it.area.right, stroke.area.left, stroke.area.right) }
        .filter { it.second < size * WIDEST_GAP }.sortedBy { it.second }.take(NEIGHBOURS).map { it.first.area }
    if (near.isEmpty()) return 1f
    val all = misfit(stroke.area, near, size)
    // A tall letter after a word that reaches far down shares more with the last letter than with the whole word.
    val closest = near.firstOrNull { it.height >= size * SMALL } ?: return all
    return minOf(all, misfit(stroke.area, listOf(closest), size))
}

private fun misfit(stroke: Area, near: List<Area>, size: Float): Float {
    val top = near.minOf { it.top }
    val bottom = near.maxOf { it.bottom }
    if (stroke.height < size * SMALL || bottom - top < size * SMALL) {
        // A dot or a dash may be a little above or below the rest. Above is more common.
        return gap(top, bottom, stroke.top, stroke.bottom) / (size * if (stroke.bottom < top) 1f else 0.6f)
    }
    val shared = minOf(bottom, stroke.bottom) - maxOf(top, stroke.top)
    return (1 - shared / minOf(bottom - top, stroke.height)) * 2
}

private fun gap(from: Float, to: Float, otherFrom: Float, otherTo: Float) = maxOf(0f, otherFrom - to, from - otherTo)

/**
 * Words from left to right, and in each of them the strokes as they were written. A word that was added later in the
 * middle of a line is thus read where it stands.
 */
private fun inReadingOrder(line: List<PenPath>, size: Float): List<PenPath> {
    val written = line.withIndex().associate { it.value to it.index }
    val words = ArrayList<MutableList<PenPath>>()
    var end = Float.NEGATIVE_INFINITY
    for (stroke in line.sortedBy { it.area.left }) {
        if (stroke.area.left > end + size * WORD_GAP) words.add(mutableListOf())
        words.last().add(stroke)
        end = maxOf(end, stroke.area.right)
    }
    return words.flatMap { word -> word.sortedBy { written.getValue(it) } }
}

/** Removes points that are closer together than matters for reading. */
fun thinned(xs: FloatArray, ys: FloatArray, distance: Float = 0.5f): Pair<FloatArray, FloatArray> {
    val keep = ArrayList<Int>()
    for (i in xs.indices) {
        val last = keep.lastOrNull()
        if (last == null || i == xs.lastIndex || abs(xs[i] - xs[last]) + abs(ys[i] - ys[last]) >= distance) keep += i
    }
    return FloatArray(keep.size) { xs[keep[it]] } to FloatArray(keep.size) { ys[keep[it]] }
}

/** In page units: about 1 and 25 mm. */
private const val SMALLEST_LETTER = 5f
private const val LARGEST_LETTER = 120f

/** As parts of the size of a letter. */
private const val SMALL = 0.3f
private const val WIDEST_GAP = 5f
private const val WORD_GAP = 0.3f

private const val NEIGHBOURS = 6
private const val MOST_STROKES = 400
