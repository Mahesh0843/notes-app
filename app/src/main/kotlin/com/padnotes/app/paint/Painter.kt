package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** Everything chosen for a stroke. It stays the same until the stroke is finished. */
data class StrokeStyle(
    val brush: PaintBrush,
    val color: Int,
    val size: Float,
    val opacity: Float = 1f,
    val symmetry: Symmetry = Symmetry.NONE,
    val steadiness: Float = 0f,
    val sticker: String = "⭐",
)

/** Paints strokes into a [buffer]. Several fingers can paint at once; together they are one stroke. */
class Painter(private val random: Random = Random.Default) {
    private val buffer = TileBuffer()
    private val paths = HashMap<Int, StrokePath>()
    private var style = StrokeStyle(PaintBrush.PEN, Color.BLACK, 1f)
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** How the finished stroke, or its preview, goes onto the layer. */
    private val finish = Paint()
    private var painting = false
    private var marks = 0
    private var sticker: Bitmap? = null
    private var stickerReach = REACH
    private val smudge = Smudge()

    val isPainting get() = paths.isNotEmpty()

    fun start(pointer: Int, chosen: StrokeStyle, layer: Layer, x: Float, y: Float, pressure: Float) {
        if (!painting) begin(chosen, layer)
        val brush = style.brush
        val path = StrokePath(
            style.steadiness,
            spacing = { brush.spacing * if (brush.scatter > 0) style.size else sizeAt(it) },
            emit = ::dab,
        )
        paths[pointer] = path
        path.start(x, y, pressure)
    }

    private fun begin(chosen: StrokeStyle, layer: Layer) {
        painting = true
        style = chosen
        val brush = chosen.brush
        buffer.begin(replacing = layer.tiles.takeIf { brush == PaintBrush.SMUDGE })
        smudge.reset()
        marks = -1
        sticker = if (brush == PaintBrush.STICKER) drawSticker(chosen) else null
        finish.alpha = Math.round(255 * chosen.opacity * brush.strength)
        finish.blendMode = when {
            brush == PaintBrush.ERASER -> BlendMode.DST_OUT
            layer.alphaLock -> BlendMode.SRC_ATOP
            brush.glazes -> BlendMode.MULTIPLY
            else -> BlendMode.SRC_OVER
        }
        mark.reset()
        mark.isAntiAlias = true
        mark.isFilterBitmap = true
        mark.shader = if (brush.grain == Grain.NONE) null else Textures.grain(brush.grain, chosen.color)
    }

    fun move(pointer: Int, x: Float, y: Float, pressure: Float) {
        paths[pointer]?.move(x, y, pressure)
    }

    /** Returns true when no other finger is still painting; then take the [result]. */
    fun finish(pointer: Int): Boolean {
        paths.remove(pointer)?.finish() ?: return false
        return paths.isEmpty()
    }

    fun cancel() {
        paths.clear()
        painting = false
        buffer.clear()
    }

    /** The layer with the stroke in it. Ends the stroke. */
    fun result(tiles: Tiles): Tiles {
        val new = if (buffer.isEmpty) tiles else tiles.with(buffer, finish)
        cancel()
        return new
    }

    /** Draws a layer as it will look when the stroke is finished. */
    fun drawPreview(canvas: Canvas, layer: Layer) {
        if (!painting) return layer.tiles.draw(canvas, layer.paint())
        // In a group of its own, so that erasing does not go through to the layers below.
        val group = canvas.saveLayer(0f, 0f, PAINTING_WIDTH.toFloat(), PAINTING_HEIGHT.toFloat(), layer.paint())
        layer.tiles.draw(canvas, SMOOTH, buffer)
        buffer.drawAdded(canvas, finish)
        canvas.restoreToCount(group)
    }

    private fun sizeAt(pressure: Float) =
        style.size * (style.brush.thinnest + (1 - style.brush.thinnest) * pressure.coerceIn(0f, 1f))

    private fun dab(dab: Dab) {
        val brush = style.brush
        if (brush == PaintBrush.SMUDGE) return smudge.dab(dab, style.size, style.opacity)
        val size = sizeAt(dab.pressure)
        marks++
        repeat(brush.count) {
            val away = brush.scatter * style.size * kotlin.math.sqrt(random.nextFloat())
            val direction = random.nextFloat() * 2 * Math.PI.toFloat()
            val x = dab.x + if (away > 0) away * cos(direction) else 0f
            val y = dab.y + if (away > 0) away * sin(direction) else 0f
            val own = size * brush.mark * (1 - brush.sizeJitter * random.nextFloat())
            val angle = (if (brush.follows) dab.angle else 0f) + brush.turn * (random.nextFloat() * 2 - 1)
            val flow = brush.flow * if (brush.flowByPressure) 0.25f + 0.75f * dab.pressure.coerceIn(0f, 1f) else 1f
            val color = colorOf(dab)
            for (copy in style.symmetry.copies) paintCopy(copy, x, y, own, angle, color, flow)
        }
    }

    private fun colorOf(dab: Dab): Int {
        val hsv = FloatArray(3).also { Color.colorToHSV(style.color, it) }
        when (style.brush.coloring) {
            Coloring.CHOSEN -> return style.color
            Coloring.RAINBOW -> return Color.HSVToColor(floatArrayOf((hsv[0] + dab.travelled * 0.3f) % 360, 0.85f, 1f))
            Coloring.CONFETTI -> return Color.HSVToColor(floatArrayOf(random.nextFloat() * 360, 0.6f, 1f))
            Coloring.SHADES -> {
                hsv[0] = (hsv[0] + random.nextInt(-12, 13) + 360) % 360
                hsv[1] = (hsv[1] * (0.6f + 0.4f * random.nextFloat()))
                hsv[2] = (hsv[2] + random.nextFloat() * 0.5f - 0.2f).coerceIn(0f, 1f)
                return Color.HSVToColor(hsv)
            }
            Coloring.FIRE -> return Color.HSVToColor(floatArrayOf(4 + 48 * random.nextFloat(), 0.95f, 1f))
            Coloring.COSMOS -> return Color.HSVToColor(floatArrayOf(205 + 125 * random.nextFloat(), 0.85f, 0.35f + 0.6f * random.nextFloat()))
            Coloring.CANDY -> return if ((dab.travelled / (style.size * 0.7f)).toInt() % 2 == 0) style.color else Color.WHITE
        }
    }

    private fun paintCopy(copy: Symmetry.Copy, x: Float, y: Float, size: Float, angle: Float, color: Int, flow: Float) {
        val fromX = if (copy.flipped) MIDDLE_X - x else x - MIDDLE_X
        val fromY = y - MIDDLE_Y
        val turn = Math.toRadians(copy.degrees.toDouble())
        val atX = MIDDLE_X + (fromX * cos(turn) - fromY * sin(turn)).toFloat()
        val atY = MIDDLE_Y + (fromX * sin(turn) + fromY * cos(turn)).toFloat()
        val tip = style.brush.tip
        val glows = tip == Tip.NEON && marks % GLOW_EVERY == 0
        val reach = size * (if (glows) REACH else if (tip == Tip.STICKER) stickerReach else 0.75f) + 2
        if (tip in SAME_FROM_ALL_SIDES) {
            // The same from every side, so there is no need to turn it, which is slow.
            buffer.paint(atX - reach, atY - reach, atX + reach, atY + reach) { paintMark(it, atX, atY, size, angle, color, flow) }
            return
        }
        buffer.paint(atX - reach, atY - reach, atX + reach, atY + reach) { canvas ->
            canvas.withSave {
                if (copy.degrees != 0f) rotate(copy.degrees, MIDDLE_X, MIDDLE_Y)
                if (copy.flipped) scale(-1f, 1f, MIDDLE_X, MIDDLE_Y)
                paintMark(this, x, y, size, angle, color, flow)
            }
        }
    }

    private fun paintMark(canvas: Canvas, x: Float, y: Float, size: Float, angle: Float, color: Int, flow: Float) {
        val half = size / 2
        mark.blendMode = BlendMode.SRC_OVER
        mark.style = Paint.Style.FILL
        mark.color = color
        mark.alpha = Math.round(255 * flow)
        when (style.brush.tip) {
            Tip.ROUND -> canvas.drawCircle(x, y, half, mark)
            Tip.SOFT -> canvas.drawBitmap(Textures.soft, null, RectF(x - half, y - half, x + half, y + half), mark)
            Tip.FLAT -> canvas.withSave {
                rotate(-45f, x, y)
                drawRoundRect(x - half, y - half * 0.25f, x + half, y + half * 0.25f, half * 0.2f, half * 0.2f, mark)
            }
            Tip.BRISTLES -> paintBristles(canvas, x, y, size, color)
            Tip.NEON -> {
                mark.color = lighten(color)
                canvas.drawCircle(x, y, half * 0.35f, mark)
                // Below what is there, so that the bright middle of the line is never covered by its own glow.
                mark.blendMode = BlendMode.DST_OVER
                mark.color = color
                canvas.drawCircle(x, y, half * 0.55f, mark)
                if (marks % GLOW_EVERY != 0) return
                mark.alpha = 72
                val glow = size * REACH
                canvas.drawBitmap(Textures.soft, null, RectF(x - glow, y - glow, x + glow, y + glow), mark)
            }
            Tip.PIXEL -> {
                val left = floor(x / size) * size
                val top = floor(y / size) * size
                mark.isAntiAlias = false
                canvas.drawRect(left, top, left + size, top + size, mark)
            }
            Tip.STICKER -> canvas.withSave {
                rotate(angle, x, y)
                mark.color = Color.BLACK
                val reach = size * stickerReach
                sticker?.let { drawBitmap(it, null, RectF(x - reach, y - reach, x + reach, y + reach), mark) }
            }
            Tip.BUBBLE -> {
                mark.alpha = 40
                canvas.drawCircle(x, y, half * 0.9f, mark)
                mark.alpha = 220
                mark.style = Paint.Style.STROKE
                mark.strokeWidth = size * 0.05f
                canvas.drawCircle(x, y, half * 0.9f, mark)
                mark.style = Paint.Style.FILL
                mark.color = Color.WHITE
                canvas.drawCircle(x - half * 0.35f, y - half * 0.4f, half * 0.18f, mark)
            }
            Tip.FLOWER -> {
                for (i in 0 until 6) {
                    val turn = Math.toRadians(angle + i * 60.0)
                    canvas.drawCircle(x + half * 0.55f * cos(turn).toFloat(), y + half * 0.55f * sin(turn).toFloat(), half * 0.38f, mark)
                }
                mark.color = FLOWER_MIDDLE
                canvas.drawCircle(x, y, half * 0.32f, mark)
            }
            Tip.SCREEN -> {
                // The dots stay where they are and get larger towards the middle of the stroke.
                val cell = maxOf(style.size / 7, 5f)
                var row = floor((y - half) / cell)
                while (row * cell <= y + half) {
                    var column = floor((x - half) / cell)
                    while (column * cell <= x + half) {
                        val dotX = (column + if (row.toInt() % 2 == 0) 0f else 0.5f) * cell
                        val near = 1 - kotlin.math.hypot(dotX - x, row * cell - y) / half
                        if (near > 0) canvas.drawCircle(dotX, row * cell, cell * minOf(0.44f, 0.1f + near * 0.6f), mark)
                        column++
                    }
                    row++
                }
            }
            Tip.RAILS -> canvas.withSave {
                rotate(angle, x, y)
                drawCircle(x, y - half * 0.8f, half * 0.2f, mark)
                drawCircle(x, y + half * 0.8f, half * 0.2f, mark)
            }
            Tip.TUBE -> paintTube(canvas, x, y, half, angle, color)
            Tip.ANAGLYPH -> {
                canvas.drawCircle(x, y, half * 0.42f, mark)
                // Below the line itself, wherever it goes.
                mark.blendMode = BlendMode.DST_OVER
                mark.color = CYAN
                canvas.drawCircle(x - half * 0.7f, y - half * 0.2f, half * 0.42f, mark)
                mark.color = RED
                canvas.drawCircle(x + half * 0.7f, y + half * 0.2f, half * 0.42f, mark)
            }
            Tip.STARDUST -> {
                canvas.drawBitmap(Textures.soft, null, RectF(x - half, y - half, x + half, y + half), mark)
                if (marks % 3 != 0) return
                mark.color = Color.WHITE
                canvas.withTranslation(x + half * 0.6f * (size * 7 % 1 - 0.5f), y + half * 0.6f * (size * 13 % 1 - 0.5f)) {
                    val star = size * (0.05f + 0.14f * (size * 29 % 1))
                    scale(star, star)
                    drawPath(Shapes.of(Tip.SPARK), mark)
                }
            }
            Tip.STAR, Tip.HEART, Tip.SPARK, Tip.HAIR, Tip.LEAF, Tip.SNOWFLAKE, Tip.BOLT, Tip.STREAK, Tip.FLAME -> canvas.withSave {
                translate(x, y)
                rotate(angle)
                scale(size, size)
                if (style.brush.tip == Tip.SNOWFLAKE) {
                    mark.style = Paint.Style.STROKE
                    mark.strokeWidth = 0.06f
                    mark.strokeCap = Paint.Cap.ROUND
                }
                drawPath(Shapes.of(style.brush.tip), mark)
            }
        }
    }

    /** Drawn once and then used for every mark, as drawing emoji is slow. */
    private fun drawSticker(style: StrokeStyle): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            color = style.color
            textAlign = Paint.Align.CENTER
            textSize = 80f
        }
        // Width for a size of 100. Words may be wider than the brush, but not wider than the area that is painted.
        val width = paint.measureText(style.sticker)
        stickerReach = if (width > 120) REACH else 0.75f
        val side = (style.size * stickerReach * 2).toInt().coerceIn(16, 900)
        paint.textSize = side / (stickerReach * 2) * 0.8f * minOf(1f, 270 / width)
        return createBitmap(side, side).also {
            Canvas(it).drawText(style.sticker, side / 2f, side / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        }
    }

    /** Many hairs side by side, across a fixed angle, each with its own shade. */
    private fun paintBristles(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)
        for (i in 0 until BRISTLES) {
            val offset = (i + 0.5f) / BRISTLES - 0.5f
            val shade = SHADES[i]
            mark.color = Color.rgb((red + shade).coerceIn(0, 255), (green + shade).coerceIn(0, 255), (blue + shade).coerceIn(0, 255))
            mark.alpha = 200
            canvas.drawCircle(x + offset * size * 0.7f, y - offset * size * 0.7f, size / BRISTLES * 0.8f, mark)
        }
    }

    private fun lighten(color: Int) = Color.rgb(
        255 - (255 - Color.red(color)) / 6, 255 - (255 - Color.green(color)) / 6, 255 - (255 - Color.blue(color)) / 6,
    )

    /**
     * Narrow lanes across the direction of travel, so that each mark only paints over its own lane of the mark before
     * it. The light comes from the upper left, whichever way the tube goes.
     */
    private fun paintTube(canvas: Canvas, x: Float, y: Float, half: Float, angle: Float, color: Int) {
        val turn = Math.toRadians(angle.toDouble())
        val acrossX = -sin(turn).toFloat()
        val acrossY = cos(turn).toFloat()
        for (i in 0 until LANES) {
            val at = (i + 0.5f) / LANES * 2 - 1
            // How much this side of the tube faces the light, from -1 to 1.
            val facing = at * (acrossX * -0.5f + acrossY * -0.87f)
            val shine = (1 - kotlin.math.abs(facing - 0.45f) * 5).coerceIn(0f, 1f)
            val shade = shaded(color, (0.78f + facing * 0.5f - at * at * 0.2f).coerceIn(0.4f, 1f))
            mark.color = Color.rgb(
                (Color.red(shade) + (255 - Color.red(shade)) * shine * 0.75f).toInt(),
                (Color.green(shade) + (255 - Color.green(shade)) * shine * 0.75f).toInt(),
                (Color.blue(shade) + (255 - Color.blue(shade)) * shine * 0.75f).toInt(),
            )
            canvas.drawCircle(x + acrossX * at * half, y + acrossY * at * half, half * 1.5f / LANES, mark)
        }
    }

    private fun shaded(color: Int, light: Float) =
        Color.rgb((Color.red(color) * light).toInt(), (Color.green(color) * light).toInt(), (Color.blue(color) * light).toInt())

    /** Picks up paint under the brush and mixes it with the paint a little further on. */
    private inner class Smudge {
        private var carried: Bitmap? = null
        private var side = 0
        private var spot = createBitmap(1, 1)
        private var masked = spot
        private val remove = Paint().apply { blendMode = BlendMode.DST_OUT }
        private val add = Paint().apply { blendMode = BlendMode.PLUS }
        private val cut = Paint().apply { blendMode = BlendMode.DST_IN }

        fun reset() {
            carried = null
        }

        fun dab(dab: Dab, size: Float, strength: Float) {
            if (carried == null) prepare(size.toInt().coerceAtLeast(4))
            val left = (dab.x - side / 2f).toInt().toFloat()
            val top = (dab.y - side / 2f).toInt().toFloat()
            carried?.let { patch ->
                val canvas = Canvas(masked)
                masked.eraseColor(0)
                canvas.drawBitmap(patch, 0f, 0f, null)
                canvas.drawBitmap(spot, 0f, 0f, cut)
                // Takes away as much as it adds, so that clear parts spread as well and nothing gets thicker.
                remove.alpha = Math.round(255 * strength * (0.5f + 0.4f * dab.pressure.coerceIn(0f, 1f)))
                add.alpha = remove.alpha
                buffer.paint(left, top, left + side, top + side) {
                    it.drawBitmap(spot, left, top, remove)
                    it.drawBitmap(masked, left, top, add)
                }
            }
            val patch = carried ?: createBitmap(side, side).also { carried = it }
            patch.eraseColor(0)
            Canvas(patch).withSave {
                translate(-left, -top)
                buffer.read(this, left, top, left + side, top + side)
            }
        }

        private fun prepare(size: Int) {
            if (side == size) return
            side = size
            spot = createBitmap(size, size)
            Canvas(spot).drawBitmap(Textures.soft, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), SMOOTH)
            masked = createBitmap(size, size)
        }
    }

    private companion object {
        const val MIDDLE_X = PAINTING_WIDTH / 2f
        const val MIDDLE_Y = PAINTING_HEIGHT / 2f

        /** The glow of the neon brush goes furthest: one and a half times its size. */
        const val REACH = 1.5f

        /** It is wide and soft, so it needs far fewer marks than the line in its middle. */
        const val GLOW_EVERY = 4
        const val BRISTLES = 14
        const val LANES = 13
        const val FLOWER_MIDDLE = 0xFFFFC93C.toInt()
        val SAME_FROM_ALL_SIDES = setOf(Tip.ROUND, Tip.SOFT, Tip.NEON, Tip.STARDUST, Tip.ANAGLYPH)
        val CYAN = Color.rgb(0, 224, 255)
        val RED = Color.rgb(255, 32, 84)
        val SHADES = Random(7).let { r -> IntArray(BRISTLES) { r.nextInt(-38, 39) } }
        val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG)
    }
}

/** Shapes of marks, one unit in size around the origin. */
internal object Shapes {
    private fun star(points: Int, inner: Float) = Path().apply {
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) 0.5f else inner
            val turn = Math.PI * i / points - Math.PI / 2
            val x = (r * cos(turn)).toFloat()
            val y = (r * sin(turn)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private val star = star(5, 0.23f)
    private val spark = star(4, 0.12f)
    private val heart = Path().apply {
        moveTo(0f, 0.45f)
        cubicTo(-0.75f, -0.05f, -0.45f, -0.6f, 0f, -0.22f)
        cubicTo(0.45f, -0.6f, 0.75f, -0.05f, 0f, 0.45f)
        close()
    }
    private val leaf = Path().apply {
        moveTo(-0.5f, 0f)
        quadTo(0f, -0.38f, 0.5f, 0f)
        quadTo(0f, 0.38f, -0.5f, 0f)
        close()
    }
    private val hair = Path().apply {
        moveTo(0f, -0.02f)
        quadTo(0.35f, -0.1f, 0.6f, 0.12f)
        quadTo(0.32f, -0.03f, 0f, 0.02f)
        close()
    }
    private val bolt = Path().apply {
        // The end of one mark meets the start of the next.
        val points = floatArrayOf(
            -0.6f, -0.03f, -0.2f, -0.3f, -0.07f, 0.1f, 0.16f, -0.2f, 0.42f, -0.46f, 0.26f, -0.16f, 0.36f, 0.08f, 0.6f, -0.03f,
            0.6f, 0.03f, 0.3f, 0.2f, 0.18f, -0.08f, -0.1f, 0.26f, -0.23f, -0.18f, -0.6f, 0.03f,
        )
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    }
    private val streak = Path().apply {
        moveTo(-0.7f, 0f)
        quadTo(0f, -0.022f, 0.7f, 0f)
        quadTo(0f, 0.022f, -0.7f, 0f)
        close()
    }
    private val flame = Path().apply {
        moveTo(0.04f, -0.62f)
        cubicTo(0.1f, -0.3f, 0.36f, -0.12f, 0.28f, 0.16f)
        cubicTo(0.2f, 0.42f, -0.2f, 0.42f, -0.28f, 0.16f)
        cubicTo(-0.34f, -0.04f, -0.14f, -0.1f, -0.16f, -0.3f)
        cubicTo(-0.04f, -0.26f, 0.06f, -0.4f, 0.04f, -0.62f)
        close()
    }
    private val snowflake = Path().apply {
        for (i in 0 until 6) {
            val turn = Math.PI * i / 3
            fun point(along: Float, side: Float): Pair<Float, Float> = Pair(
                (along * cos(turn) - side * sin(turn)).toFloat(), (along * sin(turn) + side * cos(turn)).toFloat(),
            )
            fun line(a: Pair<Float, Float>, b: Pair<Float, Float>) {
                moveTo(a.first, a.second)
                lineTo(b.first, b.second)
            }
            line(point(0f, 0f), point(0.45f, 0f))
            line(point(0.25f, 0f), point(0.38f, 0.13f))
            line(point(0.25f, 0f), point(0.38f, -0.13f))
        }
    }

    fun of(tip: Tip): Path = when (tip) {
        Tip.HEART -> heart
        Tip.SPARK -> spark
        Tip.LEAF -> leaf
        Tip.HAIR -> hair
        Tip.SNOWFLAKE -> snowflake
        Tip.BOLT -> bolt
        Tip.STREAK -> streak
        Tip.FLAME -> flame
        else -> star
    }
}

private object Textures {
    /** A round spot that fades out towards its edge. Drawing it uses the colour of the paint. */
    val soft: Bitmap by lazy {
        val size = 256
        createBitmap(size, size, Bitmap.Config.ALPHA_8).also {
            val middle = size / 2f
            val paint = Paint().apply {
                shader = RadialGradient(
                    middle, middle, middle,
                    intArrayOf(0xFF000000.toInt(), 0xB0000000.toInt(), 0x40000000, 0), floatArrayOf(0f, 0.4f, 0.75f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            Canvas(it).drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        }
    }

    /** Paper structure in the given colour, fixed to the painting. It repeats without visible edges. */
    fun grain(grain: Grain, color: Int): BitmapShader {
        val size = 256
        val cell = when (grain) { Grain.WATER -> 64; Grain.WAX -> 4; else -> 2 }
        val noise = noise(size, cell)
        val pixels = IntArray(size * size) {
            val alpha = when (grain) {
                Grain.WATER -> 0.45f + 0.55f * noise[it]
                Grain.WAX -> ((noise[it] - 0.28f) * 3f).coerceIn(0f, 1f)
                else -> ((noise[it] - 0.15f) * 1.8f).coerceIn(0f, 1f)
            }
            (Math.round(alpha * 255) shl 24) or (color and 0xFFFFFF)
        }
        val image = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        return BitmapShader(image, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    /** Smooth random values between 0 and 1, with bumps about [cell] pixels wide. */
    private fun noise(size: Int, cell: Int): FloatArray {
        val random = Random(size * 31 + cell)
        val cells = size / cell
        val knots = FloatArray(cells * cells) { random.nextFloat() }
        fun ease(t: Float) = t * t * (3 - 2 * t)
        return FloatArray(size * size) {
            val x = (it % size).toFloat() / cell
            val y = (it / size).toFloat() / cell
            val x0 = x.toInt()
            val y0 = y.toInt()
            fun knot(cx: Int, cy: Int) = knots[cy % cells * cells + cx % cells]
            val tx = ease(x - x0)
            val ty = ease(y - y0)
            val upper = knot(x0, y0) * (1 - tx) + knot(x0 + 1, y0) * tx
            val lower = knot(x0, y0 + 1) * (1 - tx) + knot(x0 + 1, y0 + 1) * tx
            upper * (1 - ty) + lower * ty
        }
    }
}
