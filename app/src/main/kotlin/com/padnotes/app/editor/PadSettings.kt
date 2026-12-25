package com.padnotes.app.editor

/** How much pressing harder widens the line. */
enum class PenPressure(val nib: Nib) {
    OFF(Nib.PEN_EVEN), LOW(Nib.PEN_LOW), MEDIUM(Nib.PEN_MEDIUM), HIGH(Nib.PEN_HIGH)
}

data class PadSettings(
    val pressure: PenPressure = PenPressure.MEDIUM,
    val fingerDraws: Boolean = false,
    /** Two-finger tap for undo, three-finger tap for redo. */
    val tapGestures: Boolean = true,
    /** Painting in the play section makes music. */
    val playSounds: Boolean = true,
    /** The language in which handwriting is read for the search, as a tag. Null if it is not read. */
    val handwriting: String? = null,
    val buttons: Map<String, ButtonAction> = PenButtons.DEFAULTS,
)
