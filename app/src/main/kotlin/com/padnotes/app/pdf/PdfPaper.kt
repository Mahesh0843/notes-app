package com.padnotes.app.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.Viewport
import com.padnotes.app.editor.ViewportLimits
import kotlin.math.round
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The PDF page below the ink. All of it is kept as a picture of moderate size, whatever the zoom. Once the
 * page rests, the part on screen is drawn again in full sharpness, so memory never depends on the zoom.
 */
class PdfPaper private constructor(
    private val whole: Bitmap,
    private val size: PageSize,
    private val scope: CoroutineScope,
    private val render: suspend (Area, Float) -> Bitmap,
) {
    private class Detail(val area: Area, val scale: Float, val image: Bitmap)

    private var detail: Detail? = null
    private var drawing: Job? = null
    private var drawingFor: Pair<Area, Float>? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val place = RectF()

    /** Called when the page has become sharper. */
    var onChange: (() -> Unit)? = null

    /** Call whenever the page is moved. */
    fun show(viewport: Viewport, limits: ViewportLimits, moving: Boolean) {
        if (moving) return
        val visible = visible(viewport, limits, margin = 0f)
        if (visible.isEmpty) return
        detail?.let { if (it.scale == viewport.scale && it.area.contains(visible, 1f / it.scale)) return }
        drawingFor?.let { (area, scale) -> if (scale == viewport.scale && area.contains(visible, 1f / scale)) return }
        val area = visible(viewport, limits, MARGIN)
        val scale = viewport.scale
        drawing?.cancel()
        drawingFor = area to scale
        drawing = scope.launch {
            try {
                val image = render(area, scale)
                image.prepareToDraw()
                detail = Detail(area, scale, image)
                onChange?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PdfPaper", "Could not draw a part of a page", e) // The whole page still shows.
            }
            drawingFor = null
        }
    }

    /** Call when another page is shown. Does nothing if [shownBy] is no longer the one who shows it. */
    fun hide(shownBy: () -> Unit) {
        if (onChange !== shownBy) return
        drawing?.cancel()
        drawingFor = null
        detail = null
        onChange = null
    }

    fun draw(canvas: Canvas, v: Viewport) {
        place.set(v.offsetX, v.offsetY, v.toViewX(size.width), v.toViewY(size.height))
        canvas.drawBitmap(whole, null, place, paint)
        val d = detail ?: return
        val zoomed = v.scale / d.scale
        place.set(0f, 0f, d.image.width * zoomed, d.image.height * zoomed)
        val x = v.toViewX(d.area.left)
        val y = v.toViewY(d.area.top)
        // On whole pixels, as text would otherwise look soft.
        if (zoomed == 1f) place.offsetTo(round(x), round(y)) else place.offsetTo(x, y)
        canvas.drawBitmap(d.image, null, place, paint)
    }

    private fun visible(v: Viewport, limits: ViewportLimits, margin: Float): Area {
        val mx = limits.viewWidth * margin
        val my = limits.viewHeight * margin
        return Area(v.toPageX(-mx), v.toPageY(-my), v.toPageX(limits.viewWidth + mx), v.toPageY(limits.viewHeight + my))
            .intersect(Area(0f, 0f, size.width, size.height))
    }

    companion object {
        /** How much more than the screen is drawn on each side, for small moves. */
        private const val MARGIN = 0.1f

        /** About 1500 x 2120 pixels, or 13 MB, for each page that is kept open. */
        private const val WHOLE_PIXELS = 3_180_000f

        suspend fun open(store: PdfStore, ref: PdfRef, size: PageSize, scope: CoroutineScope): PdfPaper {
            val scale = sqrt(WHOLE_PIXELS / (size.width * size.height))
            val whole = store.draw(ref, size, Area(0f, 0f, size.width, size.height), scale)
            return PdfPaper(whole, size, scope) { area, detailScale -> store.draw(ref, size, area, detailScale) }
        }
    }
}
