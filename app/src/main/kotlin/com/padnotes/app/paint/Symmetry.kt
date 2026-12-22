package com.padnotes.app.paint

/** Copies every mark around the middle of the painting. */
enum class Symmetry(private val turns: Int, private val mirrored: Boolean) {
    NONE(1, false),
    MIRROR(1, true),
    FOUR(2, true),
    SPIN(5, false),
    KALEIDOSCOPE(6, true),
    MANDALA(12, true);

    /** Turned by [degrees] around the middle, after being mirrored left to right if [flipped]. */
    data class Copy(val degrees: Float, val flipped: Boolean)

    val copies: List<Copy> = (0 until turns).flatMap { turn ->
        val degrees = turn * 360f / turns
        if (mirrored) listOf(Copy(degrees, false), Copy(degrees, true)) else listOf(Copy(degrees, false))
    }
}
