package com.padnotes.app.ui

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.core.graphics.createBitmap
import androidx.lifecycle.ViewModelProvider
import com.padnotes.app.MainActivity
import com.padnotes.app.R
import com.padnotes.app.paint.DrawingLesson
import com.padnotes.app.paint.FillPattern
import com.padnotes.app.paint.PaintBrush
import com.padnotes.app.paint.PaintSurfaceView
import com.padnotes.app.paint.PaintTool
import com.padnotes.app.paint.PaintingKind
import com.padnotes.app.paint.Picture
import com.padnotes.app.paint.Symmetry
import com.padnotes.app.paint.Tracing
import com.padnotes.app.ui.paint.PaintStart
import com.padnotes.app.ui.paint.PaintViewModel
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class PaintUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val viewModel get() = ViewModelProvider(compose.activity)[PaintViewModel::class.java]
    private val picture: Picture get() = viewModel.open.value!!.session.picture

    private fun capture(name: String) {
        compose.waitForIdle()
        File("build/screenshots").mkdirs()
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots/$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun find(view: View): PaintSurfaceView? = when (view) {
        is PaintSurfaceView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private fun surface(): PaintSurfaceView {
        compose.waitUntil(10_000) { find(compose.activity.window.decorView)?.viewport != null }
        return find(compose.activity.window.decorView)!!
    }

    /** Points are in the painting, from 0 to 1. */
    private fun stroke(tool: Int, vararg points: Pair<Float, Float>) {
        val view = surface()
        val start = SystemClock.uptimeMillis()
        compose.runOnUiThread {
            val v = view.viewport!!
            points.forEachIndexed { i, (x, y) ->
                send(view, start, if (i == 0) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE, tool, v.toViewX(x * 2_304), v.toViewY(y * 1_536))
            }
            val (x, y) = points.last()
            send(view, start, MotionEvent.ACTION_UP, tool, v.toViewX(x * 2_304), v.toViewY(y * 1_536))
        }
        compose.waitForIdle()
    }

    private fun send(view: View, start: Long, action: Int, tool: Int, x: Float, y: Float) {
        val properties = MotionEvent.PointerProperties().apply { id = 0; toolType = tool }
        val coords = MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 0.8f }
        val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, 1, arrayOf(properties), arrayOf(coords), 0, 0, 1f, 1f, 0, 0, 0, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun spiral(x: Float, y: Float, r: Float) =
        Array(60) { i -> Pair(x + r * i / 60 * cos(i / 5f) * 0.67f, y + r * i / 60 * sin(i / 5f)) }

    /** Only what is in view exists in a list that can be scrolled. */
    private fun choose(name: String) {
        compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog())).performScrollToNode(hasText(name))
        compose.onNodeWithText(name).performClick()
    }

    private fun awaitIdle() = compose.waitUntil(20_000) { viewModel.open.value?.session?.busy == false }

    @Test
    fun `painting in the studio`() {
        compose.onNodeWithText("🖌️ Art studio").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nothing painted here yet.").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("New painting").performClick()
        surface()
        val before = picture
        stroke(MotionEvent.TOOL_TYPE_FINGER, 0.2f to 0.2f, 0.4f to 0.4f)
        assertEquals(before, picture) // A finger does not paint unless that is switched on.
        stroke(MotionEvent.TOOL_TYPE_STYLUS, 0.2f to 0.2f, 0.4f to 0.4f)
        assertNotEquals(before, picture)
        compose.onNodeWithContentDescription("Undo").performClick()
        assertTrue(picture.active.tiles.isEmpty)
        viewModel.changeTools { withBrush(PaintBrush.OIL).copy(color = 0xFF1E6FD9.toInt(), symmetry = Symmetry.KALEIDOSCOPE) }
        stroke(MotionEvent.TOOL_TYPE_STYLUS, *spiral(0.62f, 0.4f, 0.25f))
        compose.onNodeWithContentDescription("Layers").performClick()
        compose.onNodeWithContentDescription("Add layer").performClick()
        viewModel.changeTools { withBrush(PaintBrush.RAINBOW_NEON) }
        stroke(MotionEvent.TOOL_TYPE_STYLUS, *spiral(0.5f, 0.75f, 0.2f))
        assertEquals(2, picture.layers.size)
        Thread.sleep(500)
        capture("studio-layers")
        compose.onNodeWithContentDescription("Brush").performClick()
        compose.waitForIdle()
        Thread.sleep(500)
        capture("studio")
        compose.onNodeWithContentDescription("Colour").performClick()
        capture("studio-color")
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Effects").performClick()
        compose.onNodeWithText("Negative").performClick()
        awaitIdle()
        compose.onNodeWithText("Back").performClick()
        compose.waitUntil(10_000) { viewModel.unsaved.value.isEmpty() }
        capture("paintings")
    }

    @Test
    fun `a layer follows the pen exactly, also in several steps`() {
        compose.onNodeWithText("🖌️ Art studio").performClick()
        compose.onNodeWithText("New painting").performClick()
        surface()
        viewModel.changeTools { withBrush(PaintBrush.PIXELS).copy(color = Color.RED).withSize(4f) }
        stroke(MotionEvent.TOOL_TYPE_STYLUS, 0.2f to 0.2f)
        val before = picture.toBitmap()
        viewModel.changeTools { copy(tool = PaintTool.MOVE) }
        stroke(MotionEvent.TOOL_TYPE_STYLUS, 0.5f to 0.5f, 0.6f to 0.5f, 0.7f to 0.6f)
        stroke(MotionEvent.TOOL_TYPE_STYLUS, 0.1f to 0.1f, 0.2f to 0.2f)
        val after = picture.toBitmap()
        fun Bitmap.firstRed(): Pair<Int, Int> {
            for (y in 0 until height) for (x in 0 until width) if (getPixel(x, y) == Color.RED) return x to y
            error("Nothing is red")
        }
        val (x, y) = before.firstRed()
        val (movedX, movedY) = after.firstRed()
        assertEquals(x + 0.3f * 2_304, movedX.toFloat(), 2f)
        assertEquals(y + 0.2f * 1_536, movedY.toFloat(), 2f)
    }

    @Test
    fun `learning to draw step by step`() {
        compose.onNodeWithText("✏️ Learn to draw").performClick()
        compose.onNodeWithText("New drawing").performClick()
        compose.waitForIdle()
        Thread.sleep(1_500)
        val dialog = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File("build/screenshots/learn-start.png").outputStream().use { dialog.compress(Bitmap.CompressFormat.PNG, 100, it) }
        viewModel.changeTools { withBrush(PaintBrush.NEON).copy(symmetry = Symmetry.MANDALA) } // Left over from the studio
        choose("Cat")
        surface()
        awaitHelp()
        assertEquals(PaintBrush.PENCIL, viewModel.tools.value.brush)
        assertEquals(Symmetry.NONE, viewModel.tools.value.symmetry)
        compose.onNodeWithText("Step 1 of 6").assertExists()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Step 2 of 6").assertExists()
        awaitHelp()
        // The lines are shown, but they are not in the drawing.
        assertEquals(Color.WHITE, picture.toBitmap().run { (0 until 1_536).map { getPixel(1_152, it) }.distinct().single() })
        stroke(MotionEvent.TOOL_TYPE_STYLUS, 0.36f to 0.25f, 0.333f to 0.063f, 0.4f to 0.1f, 0.44f to 0.178f)
        compose.onNodeWithText("Example").performClick()
        capture("learn-lesson")
        repeat(4) { compose.onNodeWithText("Next").performClick() }
        compose.onNodeWithText("Finish").performClick()
        compose.onNodeWithText("Well done!").assertExists()
        awaitHelp()
        assertEquals(null, viewModel.help.value!!.lines)
        val id = viewModel.open.value!!.id
        compose.waitUntil(10_000) { viewModel.paintings.value!!.first { it.id == id }.tracing == Tracing.Lesson(DrawingLesson.CAT, 6) }
        compose.onNodeWithText("Back").performClick()
        compose.waitForIdle()
        assertEquals(PaintBrush.NEON, viewModel.tools.value.brush)
    }

    @Test
    fun `drawing over the outline of a photo`() {
        val file = File(compose.activity.cacheDir, "photo.png")
        val photo = System.getenv("PADNOTES_PHOTO")?.let { BitmapFactory.decodeFile(it) } ?: createBitmap(1_200, 900).also {
            val canvas = Canvas(it)
            canvas.drawColor(0xFF9CC9E8.toInt())
            canvas.drawCircle(600f, 450f, 300f, Paint().apply { color = 0xFFB5482E.toInt() })
        }
        file.outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val picker = OneFile(file).apply { attachInfo(compose.activity, ProviderInfo().apply { authority = "photos" }) }
        ShadowContentResolver.registerProviderInternal("photos", picker)
        compose.onNodeWithText("✏️ Learn to draw").performClick()
        // The system's photo picker cannot run here, so this does what it does with the chosen photo.
        var id = ""
        compose.runOnUiThread { viewModel.create("Photo", PaintingKind.LEARN, PaintStart.Trace(Uri.parse("content://photos/1"))) { id = it } }
        waitFor { id.isNotEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Photo").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Photo").performClick()
        surface()
        awaitHelp()
        val normal = viewModel.help.value!!.lines!!
        compose.onNodeWithText("Example").performClick()
        capture("learn-photo")
        compose.onNodeWithText("Detailed").performScrollTo().performClick()
        awaitHelp()
        assertNotEquals(normal, viewModel.help.value!!.lines)
        assertTrue(picture.active.tiles.isEmpty)
        compose.onNodeWithContentDescription("Hide the lines to follow").performClick()
        capture("learn-photo-hidden")
        compose.onNodeWithContentDescription("Show the lines to follow").assertExists()
    }

    /** Hands out [file] like the photo picker does. */
    private class OneFile(private val file: File) : ContentProvider() {
        override fun onCreate() = true
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        override fun getType(uri: Uri) = "image/png"
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    private fun awaitHelp() = waitFor { viewModel.help.value?.working == false }

    /** What the main thread still has to do only happens while waiting for idle. */
    private fun waitFor(condition: () -> Boolean) = compose.waitUntil(20_000) {
        compose.waitForIdle()
        condition()
    }

    @Test
    fun `playing with a colouring page`() {
        compose.onNodeWithText("🦄 Play").performClick()
        compose.onNodeWithText("New painting").performClick()
        compose.waitForIdle()
        Thread.sleep(1_500)
        val dialog = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File("build/screenshots/play-start.png").outputStream().use { dialog.compress(Bitmap.CompressFormat.PNG, 100, it) }
        choose("Cat")
        surface()
        compose.onNodeWithContentDescription("Fill").performScrollTo().performClick()
        viewModel.setColor(0xFFFF8A00.toInt())
        stroke(MotionEvent.TOOL_TYPE_FINGER, 0.5f to 0.25f)
        awaitIdle()
        assertEquals(0xFFFF8A00.toInt(), picture.toBitmap().getPixel(2_304 / 2, 1_536 / 4))
        assertEquals(PaintTool.FILL, viewModel.tools.value.tool)
        compose.onNodeWithContentDescription("Rainbow").performScrollTo().performClick()
        stroke(MotionEvent.TOOL_TYPE_FINGER, *spiral(0.2f, 0.4f, 0.25f)) // Fingers paint here
        compose.onNodeWithContentDescription("Sticker").performScrollTo().performClick()
        stroke(MotionEvent.TOOL_TYPE_FINGER, 0.85f to 0.3f)
        compose.onNodeWithContentDescription("Give me an idea").performClick()
        capture("play")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Ta-da!").performClick()
        compose.mainClock.advanceTimeByFrame() // The click arrives with the next frame.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500)
        val praise = compose.activity.resources.getStringArray(R.array.praise)
        assertTrue(praise.any { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() })
        capture("play-party")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithContentDescription("Wipe clean").performClick()
        assertTrue(picture.active.tiles.isEmpty)
        assertEquals(Color.WHITE, picture.toBitmap().getPixel(2_304 / 2, 1_536 / 4))
    }

    @Test
    fun `drawing a hero with a crazy pen, colours and outline`() {
        compose.onNodeWithText("✏️ Learn to draw").performClick()
        compose.onNodeWithText("New drawing").performClick()
        compose.onNodeWithText("Heroes and anime").assertExists()
        choose("Gecko, the night climber")
        surface()
        awaitHelp()
        compose.onNodeWithText("Step 1 of 7").assertExists()
        repeat(3) { compose.onNodeWithText("Next").performClick() }
        awaitHelp()
        compose.onNodeWithContentDescription("Comic ink").performClick()
        assertEquals(PaintBrush.INK, viewModel.tools.value.brush)
        compose.onNodeWithContentDescription("Colour").performClick()
        compose.onNodeWithText("Neon").performClick()
        compose.onNodeWithContentDescription("Colour #39FF14").performClick()
        assertEquals(0xFF39FF14.toInt(), viewModel.tools.value.color)
        capture("learn-palette")
        stroke(MotionEvent.TOOL_TYPE_STYLUS, *spiral(0.5f, 0.31f, 0.17f))
        compose.onNodeWithText("Example").performClick()
        val drawn = picture
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Crazy outline").performClick()
        compose.onNodeWithText("Power flames").performClick()
        awaitIdle()
        assertNotEquals(drawn, picture)
        capture("learn-hero")
        compose.onNodeWithContentDescription("Undo").performClick()
        assertEquals(drawn, picture)
    }

    @Test
    fun `colouring in a character with crazy patterns`() {
        compose.onNodeWithText("🦄 Play").performClick()
        compose.onNodeWithText("New painting").performClick()
        compose.waitForIdle()
        choose("Star witch")
        surface()
        val before = picture
        compose.onNodeWithContentDescription("Crazy outline").performClick()
        awaitIdle()
        assertNotEquals(before, picture)
        compose.onNodeWithContentDescription("Oops, undo").performClick()
        assertEquals(before, picture)
        viewModel.changeTools { copy(tool = PaintTool.FILL, pattern = FillPattern.BURST, color = 0xFFFF2E88.toInt()) }
        stroke(MotionEvent.TOOL_TYPE_FINGER, 0.05f to 0.05f)
        awaitIdle()
        viewModel.changeTools { copy(pattern = FillPattern.GALAXY) }
        stroke(MotionEvent.TOOL_TYPE_FINGER, 0.5f to 0.31f) // The brim of the hat
        awaitIdle()
        for ((brush, y) in listOf(PaintBrush.FIRE to 0.2f, PaintBrush.LIGHTNING to 0.4f, PaintBrush.CANDY to 0.6f, PaintBrush.SNAKE to 0.8f)) {
            viewModel.changeTools { withBrush(brush) }
            stroke(MotionEvent.TOOL_TYPE_FINGER, 0.04f to y, 0.08f to y - 0.05f, 0.14f to y + 0.05f, 0.2f to y)
        }
        viewModel.changeTools { copy(tool = PaintTool.FILL) }
        capture("play-character")
        // With a background there is no space for an outline any more, and the app says so.
        val full = picture
        compose.onNodeWithContentDescription("Crazy outline").performClick()
        awaitIdle()
        assertEquals(full, picture)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("no empty space", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }
}
