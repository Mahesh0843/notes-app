package com.padnotes.app.editor

import kotlin.math.hypot

/** Moves and resizes: a point p on the page goes to p × [scale] + ([dx], [dy]). */
data class Move(val scale: Float = 1f, val dx: Float = 0f, val dy: Float = 0f) {
    fun x(x: Float) = x * scale + dx
    fun y(y: Float) = y * scale + dy
    fun of(a: Area) = Area(x(a.left), y(a.top), x(a.right), y(a.bottom))

    companion object {
        val NONE = Move()
    }
}

/** What the pen holds on to when it drags the frame around the selection. */
enum class Grip { INSIDE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** The frame around selected ink. [ink] is the exact outline; [frame] is larger, so that it can be grabbed. */
class SelectionFrame(val ink: Area, padding: Float, minSide: Float) {
    val frame: Area = run {
        val growX = maxOf(padding, (minSide - ink.width) / 2)
        val growY = maxOf(padding, (minSide - ink.height) / 2)
        Area(ink.left - growX, ink.top - growY, ink.right + growX, ink.bottom + growY)
    }

    fun gripAt(x: Float, y: Float, reach: Float): Grip? {
        val corner = CORNERS.minBy { distance(it, x, y) }
        return when {
            distance(corner, x, y) <= reach -> corner
            x in frame.left..frame.right && y in frame.top..frame.bottom -> Grip.INSIDE
            else -> null
        }
    }

    /**
     * What dragging [grip] by ([dx], [dy]) does. Ink never leaves the [page], unless it already was
     * outside, and is never made smaller than [minScale].
     */
    fun drag(grip: Grip, dx: Float, dy: Float, page: PageSize, minScale: Float): Move =
        if (grip == Grip.INSIDE) moveWithin(ink, dx, dy, page) else resize(grip, dx, dy, page, minScale)

    private fun resize(grip: Grip, dx: Float, dy: Float, page: PageSize, minScale: Float): Move {
        // The opposite corner stays where it is.
        val anchorX = if (grip.isLeft) frame.right else frame.left
        val anchorY = if (grip.isTop) frame.bottom else frame.top
        val diagonalX = cornerX(grip) - anchorX
        val diagonalY = cornerY(grip) - anchorY
        val length = hypot(diagonalX, diagonalY)
        val wanted = 1 + (dx * diagonalX + dy * diagonalY) / (length * length)
        val largest = minOf(
            largestScale(anchorX, if (grip.isLeft) ink.left else ink.right, page.width),
            largestScale(anchorY, if (grip.isTop) ink.top else ink.bottom, page.height),
        )
        val scale = wanted.coerceIn(minOf(minScale, 1f), maxOf(largest, 1f))
        return Move(scale, anchorX * (1 - scale), anchorY * (1 - scale))
    }

    /** How far [edge] can move away from [anchor] before it reaches the end of the page. */
    private fun largestScale(anchor: Float, edge: Float, pageEnd: Float): Float {
        val room = if (edge > anchor) pageEnd - anchor else anchor
        return room / kotlin.math.abs(edge - anchor)
    }

    private fun cornerX(corner: Grip) = if (corner.isLeft) frame.left else frame.right
    private fun cornerY(corner: Grip) = if (corner.isTop) frame.top else frame.bottom
    private fun distance(corner: Grip, x: Float, y: Float) = hypot(cornerX(corner) - x, cornerY(corner) - y)

    private val Grip.isLeft get() = this == Grip.TOP_LEFT || this == Grip.BOTTOM_LEFT
    private val Grip.isTop get() = this == Grip.TOP_LEFT || this == Grip.TOP_RIGHT

    companion object {
        val CORNERS = Grip.entries - Grip.INSIDE
    }
}

/** Moves [area] by up to ([dx], [dy]), but not over the edge of the [page]. */
fun moveWithin(area: Area, dx: Float, dy: Float, page: PageSize) = Move(
    dx = dx.coerceIn(minOf(0f, -area.left), maxOf(0f, page.width - area.right)),
    dy = dy.coerceIn(minOf(0f, -area.top), maxOf(0f, page.height - area.bottom)),
)

/** The loop drawn with the lasso. It need not be closed: the end is joined to the start. */
class Loop {
    private val xs = ArrayList<Float>()
    private val ys = ArrayList<Float>()
    var bounds = Area(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        private set

    val size get() = xs.size
    fun x(i: Int) = xs[i]
    fun y(i: Int) = ys[i]

    /** Points closer than [detail] to the previous one add nothing and are left out. */
    fun add(x: Float, y: Float, detail: Float) {
        if (xs.isNotEmpty() && hypot(x - xs.last(), y - ys.last()) < detail) return
        xs += x
        ys += y
        bounds = Area(minOf(bounds.left, x), minOf(bounds.top, y), maxOf(bounds.right, x), maxOf(bounds.bottom, y))
    }

    fun contains(x: Float, y: Float): Boolean {
        if (x < bounds.left || x > bounds.right || y < bounds.top || y > bounds.bottom) return false
        var inside = false
        var j = xs.lastIndex
        for (i in xs.indices) {
            if ((ys[i] > y) != (ys[j] > y) && x < (xs[j] - xs[i]) * (y - ys[i]) / (ys[j] - ys[i]) + xs[i]) inside = !inside
            j = i
        }
        return inside
    }
}
