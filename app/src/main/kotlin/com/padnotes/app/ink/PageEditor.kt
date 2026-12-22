package com.padnotes.app.ink

import androidx.ink.strokes.Stroke
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.History
import com.padnotes.app.editor.Tool
import java.util.UUID

/** Every change to the page goes through here, so that screen, undo history and storage always agree. */
class PageEditor(val document: PageDocument = PageDocument(), private val save: (Edit<PageStroke>) -> Unit) {
    private val history = History<PageStroke>()
    private var nextZ = 0L

    /** Strokes erased since the eraser touched down. They are saved, and undone, as one action. */
    private val erased = ArrayList<PageStroke>()

    val canUndo get() = history.canUndo
    val canRedo get() = history.canRedo
    var onHistoryChange: (() -> Unit)? = null

    fun load(strokes: List<PageStroke>) {
        document.apply(Edit(added = strokes))
        nextZ = (strokes.maxOfOrNull { it.zOrder } ?: -1) + 1
    }

    fun add(strokes: List<Pair<Tool, Stroke>>) = perform(
        Edit(added = strokes.map { (tool, stroke) -> PageStroke(UUID.randomUUID().toString(), nextZ++, tool, stroke) }),
    )

    // The buttons can be tapped while the pen is still erasing. What is erased so far then counts as done,
    // as cancelling it later would bring back strokes that these actions have already dealt with.
    fun clear() {
        finishErasing()
        perform(Edit(removed = document.strokes.toList()))
    }

    fun erase(x0: Float, y0: Float, x1: Float, y1: Float, radius: Float) {
        val touched = document.strokes.filter { it.isTouchedBy(x0, y0, x1, y1, radius) }
        if (touched.isEmpty()) return
        erased += touched
        document.apply(Edit(removed = touched))
    }

    fun finishErasing() {
        if (erased.isEmpty()) return
        commit(Edit(removed = erased.toList()))
        erased.clear()
    }

    /** The touch turned out to be unintended: put everything back. */
    fun cancelErasing() {
        document.apply(Edit(added = erased.toList()))
        erased.clear()
    }

    fun undo() {
        finishErasing()
        replay(history.undo())
    }

    fun redo() {
        finishErasing()
        replay(history.redo())
    }

    private fun perform(edit: Edit<PageStroke>) {
        if (edit.isEmpty) return
        document.apply(edit)
        commit(edit)
    }

    private fun commit(edit: Edit<PageStroke>) {
        history.record(edit)
        save(edit)
        reportHistory()
    }

    private fun replay(edit: Edit<PageStroke>?) {
        if (edit == null) return
        document.apply(edit)
        save(edit)
        reportHistory()
    }

    private fun reportHistory() {
        onHistoryChange?.invoke()
    }
}
