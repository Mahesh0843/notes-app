package com.padnotes.app

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.padnotes.app.paint.LayerKind
import com.padnotes.app.paint.PaintBrush
import com.padnotes.app.paint.PaintSurfaceView
import com.padnotes.app.paint.PaintTool
import com.padnotes.app.paint.Pixels
import com.padnotes.app.paint.Symmetry
import com.padnotes.app.ui.paint.PaintViewModel
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/** Paints on an emulator: what is shown by the graphics chip, video, gallery and sound exist only there. */
@RunWith(AndroidJUnit4::class)
class PaintingOnDeviceTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val noPaintings = object : ExternalResource() {
        override fun before() {
            context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
            File(context.filesDir, "paintings").deleteRecursively()
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val viewModel get() = ViewModelProvider(compose.activity)[PaintViewModel::class.java]
    private val session get() = viewModel.open.value!!.session
    private var downTime = 0L

    private fun find(view: View): PaintSurfaceView? = when (view) {
        is PaintSurfaceView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private fun surface(): PaintSurfaceView {
        compose.waitUntil(15_000) { find(compose.activity.window.decorView)?.viewport != null }
        return find(compose.activity.window.decorView)!!
    }

    /** Points of the painting. */
    private class Touch(val id: Int, val tool: Int, val x: Float, val y: Float)

    private fun send(action: Int, vararg touches: Touch) = compose.activity.runOnUiThread {
        val view = surface0
        val v = view.viewport!!
        val place = IntArray(2).also(view::getLocationInWindow)
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val properties = touches.map { t -> MotionEvent.PointerProperties().apply { id = t.id; toolType = t.tool } }
        val coords = touches.map { t ->
            MotionEvent.PointerCoords().apply { x = v.toViewX(t.x) + place[0]; y = v.toViewY(t.y) + place[1]; pressure = 0.8f }
        }
        val event = MotionEvent.obtain(
            downTime, now, action, touches.size, properties.toTypedArray(), coords.toTypedArray(), 0, 0, 1f, 1f, 0, 0,
            InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        compose.activity.dispatchTouchEvent(event)
        event.recycle()
    }

    private lateinit var surface0: PaintSurfaceView

    private fun penStroke(points: List<Pair<Float, Float>>) {
        surface0 = surface()
        points.forEachIndexed { i, (x, y) ->
            send(if (i == 0) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE, Touch(0, MotionEvent.TOOL_TYPE_STYLUS, x, y))
            SystemClock.sleep(8)
        }
        val (x, y) = points.last()
        send(MotionEvent.ACTION_UP, Touch(0, MotionEvent.TOOL_TYPE_STYLUS, x, y))
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        compose.waitForIdle()
    }

    private fun screen(name: String): Bitmap {
        compose.waitForIdle()
        SystemClock.sleep(400)
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { directory ->
            File(directory, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return image.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun Bitmap.at(x: Float, y: Float): Int {
        val view = surface()
        val place = IntArray(2).also(view::getLocationOnScreen)
        return getPixel((view.viewport!!.toViewX(x) + place[0]).toInt(), (view.viewport!!.toViewY(y) + place[1]).toInt())
    }

    private fun assertLike(expected: Int, actual: Int) =
        assertTrue("%08x instead of %08x".format(actual, expected), Pixels.difference(expected, actual) < 24)

    private fun openStudio() {
        compose.onNodeWithText("Art studio", substring = true).performClick()
        compose.onNodeWithText("New painting").performClick()
        surface()
    }

    private fun awaitIdle() = compose.waitUntil(30_000) { !session.busy && !viewModel.exporting.value }

    private fun spiral(x: Float, y: Float, r: Float) = List(90) { i -> Pair(x + r * i / 90 * cos(i / 6f), y + r * i / 90 * sin(i / 6f)) }

    private fun newest(collection: Uri): Uri? = context.contentResolver.query(
        collection, arrayOf(MediaStore.MediaColumns._ID), null, null, "${MediaStore.MediaColumns._ID} DESC",
    )?.use { if (it.moveToFirst()) ContentUris.withAppendedId(collection, it.getLong(0)) else null }

    @Test
    fun layersAndBlendingLookOnScreenAsInTheFile() {
        openStudio()
        viewModel.changeTools { withBrush(PaintBrush.OIL).copy(color = 0xFF1E6FD9.toInt(), symmetry = Symmetry.KALEIDOSCOPE, steadiness = 0f) }
        penStroke(spiral(1_500f, 600f, 300f))
        compose.runOnUiThread { session.change { addLayer() } }
        viewModel.changeTools { withBrush(PaintBrush.WATERCOLOR).copy(color = 0xFFFFC93C.toInt(), symmetry = Symmetry.NONE) }
        penStroke(List(40) { Pair(300f + it * 40, 768f) })
        viewModel.changeTools { withBrush(PaintBrush.NEON).copy(color = 0xFFFF4FB8.toInt()) }
        penStroke(spiral(500f, 400f, 250f))
        val shown = screen("studio")
        val file = session.picture.toBitmap()
        for (x in listOf(400f, 700f, 1_000f, 1_500f, 1_800f)) for (y in listOf(300f, 768f, 1_100f)) {
            // Edges differ slightly because the screen shows the painting at another size.
            val soft = (-6..6 step 3).minOf { Pixels.difference(file.getPixel(x.toInt() + it, y.toInt() + it), shown.at(x, y)) }
            assertTrue("$x,$y differs by $soft", soft < 40)
        }
    }

    @Test
    fun aHeldStrokeIsVisibleAndErasingShowsThePaper() {
        openStudio()
        viewModel.changeTools { withBrush(PaintBrush.PEN).copy(color = Color.RED, steadiness = 0f).withSize(4f) }
        surface0 = surface()
        send(MotionEvent.ACTION_DOWN, Touch(0, MotionEvent.TOOL_TYPE_STYLUS, 600f, 600f))
        for (x in 610..1_200 step 20) send(MotionEvent.ACTION_MOVE, Touch(0, MotionEvent.TOOL_TYPE_STYLUS, x.toFloat(), 600f))
        assertLike(Color.RED, screen("wet-paint").at(900f, 600f))
        send(MotionEvent.ACTION_UP, Touch(0, MotionEvent.TOOL_TYPE_STYLUS, 1_200f, 600f))
        assertLike(Color.RED, screen("dry-paint").at(900f, 600f))
        viewModel.changeTools { copy(tool = PaintTool.ERASER) }
        penStroke(List(30) { Pair(900f, 450f + it * 10) })
        assertLike(Color.WHITE, screen("erased").at(900f, 600f))
    }

    @Test
    fun pictureVideoAndPhoto() {
        openStudio()
        viewModel.changeTools { withBrush(PaintBrush.RAINBOW).copy(symmetry = Symmetry.MANDALA) }
        repeat(4) { penStroke(spiral(1_300f + it * 100, 500f, 150f)) }

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Save time-lapse video").performClick()
        awaitIdle()
        assertEquals(R.string.video_saved, viewModel.notice.value?.text)
        MediaMetadataRetriever().use { video ->
            video.setDataSource(context, newest(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)!!)
            assertEquals("1152", video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
            assertTrue(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() in 2_000..6_000)
            // The last picture of the video is the painting.
            val last = video.getFrameAtTime(Long.MAX_VALUE, MediaMetadataRetriever.OPTION_CLOSEST)!!
            val painting = session.picture.toBitmap(1_152)
            var difference = 0L
            for (x in 0 until 1_152 step 16) for (y in 0 until 768 step 16) difference += Pixels.difference(last.getPixel(x, y), painting.getPixel(x, y))
            val average = difference / (72 * 48)
            assertTrue("The video differs by $average", average < 20)
        }

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Save picture to Gallery").performClick()
        awaitIdle()
        assertEquals(R.string.picture_saved, viewModel.notice.value?.text)
        val saved = newest(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)!!

        compose.runOnUiThread { viewModel.importPhoto(saved) }
        compose.waitUntil(30_000) { session.picture.layers.size == 2 }
        assertEquals(LayerKind.PHOTO, session.picture.active.kind)
        // With the pen, the photo can now be moved.
        awaitIdle()
        val before = session.picture.active.tiles.toBitmap()
        penStroke(List(20) { Pair(500f + it * 20, 500f) })
        val after = session.picture.active.tiles.toBitmap()
        assertEquals(0, after.getPixel(100, 700)) // Nothing is left where the photo was.
        var different = 0
        for (x in 400 until 2_300 step 25) for (y in 10 until 1_530 step 25) {
            if (Pixels.difference(before.getPixel(x - 380, y), after.getPixel(x, y)) > 60) different++
        }
        assertTrue("$different points differ", different < 100) // Of 4636; positions are rounded to screen pixels
        screen("photo-moved")
    }

    @Test
    fun playWithTwoFingersAndComeBack() {
        compose.onNodeWithText("Play", substring = true).performClick()
        compose.onNodeWithText("New painting").performClick()
        // Only what is in view exists in a list that can be scrolled.
        compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog())).performScrollToNode(hasText("Castle"))
        compose.onNodeWithText("Castle").performClick()
        surface0 = surface()
        compose.waitForIdle()
        viewModel.setColor(Color.RED)
        compose.onNodeWithContentDescription("Fill").performScrollTo().performClick()
        send(MotionEvent.ACTION_DOWN, Touch(0, MotionEvent.TOOL_TYPE_FINGER, 1_150f, 860f))
        send(MotionEvent.ACTION_UP, Touch(0, MotionEvent.TOOL_TYPE_FINGER, 1_150f, 860f))
        SystemClock.sleep(200)
        awaitIdle()
        assertEquals(Color.RED, session.picture.toBitmap().getPixel(1_150, 860))
        compose.onNodeWithContentDescription("Rainbow").performScrollTo().performClick()
        val finger = MotionEvent.TOOL_TYPE_FINGER
        send(MotionEvent.ACTION_DOWN, Touch(0, finger, 200f, 200f))
        send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), Touch(0, finger, 200f, 200f), Touch(1, finger, 1_400f, 200f))
        for (i in 1..40) {
            send(MotionEvent.ACTION_MOVE, Touch(0, finger, 200f + i * 10, 200f + i * 5), Touch(1, finger, 1_400f - i * 10, 200f + i * 5))
            SystemClock.sleep(16)
        }
        send(MotionEvent.ACTION_POINTER_UP, Touch(0, finger, 600f, 400f), Touch(1, finger, 1_000f, 400f))
        send(MotionEvent.ACTION_UP, Touch(1, finger, 1_000f, 400f))
        compose.waitForIdle()
        val tiles = session.picture.active.tiles.toBitmap()
        assertEquals(255, Color.alpha(tiles.getPixel(400, 300)))
        assertEquals(255, Color.alpha(tiles.getPixel(1_200, 300)))
        compose.onNodeWithContentDescription("Ta-da!").performClick()
        screen("play")
        val painted = session.picture.toBitmap()
        compose.onNodeWithText("Back").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Castle").fetchSemanticsNodes().isNotEmpty() && viewModel.unsaved.value.isEmpty() }
        compose.onNodeWithText("Castle").performClick()
        surface()
        assertTrue(painted.sameAs(session.picture.toBitmap()))
    }
}
