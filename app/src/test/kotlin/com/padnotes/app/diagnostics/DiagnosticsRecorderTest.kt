package com.padnotes.app.diagnostics

import android.view.KeyEvent
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiagnosticsRecorderTest {
    private val recorder = DiagnosticsRecorder(maxLog = 5)

    private fun reading(
        action: Int,
        vararg samples: Sample = arrayOf(sample(0)),
        buttons: Int = 0,
        flags: Int = 0,
        tool: Int = MotionEvent.TOOL_TYPE_STYLUS,
    ) = MotionReading(action, 0, flags, buttons, 0x4002, 3, "pen", tool, 1, samples.toList())

    private fun sample(time: Long, pressure: Float = 0.5f, distance: Float = 0f) =
        Sample(time, 0f, 0f, pressure, 0.2f, 0f, distance)

    @Test
    fun `tracks pressure of touch and distance of hover separately`() {
        recorder.onMotion(reading(MotionEvent.ACTION_HOVER_MOVE, sample(0, pressure = 0f, distance = 3f)))
        recorder.onMotion(reading(MotionEvent.ACTION_MOVE, sample(10, 0.1f), sample(14, 0.9f)))
        val pen = recorder.state.tools.getValue(MotionEvent.TOOL_TYPE_STYLUS)
        assertEquals(Range(0.1f, 0.9f), pen.pressure)
        assertEquals(Range(3f, 3f), pen.hoverDistance)
        assertEquals(2, pen.maxSamplesPerEvent)
    }

    @Test
    fun `keeps tools apart`() {
        recorder.onMotion(reading(MotionEvent.ACTION_DOWN))
        recorder.onMotion(reading(MotionEvent.ACTION_DOWN, tool = MotionEvent.TOOL_TYPE_FINGER))
        assertEquals(setOf(MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_FINGER), recorder.state.tools.keys)
    }

    @Test
    fun `moves are not logged unless a button changes`() {
        recorder.onMotion(reading(MotionEvent.ACTION_MOVE))
        assertTrue(recorder.state.log.isEmpty())
        recorder.onMotion(reading(MotionEvent.ACTION_MOVE, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY))
        recorder.onMotion(reading(MotionEvent.ACTION_MOVE, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY))
        recorder.onMotion(reading(MotionEvent.ACTION_MOVE))
        assertEquals(2, recorder.state.log.size)
        assertTrue(recorder.state.buttonsSeen.single().startsWith("STYLUS_PRIMARY (0x20)"))
    }

    @Test
    fun `counts cancelled touches`() {
        recorder.onMotion(reading(MotionEvent.ACTION_CANCEL, flags = MotionEvent.FLAG_CANCELED))
        val pen = recorder.state.tools.getValue(MotionEvent.TOOL_TYPE_STYLUS)
        assertEquals(1, pen.cancels)
        assertEquals(1, pen.canceledFlags)
    }

    @Test
    fun `log is bounded and newest first`() {
        repeat(8) { recorder.onMotion(reading(MotionEvent.ACTION_DOWN, sample(it * 1_000L))) }
        assertEquals(5, recorder.state.log.size)
        assertTrue(recorder.state.log.first().startsWith("+7.000s DOWN STYLUS"))
    }

    @Test
    fun `report contains keys and unknown codes`() {
        recorder.onKey(KeyReading(0, KeyEvent.ACTION_DOWN, 9999, 777, 0, 0, 0x101, 4, "Focus Pen"))
        val report = buildReport(recorder.state, DeviceFacts(build = listOf("Tablet X")))
        assertTrue(report.contains("9999"))
        assertTrue(report.contains("scan=777"))
        assertTrue(report.contains("device=Focus Pen"))
        assertTrue(report.contains("Tablet X"))
    }

    @Test
    fun `unknown bits stay visible`() {
        assertEquals("STYLUS_PRIMARY+0x1000", EventNames.buttons(0x20 or 0x1000))
        assertEquals("none", EventNames.buttons(0))
    }

    @Test
    fun `clear removes everything`() {
        recorder.onMotion(reading(MotionEvent.ACTION_DOWN))
        recorder.clear()
        assertEquals(DiagnosticsState(), recorder.state)
        assertFalse(buildReport(recorder.state, DeviceFacts()).contains("STYLUS"))
    }
}
