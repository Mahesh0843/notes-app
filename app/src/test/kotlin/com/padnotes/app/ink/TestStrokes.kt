package com.padnotes.app.ink

import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import com.padnotes.app.editor.Nib
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState

/** A real stroke from x = 100 to [endX], with the height given for each of its 201 points. */
fun testStroke(
    id: String,
    z: Long,
    tools: ToolState = ToolState(),
    pressure: Float = 0.5f,
    endX: Float = 900f,
    nib: Nib = if (tools.tool == Tool.HIGHLIGHTER) Nib.HIGHLIGHTER else Nib.PEN_MEDIUM,
    y: (Int) -> Float,
): PageStroke {
    val inputs = MutableStrokeInputBatch()
    for (i in 0..200) {
        inputs.add(InputToolType.STYLUS, 100f + i * (endX - 100f) / 200, y(i), i * 4L, pressure = pressure)
    }
    val style = tools.style!!
    return PageStroke(id, z, nib, Stroke(brushFor(nib, style.color, style.size), inputs))
}

/** A stroke through the given points, as the tests write letters. */
fun penStroke(id: String, z: Long, xs: FloatArray, ys: FloatArray, nib: Nib = Nib.PEN_MEDIUM): PageStroke {
    val inputs = MutableStrokeInputBatch()
    for (i in xs.indices) inputs.add(InputToolType.STYLUS, xs[i], ys[i], i * 8L, pressure = 0.5f)
    return PageStroke(id, z, nib, Stroke(brushFor(nib, 0xFF1C1B1A.toInt(), 3f), inputs))
}
