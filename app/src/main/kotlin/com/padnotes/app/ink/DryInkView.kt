package com.padnotes.app.ink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RenderNode
import android.view.View
import androidx.core.graphics.withClip
import androidx.core.graphics.withMatrix
import androidx.core.graphics.withSave
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.padnotes.app.editor.InkCache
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
            field = value
            onDocumentChanged(PageDocument.Change.REPLACED)
        }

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
            if (isHardwareAccelerated) {
                if (cache?.isUsable(v, limits, moving) != true) redrawSettled(v, limits)
                drawSettled(this, v)
                drawStrokes(this, v, from = settledCount, visible = null)
            } else {
                drawStrokes(this, v, from = 0, visible = null)
            }
        }
        canvas.drawRect(v.offsetX, v.offsetY, right, bottom, edgePaint)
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
                if (visible != null && !visible.pageArea.overlaps(bounds)) continue
                renderer.draw(this, strokes[i].stroke, pageToView)
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(settleWhenIdle)
        settled.discardDisplayList()
        cache = null
    }

    private companion object {
        const val PAPER_EDGE = 0x33000000
        const val ERASER_RING = 0x99000000.toInt()
        const val SETTLE_AT = 32
        const val SETTLE_AFTER_MS = 1_000L
    }
}
