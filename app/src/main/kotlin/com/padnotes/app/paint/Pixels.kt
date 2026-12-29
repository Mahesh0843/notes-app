package com.padnotes.app.paint

import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Works on whole images as ARGB pixels, row by row. Nothing here needs Android. */
class Pixels(val width: Int, val height: Int, val argb: IntArray = IntArray(width * height)) {
    inline fun map(crossinline change: (index: Int, color: Int) -> Int): Pixels {
        val out = IntArray(argb.size)
        rows(height) { y -> for (i in y * width until (y + 1) * width) out[i] = change(i, argb[i]) }
        return Pixels(width, height, out)
    }

    /**
     * The area around a point with nearly the same colour. It grows by [spread] pixels afterwards, to reach
     * below the soft edge of the lines around it.
     */
    fun area(x: Int, y: Int, tolerance: Int, spread: Int): BooleanArray {
        val inside = BooleanArray(argb.size)
        val wanted = argb[y * width + x]
        fun fits(i: Int) = !inside[i] && difference(argb[i], wanted) <= tolerance
        val open = IntStack()
        open.push(y * width + x)
        while (!open.isEmpty) {
            val at = open.pop()
            if (!fits(at)) continue
            val start = at / width * width
            var left = at
            while (left > start && fits(left - 1)) left--
            var right = at
            while (right < start + width - 1 && fits(right + 1)) right++
            for (i in left..right) inside[i] = true
            for (row in intArrayOf(-width, width)) {
                var open1 = false
                for (i in left + row..right + row) {
                    val fits = i in argb.indices && fits(i)
                    if (fits && !open1) open.push(i)
                    open1 = fits
                }
            }
        }
        var grown = inside
        repeat(spread) {
            val from = grown
            val to = from.copyOf()
            rows(height) { row ->
                for (i in row * width until (row + 1) * width) {
                    if (from[i]) continue
                    val column = i - row * width
                    to[i] = (column > 0 && from[i - 1]) || (column < width - 1 && from[i + 1]) ||
                        (row > 0 && from[i - width]) || (row < height - 1 && from[i + width])
                }
            }
            grown = to
        }
        return grown
    }

    /** Three passes of a plain average come close to a soft lens blur. */
    fun blurred(radius: Int): Pixels {
        var image = this
        repeat(3) { image = image.averaged(radius, across = true).averaged(radius, across = false) }
        return image
    }

    private fun averaged(radius: Int, across: Boolean): Pixels {
        val out = IntArray(argb.size)
        val lines = if (across) height else width
        val length = if (across) width else height
        val step = if (across) 1 else width
        rows(lines) { line ->
            val start = if (across) line * width else line
            var a = 0L; var r = 0L; var g = 0L; var b = 0L
            fun add(i: Int, sign: Int) {
                if (i !in 0 until length) return
                val c = argb[start + i * step]
                val alpha = c ushr 24
                // Weighted by opacity, or the hidden colour of clear pixels would bleed in.
                a += sign * alpha
                r += sign * (c shr 16 and 255) * alpha
                g += sign * (c shr 8 and 255) * alpha
                b += sign * (c and 255) * alpha
            }
            for (i in 0 until radius) add(i, 1)
            for (i in 0 until length) {
                add(i + radius, 1)
                if (a > 0) {
                    val alpha = (a / (2 * radius + 1)).toInt()
                    out[start + i * step] = argb(alpha, (r / a).toInt(), (g / a).toInt(), (b / a).toInt())
                }
                add(i - radius, -1)
            }
        }
        return Pixels(width, height, out)
    }

    /** Dark lines on a clear background, from the edges in a photo. */
    fun lineArt(): Pixels {
        // Clear parts count as white.
        val gray = map { _, c ->
            val light = (luminance(c) * (c ushr 24) + 255 * (255 - (c ushr 24))) / 255
            argb(255, light, light, light)
        }.blurred(1)
        val soft = gray.blurred(7)
        // Where a point is darker than its surroundings there is a line.
        return map { i, _ ->
            val ratio = (gray.argb[i] and 255).toFloat() / maxOf(1, soft.argb[i] and 255)
            argb((((0.95f - ratio) * 8f).coerceIn(0f, 1f) * 255).toInt(), 28, 27, 26)
        }
    }

    companion object {
        inline fun rows(count: Int, crossinline action: (Int) -> Unit) =
            IntStream.range(0, count).parallel().forEach { action(it) }

        fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

        fun luminance(c: Int) = ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 151 + (c and 255) * 28) shr 8

        fun difference(a: Int, b: Int): Int {
            // Two clear pixels are the same, whatever their hidden colour.
            if (a ushr 24 == 0 && b ushr 24 == 0) return 0
            return maxOf(
                abs((a ushr 24) - (b ushr 24)), abs((a shr 16 and 255) - (b shr 16 and 255)),
                maxOf(abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255))),
            )
        }
    }
}

internal class IntStack {
    private var items = IntArray(1_024)
    private var size = 0
    val isEmpty get() = size == 0
    fun push(value: Int) {
        if (size == items.size) items = items.copyOf(size * 2)
        items[size++] = value
    }
    fun pop() = items[--size]
}

/** For each of four pictures, from its darkest to its brightest colour. */
private val POP_COLORS = listOf(
    intArrayOf(0xFF2B0A5E.toInt(), 0xFFFF2E88.toInt(), 0xFFFFB000.toInt(), 0xFFFFF04D.toInt()),
    intArrayOf(0xFF06283D.toInt(), 0xFF0081FF.toInt(), 0xFFFF6B35.toInt(), 0xFF7DF9E9.toInt()),
    intArrayOf(0xFF3D0C11.toInt(), 0xFF00A86B.toInt(), 0xFFB6F500.toInt(), 0xFFFF9BD2.toInt()),
    intArrayOf(0xFF12122B.toInt(), 0xFF8B45FF.toInt(), 0xFF00E0C6.toInt(), 0xFFFF7A5C.toInt()),
)
private val HEAT_COLORS =
    intArrayOf(0xFF0B0540.toInt(), 0xFF5A0FC8.toInt(), 0xFFE0218A.toInt(), 0xFFFF6A00.toInt(), 0xFFFFD400.toInt(), 0xFFFFFDE0.toInt())

/** One-tap changes to a whole layer. */
enum class Effect(val apply: (Pixels) -> Pixels) {
    BLUR({ it.blurred(8) }),
    GLOW({ image ->
        val halo = image.blurred(18)
        image.map { i, c ->
            val h = halo.argb[i]
            val under = h ushr 24
            val over = c ushr 24
            val alpha = maxOf(over, minOf(255, under * 2))
            fun channel(shift: Int): Int {
                val light = (h shr shift and 255) * under / 255
                val base = (c shr shift and 255)
                // Clear parts take the colour of the halo, painted parts get brighter.
                return ((h shr shift and 255) * (255 - over) + (255 - (255 - base) * (255 - light) / 255) * over) / 255
            }
            Pixels.argb(alpha, channel(16), channel(8), channel(0))
        }
    }),
    GRAY({ image -> image.map { _, c -> Pixels.luminance(c).let { Pixels.argb(c ushr 24, it, it, it) } } }),
    INVERT({ image -> image.map { _, c -> (c and -0x1000000) or (c.inv() and 0xFFFFFF) } }),

    /** Red becomes green, green becomes blue, blue becomes red. */
    COLOR_SHIFT({ image ->
        image.map { _, c -> Pixels.argb(c ushr 24, c and 255, c shr 16 and 255, c shr 8 and 255) }
    }),
    PIXELATE({ image ->
        val cell = 24
        val soft = image.blurred(cell / 3)
        image.map { i, _ ->
            val x = minOf(i % image.width / cell * cell + cell / 2, image.width - 1)
            val y = minOf(i / image.width / cell * cell + cell / 2, image.height - 1)
            soft.argb[y * image.width + x]
        }
    }),
    GLITCH({ image ->
        val random = kotlin.random.Random(image.argb.size)
        val shifts = IntArray(image.height / 24 + 1) { if (random.nextInt(4) == 0) random.nextInt(-90, 91) else 0 }
        image.map { i, _ ->
            val y = i / image.width
            val x = i % image.width + shifts[y / 24]
            fun at(dx: Int) = (x + dx).let { if (it in 0 until image.width) image.argb[y * image.width + it] else 0 }
            val red = at(-10)
            val green = at(0)
            val blue = at(10)
            Pixels.argb(
                maxOf(red ushr 24, green ushr 24, blue ushr 24),
                (red shr 16 and 255) * (red ushr 24) / 255,
                (green shr 8 and 255) * (green ushr 24) / 255,
                (blue and 255) * (blue ushr 24) / 255,
            )
        }
    }),

    /** Printed dots, larger where the picture is darker. */
    COMIC({ image ->
        val cell = 14
        val soft = image.blurred(3)
        image.map { i, c ->
            val x = i % image.width
            val y = i / image.width
            val middleX = minOf(x / cell * cell + cell / 2, image.width - 1)
            val middleY = minOf(y / cell * cell + cell / 2, image.height - 1)
            val dot = soft.argb[middleY * image.width + middleX]
            val radius = cell * 0.75f * (1 - Pixels.luminance(dot) / 255f)
            val inDot = hypot((x - middleX).toFloat(), (y - middleY).toFloat()) < radius
            fun strong(v: Int) = (v / 64 * 85).coerceAtMost(255)
            val r = strong(soft.argb[i] shr 16 and 255)
            val g = strong(soft.argb[i] shr 8 and 255)
            val b = strong(soft.argb[i] and 255)
            if (inDot) Pixels.argb(c ushr 24, r / 2, g / 2, b / 2) else Pixels.argb(c ushr 24, r, g, b)
        }
    }),
    LINE_ART({ it.lineArt() }),

    /** Four small copies, each in its own loud colours. */
    POP_ART({ image ->
        val halfWidth = image.width / 2
        val halfHeight = image.height / 2
        image.map { i, _ ->
            val x = i % image.width
            val y = i / image.width
            val c = image.argb[minOf(y % halfHeight * 2, image.height - 1) * image.width + minOf(x % halfWidth * 2, image.width - 1)]
            val alpha = c ushr 24
            val light = (Pixels.luminance(c) * alpha + 255 * (255 - alpha)) / 255
            POP_COLORS[y / halfHeight.coerceAtLeast(1) % 2 * 2 + x / halfWidth.coerceAtLeast(1) % 2][minOf(3, light / 64)]
        }
    }),

    /** Dark is cold and blue, bright is hot and yellow, as in a heat camera. */
    HEAT({ image ->
        image.map { _, c ->
            val at = Pixels.luminance(c) / 255f * (HEAT_COLORS.size - 1)
            val from = HEAT_COLORS[at.toInt()]
            val to = HEAT_COLORS[minOf(at.toInt() + 1, HEAT_COLORS.size - 1)]
            val t = at - at.toInt()
            fun channel(shift: Int) = ((from shr shift and 255) * (1 - t) + (to shr shift and 255) * t).toInt()
            Pixels.argb(c ushr 24, channel(16), channel(8), channel(0))
        }
    }),

    /** Stirred around the middle. */
    SWIRL({ image ->
        val middleX = image.width / 2f
        val middleY = image.height / 2f
        val reach = minOf(middleX, middleY)
        image.map { i, c ->
            val dx = i % image.width - middleX
            val dy = i / image.width - middleY
            val near = 1 - hypot(dx, dy) / reach
            if (near <= 0) return@map c
            val turn = near * near * 5
            val x = (middleX + dx * cos(turn) - dy * sin(turn)).toInt().coerceIn(0, image.width - 1)
            val y = (middleY + dx * sin(turn) + dy * cos(turn)).toInt().coerceIn(0, image.height - 1)
            image.argb[y * image.width + x]
        }
    }),
    FLIP({ image -> image.map { i, _ -> image.argb[i / image.width * image.width + image.width - 1 - i % image.width] } }),
}
