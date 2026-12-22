package com.padnotes.app.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RateMeterTest {
    private val meter = RateMeter()

    @Test
    fun `reports 250 per second for samples 4 ms apart`() {
        for (t in 0L..2_000L step 4) meter.add(t)
        assertEquals(250f, meter.perSecond()!!, 0.5f)
    }

    @Test
    fun `needs enough data`() {
        meter.add(0)
        meter.add(4)
        assertNull(meter.perSecond())
    }

    @Test
    fun `a pause does not lower the rate`() {
        for (t in 0L..500L step 4) meter.add(t)
        for (t in 900L..1_400L step 4) meter.add(t)
        assertEquals(250f, meter.perSecond()!!, 0.5f)
    }
}
