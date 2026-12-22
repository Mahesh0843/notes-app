package com.padnotes.app

import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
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
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/**
 * Runs the whole ink pipeline, including the low-latency layer, with synthetic pen events on an emulator.
 * It proves that ink appears, is kept and is not doubled. It cannot judge latency or real palm contact.
 */
@RunWith(AndroidJUnit4::class)
class PenWritingTest {
    /** Every test starts with an empty library. Runs before the app is opened. */
    @get:Rule(order = 0)
    val emptyLibrary = object : ExternalResource() {
        override fun before() {
            if (databaseFile.exists()) {
                database { for (table in listOf("stroke", "page", "notebook", "folder")) execSQL("DELETE FROM $table") }
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var surface: InkSurfaceView
    private val editor get() = ViewModelProvider(compose.activity)[EditorViewModel::class.java]
    private val strokes get() = editor.state.value.page!!.editor.document.strokes
    private val viewport get() = editor.position.viewport!!
    private var downTime = 0L

    private class Touch(val id: Int, val tool: Int, val x: Float, val y: Float)

    private fun pen(x: Float, y: Float) = Touch(0, MotionEvent.TOOL_TYPE_STYLUS, x, y)
    private fun finger(id: Int, x: Float, y: Float) = Touch(id, MotionEvent.TOOL_TYPE_FINGER, x, y)

    @Before
    fun openPage() {
        compose.onNodeWithText("New notebook").performClick()
        compose.onNodeWithText("Blank").performClick()
        compose.onNodeWithText("Create").performClick()
        awaitSurface()
        SystemClock.sleep(500)
    }

    private fun awaitSurface() {
        compose.waitUntil(10_000) { find(compose.activity.window.decorView) != null }
        surface = find(compose.activity.window.decorView)!!
    }

    private fun openNotebook() {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(NOTEBOOK).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(NOTEBOOK).performClick()
    }

    private val databaseFile
        get() = InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath("padnotes.db")

    /** A connection of its own, which sees only what has really been stored. */
    private fun <T> database(block: SQLiteDatabase.() -> T): T = SQLiteDatabase.openDatabase(
        databaseFile.path,
        null,
        SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING,
    ).use { it.block() }

    private fun storedStrokes() = database { DatabaseUtils.queryNumEntries(this, "stroke").toInt() }

    private fun waitForStored(count: Int) = compose.waitUntil(5_000) { storedStrokes() == count }

    private fun find(view: View): InkSurfaceView? = when (view) {
        is InkSurfaceView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private fun send(action: Int, vararg touches: Touch, flags: Int = 0, now: Long = SystemClock.uptimeMillis()) {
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

    private fun waitForStrokes(count: Int) = compose.waitUntil(5_000) { strokes.size == count }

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
        val bounds = strokes.single().bounds!!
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
        assertEquals(0, strokes.size)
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
        assertEquals("fingers must not draw", 1, strokes.size)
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
        openNotebook()
        awaitSurface()
        compose.activityRule.scenario.recreate()
        awaitSurface()
        assertEquals(1, strokes.size)
        assertTrue(screenshot("11-recreated").darkest(midX, midY) < 0.3f)
    }

    @Test
    fun clearingAsksFirst() {
        drawLine(midX - 300, midX + 300, midY)
        waitForStrokes(1)
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Clear page").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, strokes.size)
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Clear page").performClick()
        compose.onNodeWithText("Clear page now").performClick()
        compose.waitForIdle()
        SystemClock.sleep(500) // The dialog fades out.
        assertEquals(0, strokes.size)
        assertTrue(screenshot("12-cleared").darkest(midX, midY) > 0.9f)
    }

    @Test
    fun strokesAreStoredOnLiftAndLoadedWhenTheAppIsOpenedAgain() {
        drawLine(midX - 300, midX + 300, midY - 100)
        drawLine(midX - 300, midX + 300, midY + 100)
        waitForStored(2)
        compose.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use { again ->
            openNotebook()
            var opened: InkSurfaceView? = null
            compose.waitUntil(10_000) {
                again.onActivity { opened = find(it.window.decorView) }
                opened != null
            }
            surface = opened!!
            SystemClock.sleep(500)
            val shot = screenshot("13-opened-again")
            assertTrue(shot.darkest(midX, midY - 100) < 0.3f)
            assertTrue(shot.darkest(midX, midY + 100) < 0.3f)
        }
    }

    @Test
    fun eraserRemovesWholeStrokesAndUndoBringsThemBack() {
        for (dy in listOf(-100f, 0f, 100f)) drawLine(midX - 300, midX + 300, midY + dy)
        waitForStored(3)
        compose.onNodeWithContentDescription("Eraser").performClick()
        send(MotionEvent.ACTION_DOWN, pen(midX, midY - 150))
        send(MotionEvent.ACTION_MOVE, pen(midX, midY + 50))
        assertEquals("must vanish while erasing", 1, strokes.size)
        assertTrue(screenshot("14-erasing").darkest(midX - 200, midY) > 0.9f)
        send(MotionEvent.ACTION_UP, pen(midX, midY + 50))
        waitForStored(1)
        compose.onNodeWithContentDescription("Undo").performClick()
        waitForStored(3)
        assertTrue(screenshot("15-undone").darkest(midX - 200, midY) < 0.3f)
        compose.onNodeWithContentDescription("Redo").performClick()
        waitForStored(1)
    }

    /** A tap of 10 ms per event, however slow the emulator is. */
    private fun tap(count: Int) {
        var time = SystemClock.uptimeMillis()
        fun next(): Long { time += 10; return time }
        val fingers = Array(count) { finger(it, midX + it * 120, midY + 200) }
        fun action(action: Int, i: Int) = action or (i shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        send(MotionEvent.ACTION_DOWN, fingers[0], now = next())
        for (i in 1 until count) send(action(MotionEvent.ACTION_POINTER_DOWN, i), *fingers.copyOf(i + 1).requireNoNulls(), now = next())
        for (i in count - 1 downTo 1) send(action(MotionEvent.ACTION_POINTER_UP, i), *fingers.copyOf(i + 1).requireNoNulls(), now = next())
        send(MotionEvent.ACTION_UP, fingers[0], now = next())
    }

    @Test
    fun twoFingerTapUndoesAndThreeFingerTapRedoes() {
        drawLine(midX - 300, midX + 300, midY)
        waitForStrokes(1)
        SystemClock.sleep(400) // Fingers are ignored just after writing.
        tap(2)
        waitForStrokes(0)
        tap(3)
        waitForStrokes(1)
        waitForStored(1)
    }

    private fun pageIndex() = editor.state.value.index

    @Test
    fun eachPageKeepsItsOwnInkAndUndoHistory() {
        drawLine(midX - 300, midX + 300, midY)
        compose.onNodeWithContentDescription("Add page").performClick() // Straight after lifting the pen.
        compose.waitUntil(5_000) { pageIndex() == 1 }
        assertEquals(0, strokes.size)
        assertTrue("the first page's ink must be gone", screenshot("16-second-page").darkest(midX, midY) > 0.9f)
        drawLine(midX - 300, midX + 300, midY + 100)
        drawLine(midX - 300, midX + 300, midY + 150)
        waitForStored(3)

        compose.onNodeWithContentDescription("Previous page").performClick()
        compose.waitUntil(5_000) { pageIndex() == 0 }
        val first = screenshot("17-first-page")
        assertEquals(1, strokes.size)
        assertTrue(first.darkest(midX, midY) < 0.3f)
        assertTrue(first.darkest(midX, midY + 100) > 0.9f)
        compose.onNodeWithContentDescription("Undo").performClick()
        waitForStored(2)

        compose.onNodeWithContentDescription("Next page").performClick()
        compose.waitUntil(5_000) { pageIndex() == 1 }
        assertEquals(2, strokes.size)
    }

    @Test
    fun strokeIsKeptWhenThePageIsLeftAtOnce() {
        for (i in 1..3) {
            drawLine(midX - 300, midX + 300, midY + i * 40)
            // Without waiting for anything, unlike a click by the test library.
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            openNotebook()
            awaitSurface()
        }
        waitForStored(3)
        assertEquals(3, strokes.size)
    }

    @Test
    fun paperIsPrintedAndPagesCanBeTrashedAndRestored() {
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Paper").performClick()
        compose.onNodeWithText("Ruled").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitUntil(5_000) { strokes.isEmpty() && editor.state.value.template.key == "ruled" }
        drawLine(midX - 300, midX + 300, midY)
        waitForStored(1)
        screenshot("18-ruled")
        compose.onNodeWithContentDescription("Add page").performClick()
        compose.waitUntil(5_000) { pageIndex() == 1 && editor.state.value.template.key == "ruled" }

        compose.onNodeWithText("Pages").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Page 2").fetchSemanticsNodes().isNotEmpty() }
        SystemClock.sleep(1_000)
        screenshot("19-overview")
        compose.onNodeWithContentDescription("Options for Page 1").performClick()
        compose.onNodeWithText("Move to trash").performClick()
        compose.waitUntil(5_000) { editor.state.value.pageIds.size == 1 }
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(5_000) { editor.state.value.pageIds.size == 2 && pageIndex() == 0 }
        compose.onNodeWithText("Page 1").performClick()
        awaitSurface()
        assertEquals(1, strokes.size)
        assertTrue(screenshot("20-restored").darkest(midX, midY) < 0.3f)
        compose.onNodeWithText("Back").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(NOTEBOOK).fetchSemanticsNodes().isNotEmpty() }
        SystemClock.sleep(1_000)
        screenshot("21-library")
    }

    private companion object {
        const val NOTEBOOK = "Untitled notebook"
    }
}
