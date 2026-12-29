package com.padnotes.app.paint

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** What can be drawn around a finished drawing. [reach] is how far it goes, in pixels of the painting. */
enum class CrazyOutline(val reach: Int) {
    /** Black, white and the chosen colour, like the edge of a sticker. */
    STICKER(58),

    /** Bands in all colours, one around the other. */
    RAINBOW(112),

    /** A shining tube that changes its colour on the way around. */
    NEON(90),

    /** Flames that shoot out to all sides, as when a hero powers up. */
    POWER(170),

    /** Printed dots that get smaller further out, in the chosen colour. */
    DOTS(130),
}

/** Only the outline, on a clear background. This image has to be clear where nothing was painted. */
fun Pixels.around(outline: CrazyOutline, color: Int): Pixels {
    val outside = outside()
    val distances = distances(outside)
    var left = width; var right = 0; var top = height; var bottom = 0
    for (i in outside.indices) if (!outside[i]) {
        left = minOf(left, i % width); right = maxOf(right, i % width)
        top = minOf(top, i / width); bottom = maxOf(bottom, i / width)
    }
    if (left > right) return Pixels(width, height) // Nothing was painted.
    val middleX = (left + right) / 2f
    val middleY = (top + bottom) / 2f
    val flames = Random(3).let { random -> FloatArray(FLAMES) { 0.45f + 0.55f * random.nextFloat() } }
    return map { i, _ ->
        val d = distances[i]
        // Also just below the soft edge of the paint, or the paper would shine through there.
        val nearEdge = !outside[i] && isNextTo(outside, i)
        if (d > outline.reach || (!outside[i] && !nearEdge)) return@map 0
        val x = i % width
        val y = i / width
        val angle = atan2(y - middleY, x - middleX)
        when (outline) {
            CrazyOutline.STICKER -> when {
                d < 11 -> INK
                d < 40 -> mix(INK, WHITE, d - 11)
                d < 54 -> mix(WHITE, color, d - 40)
                else -> fade(color, 54 - d + 1)
            }
            CrazyOutline.RAINBOW -> fade(hue(floor(d / 16) * 50), outline.reach - d)
            CrazyOutline.NEON -> {
                val off = kotlin.math.abs(d - 26)
                val glow = exp(-off * off / 700f) * 0.75f * ((outline.reach - d) / 20).coerceIn(0f, 1f)
                val tube = (8 - off).coerceIn(0f, 1f)
                val shine = (1 - off / 6).coerceIn(0f, 1f)
                val own = hue(angle / (2 * PI.toFloat()) * 720 + 720)
                val alpha = maxOf(glow, tube)
                Pixels.argb((alpha * 255).toInt(), light(own shr 16, shine), light(own shr 8, shine), light(own, shine))
            }
            CrazyOutline.POWER -> {
                val at = (angle / (2 * PI.toFloat()) + 0.5f) * FLAMES + sin(d * 0.06f) * 0.25f
                val flame = Math.floorMod(floor(at).toInt(), FLAMES)
                val slope = 1 - kotlin.math.abs((at - floor(at)) * 2 - 1)
                val end = 30 + (outline.reach - 30) * flames[flame] * slope
                val hot = d / end
                val own = when {
                    hot < 0.35f -> 0xFFFFFBD0.toInt()
                    hot < 0.6f -> 0xFFFFD21F.toInt()
                    hot < 0.82f -> 0xFFFF7A00.toInt()
                    else -> 0xFFE5203A.toInt()
                }
                fade(own, end - d)
            }
            CrazyOutline.DOTS -> {
                val row = floor(y / DOT + 0.5f)
                val shift = if (row.toInt() % 2 == 0) 0f else 0.5f
                val dotX = (floor(x / DOT - shift + 0.5f) + shift) * DOT
                val radius = DOT * 0.68f * (1 - d / outline.reach)
                fade(color, radius - hypot(x - dotX, y - row * DOT))
            }
        }
    }
}

private const val FLAMES = 34
private const val DOT = 20f
private const val INK = 0xFF1C1B1A.toInt()
private const val WHITE = -1

/** Where nothing was painted, as far as it can be reached from the edge of the sheet. A face is not outside. */
private fun Pixels.outside(): BooleanArray {
    val found = BooleanArray(argb.size)
    val open = IntStack()
    fun visit(i: Int) {
        if (found[i] || argb[i] ushr 24 >= 128) return
        found[i] = true
        open.push(i)
    }
    for (x in 0 until width) { visit(x); visit((height - 1) * width + x) }
    for (y in 0 until height) { visit(y * width); visit(y * width + width - 1) }
    while (!open.isEmpty) {
        val i = open.pop()
        val x = i % width
        if (x > 0) visit(i - 1)
        if (x < width - 1) visit(i + 1)
        if (i >= width) visit(i - width)
        if (i < argb.size - width) visit(i + width)
    }
    return found
}

/** How far each point is from what was painted. Two passes, each step across costing 1 and each diagonal 1.4. */
private fun Pixels.distances(outside: BooleanArray): FloatArray {
    val d = FloatArray(argb.size) { if (outside[it]) Float.MAX_VALUE else 0f }
    fun pass(rows: IntProgression, columns: IntProgression, back: Int) {
        for (y in rows) for (x in columns) {
            val i = y * width + x
            if (d[i] == 0f) continue
            var best = d[i]
            if (x + back in 0 until width) best = minOf(best, d[i + back] + 1)
            if (y + back in 0 until height) {
                val row = i + back * width
                best = minOf(best, d[row] + 1)
                if (x > 0) best = minOf(best, d[row - 1] + DIAGONAL)
                if (x < width - 1) best = minOf(best, d[row + 1] + DIAGONAL)
            }
            d[i] = best
        }
    }
    pass(0 until height, 0 until width, back = -1)
    pass(height - 1 downTo 0, width - 1 downTo 0, back = 1)
    return d
}

private const val DIAGONAL = 1.4142f

private fun Pixels.isNextTo(outside: BooleanArray, i: Int): Boolean {
    val x = i % width
    return (x > 1 && outside[i - 2]) || (x < width - 2 && outside[i + 2]) ||
        (i >= 2 * width && outside[i - 2 * width]) || (i < outside.size - 2 * width && outside[i + 2 * width])
}

private fun fade(color: Int, inside: Float) = (color and 0xFFFFFF) or ((inside.coerceIn(0f, 1f) * 255).toInt() shl 24)

private fun mix(from: Int, to: Int, share: Float): Int {
    val t = share.coerceIn(0f, 1f)
    fun channel(shift: Int) = ((from shr shift and 255) * (1 - t) + (to shr shift and 255) * t).toInt()
    return Pixels.argb(255, channel(16), channel(8), channel(0))
}

private fun light(channel: Int, shine: Float) = (channel and 255).let { it + ((255 - it) * shine).toInt() }

/** A strong, bright colour from its place on the colour wheel, in degrees. */
private fun hue(degrees: Float): Int {
    val at = degrees.mod(360f) / 60
    fun channel(offset: Float) = ((kotlin.math.abs((at + offset).mod(6f) - 3) - 1).coerceIn(0f, 1f) * 255).toInt()
    return Pixels.argb(255, channel(0f), channel(4f), channel(2f))
}
