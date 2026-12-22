package com.padnotes.app.ink

import androidx.ink.brush.Brush
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.ToolTypeFilterNode
import com.padnotes.app.editor.Nib

/** Smallest detail kept in a stroke's outline, in page units. Below one pixel even at full zoom. */
private const val EPSILON = 0.05f

fun brushFor(nib: Nib, color: Int, size: Float, epsilon: Float = EPSILON): Brush =
    Brush.createWithColorIntArgb(families.getValue(nib), color, size, epsilon)

/**
 * Strokes are stored as pen input and drawn anew when a page is opened, so any change here would change the
 * look of old notes. Add a new [Nib] instead. For the same reason the library's brush versions are fixed.
 */
private val families: Map<Nib, BrushFamily> by lazy {
    val classic = StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1)
    // Its first behaviour fades out the predicted part of a line. The last one is its use of pressure; those
    // between vary the width a little with direction, bends and at the end, as a real pen does.
    val behaviors = classic.coats.single().tip.behaviors
    Nib.entries.associateWith {
        when (it) {
            Nib.PEN_CLASSIC -> classic
            Nib.PEN_EVEN -> classic.withBehaviors(behaviors.take(1))
            Nib.PEN_LOW -> classic.withBehaviors(behaviors.dropLast(1) + widthByPressure(0.8f, 1.2f))
            Nib.PEN_MEDIUM -> classic.withBehaviors(behaviors.dropLast(1) + widthByPressure(0.55f, 1.5f))
            Nib.PEN_HIGH -> classic.withBehaviors(behaviors.dropLast(1) + widthByPressure(0.3f, 1.9f))
            // DISCARD: crossing your own highlight does not make it darker.
            Nib.HIGHLIGHTER -> StockBrushes.highlighter(SelfOverlap.DISCARD, StockBrushes.HighlighterVersion.V1)
        }
    }
}

private fun BrushFamily.withBehaviors(behaviors: List<BrushBehavior>): BrushFamily {
    val coat = coats.single()
    return BrushFamily(coat.tip.copy(behaviors = behaviors), coat.paintPreferences.single(), inputModel)
}

/** From [lightest] to [hardest] times the chosen width. Fingers have no useful pressure and are left out. */
private fun widthByPressure(lightest: Float, hardest: Float) = BrushBehavior(
    listOf(
        TargetNode(
            TargetNode.Target.SIZE_MULTIPLIER,
            lightest,
            hardest,
            ToolTypeFilterNode(
                setOf(InputToolType.STYLUS),
                DampingNode(
                    ProgressDomain.TIME_IN_SECONDS,
                    0.03f,
                    SourceNode(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f),
                ),
            ),
        ),
    ),
)
