package com.padnotes.app.ink

import androidx.ink.strokes.Stroke
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.PageSize

/** A finished stroke with its bounds, both in page units. */
class PageStroke(val stroke: Stroke) {
    val bounds: Area? = stroke.shape.computeBoundingBox()?.let { Area(it.xMin, it.yMin, it.xMax, it.yMax) }
}

/** The page being edited, in drawing order. Use on the main thread. Kept in memory until milestone 2. */
class PageDocument(val size: PageSize = PageSize.A4) {
    private val _strokes = ArrayList<PageStroke>()
    val strokes: List<PageStroke> get() = _strokes

    /** Called after every change. [Change.REPLACED] means that earlier strokes may differ. */
    var onChange: ((Change) -> Unit)? = null

    enum class Change { APPENDED, REPLACED }

    fun append(strokes: Collection<Stroke>) {
        strokes.mapTo(_strokes, ::PageStroke)
        onChange?.invoke(Change.APPENDED)
    }

    fun clear() {
        _strokes.clear()
        onChange?.invoke(Change.REPLACED)
    }
}
