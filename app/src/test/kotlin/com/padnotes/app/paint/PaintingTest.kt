package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaintingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val painter = Painter(Random(1))
    private val red = StrokeStyle(PaintBrush.PEN, Color.RED, 40f)

    private fun Picture.line(style: StrokeStyle, x1: Float, y1: Float, x2: Float, y2: Float): Picture {
        painter.start(0, style, active, x1, y1, 1f)
        for (i in 1..20) painter.move(0, x1 + (x2 - x1) * i / 20, y1 + (y2 - y1) * i / 20, 1f)
        assertTrue(painter.finish(0))
        return withPixels(painter.result(active.tiles))
    }

    private fun Picture.at(x: Int, y: Int) = toBitmap().getPixel(x, y)
    private val blank = Picture.blank(Color.WHITE)
    private val lined = blank.line(red, 300f, 300f, 900f, 300f)

    @Test
    fun `a stroke is painted across tiles and shares the tiles it does not touch`() {
        assertEquals(Color.RED, lined.at(300, 300))
        assertEquals(Color.RED, lined.at(512, 300)) // Where two tiles meet
        assertEquals(Color.WHITE, lined.at(600, 340))
        val more = lined.line(red, 1_500f, 1_200f, 1_600f, 1_200f)
        assertTrue(more.bytesBeyond(lined) <= 4L * 256 * 256 * 4)
        assertEquals(Color.WHITE, lined.at(1_550, 1_200)) // The earlier picture is untouched, for undo
    }

    @Test
    fun `erasing one layer shows the one below`() {
        val two = lined.addLayer().line(red.copy(color = Color.BLUE), 300f, 300f, 900f, 300f)
        assertEquals(Color.BLUE, two.at(600, 300))
        assertEquals(Color.RED, two.line(red.copy(brush = PaintBrush.ERASER), 300f, 300f, 900f, 300f).at(600, 300))
    }

    @Test
    fun `the preview of a stroke looks like the result`() {
        for (brush in listOf(PaintBrush.MARKER, PaintBrush.ERASER, PaintBrush.SMUDGE, PaintBrush.AIRBRUSH)) {
            val layer = lined.active.copy(opacity = 0.7f)
            painter.start(0, red.copy(brush = brush, color = Color.BLUE, size = 90f), layer, 400f, 200f, 1f)
            painter.move(0, 500f, 400f, 1f)
            val preview = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888)
            // Without finish: the last piece of the way is only painted then.
            painter.drawPreview(android.graphics.Canvas(preview), layer)
            val result = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888)
            painter.result(layer.tiles).draw(android.graphics.Canvas(result), layer.paint())
            for (y in 200..400 step 20) {
                for (x in 380..520 step 20) {
                    assertTrue("$brush at $x,$y", Pixels.difference(preview.getPixel(x, y), result.getPixel(x, y)) <= 3)
                }
            }
        }
    }

    @Test
    fun `alpha lock keeps paint inside what is there`() {
        val locked = lined.changeLayer(1) { copy(alphaLock = true) }.line(red.copy(color = Color.BLUE), 600f, 200f, 600f, 400f)
        assertEquals(Color.BLUE, locked.at(600, 300))
        assertEquals(Color.WHITE, locked.at(600, 230))
    }

    @Test
    fun `symmetry repeats a stroke around the middle`() {
        val image = blank.line(red.copy(symmetry = Symmetry.MIRROR), 300f, 300f, 400f, 300f)
        assertEquals(Color.RED, image.at(PAINTING_WIDTH - 350, 300))
        val four = blank.line(red.copy(symmetry = Symmetry.FOUR), 300f, 300f, 400f, 300f)
        assertEquals(Color.RED, four.at(350, PAINTING_HEIGHT - 300))
        assertEquals(24, Symmetry.MANDALA.copies.size)
    }

    @Test
    fun `fill stops at lines and stays below them`() {
        val lines = blank.line(red, 300f, 300f, 900f, 300f).line(red, 900f, 300f, 900f, 900f)
            .line(red, 900f, 900f, 300f, 900f).line(red, 300f, 900f, 300f, 300f).active.tiles
        val page = Picture(Color.WHITE, listOf(Layer(1), Layer(2, LayerKind.LINES, blend = LayerBlend.MULTIPLY, tiles = lines)), 1)
        val filled = page.fill(600, 600, Color.YELLOW, 1f, FillPattern.PLAIN)
        assertEquals(Color.YELLOW, filled.at(600, 600))
        assertEquals(Color.YELLOW, filled.at(325, 600)) // Right up to the line
        assertEquals(Color.RED, filled.at(300, 600))
        assertEquals(Color.WHITE, filled.at(200, 600))
        assertSame(lines, filled.layers[1].tiles)
        val outside = page.fill(5, 5, Color.GREEN, 1f, FillPattern.HEARTS)
        assertEquals(Color.WHITE, outside.at(600, 600))
        assertNotEquals(Color.WHITE, outside.at(100, 100))
    }

    @Test
    fun `layers can be added, moved, merged and deleted`() {
        val two = lined.addLayer().line(red.copy(color = Color.BLUE), 600f, 200f, 600f, 400f)
        assertEquals(Color.BLUE, two.at(600, 300))
        assertEquals(Color.RED, two.moveLayer(-1).at(600, 300))
        val multiplied = two.changeLayer(two.activeId) { copy(blend = LayerBlend.MULTIPLY) }
        assertEquals(Color.BLACK, multiplied.at(600, 300))
        val merged = multiplied.mergeDown()
        assertEquals(1, merged.layers.size)
        assertEquals(Color.BLACK, merged.at(600, 300))
        assertEquals(1, two.deleteLayer().activeId)
        assertEquals(1, lined.deleteLayer().layers.size)
        var many = blank
        repeat(20) { many = many.addLayer() }
        assertEquals(Picture.MAX_LAYERS, many.layers.size)
        assertEquals(Picture.MAX_LAYERS, many.layers.map { it.id }.distinct().size)
    }

    @Test
    fun `several fingers make one change`() {
        val changes = ArrayList<Picture>()
        val session = PaintSession(blank) { changes += it }
        val p = session.painter
        p.start(0, red, session.picture.active, 100f, 100f, 1f)
        p.start(1, red, session.picture.active, 1_000f, 1_000f, 1f)
        p.move(0, 200f, 100f, 1f)
        p.move(1, 1_100f, 1_000f, 1f)
        assertFalse(p.finish(0))
        assertTrue(p.finish(1))
        val tiles = p.result(session.picture.active.tiles)
        session.change { withPixels(tiles) }
        assertEquals(1, changes.size)
        assertEquals(Color.RED, session.picture.at(150, 100))
        assertEquals(Color.RED, session.picture.at(1_050, 1_000))
        session.undo()
        assertEquals(Color.WHITE, session.picture.at(150, 100))
    }

    @Test
    fun `a slider makes one undo step and choosing a layer none`() {
        val session = PaintSession(lined.addLayer()) {}
        for (i in 1..9) session.adjust("opacity") { changeLayer(1) { copy(opacity = i / 10f) } }
        session.stopAdjusting()
        session.selectLayer(1)
        assertEquals(1, session.picture.activeId)
        session.undo()
        assertEquals(1f, session.picture.layers[0].opacity)
        assertFalse(session.state.value.canUndo)
    }

    @Test
    fun `nothing else changes the painting during longer work`() = runBlocking {
        val session = PaintSession(lined.addLayer()) {}
        session.work { before ->
            session.change { addLayer() }
            session.selectLayer(1)
            session.undo()
            before.copy(paper = Color.BLACK)
        }
        assertEquals(2, session.picture.layers.size)
        assertEquals(2, session.picture.activeId)
        assertEquals(Color.BLACK, session.picture.paper)
        session.undo()
        assertEquals(Color.WHITE, session.picture.paper)
    }

    @Test
    fun `a closed painting can be opened and saved again`() = runBlocking {
        val store = store()
        val id = store.create("A", PaintingKind.STUDIO, blank)
        store.save(id, lined)
        store.close(id)
        val again = store.load(id)
        assertArrayEquals(pixels(lined), pixels(again))
        store.save(id, again.copy(paper = Color.BLACK))
        store.flush()
        assertEquals(Color.RED, store().load(id).at(600, 300))
    }

    @Test
    fun `a layer can be moved`() {
        val moved = lined.withPixels(lined.active.tiles.transformed(Matrix().apply { setTranslate(0f, 500f) }))
        assertEquals(Color.RED, moved.at(600, 800))
        assertEquals(Color.WHITE, moved.at(600, 300))
    }

    // Storage

    private val directory by lazy { folder.newFolder() }
    private fun store() = PaintingStore(directory, CoroutineScope(SupervisorJob()), Dispatchers.IO)
    private fun pixels(picture: Picture) = picture.toBitmap().let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) } }

    @Test
    fun `a painting comes back exactly as it was`() = runBlocking {
        val picture = lined.addLayer().line(StrokeStyle(PaintBrush.AIRBRUSH, Color.BLUE, 200f), 300f, 500f, 900f, 500f)
            .changeLayer(2) { copy(opacity = 0.4f, blend = LayerBlend.MULTIPLY, alphaLock = true) }.addLayer().changeLayer(3) { copy(visible = false) }
        val first = store()
        val id = first.create("Cat", PaintingKind.PLAY, blank)
        first.save(id, picture)
        first.flush()
        assertTrue(first.unsaved.value.isEmpty())
        val second = store()
        second.refresh()
        assertEquals(listOf("Cat" to PaintingKind.PLAY), second.paintings.value!!.map { it.name to it.kind })
        val loaded = second.load(id)
        assertArrayEquals(pixels(picture), pixels(loaded))
        assertEquals(picture.layers.map { it.copy(tiles = Tiles.EMPTY) }, loaded.layers.map { it.copy(tiles = Tiles.EMPTY) })
        assertEquals(picture.activeId, loaded.activeId)
    }

    @Test
    fun `saving writes changed layers only and removes old files`() = runBlocking {
        val store = store()
        val two = lined.addLayer().line(red, 300f, 700f, 900f, 700f)
        val id = store.create("A", PaintingKind.STUDIO, two)
        val files = { File(directory, id).list()!!.filter { it.startsWith("layer-") }.toSet() }
        val before = files()
        assertEquals(2, before.size)
        store.save(id, two.line(red, 300f, 900f, 900f, 900f))
        store.flush()
        val after = files()
        assertEquals(2, after.size)
        assertEquals(1, (before intersect after).size)
    }

    @Test
    fun `a painting with a missing layer is not opened, so that saving cannot lose it`() {
        runBlocking {
            val store = store()
            val id = store.create("A", PaintingKind.STUDIO, lined)
            File(directory, id).listFiles()!!.first { it.name.startsWith("layer-") }.writeText("broken")
            assertThrows(IOException::class.java) { runBlocking { store().load(id) } }
        }
    }

    @Test
    fun `a failed save is reported, kept and tried again`() = runBlocking {
        val store = store()
        val id = store.create("A", PaintingKind.STUDIO, blank)
        val description = File(directory, "$id/painting.json")
        val content = description.readText()
        description.writeText("broken")
        store.save(id, lined)
        store.flush()
        assertTrue(store.failed.value)
        assertEquals(setOf(id), store.unsaved.value)
        description.writeText(content)
        withTimeout(10_000) { store.unsaved.first { it.isEmpty() } }
        assertFalse(store.failed.value)
        assertEquals(Color.RED, store().load(id).at(600, 300))
    }

    @Test
    fun `rename, move, duplicate and delete`() = runBlocking {
        val store = store()
        val id = store.create("A", PaintingKind.PLAY, lined)
        store.rename(id, "B")
        store.setKind(id, PaintingKind.STUDIO)
        store.duplicate(id, "Copy")
        assertEquals(setOf("B", "Copy"), store.paintings.value!!.map { it.name }.toSet())
        assertTrue(store.paintings.value!!.all { it.kind == PaintingKind.STUDIO })
        store.delete(id)
        val copy = store.paintings.value!!.single()
        assertArrayEquals(pixels(lined), pixels(store.load(copy.id)))
    }

    @Test
    fun `the time-lapse never keeps too many pictures`() {
        val timelapse = Timelapse(folder.newFolder())
        val directory = folder.newFolder()
        for (i in 1..Timelapse.MAX_FRAMES) File(directory, "%07d.jpg".format(i)).writeText("x")
        val full = Timelapse(directory)
        full.add(blank)
        assertEquals(Timelapse.MAX_FRAMES / 2 + 1, full.frames.size)
        assertEquals("0000401.jpg", full.frames.last().name)
        timelapse.add(blank)
        assertEquals(1, timelapse.frames.size)
    }

    @Test
    fun `notes start and end quietly`() {
        for (note in 0 until Music.NOTES) {
            val sound = Music.tone(note)
            assertEquals(0, sound.first().toInt())
            assertTrue(sound.takeLast(50).all { it in -200..200 })
        }
    }
}
