package com.padnotes.app.data

import androidx.ink.storage.StrokeInputBatchSerialization
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import androidx.ink.strokes.StrokeInputBatch
import com.padnotes.app.editor.Nib
import com.padnotes.app.ink.PageStroke
import com.padnotes.app.ink.brushFor
import com.padnotes.app.recognition.PenPath
import com.padnotes.app.recognition.thinned
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Thrown for a stroke this version cannot read. The stored data is left as it is. */
class UnreadableStroke(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Converts strokes to and from the database.
 *
 * Format 1: `points` is the ink library's encoding of the pen input, and the brush name is the key of a
 * [Nib]. A new way to store points needs format 2, with format 1 still read. A new look needs a new nib.
 */
object StrokeCodec {
    private const val FORMAT = 1

    fun encode(pageId: String, stroke: PageStroke, time: Long): StrokeEntity {
        val brush = stroke.stroke.brush
        val points = ByteArrayOutputStream().also { StrokeInputBatchSerialization.encode(stroke.stroke.inputs, it) }
        return StrokeEntity(
            id = stroke.id,
            pageId = pageId,
            zOrder = stroke.zOrder,
            brushFamily = stroke.nib.key,
            colorArgb = brush.colorIntArgb,
            size = brush.size,
            epsilon = brush.epsilon,
            points = points.toByteArray(),
            minX = stroke.bounds?.left ?: 0f,
            minY = stroke.bounds?.top ?: 0f,
            maxX = stroke.bounds?.right ?: 0f,
            maxY = stroke.bounds?.bottom ?: 0f,
            formatVersion = FORMAT,
            createdAt = time,
        )
    }

    fun decode(row: StrokeEntity): PageStroke = read(row) { nib, inputs ->
        val brush = brushFor(nib, row.colorArgb, row.size, row.epsilon)
        PageStroke(row.id, row.zOrder, nib, Stroke(brush, inputs))
    }

    /** Only where the pen went, which is much quicker than [decode]. Null for a stroke without points. */
    fun path(row: StrokeEntity): Pair<Nib, PenPath>? = read(row) { nib, inputs ->
        val point = StrokeInput()
        val xs = FloatArray(inputs.size)
        val ys = FloatArray(inputs.size)
        for (i in 0 until inputs.size) {
            inputs.populate(i, point)
            xs[i] = point.x
            ys[i] = point.y
        }
        val (fewerXs, fewerYs) = thinned(xs, ys)
        if (inputs.isEmpty()) null else nib to PenPath(row.id, fewerXs, fewerYs)
    }

    private inline fun <T> read(row: StrokeEntity, use: (Nib, StrokeInputBatch) -> T): T {
        if (row.formatVersion != FORMAT) throw UnreadableStroke("format ${row.formatVersion}")
        val nib = Nib.entries.find { it.key == row.brushFamily }
            ?: throw UnreadableStroke("brush ${row.brushFamily}")
        try {
            return use(nib, StrokeInputBatchSerialization.decode(ByteArrayInputStream(row.points)))
        } catch (e: Exception) {
            throw UnreadableStroke("damaged stroke ${row.id}", e)
        }
    }
}
