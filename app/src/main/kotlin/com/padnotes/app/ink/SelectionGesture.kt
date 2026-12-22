package com.padnotes.app.ink

import com.padnotes.app.editor.Grip
import com.padnotes.app.editor.Loop
import com.padnotes.app.editor.Move
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.SelectionFrame
import kotlin.math.hypot

/** One touch of the pen that selects ink or drags the selection. All positions are in page units. */
sealed interface SelectionGesture {
    fun extend(x: Float, y: Float)
    fun finish(editor: PageEditor)

    /** Selects what the drawn loop surrounds, or with a tap, the stroke below the pen. */
    class Select(private val x: Float, private val y: Float, private val reach: Float, private val detail: Float) :
        SelectionGesture {
        val loop = Loop().apply { add(x, y, detail) }

        override fun extend(x: Float, y: Float) = loop.add(x, y, detail)

        override fun finish(editor: PageEditor) {
            if (maxOf(loop.bounds.width, loop.bounds.height) <= reach) editor.selectAt(x, y, reach)
            else editor.selectInside(loop)
        }
    }

    /** Moves or resizes. Nothing changes before the pen has travelled [slop], so that a tap has no effect. */
    class Drag(
        private val frame: SelectionFrame,
        private val grip: Grip,
        private val fromX: Float,
        private val fromY: Float,
        private val slop: Float,
        private val page: PageSize,
        private val minScale: Float,
    ) : SelectionGesture {
        private var started = false
        var move = Move.NONE
            private set

        override fun extend(x: Float, y: Float) {
            if (hypot(x - fromX, y - fromY) > slop) started = true
            if (started) move = frame.drag(grip, x - fromX, y - fromY, page, minScale)
        }

        override fun finish(editor: PageEditor) = editor.moveSelection(move)
    }
}
