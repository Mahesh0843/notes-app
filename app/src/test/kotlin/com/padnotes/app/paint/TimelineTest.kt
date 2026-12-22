package com.padnotes.app.paint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {
    private fun timeline(budget: Long = 1_000) = Timeline("0", budget) { new, _ -> new.length.toLong() }

    @Test
    fun `undo and redo go back and forth`() {
        val t = timeline()
        t.record("1")
        t.record("2")
        t.undo()
        assertEquals("1", t.now)
        t.redo()
        assertEquals("2", t.now)
        assertFalse(t.canRedo)
        t.undo()
        t.undo()
        assertEquals("0", t.now)
        assertFalse(t.canUndo)
        t.undo()
        assertEquals("0", t.now)
    }

    @Test
    fun `a new change ends redo`() {
        val t = timeline()
        t.record("1")
        t.undo()
        t.record("2")
        assertFalse(t.canRedo)
        t.undo()
        assertEquals("0", t.now)
    }

    @Test
    fun `amending makes no step`() {
        val t = timeline()
        t.record("1")
        t.amend("1b")
        t.amend("1c")
        t.undo()
        assertEquals("0", t.now)
        t.redo()
        assertEquals("1c", t.now)
    }

    @Test
    fun `the oldest steps go when memory runs out, but one always stays`() {
        val t = timeline(budget = 5)
        for (state in listOf("aa", "bb", "cc", "dd")) t.record(state)
        t.undo()
        t.undo()
        assertEquals("cc", t.now)
        assertFalse(t.canUndo)
        t.record("much too long")
        assertTrue(t.canUndo)
    }
}
