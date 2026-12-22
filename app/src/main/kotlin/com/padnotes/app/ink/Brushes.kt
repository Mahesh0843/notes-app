package com.padnotes.app.ink

import androidx.ink.brush.Brush
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState

/** Smallest detail kept in a stroke's outline, in page units. Below one pixel even at full zoom. */
private const val EPSILON = 0.05f

fun ToolState.toBrush(): Brush = Brush.createWithColorIntArgb(
    family = when (tool) {
        Tool.PEN -> StockBrushes.pressurePen()
        // DISCARD: crossing your own highlight does not make it darker.
        Tool.HIGHLIGHTER -> StockBrushes.highlighter(SelfOverlap.DISCARD)
    },
    colorIntArgb = style.color,
    size = style.size,
    epsilon = EPSILON,
)
