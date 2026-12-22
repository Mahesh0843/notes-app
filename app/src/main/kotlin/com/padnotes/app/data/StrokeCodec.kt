package com.padnotes.app.data

import androidx.ink.storage.StrokeInputBatchSerialization
import androidx.ink.strokes.Stroke
import com.padnotes.app.editor.Tool
import com.padnotes.app.ink.PageStroke
import com.padnotes.app.ink.brushFor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Thrown for a stroke this version cannot read. The stored data is left as it is. */
class UnreadableStroke(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Converts strokes to and from the database.
 *
 * Format 1: `points` is the ink library's encoding of the pen input, and the brush names below stand for
 * version V1 of its stock brushes. Anything that changes either needs format 2, with format 1 still read.
 */
object StrokeCodec {
    private const val FORMAT = 1
    private val NAMES = mapOf(Tool.PEN to "pen", Tool.HIGHLIGHTER to "highlighter")

    fun encode(pageId: String, stroke: PageStroke, time: Long): StrokeEntity {
        val brush = stroke.stroke.brush
        val points = ByteArrayOutputStream().also { StrokeInputBatchSerialization.encode(stroke.stroke.inputs, it) }
        return StrokeEntity(
            id = stroke.id,
            pageId = pageId,
            zOrder = stroke.zOrder,
            brushFamily = NAMES.getValue(stroke.tool),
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

    fun decode(row: StrokeEntity): PageStroke {
        if (row.formatVersion != FORMAT) throw UnreadableStroke("format ${row.formatVersion}")
        val tool = NAMES.entries.firstOrNull { it.value == row.brushFamily }?.key
            ?: throw UnreadableStroke("brush ${row.brushFamily}")
        try {
            val inputs = StrokeInputBatchSerialization.decode(ByteArrayInputStream(row.points))
            val brush = brushFor(tool, row.colorArgb, row.size, row.epsilon)
            return PageStroke(row.id, row.zOrder, tool, Stroke(brush, inputs))
        } catch (e: Exception) {
            throw UnreadableStroke("damaged stroke ${row.id}", e)
        }
    }
}
