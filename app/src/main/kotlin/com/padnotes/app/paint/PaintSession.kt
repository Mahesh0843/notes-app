package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class PaintState(val picture: Picture, val canUndo: Boolean, val canRedo: Boolean, val busy: Boolean = false)

/**
 * A painting that is open: its layers, its history and the brush. Used from the main thread only.
 * While [busy], everything that would change it does nothing.
 */
class PaintSession(start: Picture, private val onChanged: (Picture) -> Unit) {
    private val timeline = Timeline(start, HISTORY_BYTES) { new, old -> new.bytesBeyond(old) }
    private val _state = MutableStateFlow(PaintState(start, canUndo = false, canRedo = false))
    val state: StateFlow<PaintState> = _state
    val picture get() = timeline.now
    val painter = Painter()
    val busy get() = _state.value.busy

    /** What is being adjusted step by step, such as with a slider. It all counts as one change. */
    private var adjusting: Any? = null

    fun change(change: Picture.() -> Picture) {
        if (!busy) record(change)
    }

    private fun record(change: Picture.() -> Picture) {
        painter.cancel() // An unfinished stroke belongs to the layer as it was.
        val new = picture.change()
        if (new == picture) return
        adjusting = null
        timeline.record(new)
        publish()
    }

    fun adjust(what: Any, change: Picture.() -> Picture) {
        if (busy) return
        painter.cancel()
        val new = picture.change()
        if (new == picture) return
        if (adjusting == what) timeline.amend(new) else timeline.record(new)
        adjusting = what
        publish()
    }

    /** Not a change of its own that could be undone. */
    fun selectLayer(id: Int) {
        if (busy || id == picture.activeId) return
        painter.cancel()
        adjusting = null
        timeline.amend(picture.copy(activeId = id))
        publish()
    }

    fun stopAdjusting() {
        adjusting = null
    }

    fun undo() = step { timeline.undo() }
    fun redo() = step { timeline.redo() }

    private fun step(action: () -> Unit) {
        if (busy) return
        painter.cancel()
        adjusting = null
        val before = picture
        action()
        if (picture !== before) publish()
    }

    private fun publish() {
        _state.value = _state.value.copy(picture = picture, canUndo = timeline.canUndo, canRedo = timeline.canRedo)
        onChanged(picture)
    }

    /** For longer work: [compute] may leave the main thread. Nothing else changes the painting meanwhile. */
    suspend fun work(compute: suspend (Picture) -> Picture) {
        if (busy) return
        painter.cancel()
        _state.value = _state.value.copy(busy = true)
        try {
            val new = compute(picture)
            record { new }
        } finally {
            _state.value = _state.value.copy(busy = false)
        }
    }

    private companion object {
        const val HISTORY_BYTES = 256L * 1024 * 1024
    }
}

/** Fills the area around a point, as it is visible, on the active layer. */
fun Picture.fill(x: Int, y: Int, color: Int, opacity: Float, pattern: FillPattern): Picture {
    if (x !in 0 until PAINTING_WIDTH || y !in 0 until PAINTING_HEIGHT) return this
    val seen = IntArray(PAINTING_WIDTH * PAINTING_HEIGHT)
    toBitmap().getPixels(seen, 0, PAINTING_WIDTH, 0, 0, PAINTING_WIDTH, PAINTING_HEIGHT)
    val area = Pixels(PAINTING_WIDTH, PAINTING_HEIGHT, seen).area(x, y, tolerance = 48, spread = 2)
    for (i in area.indices) seen[i] = if (area[i]) Color.BLACK else 0
    val paintBitmap = Bitmap.createBitmap(seen, PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
    Canvas(paintBitmap).drawPaint(pattern.paint(color).apply { blendMode = BlendMode.SRC_IN })
    val result = active.tiles.toBitmap()
    Canvas(result).drawBitmap(
        paintBitmap, 0f, 0f,
        Paint().apply {
            alpha = Math.round(opacity * 255)
            if (active.alphaLock) blendMode = BlendMode.SRC_ATOP
        },
    )
    return withPixels(Tiles.of(result))
}

private fun FillPattern.paint(chosen: Int) = Paint(Paint.ANTI_ALIAS_FLAG).also { paint ->
    paint.color = chosen
    val hsv = FloatArray(3).also { Color.colorToHSV(chosen, it) }
    val light = Color.HSVToColor(floatArrayOf(hsv[0], hsv[1] * 0.35f, 1f))
    when (this) {
        FillPattern.PLAIN -> Unit
        FillPattern.RAINBOW -> paint.shader = LinearGradient(
            0f, 0f, 900f, 600f, IntArray(7) { Color.HSVToColor(floatArrayOf((hsv[0] + it * 60f) % 360, 0.7f, 1f)) }, null,
            Shader.TileMode.REPEAT,
        )
        FillPattern.STRIPES -> paint.shader = LinearGradient(
            0f, 0f, 36f, 36f, intArrayOf(chosen, chosen, light, light), floatArrayOf(0f, 0.5f, 0.5f, 1f), Shader.TileMode.REPEAT,
        )
        FillPattern.DOTS, FillPattern.HEARTS -> {
            val side = 72
            val tile = createBitmap(side, side)
            val canvas = Canvas(tile)
            canvas.drawColor(light)
            for ((x, y) in listOf(18f to 18f, 54f to 54f)) {
                if (this == FillPattern.DOTS) {
                    canvas.drawCircle(x, y, 13f, paint)
                } else {
                    canvas.withTranslation(x, y) {
                        scale(32f, 32f)
                        drawPath(Shapes.of(Tip.HEART), paint)
                    }
                }
            }
            paint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
    }
}

fun Picture.with(effect: Effect): Picture {
    val pixels = Pixels(PAINTING_WIDTH, PAINTING_HEIGHT, active.tiles.toPixels())
    return withPixels(Tiles.of(effect.apply(pixels).argb))
}

/** This layer moved, turned and resized. What leaves the painting is lost. */
fun Tiles.transformed(matrix: Matrix): Tiles {
    val image = createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT)
    Canvas(image).drawBitmap(toBitmap(), matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    return Tiles.of(image)
}
