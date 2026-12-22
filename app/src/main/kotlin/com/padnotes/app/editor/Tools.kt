package com.padnotes.app.editor

enum class Tool { PEN, HIGHLIGHTER, ERASER }

/** [size] is in page units. */
data class ToolStyle(val color: Int, val size: Float)

data class NamedColor(val name: InkColor, val argb: Int)

enum class InkColor { BLACK, BLUE, RED, GREEN, YELLOW, PINK }

/** The selected tool and the last colour and width used with each tool. */
data class ToolState(
    val tool: Tool = Tool.PEN,
    private val pen: ToolStyle = ToolStyle(PEN_COLORS.first().argb, PEN_SIZES[1]),
    private val highlighter: ToolStyle = ToolStyle(HIGHLIGHTER_COLORS.first().argb, HIGHLIGHTER_SIZES[1]),
) {
    /** Null for the eraser, which has neither colour nor width. */
    val style: ToolStyle?
        get() = when (tool) {
            Tool.PEN -> pen
            Tool.HIGHLIGHTER -> highlighter
            Tool.ERASER -> null
        }

    val colors: List<NamedColor>
        get() = when (tool) {
            Tool.PEN -> PEN_COLORS
            Tool.HIGHLIGHTER -> HIGHLIGHTER_COLORS
            Tool.ERASER -> emptyList()
        }

    val sizes: List<Float>
        get() = when (tool) {
            Tool.PEN -> PEN_SIZES
            Tool.HIGHLIGHTER -> HIGHLIGHTER_SIZES
            Tool.ERASER -> emptyList()
        }

    fun withStyle(change: ToolStyle.() -> ToolStyle): ToolState = when (tool) {
        Tool.PEN -> copy(pen = pen.change())
        Tool.HIGHLIGHTER -> copy(highlighter = highlighter.change())
        Tool.ERASER -> this
    }

    private companion object {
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
        val PEN_SIZES = listOf(1.6f, 2.6f, 4.5f)
        val HIGHLIGHTER_SIZES = listOf(16f, 26f, 40f)
    }
}
