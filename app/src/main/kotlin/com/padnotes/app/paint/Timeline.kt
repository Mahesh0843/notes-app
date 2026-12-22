package com.padnotes.app.paint

/**
 * Undo and redo by keeping earlier states. [costOf] tells how much memory a state needs beyond the one
 * before it. The oldest states are forgotten when more than [budget] is used, but one step always remains.
 */
class Timeline<S>(start: S, private val budget: Long, private val costOf: (new: S, old: S) -> Long) {
    private class Step<S>(val state: S, val cost: Long)

    private val past = ArrayDeque<Step<S>>()
    private val future = ArrayDeque<Step<S>>()
    private var step = Step(start, 0L)

    val now: S get() = step.state
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun record(state: S) {
        future.clear()
        past.addLast(step)
        step = Step(state, costOf(state, step.state))
        var used = step.cost + past.sumOf { it.cost }
        while (past.size > 1 && (used > budget || past.size > MAX_STEPS)) used -= past.removeFirst().cost
    }

    /** Changes the present without a step of its own, for example while a slider is dragged. */
    fun amend(state: S) {
        step = Step(state, step.cost)
    }

    fun undo() {
        val before = past.removeLastOrNull() ?: return
        future.addLast(step)
        step = before
    }

    fun redo() {
        val after = future.removeLastOrNull() ?: return
        past.addLast(step)
        step = after
    }

    private companion object {
        const val MAX_STEPS = 100
    }
}
