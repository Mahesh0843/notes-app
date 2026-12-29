package com.padnotes.app.paint

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/**
 * A character, made of shapes from back to front on a sheet of 1200 by 800. The same shapes give the steps of a
 * lesson, a page to colour in, and the example in colour. What a shape in front covers is never drawn, not even in
 * the steps before it: nobody should have to erase a line because of the next step.
 */
class Figure(build: Builder.() -> Unit) {
    internal class Part(val step: Int, val path: Path, val fill: Int?, val lined: Boolean, val sketch: Boolean)

    private val parts = Builder().apply(build).parts
    val stepCount = parts.maxOf { it.step } + 1

    /** Black lines on a clear sheet, closed so that they can be filled. */
    fun drawLines(canvas: Canvas) = draw(canvas) { part -> line(INK, 6f).takeIf { part.lined } }

    fun drawColored(canvas: Canvas) = draw(canvas, colored = true) { part -> line(INK, 6f).takeIf { part.lined } }

    /** The lines of [step], and those before it. */
    fun drawStep(canvas: Canvas, step: Int, now: Int, before: Int) {
        draw(canvas) { part ->
            if (!part.lined || part.step > step) null else if (part.step == step) line(now, 8f) else line(before, 5f)
        }
        // At the end the helping lines are erased.
        for (part in parts) if (part.sketch && (part.step == step || part.step < step && step < stepCount - 1)) {
            val pen = if (part.step == step) line(now, 8f) else line(before, 5f)
            canvas.drawPath(part.path, pen.apply { pathEffect = DashPathEffect(floatArrayOf(16f, 14f), 0f) })
        }
    }

    private inline fun draw(canvas: Canvas, colored: Boolean = false, pen: (Part) -> Paint?) {
        for (part in parts) {
            if (part.sketch) continue
            val outline = pen(part)
            if (part.fill != null && (colored || part.lined)) canvas.drawPath(part.path, if (colored) solid(part.fill) else CLEAR)
            if (outline == null) continue
            canvas.drawPath(part.path, outline)
            // Pupils and lashes are ink, not something to colour in.
            if (part.fill == INK) canvas.drawPath(part.path, solid(outline.color))
        }
    }

    private fun solid(ink: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }

    private fun line(ink: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    /** Shapes with a colour are closed and cover what is behind them. Those without one are only lines. */
    class Builder {
        internal val parts = mutableListOf<Part>()
        private var step = 0
        private var mirrored = false

        /** In which step of the lesson the next shapes are drawn. The first is 1, as in the texts. */
        fun step(number: Int) {
            step = number - 1
        }

        /** Once as it is, and once mirrored around the middle of the sheet. */
        fun both(shapes: Builder.() -> Unit) {
            val first = step
            shapes()
            step = first
            mirrored = !mirrored
            shapes()
            mirrored = !mirrored
        }

        fun shape(fill: Int? = null, lined: Boolean = true, sketch: Boolean = false, build: Path.() -> Unit) {
            val path = Path().apply(build)
            if (fill != null) path.close()
            if (mirrored) path.transform(Matrix().apply { setScale(-1f, 1f, MIDDLE, 0f) })
            parts += Part(step, path, fill, lined, sketch)
        }

        fun sketch(build: Path.() -> Unit) = shape(sketch = true, build = build)
        fun circle(x: Float, y: Float, r: Float, fill: Int? = null, lined: Boolean = true) = oval(x - r, y - r, x + r, y + r, fill, lined)
        fun oval(l: Float, t: Float, r: Float, b: Float, fill: Int? = null, lined: Boolean = true) =
            shape(fill, lined) { addOval(RectF(l, t, r, b), Path.Direction.CW) }
        fun box(l: Float, t: Float, r: Float, b: Float, fill: Int, round: Float = 10f) =
            shape(fill) { addRoundRect(RectF(l, t, r, b), round, round, Path.Direction.CW) }
        fun poly(fill: Int, vararg points: Float) = shape(fill) {
            moveTo(points[0], points[1])
            for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        }
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = shape {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        fun star(x: Float, y: Float, r: Float, fill: Int, points: Int = 5) = shape(fill) { starPath(x, y, r, points) }

        /** A large, shining eye with lashes towards the left. [open] is how high it is. */
        fun eye(x: Float, y: Float, iris: Int, size: Float = 1f, open: Float = 1f) {
            fun h(v: Float) = y + v * size * open
            fun w(v: Float) = x + v * size
            shape(WHITE) {
                moveTo(w(-55f), h(2f))
                cubicTo(w(-45f), h(-55f), w(40f), h(-72f), w(52f), h(0f))
                cubicTo(w(45f), h(62f), w(-40f), h(64f), w(-55f), h(2f))
            }
            oval(w(-31f), h(-48f), w(31f), h(48f), iris)
            oval(w(-15f), h(-24f), w(15f), h(24f), INK)
            circle(w(-12f), h(-22f), 11f * size, WHITE)
            circle(w(14f), h(24f), 6f * size, WHITE)
            shape(INK) {
                moveTo(w(-74f), h(-8f))
                quadTo(w(-55f), h(-12f), w(-50f), h(-24f))
                cubicTo(w(-25f), h(-68f), w(40f), h(-70f), w(54f), h(0f))
                cubicTo(w(35f), h(-52f), w(-25f), h(-50f), w(-54f), h(4f))
            }
        }
    }

    internal companion object {
        const val MIDDLE = 600f
        val INK = Color.rgb(28, 27, 26)
        const val WHITE = Color.WHITE
        private val CLEAR = Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.CLEAR }
    }
}

/** A star with its first point up. */
internal fun Path.starPath(x: Float, y: Float, r: Float, points: Int = 5) {
    for (i in 0 until points * 2) {
        val turn = Math.PI * i / points - Math.PI / 2
        val length = if (i % 2 == 0) r else r * 0.45f
        val px = x + (length * cos(turn)).toFloat()
        val py = y + (length * sin(turn)).toFloat()
        if (i == 0) moveTo(px, py) else lineTo(px, py)
    }
    close()
}
