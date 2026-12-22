package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import kotlin.math.floor

/** The size of every painting, in pixels. Three to two, like the tablet's screen. */
const val PAINTING_WIDTH = 2_304
const val PAINTING_HEIGHT = 1_536

private const val TILE = 256
private const val COLUMNS = PAINTING_WIDTH / TILE
private const val ROWS = PAINTING_HEIGHT / TILE
private const val TILE_BYTES = TILE * TILE * 4L

private fun left(index: Int) = (index % COLUMNS * TILE).toFloat()
private fun top(index: Int) = (index / COLUMNS * TILE).toFloat()

/**
 * The pixels of one layer, in square tiles. Tiles without paint are null. A tile never changes once it is in
 * here, so layers can share tiles, undo costs only what was painted, and saving can run in the background.
 */
class Tiles private constructor(private val tiles: Array<Bitmap?>) {
    val isEmpty get() = tiles.all { it == null }

    /** With [stroke], shows the page as if that stroke was already finished. */
    fun draw(canvas: Canvas, paint: Paint?, stroke: TileBuffer? = null) {
        for (i in tiles.indices) {
            val tile = stroke?.replacing(i) ?: tiles[i] ?: continue
            canvas.drawBitmap(tile, left(i), top(i), paint)
        }
    }

    fun toBitmap(): Bitmap = createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT).also { draw(Canvas(it), null) }

    fun toPixels(): IntArray = toBitmap().run {
        IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    }

    /** A new version with [stroke] painted into it. */
    fun with(stroke: TileBuffer, paint: Paint): Tiles {
        val new = tiles.copyOf()
        for (i in new.indices) {
            val replacing = stroke.replacing(i)
            if (replacing != null) {
                new[i] = replacing.copy(Bitmap.Config.ARGB_8888, true)
                continue
            }
            val added = stroke.added(i) ?: continue
            val tile = new[i]?.copy(Bitmap.Config.ARGB_8888, true) ?: createBitmap(TILE, TILE)
            Canvas(tile).drawBitmap(added, 0f, 0f, paint)
            new[i] = tile
        }
        return Tiles(new)
    }

    /** Memory used by this that [other] does not use as well. */
    fun bytesBeyond(other: Tiles?): Long =
        tiles.indices.count { tiles[it] != null && tiles[it] !== other?.tiles?.get(it) } * TILE_BYTES

    internal operator fun get(index: Int) = tiles[index]

    companion object {
        val EMPTY = Tiles(arrayOfNulls(COLUMNS * ROWS))

        /** Whatever is not covered by [image] stays transparent. */
        fun of(image: Bitmap): Tiles {
            val pixels = IntArray(TILE * TILE)
            return Tiles(
                Array(COLUMNS * ROWS) { i ->
                    val tile = createBitmap(TILE, TILE)
                    Canvas(tile).drawBitmap(image, -left(i), -top(i), null)
                    tile.getPixels(pixels, 0, TILE, 0, 0, TILE, TILE)
                    tile.takeIf { pixels.any { it != 0 } }
                },
            )
        }

        fun of(pixels: IntArray) = of(Bitmap.createBitmap(pixels, PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888))
    }
}

/** Where a stroke is painted until it is finished. Most brushes add to the layer; smudging replaces its tiles. */
class TileBuffer {
    private val tiles = arrayOfNulls<Bitmap>(COLUMNS * ROWS)
    private val canvases = arrayOfNulls<Canvas>(COLUMNS * ROWS)
    private val spare = ArrayList<Bitmap>()

    /** The layer whose tiles are being replaced, if any. */
    private var source: Tiles? = null

    val isEmpty get() = tiles.all { it == null }

    fun begin(replacing: Tiles?) {
        clear()
        source = replacing
    }

    internal fun added(index: Int) = if (source == null) tiles[index] else null
    internal fun replacing(index: Int) = if (source != null) tiles[index] else null

    /** Runs [block] for every tile that the rectangle touches, in the coordinates of the painting. */
    fun paint(l: Float, t: Float, r: Float, b: Float, block: (Canvas) -> Unit) = forTiles(l, t, r, b) { i ->
        if (tiles[i] == null) {
            val tile = spare.removeLastOrNull()?.also { it.eraseColor(0) } ?: createBitmap(TILE, TILE)
            val canvas = Canvas(tile)
            source?.get(i)?.let { canvas.drawBitmap(it, 0f, 0f, null) }
            canvas.translate(-left(i), -top(i))
            tiles[i] = tile
            canvases[i] = canvas
        }
        block(canvases[i]!!)
    }

    /** Draws what is there now onto [canvas], which uses the coordinates of the painting. */
    fun read(canvas: Canvas, l: Float, t: Float, r: Float, b: Float) = forTiles(l, t, r, b) { i ->
        (tiles[i] ?: source?.get(i))?.let { canvas.drawBitmap(it, left(i), top(i), null) }
    }

    fun drawAdded(canvas: Canvas, paint: Paint) {
        for (i in tiles.indices) added(i)?.let { canvas.drawBitmap(it, left(i), top(i), paint) }
    }

    fun clear() {
        for (i in tiles.indices) {
            tiles[i]?.let { spare += it }
            tiles[i] = null
            canvases[i] = null
        }
        source = null
    }

    private inline fun forTiles(l: Float, t: Float, r: Float, b: Float, action: (Int) -> Unit) {
        val firstColumn = floor(l / TILE).toInt().coerceAtLeast(0)
        val lastColumn = floor(r / TILE).toInt().coerceAtMost(COLUMNS - 1)
        val firstRow = floor(t / TILE).toInt().coerceAtLeast(0)
        val lastRow = floor(b / TILE).toInt().coerceAtMost(ROWS - 1)
        for (row in firstRow..lastRow) for (column in firstColumn..lastColumn) action(row * COLUMNS + column)
    }
}
