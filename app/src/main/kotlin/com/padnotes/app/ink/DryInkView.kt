package com.padnotes.app.ink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderNode
import android.view.View
import androidx.core.graphics.withClip
import androidx.core.graphics.withMatrix
import androidx.core.graphics.withSave
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.InkCache
import com.padnotes.app.editor.Loop
import com.padnotes.app.editor.Move
import com.padnotes.app.editor.SelectionFrame
import com.padnotes.app.editor.Viewport
import com.padnotes.app.editor.ViewportLimits
import kotlin.math.ceil

/**
 * Draws the paper and all finished strokes.
 *
 * Older strokes live in a GPU image ([settled]) that is only redrawn when the page moves out of it, or
 * its zoom changes. The strokes written since then are drawn on top one by one, so finishing a stroke
 * costs the same however full the page is. They are folded into the image while the pen is resting.
 */
@SuppressLint("ViewConstructor")
class DryInkView(context: Context, document: PageDocument) : View(context) {
    var document = document
        set(value) {
            field.pdf?.hide(redraw)
            field = value
            found = emptyList()
            if (isAttachedToWindow) value.pdf?.onChange = redraw
            onDocumentChanged(PageDocument.Change.REPLACED)
        }

    /** Always the same object, by which a PDF page knows who shows it. */
    private val redraw: () -> Unit = ::invalidate

    private val renderer = CanvasStrokeRenderer.create()
    private val density = resources.displayMetrics.density
    private val edgePaint = Paint().apply {
        color = PAPER_EDGE
        style = Paint.Style.STROKE
        strokeWidth = density
    }

    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ERASER_RING
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f)
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val loopPath = Path()

    /** Places on the page that a search found, marked until the pen touches. */
    var found: List<Area> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private val foundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FOUND }

    /** The loop being drawn with the lasso. Call [invalidate] after changing it. */
    var loop: Loop? = null

    /** The frame around the selected ink, asked for whenever this view is drawn. */
    var selectionFrame: () -> SelectionFrame? = { null }

    /** These strokes are being dragged: they are drawn on top, moved by [draggedBy]. */
    private var dragged = emptySet<String>()
    private var draggedBy = Move.NONE

    private var eraserX = Float.NaN
    private var eraserY = Float.NaN
    private var eraserRadius = 0f

    private var viewport = Viewport(1f, 0f, 0f)
    private var limits: ViewportLimits? = null
    private var moving = false

    private val settled = RenderNode("settled ink").apply { setUseCompositingLayer(true, null) }
    private var cache: InkCache? = null
    private var settledCount = 0
    private val pageToView = Matrix()

    private val settleWhenIdle = Runnable {
        if (document.strokes.size - settledCount >= SETTLE_AT) {
            cache = null
            invalidate()
        }
    }

    fun show(viewport: Viewport, limits: ViewportLimits, moving: Boolean) {
        this.viewport = viewport
        this.limits = limits
        this.moving = moving
        document.pdf?.show(viewport, limits, moving)
        invalidate()
    }

    /** Shows what the eraser covers, in view pixels. */
    fun showEraser(x: Float, y: Float, radius: Float) {
        eraserX = x
        eraserY = y
        eraserRadius = radius
        invalidate()
    }

    fun hideEraser() {
        eraserX = Float.NaN
        invalidate()
    }

    /** Shows the strokes with the given [ids] elsewhere, without changing the page. */
    fun showDragged(ids: Set<String>, move: Move) {
        // The image must be drawn anew without them, but only once.
        if (ids != dragged) cache = null
        dragged = ids
        draggedBy = move
        invalidate()
    }

    fun onDocumentChanged(change: PageDocument.Change) {
        if (change == PageDocument.Change.REPLACED) cache = null
        onPenDown()
        postDelayed(settleWhenIdle, SETTLE_AFTER_MS)
        invalidate()
    }

    /** Redrawing the image could delay the pen, so it is put off. */
    fun onPenDown() {
        removeCallbacks(settleWhenIdle)
    }

    override fun onDraw(canvas: Canvas) {
        val limits = limits ?: return
        val v = viewport
        val right = v.toViewX(limits.page.width)
        val bottom = v.toViewY(limits.page.height)
        canvas.withClip(v.offsetX, v.offsetY, right, bottom) {
            withSave {
                translate(v.offsetX, v.offsetY)
                scale(v.scale, v.scale)
                Paper.draw(this, document.size, document.template)
            }
            document.pdf?.draw(this, v)
            for (area in found) {
                val margin = FOUND_MARGIN * v.scale
                drawRoundRect(
                    v.toViewX(area.left) - margin, v.toViewY(area.top) - margin, v.toViewX(area.right) + margin, v.toViewY(area.bottom) + margin,
                    margin, margin, foundPaint,
                )
            }
            if (isHardwareAccelerated) {
                if (cache?.isUsable(v, limits, moving) != true) redrawSettled(v, limits)
                drawSettled(this, v)
                drawStrokes(this, v, from = settledCount, visible = null)
            } else {
                drawStrokes(this, v, from = 0, visible = null)
            }
            if (dragged.isNotEmpty()) drawDragged(this, v)
        }
        canvas.drawRect(v.offsetX, v.offsetY, right, bottom, edgePaint)
        drawSelection(canvas, v)
        if (!eraserX.isNaN()) canvas.drawCircle(eraserX, eraserY, eraserRadius, eraserPaint)
    }

    private fun redrawSettled(v: Viewport, limits: ViewportLimits) {
        val plan = InkCache.plan(v, limits)
        cache = plan
        settledCount = document.strokes.size
        if (plan.pageArea.isEmpty) return
        val width = ceil(plan.pageArea.width * v.scale).toInt()
        val height = ceil(plan.pageArea.height * v.scale).toInt()
        settled.setPosition(0, 0, width, height)
        val canvas = settled.beginRecording(width, height)
        try {
            val origin = Viewport(v.scale, -plan.pageArea.left * v.scale, -plan.pageArea.top * v.scale)
            drawStrokes(canvas, origin, from = 0, visible = plan)
        } finally {
            settled.endRecording()
        }
    }

    private fun drawSettled(canvas: Canvas, v: Viewport) {
        val cache = cache ?: return
        if (cache.pageArea.isEmpty || !settled.hasDisplayList()) return
        canvas.withSave {
            translate(v.toViewX(cache.pageArea.left), v.toViewY(cache.pageArea.top))
            val zoomed = v.scale / cache.viewport.scale
            scale(zoomed, zoomed)
            drawRenderNode(settled)
        }
    }

    private fun drawStrokes(canvas: Canvas, v: Viewport, from: Int, visible: InkCache?) {
        val strokes = document.strokes
        if (from >= strokes.size) return
        pageToView.setScale(v.scale, v.scale)
        pageToView.postTranslate(v.offsetX, v.offsetY)
        canvas.withMatrix(pageToView) {
            for (i in from until strokes.size) {
                val bounds = strokes[i].bounds ?: continue
                if (strokes[i].id in dragged) continue
                if (visible != null && !visible.pageArea.overlaps(bounds)) continue
                renderer.draw(this, strokes[i].stroke, pageToView)
            }
        }
    }

    private fun drawDragged(canvas: Canvas, v: Viewport) {
        pageToView.setScale(v.scale * draggedBy.scale, v.scale * draggedBy.scale)
        pageToView.postTranslate(v.toViewX(draggedBy.dx), v.toViewY(draggedBy.dy))
        canvas.withMatrix(pageToView) {
            for (stroke in document.strokes) if (stroke.id in dragged) renderer.draw(this, stroke.stroke, pageToView)
        }
    }

    private fun drawSelection(canvas: Canvas, v: Viewport) {
        loop?.let {
            loopPath.rewind()
            for (i in 0 until it.size) {
                val x = v.toViewX(it.x(i))
                val y = v.toViewY(it.y(i))
                if (i == 0) loopPath.moveTo(x, y) else loopPath.lineTo(x, y)
            }
            canvas.drawPath(loopPath, selectionPaint)
        }
        val frame = selectionFrame()?.let { draggedBy.of(it.frame) } ?: return
        val left = v.toViewX(frame.left)
        val top = v.toViewY(frame.top)
        val right = v.toViewX(frame.right)
        val bottom = v.toViewY(frame.bottom)
        canvas.drawRect(left, top, right, bottom, selectionPaint)
        for (x in floatArrayOf(left, right)) {
            for (y in floatArrayOf(top, bottom)) {
                handlePaint.color = SELECTION
                canvas.drawCircle(x, y, HANDLE_DP * density, handlePaint)
                handlePaint.color = HANDLE_FILL
                canvas.drawCircle(x, y, (HANDLE_DP - 1.5f) * density, handlePaint)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        document.pdf?.onChange = redraw
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        document.pdf?.hide(redraw)
        removeCallbacks(settleWhenIdle)
        settled.discardDisplayList()
        cache = null
    }

    private companion object {
        const val PAPER_EDGE = 0x33000000
        const val ERASER_RING = 0x99000000.toInt()
        const val SELECTION = 0xFF1F6FEB.toInt()
        const val FOUND = 0x80FFD54F.toInt()
        const val FOUND_MARGIN = 8f // Page units.
        const val HANDLE_FILL = 0xFFFFFFFF.toInt()
        const val HANDLE_DP = 6f
        const val SETTLE_AT = 32
        const val SETTLE_AFTER_MS = 1_000L
    }
}
