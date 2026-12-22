package com.padnotes.app.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchRouterTest {
    private val calls = mutableListOf<String>()
    private val router = TouchRouter(
        object : TouchRouter.Actions {
            override fun startStroke(pointerId: Int) { calls += "start$pointerId" }
            override fun extendStroke(pointerId: Int) { calls += "extend$pointerId" }
            override fun finishStroke(pointerId: Int) { calls += "finish$pointerId" }
            override fun cancelStroke(pointerId: Int) { calls += "cancel$pointerId" }
            override fun startMoving() { calls += "startMoving" }
            override fun fingersChanged() { calls += "fingers" }
            override fun move() { calls += "move" }
            override fun stopMoving(undo: Boolean) { calls += if (undo) "undoMove" else "stopMoving" }
        },
    )

    private fun expect(vararg expected: String) {
        assertEquals(expected.toList(), calls)
        calls.clear()
    }

    @Test
    fun `pen draws`() {
        router.down(0, Pointer.PEN, 0)
        router.move(5)
        router.up(0, canceled = false, 10)
        expect("start0", "extend0", "finish0")
    }

    @Test
    fun `palm landing while writing is ignored until lifted`() {
        router.down(0, Pointer.PEN, 0)
        router.down(1, Pointer.FINGER, 5)
        router.move(6)
        router.up(0, canceled = false, 10)
        router.move(2_000)
        router.up(1, canceled = false, 2_001)
        expect("start0", "extend0", "finish0")
    }

    @Test
    fun `palm landing just before the pen has its movement undone`() {
        router.down(1, Pointer.FINGER, 0)
        router.move(50)
        router.down(2, Pointer.PEN, 100)
        router.move(110)
        expect("startMoving", "fingers", "move", "undoMove", "start2", "extend2")
        assertTrue(router.fingers.isEmpty())
    }

    @Test
    fun `a long deliberate move is kept when the pen arrives`() {
        router.down(1, Pointer.FINGER, 0)
        router.move(3_000)
        router.down(2, Pointer.PEN, 3_010)
        expect("startMoving", "fingers", "move", "stopMoving", "start2")
    }

    @Test
    fun `palm between words is ignored, later touch is not`() {
        router.down(0, Pointer.PEN, 0)
        router.up(0, canceled = false, 100)
        calls.clear()
        router.down(1, Pointer.FINGER, 300)
        router.up(1, canceled = false, 320)
        expect()
        router.down(1, Pointer.FINGER, 500)
        expect("startMoving", "fingers")
    }

    @Test
    fun `hovering pen blocks palms`() {
        router.penHover(1_000)
        router.down(1, Pointer.FINGER, 1_100)
        expect()
    }

    @Test
    fun `cancelled pen stroke is discarded`() {
        router.down(0, Pointer.PEN, 0)
        router.cancel(10)
        expect("start0", "cancel0")
        router.down(0, Pointer.PEN, 20)
        router.up(0, canceled = true, 30)
        expect("start0", "cancel0")
    }

    @Test
    fun `touch that Android calls a palm is undone`() {
        router.down(1, Pointer.FINGER, 0)
        router.down(2, Pointer.FINGER, 5)
        router.up(2, canceled = true, 50)
        expect("startMoving", "fingers", "fingers", "undoMove")
        router.move(60)
        expect()
    }

    @Test
    fun `lifting one of two fingers continues with the other`() {
        router.down(1, Pointer.FINGER, 0)
        router.down(2, Pointer.FINGER, 5)
        router.up(1, canceled = false, 50)
        assertEquals(listOf(2), router.fingers)
        router.up(2, canceled = false, 60)
        expect("startMoving", "fingers", "fingers", "fingers", "stopMoving")
    }

    @Test
    fun `first touch after boot is not mistaken for a palm`() {
        router.down(1, Pointer.FINGER, 10)
        expect("startMoving", "fingers")
    }
}
