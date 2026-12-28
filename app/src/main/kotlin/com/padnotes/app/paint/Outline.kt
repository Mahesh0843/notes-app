package com.padnotes.app.paint

import kotlin.math.abs
import kotlin.math.hypot

/**
 * How much of a photo its outline shows. [key] is stored, so it must not change. Lengths are in pixels of an
 * image of [OUTLINE_WIDTH].
 */
enum class OutlineDetail(
    val key: String,
    /** Texture smaller than [radius] and weaker than [smoothing] disappears. */
    val radius: Int,
    val smoothing: Float,
    val blur: Int,
    /** How strong an edge must be. */
    val threshold: Float,
    /** Shorter lines are left out. */
    val shortest: Int,
    /** Lines closer together than twice this become one. */
    val join: Int,
) {
    SIMPLE("simple", 7, 0.015f, 2, 0.55f, 60, 2),
    NORMAL("normal", 5, 0.010f, 1, 0.55f, 40, 2),
    FINE("fine", 3, 0.004f, 1, 0.42f, 24, 1),
}

/** Photos are outlined at half the size of a painting: larger would only add texture. */
const val OUTLINE_WIDTH = PAINTING_WIDTH / 2
const val OUTLINE_HEIGHT = PAINTING_HEIGHT / 2

/**
 * Thin lines of one [color] along everything that stands out in a photo, on a clear background. They are made
 * for drawing over: even in width, without the specks and dark areas that [Pixels.lineArt] keeps.
 */
fun Pixels.outline(detail: OutlineDetail, color: Int): Pixels {
    val out = Pixels(width, height)
    val part = visiblePart() ?: return out
    val lines = part.drawnLines() ?: part.edges(detail)
    val soft = thinned(lines, part.width, part.height).withoutShort(part.width, detail.shortest).widened(part.width, part.height)
    for (y in 0 until part.height) for (x in 0 until part.width) {
        val alpha = soft[y * part.width + x]
        if (alpha > 0) out.argb[(y + part.top) * width + x + part.left] = (alpha shl 24) or (color and 0xFFFFFF)
    }
    return out
}

/** Three channels from 0 to 1, for a part of an image. */
private class Photo(val width: Int, val height: Int, val left: Int, val top: Int, val channels: List<FloatArray>)

/** Without the clear margins, whose border would otherwise become a frame. Clear parts of a cut-out count as white. */
private fun Pixels.visiblePart(): Photo? {
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    var opaque = 0
    for (y in 0 until height) for (x in 0 until width) {
        if (argb[y * width + x] ushr 24 < 250) continue
        opaque++
        left = minOf(left, x); right = maxOf(right, x)
        top = minOf(top, y); bottom = maxOf(bottom, y)
    }
    if (right - left < 8 || bottom - top < 8) return null
    if (opaque < (right - left + 1L) * (bottom - top + 1L) * 98 / 100) {
        left = 0; top = 0; right = width - 1; bottom = height - 1
    }
    val w = right - left + 1
    val h = bottom - top + 1
    val channels = listOf(16, 8, 0).map { shift ->
        FloatArray(w * h) { i ->
            val c = argb[(i / w + top) * width + i % w + left]
            val alpha = c ushr 24
            ((c shr shift and 255) * alpha + 255 * (255 - alpha)) / (255f * 255f)
        }
    }
    return Photo(w, h, left, top, channels)
}

/**
 * The lines of a picture that is already a drawing on light paper, or null if it is something else. Looking for
 * edges would find both sides of every line.
 */
private fun Photo.drawnLines(): BooleanArray? {
    val dark = BooleanArray(width * height)
    var paper = 0
    var ink = 0
    for (i in dark.indices) {
        val darkest = minOf(channels[0][i], channels[1][i], channels[2][i])
        if (darkest > 0.85f) paper++
        if (darkest < 0.6f) { dark[i] = true; ink++ }
    }
    if (paper < dark.size * 0.7 || ink == 0) return null
    // Lines are thin. What is still there after taking away the rim is an area, as in a photo on white.
    var rest = dark
    repeat(6) { rest = rest.grown(width, height, inside = false) }
    return dark.takeIf { rest.count { it } < ink * 0.05 }
}

/** The places where colour changes most, one pixel wide. */
private fun Photo.edges(detail: OutlineDetail): BooleanArray {
    val strength = FloatArray(width * height)
    val acrossX = FloatArray(strength.size)
    val acrossY = FloatArray(strength.size)
    for (channel in withFullContrast()) {
        var smooth = channel
        repeat(2) { smooth = flattened(smooth, width, height, detail.radius, detail.smoothing) }
        repeat(3) { smooth = averaged(smooth, width, height, detail.blur) }
        Pixels.rows(height) { y ->
            val up = maxOf(y - 1, 0) * width
            val here = y * width
            val down = minOf(y + 1, height - 1) * width
            for (x in 0 until width) {
                val l = maxOf(x - 1, 0)
                val r = minOf(x + 1, width - 1)
                val dx = smooth[up + r] - smooth[up + l] + 2 * (smooth[here + r] - smooth[here + l]) + smooth[down + r] - smooth[down + l]
                val dy = smooth[down + l] - smooth[up + l] + 2 * (smooth[down + x] - smooth[up + x]) + smooth[down + r] - smooth[up + r]
                val size = hypot(dx, dy)
                // The channel with the clearest edge decides, so that colours of equal brightness are told apart.
                if (size > strength[here + x]) {
                    strength[here + x] = size
                    acrossX[here + x] = dx / size
                    acrossY[here + x] = dy / size
                }
            }
        }
    }
    // A pale or dark photo has weaker edges, but they matter as much.
    val strongest = strength.copyOf().also { it.sort() }[(strength.size * 0.98).toInt()]
    val enough = detail.threshold * (strongest / 1.2f).coerceIn(0.35f, 1f)
    fun at(x: Float, y: Float): Float {
        val x0 = x.toInt()
        val y0 = y.toInt()
        val fx = x - x0
        val fy = y - y0
        val i = y0 * width + x0
        return (strength[i] * (1 - fx) + strength[i + 1] * fx) * (1 - fy) + (strength[i + width] * (1 - fx) + strength[i + width + 1] * fx) * fy
    }
    val weak = BooleanArray(strength.size)
    val strong = BooleanArray(strength.size)
    Pixels.rows(height - 4) { row ->
        val y = row + 2
        for (x in 2 until width - 2) {
            val i = y * width + x
            val s = strength[i]
            if (s <= enough * 0.4f) continue
            // Only the top of the slope is a line, not everything beside it.
            if (s < at(x + acrossX[i], y + acrossY[i]) || s <= at(x - acrossX[i], y - acrossY[i])) continue
            weak[i] = true
            strong[i] = s > enough
        }
    }
    // Weak edges only count where they continue a strong one.
    var lines = weak.pieces(width, atLeast = detail.shortest / 2) { strong[it] }
    repeat(detail.join) { lines = lines.grown(width, height, inside = true) }
    return lines
}

/** A pale photo becomes stronger, up to a limit, as noise becomes stronger too. */
private fun Photo.withFullContrast(): List<FloatArray> {
    val counts = IntArray(256)
    for (channel in channels) for (value in channel) counts[(value * 255).toInt().coerceIn(0, 255)]++
    val few = channels.size * width * height / 100
    fun firstBeyond(order: IntProgression): Int {
        var sum = 0
        return order.first { sum += counts[it]; sum > few }
    }
    val low = firstBeyond(0..255) / 255f
    val high = firstBeyond(255 downTo 0) / 255f
    val gain = (1 / (high - low).coerceAtLeast(0.01f)).coerceIn(1f, MOST_GAIN)
    return if (gain == 1f) channels else channels.map { from -> FloatArray(from.size) { ((from[it] - low) * gain).coerceIn(0f, 1f) } }
}

private const val MOST_GAIN = 2.5f

/** Smooths [image] but keeps its edges (a guided filter). */
private fun flattened(image: FloatArray, w: Int, h: Int, radius: Int, smoothing: Float): FloatArray {
    val mean = averaged(image, w, h, radius)
    val variance = averaged(FloatArray(image.size) { image[it] * image[it] }, w, h, radius)
    for (i in image.indices) variance[i] = (variance[i] - mean[i] * mean[i]).coerceAtLeast(0f)
    val keep = FloatArray(image.size) { variance[it] / (variance[it] + smoothing) }
    val rest = averaged(FloatArray(image.size) { (1 - keep[it]) * mean[it] }, w, h, radius)
    val kept = averaged(keep, w, h, radius)
    return FloatArray(image.size) { kept[it] * image[it] + rest[it] }
}

/** The average of a square around each point. The border is repeated outwards. */
private fun averaged(image: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
    val across = FloatArray(image.size)
    Pixels.rows(h) { y -> averageLine(image, across, y * w, 1, w, radius) }
    val out = FloatArray(image.size)
    Pixels.rows(w) { x -> averageLine(across, out, x, w, h, radius) }
    return out
}

private fun averageLine(from: FloatArray, to: FloatArray, start: Int, step: Int, length: Int, radius: Int) {
    var sum = 0.0
    for (i in -radius..radius) sum += from[start + i.coerceIn(0, length - 1) * step]
    val count = 2 * radius + 1
    for (i in 0 until length) {
        to[start + i * step] = (sum / count).toFloat()
        sum += from[start + minOf(i + radius + 1, length - 1) * step] - from[start + maxOf(i - radius, 0) * step]
    }
}

/** One pixel more on every side, or one less if not [inside]. */
private fun BooleanArray.grown(w: Int, h: Int, inside: Boolean): BooleanArray {
    val out = copyOf()
    Pixels.rows(h) { y ->
        for (x in 0 until w) {
            if (this[y * w + x] == inside) continue
            search@ for (ny in maxOf(y - 1, 0)..minOf(y + 1, h - 1)) for (nx in maxOf(x - 1, 0)..minOf(x + 1, w - 1)) {
                if (this[ny * w + nx] == inside) {
                    out[y * w + x] = inside
                    break@search
                }
            }
        }
    }
    return out
}

private fun BooleanArray.withoutShort(w: Int, shortest: Int) = pieces(w, shortest) { true }

/** The connected pieces with [atLeast] so many pixels, of which [wanted] accepts one or more. */
private inline fun BooleanArray.pieces(w: Int, atLeast: Int, wanted: (Int) -> Boolean): BooleanArray {
    val out = BooleanArray(size)
    val seen = BooleanArray(size)
    val open = IntStack()
    val piece = ArrayList<Int>()
    for (first in indices) {
        if (!this[first] || seen[first]) continue
        piece.clear()
        var accepted = false
        seen[first] = true
        open.push(first)
        while (!open.isEmpty) {
            val at = open.pop()
            piece += at
            accepted = accepted || wanted(at)
            for (dy in -1..1) for (dx in -1..1) {
                val next = at + dy * w + dx
                if (next !in indices || abs(next % w - at % w) > 1 || !this[next] || seen[next]) continue
                seen[next] = true
                open.push(next)
            }
        }
        if (accepted && piece.size >= atLeast) for (i in piece) out[i] = true
    }
    return out
}

/** The middle of every line, one pixel wide, by taking away its rim for as long as it stays connected (Zhang and Suen). */
private fun thinned(lines: BooleanArray, w: Int, h: Int): BooleanArray {
    val now = lines.copyOf()
    var left = now.indices.filter { now[it] }
    // Starting above and then clockwise.
    val around = intArrayOf(-w, -w + 1, 1, w + 1, w, w - 1, -1, -w - 1)
    while (true) {
        var changed = false
        for (pass in 0..1) {
            val gone = left.filter { i ->
                val x = i % w
                val y = i / w
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) return@filter false
                var count = 0
                var starts = 0
                for (k in 0..7) {
                    if (now[i + around[k]]) count++ else if (now[i + around[(k + 1) % 8]]) starts++
                }
                if (count !in 2..6 || starts != 1) return@filter false
                val up = now[i - w]
                val right = now[i + 1]
                val down = now[i + w]
                val before = now[i - 1]
                if (pass == 0) !(up && right && down) && !(right && down && before) else !(up && right && before) && !(up && down && before)
            }
            for (i in gone) now[i] = false
            if (gone.isNotEmpty()) {
                changed = true
                left = left.filter { now[it] }
            }
        }
        if (!changed) return now
    }
}

/** Opacity from 0 to 255 of lines about three pixels wide with soft edges. */
private fun BooleanArray.widened(w: Int, h: Int): IntArray {
    val out = IntArray(size)
    Pixels.rows(h) { y ->
        for (x in 0 until w) {
            var nearest = Float.MAX_VALUE
            for (ny in maxOf(y - 2, 0)..minOf(y + 2, h - 1)) for (nx in maxOf(x - 2, 0)..minOf(x + 2, w - 1)) {
                if (this[ny * w + nx]) nearest = minOf(nearest, hypot((nx - x).toFloat(), (ny - y).toFloat()))
            }
            out[y * w + x] = ((2f - nearest).coerceIn(0f, 1f) * 255).toInt()
        }
    }
    return out
}
