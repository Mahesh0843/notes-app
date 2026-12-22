package com.padnotes.app.ink

import androidx.ink.strokes.Stroke
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.History
import com.padnotes.app.editor.Loop
import com.padnotes.app.editor.Move
import com.padnotes.app.editor.Nib
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.moveWithin
import java.util.UUID
import java.util.stream.Collectors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Every change to the page goes through here, so that screen, undo history and storage always agree. */
class PageEditor(val document: PageDocument = PageDocument(), private val save: (Edit<PageStroke>) -> Unit) {
    private val history = History<PageStroke>()
    private var nextZ = 0L

    /** Strokes erased since the eraser touched down. They are saved, and undone, as one action. */
    private val erased = ArrayList<PageStroke>()

    /** The strokes marked with the lasso, in drawing order. Always strokes that are on the page now. */
    private val _selection = MutableStateFlow<List<PageStroke>>(emptyList())
    val selection: StateFlow<List<PageStroke>> = _selection

    val canUndo get() = history.canUndo
    val canRedo get() = history.canRedo
    var onHistoryChange: (() -> Unit)? = null

    fun load(strokes: List<PageStroke>) {
        document.apply(Edit(added = strokes))
        nextZ = (strokes.maxOfOrNull { it.zOrder } ?: -1) + 1
    }

    fun add(strokes: List<Pair<Nib, Stroke>>) = perform(
        Edit(added = strokes.map { (nib, stroke) -> PageStroke(UUID.randomUUID().toString(), nextZ++, nib, stroke) }),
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
        change(Edit(removed = touched))
    }

    fun finishErasing() {
        if (erased.isEmpty()) return
        commit(Edit(removed = erased.toList()))
        erased.clear()
    }

    /** The touch turned out to be unintended: put everything back. */
    fun cancelErasing() {
        change(Edit(added = erased.toList()))
        erased.clear()
    }

    fun selectInside(loop: Loop) {
        _selection.value = document.strokes.filter { it.isInside(loop) }
    }

    /** Selects the topmost stroke at a point, or nothing. */
    fun selectAt(x: Float, y: Float, reach: Float) {
        _selection.value = listOfNotNull(document.strokes.lastOrNull { it.isTouchedBy(x, y, x, y, reach) })
    }

    fun deselect() {
        _selection.value = emptyList()
    }

    fun moveSelection(move: Move) {
        if (move == Move.NONE) return
        finishErasing()
        val old = selection.value
        // Every outline is calculated anew, which takes a while for a full page, so all cores help.
        perform(Edit(added = old.parallelStream().map { it.moved(move) }.collect(Collectors.toList()), removed = old))
    }

    /** Only strokes made with [tool] change: a pen colour would turn a highlight into a solid bar. */
    fun recolorSelection(tool: Tool, color: Int) {
        finishErasing()
        val old = selection.value.filter { it.nib.tool == tool && it.stroke.brush.colorIntArgb != color }
        perform(Edit(added = old.map { it.recolored(color) }, removed = old))
    }

    fun deleteSelection() {
        finishErasing()
        perform(Edit(removed = selection.value))
    }

    /**
     * Adds copies of [strokes] and selects them. They keep their place, slightly shifted if the originals are
     * there too, unless that is outside the [visible] part of the page.
     */
    fun paste(strokes: List<PageStroke>, visible: Area?) {
        finishErasing()
        val from = boundsOf(strokes) ?: return
        val ids = strokes.mapTo(HashSet()) { it.id }
        val shift = if (document.strokes.any { it.id in ids }) PASTE_SHIFT else 0f
        var move = moveWithin(from, shift, shift, document.size)
        if (visible != null && !visible.overlaps(move.of(from))) {
            val dx = (visible.left + visible.right - from.left - from.right) / 2
            val dy = (visible.top + visible.bottom - from.top - from.bottom) / 2
            move = moveWithin(from, dx, dy, document.size)
        }
        val first = nextZ
        nextZ += strokes.size
        val copies = strokes.indices.toList().parallelStream()
            .map { strokes[it].moved(move, UUID.randomUUID().toString(), first + it) }.collect(Collectors.toList())
        perform(Edit(added = copies))
        _selection.value = copies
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
        change(edit)
        commit(edit)
    }

    private fun commit(edit: Edit<PageStroke>) {
        history.record(edit)
        save(edit)
        reportHistory()
    }

    private fun replay(edit: Edit<PageStroke>?) {
        if (edit == null) return
        change(edit)
        save(edit)
        reportHistory()
    }

    /** A moved or recoloured stroke keeps its ID, so it stays selected, also when that is undone. */
    private fun change(edit: Edit<PageStroke>) {
        document.apply(edit)
        if (_selection.value.isEmpty() || edit.removed.isEmpty()) return
        val ids = _selection.value.mapTo(HashSet()) { it.id }
        _selection.value = document.strokes.filter { it.id in ids }
    }

    private fun reportHistory() {
        onHistoryChange?.invoke()
    }

    private companion object {
        /** In page units; about half a line of handwriting. */
        const val PASTE_SHIFT = 16f
    }
}
