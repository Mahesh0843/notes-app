package com.padnotes.app.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View.MeasureSpec
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.Move
import com.padnotes.app.editor.Nib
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

    private var next = 0L

    private fun write(tools: ToolState, pressure: Float = 0.5f, nib: Nib? = null, y: (Int) -> Float) =
        document.apply(
            Edit(added = listOf(testStroke("s$next", next++, tools, pressure, nib = nib ?: nibOf(tools), y = y))),
        )

    private fun nibOf(tools: ToolState) = if (tools.tool == Tool.HIGHLIGHTER) Nib.HIGHLIGHTER else Nib.PEN_MEDIUM

    private fun clear() = document.apply(Edit(removed = document.strokes.toList()))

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
        write(ToolState()) { 300f }
        assertTrue(Color.luminance(draw(Viewport(1f, 0f, 0f)).getPixel(500, 300)) < 0.2f)
        val zoomed = draw(Viewport(2f, -500f, -100f))
        assertTrue(Color.luminance(zoomed.getPixel(500, 500)) < 0.2f)
        assertEquals(Color.WHITE, zoomed.getPixel(500, 300))
    }

    /** The width of a line of size 4.5, in quarters of a page unit. */
    private fun width(nib: Nib, pressure: Float): Int {
        clear()
        write(ToolState().withStyle { copy(size = 4.5f) }, pressure, nib) { 200f }
        return draw(Viewport(4f, -1_000f, -400f)).inkHeightAt(500)
    }

    @Test
    fun `each pressure setting widens the line over the whole range`() {
        val spread = listOf(Nib.PEN_EVEN, Nib.PEN_LOW, Nib.PEN_MEDIUM, Nib.PEN_HIGH).map { nib ->
            val widths = listOf(0.05f, 0.35f, 0.65f, 0.95f).map { width(nib, it) }
            println("$nib $widths")
            assertEquals("ordinary pressure gives about the chosen width", 18f, width(nib, 0.45f).toFloat(), 2.5f)
            if (nib != Nib.PEN_EVEN) assertEquals("$nib $widths", widths.sorted().distinct(), widths)
            widths.last() - widths.first()
        }
        assertEquals("even lines", 0, spread.first())
        assertEquals("$spread", spread.sorted().distinct(), spread)
    }

    @Test
    fun `strokes from older versions keep their look`() {
        assertEquals(width(Nib.PEN_CLASSIC, 0.1f), width(Nib.PEN_CLASSIC, 0.75f))
        assertTrue(width(Nib.PEN_CLASSIC, 1f) > width(Nib.PEN_CLASSIC, 0.75f) * 1.2)
    }

    @Test
    fun `the new pens replace nothing but the use of pressure`() {
        val classic = brushFor(Nib.PEN_CLASSIC, 0, 1f).family.coats.single().tip.behaviors
        assertEquals(1, classic.count { "NORMALIZED_PRESSURE" in it.toString() })
        assertTrue("NORMALIZED_PRESSURE" in classic.last().toString())
        assertTrue("OPACITY_MULTIPLIER" in classic.first().toString())
    }

    @Test
    fun `dragged ink is shown in its new place only`() {
        write(ToolState()) { 300f }
        write(ToolState()) { 600f }
        val view = DryInkView(RuntimeEnvironment.getApplication(), document)
        val size = MeasureSpec.makeMeasureSpec(1_000, MeasureSpec.EXACTLY)
        view.measure(size, size)
        view.layout(0, 0, 1_000, 1_000)
        view.show(Viewport(1f, 0f, 0f), limits, moving = false)
        view.showDragged(setOf(document.strokes[0].id), Move(1f, 0f, 100f))
        val image = Bitmap.createBitmap(1_000, 1_000, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        assertEquals(Color.WHITE, image.getPixel(500, 300))
        assertTrue(Color.luminance(image.getPixel(500, 400)) < 0.2f)
        assertTrue(Color.luminance(image.getPixel(500, 600)) < 0.2f)
    }

    @Test
    fun `highlighter lets writing show through`() {
        write(ToolState()) { 300f }
        write(ToolState(Tool.HIGHLIGHTER)) { 300f }
        val page = draw(Viewport(1f, 0f, 0f))
        assertTrue(Color.luminance(page.getPixel(500, 300)) < 0.4f)
        val beside = page.getPixel(500, 307)
        assertNotEquals(Color.WHITE, beside)
        assertTrue(Color.luminance(beside) > 0.5f)
    }

    @Test
    fun `clearing removes all ink`() {
        write(ToolState()) { 300f }
        clear()
        assertEquals(Color.WHITE, draw(Viewport(1f, 0f, 0f)).getPixel(500, 300))
    }

    @Test
    fun `sample page`() {
        ToolState().colors.forEachIndexed { i, color ->
            val tools = ToolState().withStyle { copy(color = color.argb, size = ToolState().sizes[i % 3]) }
            write(tools) { 150f + i * 120 + 40 * sin(it / 9f) }
        }
        ToolState(Tool.HIGHLIGHTER).colors.forEachIndexed { i, color ->
            val tools = ToolState(Tool.HIGHLIGHTER).withStyle { copy(color = color.argb) }
            write(tools) { 150f + i * 120 }
        }
        val file = File("build/screenshots/ink.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { draw(Viewport(1f, 0f, 0f)).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
