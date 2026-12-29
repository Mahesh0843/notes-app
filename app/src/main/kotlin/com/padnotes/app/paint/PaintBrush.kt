package com.padnotes.app.paint

/** The shape of a single mark. */
enum class Tip {
    ROUND, SOFT, FLAT, BRISTLES, NEON, STAR, HEART, BUBBLE, FLOWER, SNOWFLAKE, HAIR, LEAF, SPARK, PIXEL, STICKER,
    /** Printed dots on a grid. */
    SCREEN, BOLT, STREAK,
    /** Two thin lines side by side. */
    RAILS, FLAME, STARDUST,
    /** A round tube with light on it. */
    TUBE,
    /** One line with a red and a blue shadow. */
    ANAGLYPH,
}

/** Where the colour of each mark comes from. */
enum class Coloring {
    CHOSEN, RAINBOW, CONFETTI, SHADES, FIRE, COSMOS,
    /** The chosen colour and white, in turn. */
    CANDY,
}

/** Structure of the paper that shows through. */
enum class Grain { NONE, PAPER, WAX, WATER }

enum class BrushGroup { REAL, COMIC, MAGIC, TOOL }

/** Everything that makes one brush differ from another. Lengths are relative to the brush size. */
enum class PaintBrush(
    val group: BrushGroup,
    val tip: Tip,
    val size: Float,
    val spacing: Float,
    /** Size of a mark, for brushes that spread many small ones over their size. */
    val mark: Float = 1f,
    /** How strong a single mark is, and the whole stroke at most. */
    val flow: Float = 1f,
    val strength: Float = 1f,
    /** How thin the lightest touch is. */
    val thinnest: Float = 1f,
    val flowByPressure: Boolean = false,
    val scatter: Float = 0f,
    val count: Int = 1,
    val sizeJitter: Float = 0f,
    /** Random turn of each mark in degrees, on top of the direction of travel if [follows]. */
    val turn: Float = 0f,
    val follows: Boolean = false,
    val coloring: Coloring = Coloring.CHOSEN,
    val grain: Grain = Grain.NONE,
    /** Darkens what is below, like see-through colour. */
    val glazes: Boolean = false,
) {
    PEN(BrushGroup.REAL, Tip.ROUND, 10f, 0.08f, thinnest = 0.15f),
    PENCIL(BrushGroup.REAL, Tip.ROUND, 7f, 0.15f, flow = 0.55f, thinnest = 0.6f, flowByPressure = true, grain = Grain.PAPER),
    MARKER(BrushGroup.REAL, Tip.FLAT, 36f, 0.05f, strength = 0.75f, glazes = true),
    CALLIGRAPHY(BrushGroup.REAL, Tip.FLAT, 26f, 0.04f, thinnest = 0.5f),
    CRAYON(BrushGroup.REAL, Tip.ROUND, 28f, 0.12f, flow = 0.8f, thinnest = 0.8f, grain = Grain.WAX),
    OIL(BrushGroup.REAL, Tip.BRISTLES, 60f, 0.04f, thinnest = 0.6f),
    WATERCOLOR(BrushGroup.REAL, Tip.SOFT, 90f, 0.14f, flow = 0.4f, strength = 0.6f, thinnest = 0.5f, grain = Grain.WATER, glazes = true),
    AIRBRUSH(BrushGroup.REAL, Tip.SOFT, 120f, 0.12f, flow = 0.17f, flowByPressure = true),
    SPRAY(BrushGroup.REAL, Tip.ROUND, 130f, 0.05f, mark = 0.06f, flow = 0.7f, scatter = 0.5f, count = 10, sizeJitter = 0.6f),

    CHALK(BrushGroup.REAL, Tip.ROUND, 40f, 0.05f, mark = 0.45f, flow = 0.6f, scatter = 0.32f, count = 3, sizeJitter = 0.5f, grain = Grain.WAX),

    INK(BrushGroup.COMIC, Tip.ROUND, 30f, 0.03f, thinnest = 0.05f),
    SCREEN(BrushGroup.COMIC, Tip.SCREEN, 130f, 0.15f),
    SPEED(BrushGroup.COMIC, Tip.STREAK, 110f, 0.12f, scatter = 0.45f, sizeJitter = 0.6f, turn = 2f, follows = true),
    LIGHTNING(BrushGroup.COMIC, Tip.BOLT, 90f, 1.1f, follows = true),
    DOUBLE(BrushGroup.COMIC, Tip.RAILS, 30f, 0.04f, thinnest = 0.6f),
    DOTTED(BrushGroup.COMIC, Tip.ROUND, 16f, 1.9f),

    NEON(BrushGroup.MAGIC, Tip.NEON, 24f, 0.08f, thinnest = 0.6f),
    RAINBOW(BrushGroup.MAGIC, Tip.ROUND, 40f, 0.06f, thinnest = 0.6f, coloring = Coloring.RAINBOW),
    RAINBOW_NEON(BrushGroup.MAGIC, Tip.NEON, 24f, 0.08f, thinnest = 0.6f, coloring = Coloring.RAINBOW),
    GLITTER(BrushGroup.MAGIC, Tip.SPARK, 90f, 0.12f, mark = 0.4f, scatter = 0.5f, count = 3, sizeJitter = 0.8f, turn = 180f, coloring = Coloring.SHADES),
    STARS(BrushGroup.MAGIC, Tip.STAR, 70f, 0.6f, mark = 0.7f, scatter = 0.6f, sizeJitter = 0.6f, turn = 180f, coloring = Coloring.CONFETTI),
    HEARTS(BrushGroup.MAGIC, Tip.HEART, 70f, 0.7f, mark = 0.7f, scatter = 0.5f, sizeJitter = 0.5f, turn = 30f, coloring = Coloring.SHADES),
    BUBBLES(BrushGroup.MAGIC, Tip.BUBBLE, 90f, 0.5f, mark = 0.7f, scatter = 0.6f, sizeJitter = 0.7f, coloring = Coloring.CONFETTI),
    FLOWERS(BrushGroup.MAGIC, Tip.FLOWER, 80f, 0.8f, mark = 0.8f, scatter = 0.4f, sizeJitter = 0.5f, turn = 180f, coloring = Coloring.CONFETTI),
    LEAVES(BrushGroup.MAGIC, Tip.LEAF, 60f, 0.4f, mark = 0.7f, scatter = 0.4f, sizeJitter = 0.5f, turn = 70f, follows = true, coloring = Coloring.SHADES),
    SNOW(BrushGroup.MAGIC, Tip.SNOWFLAKE, 70f, 0.7f, mark = 0.7f, scatter = 0.7f, sizeJitter = 0.7f, turn = 180f),
    FUR(BrushGroup.MAGIC, Tip.HAIR, 70f, 0.05f, sizeJitter = 0.5f, turn = 50f, follows = true, coloring = Coloring.SHADES),
    FIRE(BrushGroup.MAGIC, Tip.FLAME, 90f, 0.09f, mark = 0.75f, flow = 0.85f, scatter = 0.28f, sizeJitter = 0.6f, turn = 14f, coloring = Coloring.FIRE),
    GALAXY(BrushGroup.MAGIC, Tip.STARDUST, 110f, 0.1f, flow = 0.4f, scatter = 0.25f, sizeJitter = 0.4f, coloring = Coloring.COSMOS),
    CANDY(BrushGroup.MAGIC, Tip.TUBE, 44f, 0.05f, thinnest = 0.7f, coloring = Coloring.CANDY),
    SNAKE(BrushGroup.MAGIC, Tip.TUBE, 60f, 0.04f, thinnest = 0.6f, coloring = Coloring.RAINBOW),
    ANAGLYPH(BrushGroup.MAGIC, Tip.ANAGLYPH, 34f, 0.05f, thinnest = 0.5f),
    PIXELS(BrushGroup.MAGIC, Tip.PIXEL, 24f, 0.5f),
    STICKER(BrushGroup.MAGIC, Tip.STICKER, 200f, 1.1f, turn = 20f),

    ERASER(BrushGroup.TOOL, Tip.ROUND, 50f, 0.08f, thinnest = 0.6f),
    SMUDGE(BrushGroup.TOOL, Tip.SOFT, 60f, 0.1f),
}
