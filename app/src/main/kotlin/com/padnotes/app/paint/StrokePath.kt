package com.padnotes.app.paint

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot

/** One mark of the brush. [angle] is the direction of travel in degrees, [travelled] the way so far. */
data class Dab(val x: Float, val y: Float, val pressure: Float, val angle: Float, val travelled: Float)

/**
 * Turns the points of a pen into evenly spaced marks along a smooth curve. [steadiness], from 0 to 1, makes
 * the brush follow the pen more slowly, which takes the shake out of long lines.
 */
class StrokePath(private val steadiness: Float, private val spacing: (pressure: Float) -> Float, private val emit: (Dab) -> Unit) {
    private class Point(val x: Float, val y: Float, val pressure: Float) {
        fun middle(o: Point) = Point((x + o.x) / 2, (y + o.y) / 2, (pressure + o.pressure) / 2)
    }

    private var pen = Point(0f, 0f, 0f)
    private var last = pen
    private var from = pen
    private var sinceDab = 0f
    private var travelled = 0f
    private var angle = 0f

    fun start(x: Float, y: Float, pressure: Float) {
        pen = Point(x, y, pressure)
        last = pen
        from = pen
        emit(Dab(x, y, pressure, 0f, 0f))
    }

    fun move(x: Float, y: Float, pressure: Float) {
        pen = Point(x, y, pressure)
        val follow = 1 - steadiness * MOST_STEADY
        val next = Point(
            last.x + (x - last.x) * follow,
            last.y + (y - last.y) * follow,
            last.pressure + (pressure - last.pressure) * maxOf(follow, 0.3f),
        )
        curveTo(next)
    }

    /** Draws the rest of the way to where the pen was lifted. */
    fun finish() {
        curveTo(pen)
        line(from, last)
    }

    /** Curves through the middle of each pair of points, with the points themselves as the bends. */
    private fun curveTo(next: Point) {
        if (hypot(next.x - last.x, next.y - last.y) < 0.01f) return
        val to = last.middle(next)
        val bend = last
        val length = hypot(bend.x - from.x, bend.y - from.y) + hypot(to.x - bend.x, to.y - bend.y)
        val pieces = ceil(length / 4f).toInt().coerceIn(1, 64)
        var previous = from
        for (i in 1..pieces) {
            val t = i.toFloat() / pieces
            val a = (1 - t) * (1 - t)
            val b = 2 * t * (1 - t)
            val c = t * t
            val point = Point(
                a * from.x + b * bend.x + c * to.x,
                a * from.y + b * bend.y + c * to.y,
                a * from.pressure + b * bend.pressure + c * to.pressure,
            )
            line(previous, point)
            previous = point
        }
        from = to
        last = next
    }

    private fun line(a: Point, b: Point) {
        val length = hypot(b.x - a.x, b.y - a.y)
        if (length == 0f) return
        angle = Math.toDegrees(atan2(b.y - a.y, b.x - a.x).toDouble()).toFloat()
        var done = 0f
        while (true) {
            val at = done / length
            val gap = spacing(a.pressure + (b.pressure - a.pressure) * at).coerceAtLeast(0.5f) - sinceDab
            if (done + gap > length) break
            done += maxOf(gap, 0f)
            sinceDab = 0f
            val t = done / length
            emit(
                Dab(
                    a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.pressure + (b.pressure - a.pressure) * t,
                    angle, travelled + done,
                ),
            )
        }
        sinceDab += length - done
        travelled += length
    }

    private companion object {
        const val MOST_STEADY = 0.96f
    }
}
