package com.padnotes.app.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchRouterTest {
    private val calls = mutableListOf<String>()
    private var fingersTravel = true
    private val router = TouchRouter(
        object : TouchRouter.Actions {
            override fun startStroke(pointerId: Int) { calls += "start$pointerId" }
            override fun extendStroke(pointerId: Int) { calls += "extend$pointerId" }
            override fun finishStroke(pointerId: Int) { calls += "finish$pointerId" }
            override fun cancelStroke(pointerId: Int) { calls += "cancel$pointerId" }
            override fun startMoving() { calls += "startMoving" }
            override fun fingersChanged() { calls += "fingers" }
            override fun move(): Boolean { calls += "move"; return fingersTravel }
            override fun tap(fingers: Int) { calls += "tap$fingers" }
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
        router.move(20)
        router.up(1, canceled = false, 50)
        assertEquals(listOf(2), router.fingers)
        router.up(2, canceled = false, 60)
        expect("startMoving", "fingers", "fingers", "move", "fingers", "stopMoving")
    }

    @Test
    fun `first touch after boot is not mistaken for a palm`() {
        router.down(1, Pointer.FINGER, 10)
        expect("startMoving", "fingers")
    }

    private fun touch(fingers: Int, liftedAt: Long, canceled: Boolean = false) {
        calls.clear()
        for (id in 1..fingers) router.down(id, Pointer.FINGER, 0)
        router.move(20)
        for (id in 1..fingers) router.up(id, canceled, liftedAt)
    }

    @Test
    fun `short touches with two or three fingers are taps`() {
        fingersTravel = false
        touch(fingers = 2, liftedAt = 150)
        assertEquals("tap2", calls.last())
        touch(fingers = 3, liftedAt = 150)
        assertEquals("tap3", calls.last())
    }

    @Test
    fun `one finger, a long touch, a pinch and a palm are not taps`() {
        fingersTravel = false
        touch(fingers = 1, liftedAt = 150)
        assertEquals("stopMoving", calls.last())
        touch(fingers = 2, liftedAt = 600)
        assertEquals("stopMoving", calls.last())
        touch(fingers = 2, liftedAt = 150, canceled = true)
        assertEquals("undoMove", calls.last())
        fingersTravel = true
        touch(fingers = 2, liftedAt = 150)
        assertEquals("stopMoving", calls.last())
    }

    @Test
    fun `one finger draws when that is turned on`() {
        router.fingersDraw = true
        router.down(0, Pointer.FINGER, 0)
        router.move(10)
        router.up(0, canceled = false, 20)
        expect("start0", "extend0", "finish0")
    }

    @Test
    fun `a second finger turns drawing into moving, and a quick one into a tap`() {
        router.fingersDraw = true
        fingersTravel = false
        router.down(0, Pointer.FINGER, 0)
        router.down(1, Pointer.FINGER, 40)
        router.up(1, canceled = false, 80)
        router.up(0, canceled = false, 90)
        expect("start0", "cancel0", "startMoving", "fingers", "fingers", "fingers", "stopMoving", "tap2")
    }

    @Test
    fun `a hand resting while a finger draws is ignored`() {
        router.fingersDraw = true
        router.down(0, Pointer.FINGER, 0)
        router.down(1, Pointer.FINGER, 1_000)
        router.move(1_010)
        router.up(1, canceled = false, 1_020)
        router.up(0, canceled = false, 1_030)
        expect("start0", "extend0", "finish0")
    }

    @Test
    fun `the pen takes over from a finger, on the glass or above it`() {
        router.fingersDraw = true
        router.down(0, Pointer.FINGER, 0)
        router.down(1, Pointer.PEN, 100)
        router.up(0, canceled = false, 150)
        router.up(1, canceled = false, 200)
        expect("start0", "cancel0", "start1", "finish1")
        router.down(0, Pointer.FINGER, 1_000)
        router.penHover(1_050)
        router.move(1_060)
        expect("start0", "cancel0")
        router.up(0, canceled = false, 1_070)
        router.down(0, Pointer.FINGER, 1_200)
        expect()
    }
}
