package com.padnotes.app.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class PenButtonsTest {
    private val calls = mutableListOf<String>()
    private val buttons = PenButtons { button, down -> calls += (if (down) "+" else "-") + button }

    private fun expect(vararg expected: String) {
        assertEquals(expected.toList(), calls)
        calls.clear()
    }

    @Test
    fun `reads button states`() {
        buttons.motion(0)
        buttons.motion(32)
        buttons.motion(32)
        buttons.motion(64)
        expect("+primary", "-primary", "+secondary")
        buttons.motion(4)
        expect("-secondary", "+state:4")
    }

    @Test
    fun `reads keys, once however often they repeat`() {
        repeat(3) { buttons.key(93, 109, down = true) }
        buttons.key(93, 109, down = false)
        buttons.key(0, 700, down = true)
        expect("+key:93", "-key:93", "+scan:700")
    }

    @Test
    fun `a press reported as key and as state counts once`() {
        buttons.key(308, 0, down = true)
        buttons.motion(32)
        buttons.motion(0)
        expect("+primary")
        buttons.key(308, 0, down = false)
        expect("-primary")
    }

    @Test
    fun `nothing stays pressed in the background`() {
        buttons.key(309, 0, down = true)
        buttons.motion(32)
        calls.clear()
        buttons.releaseAll()
        assertEquals(setOf("-primary", "-secondary"), calls.toSet())
        calls.clear()
        buttons.key(309, 0, down = false)
        buttons.motion(0)
        expect()
    }
}
