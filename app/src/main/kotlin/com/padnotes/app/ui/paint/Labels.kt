package com.padnotes.app.ui.paint

import androidx.annotation.StringRes
import com.padnotes.app.R
import com.padnotes.app.paint.ColoringPage
import com.padnotes.app.paint.Effect
import com.padnotes.app.paint.FillPattern
import com.padnotes.app.paint.Guide
import com.padnotes.app.paint.LayerBlend
import com.padnotes.app.paint.PaintBrush
import com.padnotes.app.paint.PaintingKind
import com.padnotes.app.paint.Symmetry

@StringRes
internal fun PaintingKind.label() = when (this) {
    PaintingKind.STUDIO -> R.string.art_studio
    PaintingKind.PLAY -> R.string.play
}

@StringRes
internal fun PaintBrush.label() = when (this) {
    PaintBrush.PEN -> R.string.brush_pen
    PaintBrush.PENCIL -> R.string.brush_pencil
    PaintBrush.MARKER -> R.string.brush_marker
    PaintBrush.CALLIGRAPHY -> R.string.brush_calligraphy
    PaintBrush.CRAYON -> R.string.brush_crayon
    PaintBrush.OIL -> R.string.brush_oil
    PaintBrush.WATERCOLOR -> R.string.brush_watercolor
    PaintBrush.AIRBRUSH -> R.string.brush_airbrush
    PaintBrush.SPRAY -> R.string.brush_spray
    PaintBrush.NEON -> R.string.brush_neon
    PaintBrush.RAINBOW -> R.string.brush_rainbow
    PaintBrush.RAINBOW_NEON -> R.string.brush_rainbow_neon
    PaintBrush.GLITTER -> R.string.brush_glitter
    PaintBrush.STARS -> R.string.brush_stars
    PaintBrush.HEARTS -> R.string.brush_hearts
    PaintBrush.BUBBLES -> R.string.brush_bubbles
    PaintBrush.FLOWERS -> R.string.brush_flowers
    PaintBrush.LEAVES -> R.string.brush_leaves
    PaintBrush.SNOW -> R.string.brush_snow
    PaintBrush.FUR -> R.string.brush_fur
    PaintBrush.PIXELS -> R.string.brush_pixels
    PaintBrush.STICKER -> R.string.brush_sticker
    PaintBrush.ERASER -> R.string.tool_eraser
    PaintBrush.SMUDGE -> R.string.tool_smudge
}

@StringRes
internal fun Symmetry.label() = when (this) {
    Symmetry.NONE -> R.string.symmetry_none
    Symmetry.MIRROR -> R.string.symmetry_mirror
    Symmetry.FOUR -> R.string.symmetry_four
    Symmetry.SPIN -> R.string.symmetry_spin
    Symmetry.KALEIDOSCOPE -> R.string.symmetry_kaleidoscope
    Symmetry.MANDALA -> R.string.symmetry_mandala
}

@StringRes
internal fun Guide.label() = when (this) {
    Guide.FREE -> R.string.guide_free
    Guide.LINE -> R.string.guide_line
    Guide.RECTANGLE -> R.string.guide_rectangle
    Guide.ELLIPSE -> R.string.guide_ellipse
}

@StringRes
internal fun FillPattern.label() = when (this) {
    FillPattern.PLAIN -> R.string.pattern_plain
    FillPattern.RAINBOW -> R.string.pattern_rainbow
    FillPattern.STRIPES -> R.string.pattern_stripes
    FillPattern.DOTS -> R.string.pattern_dots
    FillPattern.HEARTS -> R.string.pattern_hearts
}

@StringRes
internal fun LayerBlend.label() = when (this) {
    LayerBlend.NORMAL -> R.string.blend_normal
    LayerBlend.MULTIPLY -> R.string.blend_multiply
    LayerBlend.SCREEN -> R.string.blend_screen
    LayerBlend.OVERLAY -> R.string.blend_overlay
    LayerBlend.ADD -> R.string.blend_add
    LayerBlend.DARKEN -> R.string.blend_darken
    LayerBlend.LIGHTEN -> R.string.blend_lighten
    LayerBlend.DIFFERENCE -> R.string.blend_difference
}

@StringRes
internal fun Effect.label() = when (this) {
    Effect.BLUR -> R.string.effect_blur
    Effect.GLOW -> R.string.effect_glow
    Effect.GRAY -> R.string.effect_gray
    Effect.INVERT -> R.string.effect_invert
    Effect.COLOR_SHIFT -> R.string.effect_color_shift
    Effect.PIXELATE -> R.string.effect_pixelate
    Effect.GLITCH -> R.string.effect_glitch
    Effect.COMIC -> R.string.effect_comic
    Effect.LINE_ART -> R.string.effect_line_art
    Effect.FLIP -> R.string.effect_flip
}

@StringRes
internal fun ColoringPage.label() = when (this) {
    ColoringPage.MANDALA -> R.string.coloring_mandala
    ColoringPage.CAT -> R.string.coloring_cat
    ColoringPage.ROCKET -> R.string.coloring_rocket
    ColoringPage.FISH -> R.string.coloring_fish
    ColoringPage.BUTTERFLY -> R.string.coloring_butterfly
    ColoringPage.ROBOT -> R.string.coloring_robot
    ColoringPage.GARDEN -> R.string.coloring_garden
    ColoringPage.CASTLE -> R.string.coloring_castle
}
