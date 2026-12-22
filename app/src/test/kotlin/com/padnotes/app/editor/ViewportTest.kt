package com.padnotes.app.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewportTest {
    private val limits = ViewportLimits(3_200f, 2_000f, 200f, PageSize.A4)
    private val fit = limits.fit()

    @Test
    fun `fit centres the page between the insets`() {
        assertEquals(200f, fit.toViewX(0f), 0.01f)
        assertEquals(3_000f, fit.toViewX(1_000f), 0.01f)
    }

    @Test
    fun `page and view coordinates round trip`() {
        val v = Viewport(2.7f, -340f, 91f)
        assertEquals(123.4f, v.toPageX(v.toViewX(123.4f)), 0.001f)
        assertEquals(987.6f, v.toPageY(v.toViewY(987.6f)), 0.001f)
    }

    @Test
    fun `zoom keeps the point under the fingers`() {
        val middle = limits.pan(fit, 0f, -900f)
        val zoomed = limits.zoom(middle, 2f, 1_500f, 1_000f)
        assertEquals(middle.toPageX(1_500f), zoomed.toPageX(1_500f), 0.01f)
        assertEquals(middle.toPageY(1_000f), zoomed.toPageY(1_000f), 0.01f)
        assertEquals(fit.scale * 2, zoomed.scale, 0.001f)
    }

    @Test
    fun `zoom is limited and the whole page can be seen`() {
        assertEquals(fit.scale * 5, limits.zoom(fit, 100f, 0f, 0f).scale, 0.001f)
        val far = limits.zoom(fit, 0.001f, 0f, 0f)
        assertEquals(limits.viewHeight, limits.page.height * far.scale, 0.5f)
    }

    @Test
    fun `page cannot be lost off screen`() {
        val away = limits.pan(fit, 99_999f, -99_999f)
        assertEquals(200f, away.toViewX(0f), 0.01f)
        assertEquals(1_800f, away.toViewY(1_414f), 0.01f)
    }

    @Test
    fun `rotation keeps the centre and relative zoom`() {
        val portrait = ViewportLimits(2_000f, 3_200f, 200f, PageSize.A4)
        val before = limits.zoom(limits.pan(fit, 0f, -900f), 3f, 1_600f, 1_000f)
        val after = portrait.carryOver(before, limits)
        assertEquals(before.toPageX(1_600f), after.toPageX(1_000f), 0.5f)
        assertEquals(before.toPageY(1_000f), after.toPageY(1_600f), 0.5f)
        assertEquals(before.scale / limits.fitScale, after.scale / portrait.fitScale, 0.001f)
    }

    @Test
    fun `ink image is reused for small moves and redrawn when needed`() {
        val v = limits.zoom(limits.pan(fit, 0f, -900f), 2f, 1_600f, 1_000f)
        val cache = InkCache.plan(v, limits)
        assertTrue(cache.isUsable(v, limits, moving = false))
        assertTrue(cache.isUsable(limits.pan(v, 0f, 300f), limits, moving = true))
        assertFalse(cache.isUsable(limits.pan(v, 0f, 900f), limits, moving = true))
        val closer = limits.zoom(v, 1.3f, 1_600f, 1_000f)
        assertTrue(cache.isUsable(closer, limits, moving = true))
        assertFalse("must become sharp after the pinch", cache.isUsable(closer, limits, moving = false))
    }

    @Test
    fun `panning waits for slop and then follows the finger`() {
        val pan = PanZoom(slop = 20f)
        pan.start()
        pan.rebase(floatArrayOf(500f), floatArrayOf(500f), 1)
        assertEquals(fit, pan.move(fit, limits, floatArrayOf(510f), floatArrayOf(495f), 1))
        val atSlop = pan.move(fit, limits, floatArrayOf(500f), floatArrayOf(470f), 1)
        assertEquals("no jump when slop is passed", fit, atSlop)
        assertEquals(fit.offsetY - 100f, pan.move(fit, limits, floatArrayOf(500f), floatArrayOf(370f), 1).offsetY, 0.01f)
    }

    @Test
    fun `two fingers moving apart zoom in`() {
        val pan = PanZoom(slop = 0f)
        pan.start()
        val y = floatArrayOf(800f, 800f)
        pan.rebase(floatArrayOf(1_000f, 1_200f), y, 2)
        pan.move(fit, limits, floatArrayOf(1_000f, 1_200f), y, 2)
        val zoomed = pan.move(fit, limits, floatArrayOf(900f, 1_300f), y, 2)
        assertEquals(fit.scale * 2, zoomed.scale, 0.001f)
    }
}
