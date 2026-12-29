package com.padnotes.app.paint

import android.graphics.Color

enum class PaintTool {
    BRUSH, ERASER, SMUDGE, FILL,

    /** Takes the colour from the painting. */
    PICK,

    /** Moves, turns and resizes what is on the layer. */
    MOVE,
}

/** What the brush follows: the pen itself, or a shape between where it went down and where it is now. */
enum class Guide { FREE, LINE, RECTANGLE, ELLIPSE }

enum class FillPattern { PLAIN, RAINBOW, STRIPES, DOTS, HEARTS, HALFTONE, ZIGZAG, BURST, LAVA, HOLOGRAM, GALAXY }

data class PaintTools(
    val tool: PaintTool = PaintTool.BRUSH,
    /** Used instead of [tool] while a pen button is held down. */
    val held: PaintTool? = null,
    val brush: PaintBrush = PaintBrush.PEN,
    val color: Int = 0xFF1E6FD9.toInt(),
    /** Size relative to what the brush normally has. */
    val sizes: Map<PaintBrush, Float> = emptyMap(),
    val opacity: Float = 1f,
    val steadiness: Float = 0.3f,
    val symmetry: Symmetry = Symmetry.NONE,
    val guide: Guide = Guide.FREE,
    val pattern: FillPattern = FillPattern.PLAIN,
    val sticker: String = "⭐",
) {
    val current get() = held ?: tool

    /** The brush in use, also for tools that work like one. */
    val activeBrush get() = when (current) {
        PaintTool.ERASER -> PaintBrush.ERASER
        PaintTool.SMUDGE -> PaintBrush.SMUDGE
        else -> brush
    }
    val sizeFactor get() = sizes[activeBrush] ?: 1f

    fun withSize(factor: Float) = copy(sizes = sizes + (activeBrush to factor))
    fun withBrush(brush: PaintBrush) = copy(tool = PaintTool.BRUSH, brush = brush)

    fun style(eraser: Boolean = false): StrokeStyle {
        val brush = if (eraser) PaintBrush.ERASER else activeBrush
        return StrokeStyle(
            brush, color or Color.BLACK, brush.size * (sizes[brush] ?: 1f), opacity, symmetry,
            if (guide == Guide.FREE) steadiness else 0f, sticker,
        )
    }

    companion object {
        const val SMALLEST = 0.1f
        const val LARGEST = 4f
    }
}
