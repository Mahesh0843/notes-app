package com.padnotes.app.editor

/** One user action: these strokes disappeared and those appeared. Its reverse is the same thing swapped. */
data class Edit<S>(val added: List<S> = emptyList(), val removed: List<S> = emptyList()) {
    val isEmpty get() = added.isEmpty() && removed.isEmpty()
    fun reversed() = Edit(added = removed, removed = added)
}

/** What can be undone and redone. [limit] bounds memory, as undone strokes are kept here. */
class History<S>(private val limit: Int = 500) {
    private val done = ArrayDeque<Edit<S>>()
    private val undone = ArrayDeque<Edit<S>>()

    val canUndo get() = done.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()

    fun record(edit: Edit<S>) {
        if (edit.isEmpty) return
        undone.clear()
        done.addLast(edit)
        if (done.size > limit) done.removeFirst()
    }

    /** Returns the edit to carry out now, or null when there is nothing to undo. */
    fun undo(): Edit<S>? = done.removeLastOrNull()?.let {
        undone.addLast(it)
        it.reversed()
    }

    fun redo(): Edit<S>? = undone.removeLastOrNull()?.also(done::addLast)
}
