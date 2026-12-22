package com.padnotes.app.ink

import androidx.ink.brush.Brush
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.geometry.AffineTransform
import androidx.ink.geometry.ImmutableTriangle
import androidx.ink.geometry.ImmutableVec
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.strokes.Stroke
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.editor.Tool
import kotlin.math.hypot

/** A finished stroke. Everything is in page units. [zOrder] is its place in the drawing order. */
class PageStroke(val id: String, val zOrder: Long, val tool: Tool, val stroke: Stroke) {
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
}

/** The strokes of the open page, in drawing order. Use on the main thread. */
class PageDocument(val size: PageSize = PageSize.A4, template: PaperTemplate = PaperTemplate.BLANK) {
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

/** Smallest detail kept in a stroke's outline, in page units. Below one pixel even at full zoom. */
private const val EPSILON = 0.05f

/**
 * The brush versions are fixed on purpose. Strokes are stored as pen input and drawn anew when a page is
 * opened, so a newer brush would change the look of old notes. See StrokeCodec before changing them.
 */
fun brushFor(tool: Tool, color: Int, size: Float, epsilon: Float = EPSILON): Brush = Brush.createWithColorIntArgb(
    family = when (tool) {
        Tool.PEN -> StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1)
        // DISCARD: crossing your own highlight does not make it darker.
        Tool.HIGHLIGHTER -> StockBrushes.highlighter(SelfOverlap.DISCARD, StockBrushes.HighlighterVersion.V1)
        Tool.ERASER -> error("The eraser has no brush")
    },
    colorIntArgb = color,
    size = size,
    epsilon = epsilon,
)
