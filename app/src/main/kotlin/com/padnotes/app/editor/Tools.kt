package com.padnotes.app.editor

enum class Tool { PEN, HIGHLIGHTER }

/** [size] is in page units. */
data class ToolStyle(val color: Int, val size: Float)

data class NamedColor(val name: InkColor, val argb: Int)

enum class InkColor { BLACK, BLUE, RED, GREEN, YELLOW, PINK }

/** The selected tool and the last colour and width used with each tool. */
data class ToolState(
    val tool: Tool = Tool.PEN,
    val pen: ToolStyle = ToolStyle(ToolState.colorsOf(Tool.PEN).first().argb, ToolState.sizesOf(Tool.PEN)[1]),
    val highlighter: ToolStyle = ToolStyle(ToolState.colorsOf(Tool.HIGHLIGHTER).first().argb, ToolState.sizesOf(Tool.HIGHLIGHTER)[1]),
) {
    val style: ToolStyle get() = if (tool == Tool.PEN) pen else highlighter

    fun withStyle(change: ToolStyle.() -> ToolStyle): ToolState =
        if (tool == Tool.PEN) copy(pen = pen.change()) else copy(highlighter = highlighter.change())

    companion object {
        private val PEN_COLORS = listOf(
            NamedColor(InkColor.BLACK, 0xFF1C1B1A.toInt()),
            NamedColor(InkColor.BLUE, 0xFF1F4FA3.toInt()),
            NamedColor(InkColor.RED, 0xFFB3261E.toInt()),
            NamedColor(InkColor.GREEN, 0xFF2E6B3A.toInt()),
        )
        private val HIGHLIGHTER_COLORS = listOf(
            NamedColor(InkColor.YELLOW, 0x73FFD60A),
            NamedColor(InkColor.GREEN, 0x6652D66B),
            NamedColor(InkColor.PINK, 0x66FF5CA8),
        )
        private val PEN_SIZES = listOf(1.6f, 2.6f, 4.5f)
        private val HIGHLIGHTER_SIZES = listOf(16f, 26f, 40f)

        fun colorsOf(tool: Tool) = if (tool == Tool.PEN) PEN_COLORS else HIGHLIGHTER_COLORS
        fun sizesOf(tool: Tool) = if (tool == Tool.PEN) PEN_SIZES else HIGHLIGHTER_SIZES
    }
}
