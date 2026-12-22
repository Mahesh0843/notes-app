package com.padnotes.app.paint

import android.graphics.BlendMode
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.createBitmap

/** How a layer mixes with those below. [key] is stored, so it must not change. */
enum class LayerBlend(val key: String, val mode: BlendMode) {
    NORMAL("normal", BlendMode.SRC_OVER),
    MULTIPLY("multiply", BlendMode.MULTIPLY),
    SCREEN("screen", BlendMode.SCREEN),
    OVERLAY("overlay", BlendMode.OVERLAY),
    ADD("add", BlendMode.PLUS),
    DARKEN("darken", BlendMode.DARKEN),
    LIGHTEN("lighten", BlendMode.LIGHTEN),
    DIFFERENCE("difference", BlendMode.DIFFERENCE),
}

/** What a layer is called. Ordinary layers are numbered. */
enum class LayerKind(val key: String) { PAINT("paint"), LINES("lines"), PHOTO("photo") }

data class Layer(
    val id: Int,
    val kind: LayerKind = LayerKind.PAINT,
    val visible: Boolean = true,
    /** 0 to 1. */
    val opacity: Float = 1f,
    val blend: LayerBlend = LayerBlend.NORMAL,
    /** Only what is already painted can be painted over. */
    val alphaLock: Boolean = false,
    val tiles: Tiles = Tiles.EMPTY,
)

/** Everything about a painting at one moment. Every change makes a new one; the old ones are the undo history. */
data class Picture(val paper: Int, val layers: List<Layer>, val activeId: Int) {
    val active: Layer get() = layers.first { it.id == activeId }
    val canAddLayer get() = layers.size < MAX_LAYERS

    fun changeLayer(id: Int, change: Layer.() -> Layer) =
        copy(layers = layers.map { if (it.id == id) it.change() else it })

    fun withPixels(tiles: Tiles) = changeLayer(activeId) { copy(tiles = tiles) }

    /** Adds a layer above the active one and makes it active. */
    fun addLayer(kind: LayerKind = LayerKind.PAINT, tiles: Tiles = Tiles.EMPTY): Picture =
        insertAboveActive(Layer(nextId(), kind, tiles = tiles))

    fun duplicateLayer(): Picture = insertAboveActive(active.copy(id = nextId()))

    private fun insertAboveActive(layer: Layer): Picture {
        if (!canAddLayer) return this
        val at = layers.indexOfFirst { it.id == activeId } + 1
        return copy(layers = layers.take(at) + layer + layers.drop(at), activeId = layer.id)
    }

    private fun nextId() = layers.maxOf { it.id } + 1

    /** A painting always has at least one layer. */
    fun deleteLayer(): Picture {
        if (layers.size == 1) return withPixels(Tiles.EMPTY)
        val at = layers.indexOfFirst { it.id == activeId }
        val rest = layers.filter { it.id != activeId }
        return copy(layers = rest, activeId = rest[(at - 1).coerceAtLeast(0)].id)
    }

    /** [by] is positive to move the active layer up. */
    fun moveLayer(by: Int): Picture {
        val from = layers.indexOfFirst { it.id == activeId }
        val to = (from + by).coerceIn(layers.indices)
        return copy(layers = layers.toMutableList().apply { add(to, removeAt(from)) })
    }

    val canMergeDown get() = layers.indexOfFirst { it.id == activeId } > 0

    /** Paints the active layer into the one below, which keeps its own settings. */
    fun mergeDown(): Picture {
        if (!canMergeDown) return this
        val at = layers.indexOfFirst { it.id == activeId }
        val below = layers[at - 1]
        val image = below.tiles.toBitmap()
        if (active.visible) active.tiles.draw(Canvas(image), active.paint())
        val merged = below.copy(tiles = Tiles.of(image))
        return copy(layers = layers.take(at - 1) + merged + layers.drop(at + 1), activeId = merged.id)
    }

    /** Paper and all visible layers. */
    fun draw(canvas: Canvas) {
        canvas.drawColor(paper)
        for (layer in layers) if (layer.visible) layer.tiles.draw(canvas, layer.paint())
    }

    fun toBitmap(width: Int = PAINTING_WIDTH): Bitmap {
        val image = createBitmap(width, width * PAINTING_HEIGHT / PAINTING_WIDTH)
        val scale = width.toFloat() / PAINTING_WIDTH
        val canvas = Canvas(image)
        if (scale == 1f) {
            draw(canvas)
        } else {
            // Blend modes need every layer at the same scale, and scaling whole images avoids seams between tiles.
            canvas.scale(scale, scale)
            canvas.drawBitmap(toBitmap(), 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return image
    }

    fun bytesBeyond(other: Picture?): Long =
        layers.sumOf { layer -> layer.tiles.bytesBeyond(other?.layers?.find { it.id == layer.id }?.tiles) }

    companion object {
        const val MAX_LAYERS = 10
        fun blank(paper: Int) = Picture(paper, listOf(Layer(1)), 1)
    }
}

fun Layer.paint() = Paint(Paint.FILTER_BITMAP_FLAG).also {
    it.alpha = Math.round(opacity * 255)
    it.blendMode = blend.mode
}
