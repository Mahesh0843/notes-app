package com.padnotes.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import androidx.core.graphics.createBitmap
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.padnotes.app.editor.Area
import com.padnotes.app.ink.Paper
import com.padnotes.app.pdf.PdfStore

/** The page as a picture with [scale] pixels per page unit, cut off at [maxHeight]. */
suspend fun LoadedPage.toBitmap(scale: Float, pdfs: PdfStore, maxHeight: Float = Float.MAX_VALUE): Bitmap {
    val height = minOf(size.height, maxHeight)
    val image = if (pdf != null) {
        pdfs.draw(pdf, size, Area(0f, 0f, size.width, height), scale)
    } else {
        createBitmap((size.width * scale).toInt(), (height * scale).toInt())
    }
    val canvas = Canvas(image)
    canvas.scale(scale, scale)
    if (pdf == null) Paper.draw(canvas, size, template)
    val renderer = CanvasStrokeRenderer.create()
    val matrix = Matrix().apply { setScale(scale, scale) }
    for (stroke in strokes) renderer.draw(canvas, stroke.stroke, matrix)
    return image
}
