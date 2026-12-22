package com.padnotes.app.editor

/** What a pen button does. "Hold" actions last while the button is down. */
enum class ButtonAction(val holds: Tool? = null) {
    NOTHING,
    HOLD_ERASER(Tool.ERASER),
    HOLD_LASSO(Tool.LASSO),
    HOLD_HIGHLIGHTER(Tool.HIGHLIGHTER),

    /** For pens that report a press but not how long it lasts. */
    SWITCH_ERASER,
    UNDO,
    REDO,
}

/**
 * Turns what Android reports about pen buttons into presses and releases of named buttons.
 *
 * How the Focus Pen reports its buttons is not documented. It may be a button state in the pen's motion
 * events, a key as from a keyboard, or both at once, so both are read and the standard ones count as one.
 */
class PenButtons(private val onChange: (button: String, down: Boolean) -> Unit) {
    private var inMotion = emptySet<String>()
    private val keys = HashSet<String>()

    /** [state] is the button state of a motion event of the pen. */
    fun motion(state: Int) {
        val now = (0 until Int.SIZE_BITS).map { 1 shl it }.filter { state and it != 0 }
            .mapTo(HashSet()) { STANDARD_STATES[it] ?: "state:$it" }
        val before = inMotion
        inMotion = now
        for (button in before - now) if (button !in keys) onChange(button, false)
        for (button in now - before) if (button !in keys) onChange(button, true)
    }

    fun key(keyCode: Int, scanCode: Int, down: Boolean) {
        val button = nameOfKey(keyCode, scanCode)
        // A key that is held down is reported again and again.
        val changed = if (down) keys.add(button) else keys.remove(button)
        if (changed && button !in inMotion) onChange(button, down)
    }

    /** The app is no longer told about releases, for example because it went to the background. */
    fun releaseAll() {
        val held = keys + inMotion
        keys.clear()
        inMotion = emptySet()
        for (button in held) onChange(button, false)
    }

    companion object {
        const val PRIMARY = "primary"
        const val SECONDARY = "secondary"
        const val TERTIARY = "tertiary"
        const val TAIL = "tail"

        // MotionEvent.BUTTON_STYLUS_* and KeyEvent.KEYCODE_STYLUS_BUTTON_*
        private val STANDARD_STATES = mapOf(32 to PRIMARY, 64 to SECONDARY)
        private val STANDARD_KEYS = mapOf(308 to PRIMARY, 309 to SECONDARY, 310 to TERTIARY, 311 to TAIL)

        fun nameOfKey(keyCode: Int, scanCode: Int) =
            STANDARD_KEYS[keyCode] ?: if (keyCode != 0) "key:$keyCode" else "scan:$scanCode"

        /** Until changed in the settings. Other buttons do nothing until they are set up there. */
        val DEFAULTS = mapOf(PRIMARY to ButtonAction.HOLD_ERASER, SECONDARY to ButtonAction.HOLD_LASSO)
    }
}
