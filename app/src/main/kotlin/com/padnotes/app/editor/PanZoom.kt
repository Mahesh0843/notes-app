package com.padnotes.app.editor

import kotlin.math.hypot

/**
 * Turns finger positions into a moved and zoomed [Viewport]. Nothing moves until the fingers have
 * travelled [slop] pixels, so a resting palm does not shift the page.
 */
class PanZoom(private val slop: Float) {
    private var centerX = 0f
    private var centerY = 0f
    private var spread = 0f
    var passedSlop = false
        private set

    fun start() {
        passedSlop = false
    }

    /** Call whenever a finger is added or removed, so that the page does not jump. */
    fun rebase(xs: FloatArray, ys: FloatArray, count: Int) {
        centerX = mean(xs, count)
        centerY = mean(ys, count)
        spread = spread(xs, ys, count)
    }

    fun move(viewport: Viewport, limits: ViewportLimits, xs: FloatArray, ys: FloatArray, count: Int): Viewport {
        val newX = mean(xs, count)
        val newY = mean(ys, count)
        val newSpread = spread(xs, ys, count)
        if (!passedSlop) {
            val travelled = maxOf(hypot(newX - centerX, newY - centerY), kotlin.math.abs(newSpread - spread))
            if (travelled < slop) return viewport
            passedSlop = true
            rebase(xs, ys, count)
            return viewport
        }
        var next = limits.pan(viewport, newX - centerX, newY - centerY)
        if (count > 1 && spread > 0f) next = limits.zoom(next, newSpread / spread, newX, newY)
        rebase(xs, ys, count)
        return next
    }

    private fun mean(values: FloatArray, count: Int): Float {
        var sum = 0f
        for (i in 0 until count) sum += values[i]
        return sum / count
    }

    private fun spread(xs: FloatArray, ys: FloatArray, count: Int): Float {
        val x = mean(xs, count)
        val y = mean(ys, count)
        var sum = 0f
        for (i in 0 until count) sum += hypot(xs[i] - x, ys[i] - y)
        return sum / count
    }
}
