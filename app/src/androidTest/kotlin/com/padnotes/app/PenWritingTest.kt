package com.padnotes.app

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.padnotes.app.ink.InkSurfaceView
import com.padnotes.app.ui.editor.EditorViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the whole ink pipeline, including the low-latency layer, with synthetic pen events on an emulator.
 * It proves that ink appears, is kept and is not doubled. It cannot judge latency or real palm contact.
 */
@RunWith(AndroidJUnit4::class)
class PenWritingTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var surface: InkSurfaceView
    private val editor get() = ViewModelProvider(compose.activity)[EditorViewModel::class.java]
    private val viewport get() = editor.position.viewport!!
    private var downTime = 0L

    private class Touch(val id: Int, val tool: Int, val x: Float, val y: Float)

    private fun pen(x: Float, y: Float) = Touch(0, MotionEvent.TOOL_TYPE_STYLUS, x, y)
    private fun finger(id: Int, x: Float, y: Float) = Touch(id, MotionEvent.TOOL_TYPE_FINGER, x, y)

    @Before
    fun openPage() {
        compose.onNodeWithText("Open test page").performClick()
        compose.waitForIdle()
        surface = find(compose.activity.window.decorView)!!
        SystemClock.sleep(500)
    }

    private fun find(view: View): InkSurfaceView? = when (view) {
        is InkSurfaceView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private fun send(action: Int, vararg touches: Touch, flags: Int = 0) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val properties = touches.map { t ->
            MotionEvent.PointerProperties().apply { id = t.id; toolType = t.tool }
        }.toTypedArray()
        val coords = touches.map { t ->
            MotionEvent.PointerCoords().apply { x = t.x; y = t.y; pressure = 0.5f; size = 0.1f }
        }.toTypedArray()
        val isPen = touches.any { it.tool == MotionEvent.TOOL_TYPE_STYLUS }
        val source = if (isPen) InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_TOUCHSCREEN else InputDevice.SOURCE_TOUCHSCREEN
        val event = MotionEvent.obtain(
            downTime, now, action, touches.size, properties, coords, 0, 0, 1f, 1f, 0, 0, source, flags,
        )
        compose.runOnUiThread { surface.dispatchTouchEvent(event) }
        event.recycle()
        SystemClock.sleep(8)
    }

    private fun drawLine(x0: Float, x1: Float, y: Float, lift: Boolean = true) {
        send(MotionEvent.ACTION_DOWN, pen(x0, y))
        for (i in 1..40) send(MotionEvent.ACTION_MOVE, pen(x0 + (x1 - x0) * i / 40, y))
        if (lift) send(MotionEvent.ACTION_UP, pen(x1, y))
    }

    private fun waitForStrokes(count: Int) = compose.waitUntil(5_000) { editor.document.strokes.size == count }

    private fun screenshot(name: String): Bitmap {
        compose.waitForIdle() // Compose only updates the toolbar and dialogs when the test lets it.
        SystemClock.sleep(300)
        val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            .copy(Bitmap.Config.ARGB_8888, false)
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { dir ->
            File(dir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return shot
    }

    /** Darkest pixel in a short column around a point given in surface pixels. */
    private fun Bitmap.darkest(x: Float, y: Float): Float {
        val at = IntArray(2)
        surface.getLocationOnScreen(at)
        return (-6..6).minOf { Color.luminance(getPixel(at[0] + x.toInt(), at[1] + y.toInt() + it)) }
    }

    private val midX get() = surface.width / 2f
    private val midY get() = surface.height / 2f

    @Test
    fun inkIsVisibleWhileWritingAndAfterLifting() {
        drawLine(midX - 300, midX + 300, midY, lift = false)
        assertTrue("wet ink is missing", screenshot("1-wet").darkest(midX, midY) < 0.3f)
        send(MotionEvent.ACTION_UP, pen(midX + 300, midY))
        waitForStrokes(1)
        assertTrue("dry ink is missing", screenshot("2-dry").darkest(midX, midY) < 0.3f)
        val bounds = editor.document.strokes.single().bounds!!
        assertEquals(viewport.toPageX(midX - 300), bounds.left, 6f)
        assertEquals(viewport.toPageX(midX + 300), bounds.right, 6f)
        assertEquals(viewport.toPageY(midY), (bounds.top + bounds.bottom) / 2, 6f)
    }

    @Test
    fun manyStrokesAreAllKeptAndStayVisibleOnceSettled() {
        for (i in 0 until 40) drawLine(midX - 200, midX + 200, 60f + i * (surface.height - 120f) / 40)
        waitForStrokes(40)
        SystemClock.sleep(1_500)
        val shot = screenshot("3-settled")
        for (i in listOf(0, 20, 39)) {
            assertTrue("line $i is missing", shot.darkest(midX, 60f + i * (surface.height - 120f) / 40) < 0.3f)
        }
    }

    @Test
    fun cancelledStrokeLeavesNoInk() {
        drawLine(midX - 300, midX + 300, midY, lift = false)
        send(MotionEvent.ACTION_CANCEL, pen(midX + 300, midY))
        assertTrue(screenshot("4-cancelled").darkest(midX, midY) > 0.9f)
        assertEquals(0, editor.document.strokes.size)
    }

    @Test
    fun palmWhileWritingNeitherDrawsNorMovesThePage() {
        val before = viewport
        val down1 = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val up1 = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        send(MotionEvent.ACTION_DOWN, pen(midX - 200, midY))
        send(down1, pen(midX - 200, midY), finger(1, midX, midY + 200))
        for (i in 1..30) send(MotionEvent.ACTION_MOVE, pen(midX - 200 + i * 10, midY), finger(1, midX + i * 5, midY + 200))
        send(up1, pen(midX + 100, midY), finger(1, midX + 150, midY + 200))
        send(MotionEvent.ACTION_UP, pen(midX + 100, midY))
        waitForStrokes(1)
        assertEquals(before, viewport)
        assertTrue(screenshot("5-palm").darkest(midX + 75, midY + 200) > 0.9f)
    }

    /** Moves two fingers, 200 px apart around the centre, away from each other by [by] pixels each. */
    private fun pinchOpen(by: Float) {
        val down1 = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val up1 = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        fun left(d: Float) = finger(0, midX - 100 - d, midY)
        fun right(d: Float) = finger(1, midX + 100 + d, midY)
        send(MotionEvent.ACTION_DOWN, left(0f))
        send(down1, left(0f), right(0f))
        for (i in 1..30) send(MotionEvent.ACTION_MOVE, left(by * i / 30), right(by * i / 30))
        send(up1, left(by), right(by))
        send(MotionEvent.ACTION_UP, left(by))
    }

    @Test
    fun pinchZoomsAndInkFollows() {
        drawLine(midX - 100, midX + 100, midY)
        waitForStrokes(1)
        SystemClock.sleep(400)
        val lineY = viewport.toPageY(midY)
        val before = viewport.scale
        pinchOpen(120f)
        assertTrue("scale ${viewport.scale} from $before", viewport.scale > before * 1.5f)
        compose.waitForIdle()
        compose.onNodeWithText("100%").assertDoesNotExist()
        assertEquals("fingers must not draw", 1, editor.document.strokes.size)
        assertTrue(screenshot("6-zoomed").darkest(midX, viewport.toViewY(lineY)) < 0.3f)
    }

    @Test
    fun wetInkIsHiddenUnderTheToolbar() {
        // Zoomed in, the page reaches under the toolbar, so a line can run below it.
        pinchOpen(200f)
        assertTrue("page must reach the left edge", viewport.offsetX < 0f)
        val toolbarX = 40 * surface.resources.displayMetrics.density
        val plain = screenshot("7-toolbar-before").darkest(toolbarX, midY)
        drawLine(midX, 5f, midY, lift = false)
        val shot = screenshot("8-toolbar-wet")
        val wet = shot.darkest(toolbarX, midY)
        assertTrue("line must be visible beside the toolbar", shot.darkest(midX - 100, midY) < 0.3f)
        send(MotionEvent.ACTION_UP, pen(5f, midY))
        assertEquals(plain, wet, 0.05f)
    }

    @Test
    fun highlighterIsVisibleWhileWritingAndDoesNotChangeOnLift() {
        compose.onNodeWithContentDescription("Highlighter").performClick()
        drawLine(midX - 300, midX + 300, midY, lift = false)
        val wet = screenshot("9-highlighter-wet").darkest(midX, midY)
        send(MotionEvent.ACTION_UP, pen(midX + 300, midY))
        waitForStrokes(1)
        val dry = screenshot("10-highlighter-dry").darkest(midX, midY)
        assertTrue("wet=$wet dry=$dry", wet < 0.95f)
        assertEquals(wet, dry, 0.03f)
    }

    @Test
    fun inkSurvivesLeavingAndRecreation() {
        drawLine(midX - 300, midX + 300, midY)
        waitForStrokes(1)
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Open test page").performClick()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        surface = find(compose.activity.window.decorView)!!
        assertEquals(1, editor.document.strokes.size)
        assertTrue(screenshot("11-recreated").darkest(midX, midY) < 0.3f)
    }

    @Test
    fun clearingAsksFirst() {
        drawLine(midX - 300, midX + 300, midY)
        waitForStrokes(1)
        compose.onNodeWithText("Clear page").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, editor.document.strokes.size)
        compose.onNodeWithText("Clear page").performClick()
        compose.onNodeWithText("Clear page now").performClick()
        compose.waitForIdle()
        SystemClock.sleep(500) // The dialog fades out.
        assertEquals(0, editor.document.strokes.size)
        assertTrue(screenshot("12-cleared").darkest(midX, midY) > 0.9f)
    }
}
