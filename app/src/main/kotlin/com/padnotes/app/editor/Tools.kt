package com.padnotes.app.editor

enum class Tool { PEN, HIGHLIGHTER, ERASER, LASSO }

/**
 * How a stroke looks apart from colour and width. [key] is stored with every stroke, so neither the keys
 * nor what they stand for may ever change.
 */
enum class Nib(val key: String, val tool: Tool) {
    /** Used up to version 0.4. Only gets wider in the top fifth of the pressure range. */
    PEN_CLASSIC("pen", Tool.PEN),
    PEN_EVEN("pen-even", Tool.PEN),
    PEN_LOW("pen-low", Tool.PEN),
    PEN_MEDIUM("pen-medium", Tool.PEN),
    PEN_HIGH("pen-high", Tool.PEN),
    HIGHLIGHTER("highlighter", Tool.HIGHLIGHTER),
}

/** [size] is in page units. */
data class ToolStyle(val color: Int, val size: Float)

data class NamedColor(val name: InkColor, val argb: Int)

enum class InkColor { BLACK, BLUE, RED, GREEN, YELLOW, PINK }

/**
 * The tool [chosen] in the toolbar, the one [held] with a pen button instead, and the last colour and width
 * used with each tool.
 */
data class ToolState(
    val chosen: Tool = Tool.PEN,
    val held: Tool? = null,
    private val pen: ToolStyle = ToolStyle(PEN_COLORS.first().argb, PEN_SIZES[1]),
    private val highlighter: ToolStyle = ToolStyle(HIGHLIGHTER_COLORS.first().argb, HIGHLIGHTER_SIZES[1]),
) {
    /** The tool that works now. */
    val tool get() = held ?: chosen

    /** Null for the eraser and the lasso, which have neither colour nor width. */
    val style: ToolStyle?
        get() = when (tool) {
            Tool.PEN -> pen
            Tool.HIGHLIGHTER -> highlighter
            Tool.ERASER, Tool.LASSO -> null
        }

    val colors: List<NamedColor>
        get() = when (tool) {
            Tool.PEN -> PEN_COLORS
            Tool.HIGHLIGHTER -> HIGHLIGHTER_COLORS
            Tool.ERASER, Tool.LASSO -> emptyList()
        }

    val sizes: List<Float>
        get() = when (tool) {
            Tool.PEN -> PEN_SIZES
            Tool.HIGHLIGHTER -> HIGHLIGHTER_SIZES
            Tool.ERASER, Tool.LASSO -> emptyList()
        }

    fun withStyle(change: ToolStyle.() -> ToolStyle): ToolState = when (tool) {
        Tool.PEN -> copy(pen = pen.change())
        Tool.HIGHLIGHTER -> copy(highlighter = highlighter.change())
        Tool.ERASER, Tool.LASSO -> this
    }

    companion object {
        val PEN_COLORS = listOf(
            NamedColor(InkColor.BLACK, 0xFF1C1B1A.toInt()),
            NamedColor(InkColor.BLUE, 0xFF1F4FA3.toInt()),
            NamedColor(InkColor.RED, 0xFFB3261E.toInt()),
            NamedColor(InkColor.GREEN, 0xFF2E6B3A.toInt()),
        )
        val HIGHLIGHTER_COLORS = listOf(
            NamedColor(InkColor.YELLOW, 0x73FFD60A),
            NamedColor(InkColor.GREEN, 0x6652D66B),
            NamedColor(InkColor.PINK, 0x66FF5CA8),
        )
        private val PEN_SIZES = listOf(1.6f, 2.6f, 4.5f)
        private val HIGHLIGHTER_SIZES = listOf(16f, 26f, 40f)
    }
}
