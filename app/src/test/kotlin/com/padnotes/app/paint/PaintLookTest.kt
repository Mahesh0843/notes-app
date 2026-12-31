package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.File
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Draws with every brush and effect. The pictures in build/screenshots are for looking at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaintLookTest {
    private val painter = Painter(Random(1))

    private fun Layer.stroke(style: StrokeStyle, x: Float, y: Float, width: Float = 600f, height: Float = 60f): Layer {
        painter.start(0, style, this, x, y, 0.1f)
        for (i in 1..40) {
            val t = i / 40f
            painter.move(0, x + width * t, y + height * sin(t * 6.28f), sin(t * 3.14f))
        }
        painter.finish(0)
        return copy(tiles = painter.result(tiles))
    }

    private fun save(name: String, picture: Picture) {
        File("build/screenshots").mkdirs()
        File("build/screenshots/$name.png").outputStream().use { picture.toBitmap(1_152).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `every brush leaves paint`() {
        var layer = Layer(1)
        val label = Paint().apply { textSize = 28f; color = Color.GRAY }
        val names = Picture.blank(Color.WHITE).toBitmap()
        PaintBrush.entries.filter { it.group != BrushGroup.TOOL }.forEachIndexed { i, brush ->
            val x = 60f + i % 4 * 570
            val y = 110f + i / 4 * 165
            val before = layer.tiles
            layer = layer.stroke(StrokeStyle(brush, 0xFF1E6FD9.toInt(), brush.size), x, y, 430f, 40f)
            assertFalse(brush.name, layer.tiles.bytesBeyond(before) == 0L)
            Canvas(names).drawText(brush.name, x, y - 75, label)
        }
        save("brushes", Picture(Color.WHITE, listOf(Layer(2, tiles = Tiles.of(names)), layer), 1))
        save("brushes-dark", Picture(0xFF15151F.toInt(), listOf(layer), 1))
    }

    @Test
    fun `symmetry, smudge and erase`() {
        var layer = Layer(1)
        val style = StrokeStyle(PaintBrush.RAINBOW_NEON, Color.RED, 24f, symmetry = Symmetry.KALEIDOSCOPE)
        layer = layer.stroke(style, 1_180f, 700f, 300f, 200f).stroke(style.copy(brush = PaintBrush.HEARTS, size = 60f), 1_200f, 300f, 200f, 90f)
        layer = layer.stroke(StrokeStyle(PaintBrush.OIL, Color.BLUE, 80f), 60f, 1_300f)
            .stroke(StrokeStyle(PaintBrush.OIL, Color.YELLOW, 80f), 60f, 1_380f)
        for (i in 0..4) {
            painter.start(0, StrokeStyle(PaintBrush.SMUDGE, 0, 70f), layer, 120f + i * 100, 1_200f, 1f)
            painter.move(0, 120f + i * 100, 1_350f, 1f)
            painter.move(0, 120f + i * 100, 1_480f, 1f)
            painter.finish(0)
            layer = layer.copy(tiles = painter.result(layer.tiles))
        }
        layer = layer.stroke(StrokeStyle(PaintBrush.ERASER, 0, 30f), 60f, 1_340f)
        save("symmetry", Picture(0xFF15151F.toInt(), listOf(layer), 1))
    }

    @Test
    fun `every effect`() {
        var layer = Layer(1)
        layer = layer.stroke(StrokeStyle(PaintBrush.OIL, 0xFFE8505B.toInt(), 200f), 300f, 500f, 1_600f, 200f)
            .stroke(StrokeStyle(PaintBrush.RAINBOW, Color.RED, 120f), 300f, 1_000f, 1_600f, 200f)
            .stroke(StrokeStyle(PaintBrush.FLOWERS, Color.RED, 200f), 300f, 750f, 1_600f, 200f)
        val sheet = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        val label = Paint().apply { textSize = 30f }
        Effect.entries.forEachIndexed { i, effect ->
            val start = System.nanoTime()
            val done = effect.apply(Pixels(PAINTING_WIDTH, PAINTING_HEIGHT, layer.tiles.toPixels()))
            println("effect ${effect.name} ${(System.nanoTime() - start) / 1_000_000} ms")
            val image = Picture(Color.WHITE, listOf(Layer(1, tiles = Tiles.of(done.argb))), 1).toBitmap(450)
            canvas.drawBitmap(image, 5f + i % 5 * 460, 50f + i / 5 * 360, null)
            canvas.drawText(effect.name, 10f + i % 5 * 460, 40f + i / 5 * 360, label)
        }
        save("effects", Picture(Color.LTGRAY, listOf(Layer(1, tiles = Tiles.of(sheet))), 1))
    }

    @Test
    fun `every colouring page`() {
        val sheet = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888)
        ColoringPage.entries.forEachIndexed { i, page ->
            val image = Picture(Color.WHITE, listOf(Layer(1, tiles = Tiles.of(page.toBitmap(i)))), 1).toBitmap(450)
            Canvas(sheet).drawBitmap(image, 5f + i % 5 * 460, 5f + i / 5 * 306, null)
        }
        save("coloring", Picture(Color.LTGRAY, listOf(Layer(1, tiles = Tiles.of(sheet))), 1))
    }

    @Test
    fun `every pattern`() {
        val sheet = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888)
        FillPattern.entries.forEachIndexed { i, pattern ->
            val image = Picture.blank(Color.WHITE).fill(10, 10, 0xFFFF2E88.toInt(), 1f, pattern).toBitmap(560)
            assertTrue(pattern.name, (0 until 370 step 10).any { image.getPixel(100, it) != Color.WHITE })
            Canvas(sheet).drawBitmap(image, 5f + i % 4 * 575, 5f + i / 4 * 380, null)
        }
        save("patterns", Picture(Color.LTGRAY, listOf(Layer(1, tiles = Tiles.of(sheet))), 1))
    }

    @Test
    fun `every crazy outline goes around the drawing and leaves the drawing itself alone`() {
        val sheet = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888)
        // Closed lines around a middle that is still empty, as in a drawing that is not coloured in yet.
        val drawing = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888)
        Canvas(drawing).run {
            scale(0.7f, 0.7f, 1_152f, 768f)
            drawBitmap(ColoringPage.FOX.toBitmap(1), 0f, 0f, null)
        }
        val before = Picture(Color.WHITE, listOf(Layer(1, tiles = Tiles.of(drawing))), 1)
        val face = before.toBitmap().getPixel(1_152, 300 + 768 / 4)
        CrazyOutline.entries.forEachIndexed { i, outline ->
            val start = System.nanoTime()
            val after = before.with(outline, 0xFFFF2E88.toInt())
            println("outline ${outline.name} ${(System.nanoTime() - start) / 1_000_000} ms")
            val image = after.toBitmap()
            assertTrue(outline.name, (0 until 300).any { image.getPixel(1_152 - 200, it) != Color.WHITE || image.getPixel(it * 2, 700) != Color.WHITE })
            assertEquals(outline.name, face, image.getPixel(1_152, 300 + 768 / 4))
            assertEquals(outline.name, Color.WHITE, image.getPixel(5, 5))
            Canvas(sheet).drawBitmap(after.toBitmap(740), 10f + i % 3 * 765, 5f + i / 3 * 510, null)
        }
        save("outlines", Picture(Color.LTGRAY, listOf(Layer(1, tiles = Tiles.of(sheet))), 1))
        val empty = Picture.blank(Color.WHITE)
        val full = empty.fill(10, 10, Color.BLUE, 1f, FillPattern.PLAIN)
        for (outline in CrazyOutline.entries) {
            assertSame(empty, empty.with(outline, Color.RED))
            assertSame(full, full.with(outline, Color.RED))
        }
    }
}
