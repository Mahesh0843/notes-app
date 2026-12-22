package com.padnotes.app.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View.MeasureSpec
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
import com.padnotes.app.editor.Viewport
import com.padnotes.app.editor.ViewportLimits
import java.io.File
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Real strokes, drawn by the real ink library into a bitmap. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InkRenderingTest {
    private val document = PageDocument()
    private val limits = ViewportLimits(1_000f, 1_000f, 0f, PageSize.A4)

    private fun stroke(tools: ToolState, pressure: Float = 0.5f, y: (Int) -> Float): Stroke {
        val inputs = MutableStrokeInputBatch()
        for (i in 0..200) {
            inputs.add(InputToolType.STYLUS, 100f + i * 4, y(i), i * 4L, pressure = pressure)
        }
        return Stroke(tools.toBrush(), inputs)
    }

    private fun draw(viewport: Viewport): Bitmap {
        val view = DryInkView(RuntimeEnvironment.getApplication(), document)
        val size = MeasureSpec.makeMeasureSpec(1_000, MeasureSpec.EXACTLY)
        view.measure(size, size)
        view.layout(0, 0, 1_000, 1_000)
        view.show(viewport, limits, moving = false)
        return Bitmap.createBitmap(1_000, 1_000, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    private fun Bitmap.inkHeightAt(x: Int) = (0 until height).count { Color.luminance(getPixel(x, it)) < 0.5f }

    @Test
    fun `finished stroke appears where it was written, at any zoom`() {
        document.append(listOf(stroke(ToolState()) { 300f }))
        assertTrue(Color.luminance(draw(Viewport(1f, 0f, 0f)).getPixel(500, 300)) < 0.2f)
        val zoomed = draw(Viewport(2f, -500f, -100f))
        assertTrue(Color.luminance(zoomed.getPixel(500, 500)) < 0.2f)
        assertEquals(Color.WHITE, zoomed.getPixel(500, 300))
    }

    @Test
    fun `hard pressure draws a wider line`() {
        val thick = ToolState().withStyle { copy(size = 4.5f) }
        document.append(listOf(stroke(thick, pressure = 0.2f) { 200f }))
        val light = draw(Viewport(4f, -1_000f, -400f)).inkHeightAt(500)
        document.clear()
        document.append(listOf(stroke(thick, pressure = 1f) { 200f }))
        val hard = draw(Viewport(4f, -1_000f, -400f)).inkHeightAt(500)
        assertTrue("light=$light hard=$hard", hard > light * 1.2)
    }

    @Test
    fun `highlighter lets writing show through`() {
        document.append(listOf(stroke(ToolState()) { 300f }))
        document.append(listOf(stroke(ToolState(tool = Tool.HIGHLIGHTER)) { 300f }))
        val page = draw(Viewport(1f, 0f, 0f))
        assertTrue(Color.luminance(page.getPixel(500, 300)) < 0.4f)
        val beside = page.getPixel(500, 307)
        assertNotEquals(Color.WHITE, beside)
        assertTrue(Color.luminance(beside) > 0.5f)
    }

    @Test
    fun `clearing removes all ink`() {
        document.append(listOf(stroke(ToolState()) { 300f }))
        document.clear()
        assertEquals(Color.WHITE, draw(Viewport(1f, 0f, 0f)).getPixel(500, 300))
    }

    @Test
    fun `sample page`() {
        ToolState.colorsOf(Tool.PEN).forEachIndexed { i, color ->
            val tools = ToolState().withStyle { copy(color = color.argb, size = ToolState.sizesOf(Tool.PEN)[i % 3]) }
            document.append(listOf(stroke(tools) { 150f + i * 120 + 40 * sin(it / 9f) }))
        }
        ToolState.colorsOf(Tool.HIGHLIGHTER).forEachIndexed { i, color ->
            val tools = ToolState(tool = Tool.HIGHLIGHTER).withStyle { copy(color = color.argb) }
            document.append(listOf(stroke(tools) { 150f + i * 120 }))
        }
        val file = File("build/screenshots/ink.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { draw(Viewport(1f, 0f, 0f)).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
