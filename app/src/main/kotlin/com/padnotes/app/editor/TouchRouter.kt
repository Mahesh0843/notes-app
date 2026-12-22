package com.padnotes.app.editor

enum class Pointer { PEN, FINGER, OTHER }

/**
 * Decides what each pointer on the page does: the pen draws, fingers move the page, palms do nothing.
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
        fun move()
        fun stopMoving(undo: Boolean)
    }

    private var pen: Int? = null
    private var lastPenMs = NEVER
    private var movingSinceMs = 0L
    private val activeFingers = ArrayList<Int>()

    /** Pointer ids of the fingers that are moving the page. */
    val fingers: List<Int> get() = activeFingers

    fun down(pointerId: Int, type: Pointer, timeMs: Long) {
        when (type) {
            Pointer.PEN -> {
                if (pen != null) return
                stopFingers(timeMs, palm = true)
                pen = pointerId
                lastPenMs = timeMs
                actions.startStroke(pointerId)
            }
            Pointer.FINGER -> {
                if (pen != null || (lastPenMs != NEVER && timeMs - lastPenMs < palmGuardMs)) return
                activeFingers += pointerId
                if (activeFingers.size == 1) {
                    movingSinceMs = timeMs
                    actions.startMoving()
                }
                actions.fingersChanged()
            }
            Pointer.OTHER -> Unit
        }
    }

    fun move(timeMs: Long) {
        val drawing = pen
        if (drawing != null) {
            lastPenMs = timeMs
            actions.extendStroke(drawing)
        } else if (activeFingers.isNotEmpty()) {
            actions.move()
        }
    }

    /** [canceled] is Android's FLAG_CANCELED: the touch was not intended. */
    fun up(pointerId: Int, canceled: Boolean, timeMs: Long) {
        if (pointerId == pen) {
            pen = null
            lastPenMs = timeMs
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
        pen?.let {
            pen = null
            lastPenMs = timeMs
            actions.cancelStroke(it)
        }
        stopFingers(timeMs, palm = true)
    }

    fun penHover(timeMs: Long) {
        lastPenMs = timeMs
        stopFingers(timeMs, palm = true)
    }

    private fun stopFingers(timeMs: Long, palm: Boolean) {
        if (activeFingers.isEmpty()) return
        activeFingers.clear()
        // After a longer time it was a deliberate move that the pen or the system interrupted.
        actions.stopMoving(undo = palm && timeMs - movingSinceMs < UNDO_WITHIN_MS)
    }

    private companion object {
        const val UNDO_WITHIN_MS = 1_000L
        const val NEVER = Long.MIN_VALUE
    }
}
