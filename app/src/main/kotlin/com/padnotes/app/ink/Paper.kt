package com.padnotes.app.ink

import android.graphics.Canvas
import android.graphics.Paint
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate

/** Draws a page's paper onto a canvas that is already scaled to page units. */
object Paper {
    private const val COLOR = 0xFFFFFFFF.toInt()
    private const val PRINT = 0x665C7399
    private const val LINE_SPACING = 38f // 8 mm on A4
    private const val TOP_MARGIN = 114f
    private const val SQUARE = 24f // 5 mm on A4

    private val fill = Paint().apply { color = COLOR }
    internal val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PRINT
        strokeWidth = 0.9f
    }
    internal val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PRINT or 0x33000000
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }

    private val prints = HashMap<Pair<PaperTemplate, PageSize>, FloatArray>()

    fun draw(canvas: Canvas, size: PageSize, template: PaperTemplate) {
        canvas.drawRect(0f, 0f, size.width, size.height, fill)
        val print = printOf(size, template)
        when (template) {
            PaperTemplate.BLANK -> Unit
            PaperTemplate.RULED, PaperTemplate.GRID -> canvas.drawLines(print, line)
            PaperTemplate.DOTTED -> canvas.drawPoints(print, dot)
        }
    }

    /** Points for dotted paper, otherwise the ends of lines: x and y in turn. */
    internal fun printOf(size: PageSize, template: PaperTemplate): FloatArray =
        synchronized(prints) { prints.getOrPut(template to size) { print(template, size) } }

    private fun print(template: PaperTemplate, size: PageSize): FloatArray {
        val xs = steps(SQUARE, SQUARE, size.width)
        val ys = steps(SQUARE, SQUARE, size.height)
        return when (template) {
            PaperTemplate.BLANK -> emptyList()
            PaperTemplate.RULED -> steps(TOP_MARGIN, LINE_SPACING, size.height).flatMap { listOf(0f, it, size.width, it) }
            PaperTemplate.GRID ->
                xs.flatMap { listOf(it, 0f, it, size.height) } + ys.flatMap { listOf(0f, it, size.width, it) }
            PaperTemplate.DOTTED -> ys.flatMap { y -> xs.flatMap { x -> listOf(x, y) } }
        }.toFloatArray()
    }

    private fun steps(from: Float, by: Float, until: Float) =
        generateSequence(from) { it + by }.takeWhile { it < until }.toList()
}
