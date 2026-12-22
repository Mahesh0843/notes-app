package com.padnotes.app.ink

import androidx.ink.geometry.AffineTransform
import androidx.ink.geometry.ImmutableTriangle
import androidx.ink.geometry.ImmutableVec
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.Loop
import com.padnotes.app.editor.Move
import com.padnotes.app.editor.Nib
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.pdf.PdfPaper
import kotlin.math.hypot

/** A finished stroke. Everything is in page units. [zOrder] is its place in the drawing order. */
class PageStroke(val id: String, val zOrder: Long, val nib: Nib, val stroke: Stroke) {
    val bounds: Area? = stroke.shape.computeBoundingBox()?.let { Area(it.xMin, it.yMin, it.xMax, it.yMax) }

    /** Whether an eraser of the given [radius], moved between two points, touches the ink itself. */
    fun isTouchedBy(x0: Float, y0: Float, x1: Float, y1: Float, radius: Float): Boolean {
        val swept = Area(minOf(x0, x1) - radius, minOf(y0, y1) - radius, maxOf(x0, x1) + radius, maxOf(y0, y1) + radius)
        if (bounds?.overlaps(swept) != true) return false
        // The rectangle around the path, extended by the radius on all sides, as two triangles. The ink
        // library's own rotated rectangle misses strokes when it points exactly down (270 degrees).
        val length = hypot(x1 - x0, y1 - y0)
        val alongX = if (length > 0f) (x1 - x0) / length * radius else radius
        val alongY = if (length > 0f) (y1 - y0) / length * radius else 0f
        val a = ImmutableVec(x0 - alongX - alongY, y0 - alongY + alongX)
        val b = ImmutableVec(x0 - alongX + alongY, y0 - alongY - alongX)
        val c = ImmutableVec(x1 + alongX + alongY, y1 + alongY - alongX)
        val d = ImmutableVec(x1 + alongX - alongY, y1 + alongY + alongX)
        return ImmutableTriangle(a, b, c).intersects(stroke.shape, AffineTransform.IDENTITY) ||
            ImmutableTriangle(a, c, d).intersects(stroke.shape, AffineTransform.IDENTITY)
    }

    /** Whether more than half of the stroke lies in the [loop]. */
    fun isInside(loop: Loop): Boolean {
        if (bounds?.overlaps(loop.bounds) != true) return false
        val inputs = stroke.inputs
        val point = StrokeInput()
        val step = maxOf(1, inputs.size / SAMPLES)
        var inside = 0
        var all = 0
        for (i in 0 until inputs.size step step) {
            inputs.populate(i, point)
            if (loop.contains(point.x, point.y)) inside++
            all++
        }
        return inside * 2 > all
    }

    fun recolored(color: Int) = PageStroke(id, zOrder, nib, stroke.copy(stroke.brush.copyWithColorIntArgb(color)))

    /** The same stroke elsewhere or in another size. The line's width is resized with it. */
    fun moved(move: Move, id: String = this.id, zOrder: Long = this.zOrder): PageStroke {
        val old = stroke.inputs
        val new = MutableStrokeInputBatch()
        val point = StrokeInput()
        var lastX = Float.NaN
        var lastY = Float.NaN
        var lastTime = -1L
        for (i in 0 until old.size) {
            old.populate(i, point)
            val x = move.x(point.x)
            val y = move.y(point.y)
            // The ink library refuses equal points. Rounding can make two that were very close equal.
            if (x == lastX && y == lastY && point.elapsedTimeMillis == lastTime) continue
            new.add(
                point.toolType, x, y, point.elapsedTimeMillis,
                // The hand still moved as far as before, on which the shape of the line depends a little.
                point.strokeUnitLengthCm / move.scale,
                point.pressure, point.tiltRadians, point.orientationRadians,
            )
            lastX = x
            lastY = y
            lastTime = point.elapsedTimeMillis
        }
        val brush = stroke.brush
        return PageStroke(id, zOrder, nib, Stroke(brushFor(nib, brush.colorIntArgb, brush.size * move.scale), new))
    }

    private companion object {
        const val SAMPLES = 64
    }
}

/** The strokes of the open page, in drawing order. Use on the main thread. */
class PageDocument(
    val size: PageSize = PageSize.A4,
    template: PaperTemplate = PaperTemplate.BLANK,
    val pdf: PdfPaper? = null,
) {
    private val _strokes = ArrayList<PageStroke>()
    val strokes: List<PageStroke> get() = _strokes

    var template = template
        set(value) {
            if (field == value) return
            field = value
            onChange?.invoke(Change.REPLACED)
        }

    /** Called after every change. [Change.REPLACED] means that earlier strokes may differ. */
    var onChange: ((Change) -> Unit)? = null

    enum class Change { APPENDED, REPLACED }

    fun apply(edit: Edit<PageStroke>) {
        if (edit.isEmpty) return
        val last = _strokes.lastOrNull()?.zOrder ?: Long.MIN_VALUE
        val appendOnly = edit.removed.isEmpty() && edit.added.all { it.zOrder > last }
        if (edit.removed.isNotEmpty()) {
            val ids = edit.removed.mapTo(HashSet()) { it.id }
            _strokes.removeAll { it.id in ids }
        }
        _strokes += edit.added
        // A stroke brought back by undo returns to its old place, not to the top.
        if (!appendOnly) _strokes.sortBy { it.zOrder }
        onChange?.invoke(if (appendOnly) Change.APPENDED else Change.REPLACED)
    }
}

/** The smallest area around all [strokes]. */
fun boundsOf(strokes: List<PageStroke>): Area? = strokes.mapNotNull { it.bounds }.reduceOrNull { a, b ->
    Area(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
}
