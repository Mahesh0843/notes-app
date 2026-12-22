package com.padnotes.app.editor

enum class Pointer { PEN, FINGER, OTHER }

/**
 * Decides what each pointer on the page does: the pen draws, fingers move the page, palms do nothing.
 * With [fingersDraw], one finger draws as well and two move the page.
 *
 * A touch is taken for a palm when it lands while the pen is down, or within [palmGuardMs] of the pen
 * touching or hovering, or when Android cancels it. It then stays ignored until it is lifted.
 * If a touch had already moved the page a little before it turned out to be a palm, the move is undone.
 */
class TouchRouter(private val actions: Actions, private val palmGuardMs: Long = 300) {

    interface Actions {
        fun startStroke(pointerId: Int)
        fun extendStroke(pointerId: Int)
        fun finishStroke(pointerId: Int)
        fun cancelStroke(pointerId: Int)
        fun startMoving()

        /** The set of [fingers] changed while moving. */
        fun fingersChanged()
        /** Returns whether the fingers have travelled far enough to count as moving. */
        fun move(): Boolean
        fun stopMoving(undo: Boolean)

        /** A short touch with [fingers] fingers, at least two, that did not move the page. */
        fun tap(fingers: Int)
    }

    var fingersDraw = false

    /** The pointer that is drawing, if any. */
    private var drawing: Int? = null
    private var penDraws = false
    private var drawingSinceMs = 0L
    private var lastPenMs = NEVER
    private var movingSinceMs = 0L
    private var moved = false
    private var mostFingers = 0
    private val activeFingers = ArrayList<Int>()

    /** Pointer ids of the fingers that are moving the page. */
    val fingers: List<Int> get() = activeFingers

    fun down(pointerId: Int, type: Pointer, timeMs: Long) {
        when (type) {
            Pointer.PEN -> {
                if (drawing != null && penDraws) return
                stopFingers(timeMs, palm = true)
                lastPenMs = timeMs
                startDrawing(pointerId, byPen = true, timeMs)
            }
            Pointer.FINGER -> {
                if (lastPenMs != NEVER && timeMs - lastPenMs < palmGuardMs) return
                val first = drawing
                if (first != null) {
                    // A second finger soon after the first means moving the page. Later it is a resting hand.
                    if (penDraws || timeMs - drawingSinceMs > SECOND_FINGER_MS) return
                    drawing = null
                    actions.cancelStroke(first)
                    addFinger(first, drawingSinceMs)
                    addFinger(pointerId, timeMs)
                } else if (fingersDraw && activeFingers.isEmpty()) {
                    startDrawing(pointerId, byPen = false, timeMs)
                } else {
                    addFinger(pointerId, timeMs)
                }
            }
            Pointer.OTHER -> Unit
        }
    }

    private fun startDrawing(pointerId: Int, byPen: Boolean, timeMs: Long) {
        drawing = pointerId
        penDraws = byPen
        drawingSinceMs = timeMs
        actions.startStroke(pointerId)
    }

    private fun addFinger(pointerId: Int, timeMs: Long) {
        activeFingers += pointerId
        if (activeFingers.size == 1) {
            movingSinceMs = timeMs
            moved = false
            mostFingers = 0
            actions.startMoving()
        }
        mostFingers = maxOf(mostFingers, activeFingers.size)
        actions.fingersChanged()
    }

    fun move(timeMs: Long) {
        val drawing = drawing
        if (drawing != null) {
            if (penDraws) lastPenMs = timeMs
            actions.extendStroke(drawing)
        } else if (activeFingers.isNotEmpty()) {
            if (actions.move()) moved = true
        }
    }

    /** [canceled] is Android's FLAG_CANCELED: the touch was not intended. */
    fun up(pointerId: Int, canceled: Boolean, timeMs: Long) {
        if (pointerId == drawing) {
            drawing = null
            if (penDraws) lastPenMs = timeMs
            if (canceled) actions.cancelStroke(pointerId) else actions.finishStroke(pointerId)
        } else if (pointerId in activeFingers) {
            if (canceled || activeFingers.size == 1) {
                stopFingers(timeMs, palm = canceled)
            } else {
                activeFingers.remove(pointerId)
                actions.fingersChanged()
            }
        }
    }

    /** ACTION_CANCEL: the system took the whole gesture away. */
    fun cancel(timeMs: Long) {
        drawing?.let {
            drawing = null
            if (penDraws) lastPenMs = timeMs
            actions.cancelStroke(it)
        }
        stopFingers(timeMs, palm = true)
    }

    fun penHover(timeMs: Long) {
        lastPenMs = timeMs
        stopFingers(timeMs, palm = true)
    }

    private fun stopFingers(timeMs: Long, palm: Boolean) {
        // Only for the pen: a finger that was drawing until now must have been the hand that holds it.
        drawing?.takeIf { !penDraws }?.let {
            drawing = null
            actions.cancelStroke(it)
        }
        if (activeFingers.isEmpty()) return
        activeFingers.clear()
        // After a longer time it was a deliberate move that the pen or the system interrupted.
        actions.stopMoving(undo = palm && timeMs - movingSinceMs < UNDO_WITHIN_MS)
        if (!palm && !moved && mostFingers >= 2 && timeMs - movingSinceMs <= TAP_WITHIN_MS) actions.tap(mostFingers)
    }

    private companion object {
        const val UNDO_WITHIN_MS = 1_000L
        const val TAP_WITHIN_MS = 250L
        const val SECOND_FINGER_MS = 300L
        const val NEVER = Long.MIN_VALUE
    }
}
