package com.padnotes.app.ui

import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.padnotes.app.MainActivity
import com.padnotes.app.diagnostics.toReading
import com.padnotes.app.ui.diagnostics.PenTestView
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the real activity with synthetic pen events. It cannot say anything about real pen feel. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h854dp-land-xhdpi")
class DiagnosticsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun openDiagnostics() {
        compose.onNodeWithText("Open pen diagnostics").performClick()
        compose.waitForIdle()
    }

    private fun report(): String {
        compose.onNodeWithText("Copy report").performClick()
        val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
        return clipboard.primaryClip!!.getItemAt(0).text.toString()
    }

    private fun send(event: MotionEvent) {
        compose.runOnUiThread { penView().dispatchTouchEvent(event) }
    }

    private fun penView(): PenTestView = find(compose.activity.window.decorView)!!

    private fun find(view: View): PenTestView? = when (view) {
        is PenTestView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val root = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun writeStroke() {
        send(penEvent(MotionEvent.ACTION_DOWN, 0, 200f, 400f, 0.1f))
        for (i in 1..100) {
            val y = 400f + 150f * kotlin.math.sin(i / 8f)
            send(penEvent(MotionEvent.ACTION_MOVE, i * 4L, 200f + i * 9f, y, i / 100f))
        }
        send(penEvent(MotionEvent.ACTION_UP, 404, 1_100f, 400f, 0f))
    }

    @Test
    fun `pen stroke reaches screen and copied report`() {
        screenshot("home")
        openDiagnostics()
        writeStroke()
        compose.onNodeWithText("Tool: STYLUS").assertIsDisplayed()
        screenshot("diagnostics-landscape")
        val report = report()
        assertTrue(report, report.contains("STYLUS: pressure 0.0100..1.0000, tilt 28.6..28.6°"))
        assertTrue(report, report.contains("max 250 samples/s"))
        assertTrue(report, report.contains("UP STYLUS"))
        assertTrue(report, report.contains("Supported: "))
    }

    @Test
    @Config(qualifiers = "w854dp-h1280dp-port-night-xhdpi")
    fun `works in portrait and dark theme`() {
        openDiagnostics()
        writeStroke()
        compose.onNodeWithText("Tool: STYLUS").assertIsDisplayed()
        screenshot("diagnostics-portrait-dark")
    }

    @Test
    fun `keys and hover are captured by the activity`() {
        openDiagnostics()
        compose.runOnUiThread {
            compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY))
            compose.activity.dispatchGenericMotionEvent(
                penEvent(MotionEvent.ACTION_HOVER_MOVE, 5, 300f, 300f, 0f, MotionEvent.BUTTON_STYLUS_SECONDARY),
            )
        }
        val report = report()
        // The code, not the name: Robolectric's name table lacks the stylus keys.
        assertTrue(report, Regex("""KEY DOWN \S*\(308\)""").containsMatchIn(report))
        assertTrue(report, report.contains("Motion buttons: STYLUS_SECONDARY"))
        assertTrue(report, report.contains("hover yes"))
    }

    @Test
    fun `nothing is recorded outside the diagnostics screen`() {
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)) }
        openDiagnostics()
        assertFalse(report().contains("KEY DOWN"))
    }

    @Test
    fun `readings survive recreation`() {
        openDiagnostics()
        writeStroke()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Tool: STYLUS").assertIsDisplayed()
    }

    @Test
    fun `clear resets the screen`() {
        openDiagnostics()
        writeStroke()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("No input yet").assertIsDisplayed()
    }

    @Test
    fun `historical points are read oldest first`() {
        val event = penEvent(MotionEvent.ACTION_MOVE, 4, 1f, 1f, 0.1f)
        event.addBatch(8, arrayOf(coords(2f, 2f, 0.2f)), 0)
        event.addBatch(12, arrayOf(coords(3f, 3f, 0.3f)), 0)
        val samples = event.toReading().samples
        assertEquals(listOf(4L, 8L, 12L), samples.map { it.timeMs })
        assertEquals(listOf(1f, 2f, 3f), samples.map { it.x })
    }
}
