package com.padnotes.app.diagnostics

import java.util.Locale

/** Facts about the tablet, already formatted as lines. */
data class DeviceFacts(
    val build: List<String> = emptyList(),
    val display: List<String> = emptyList(),
    val inputDevices: List<String> = emptyList(),
)

fun Float.fixed(digits: Int): String = String.format(Locale.ROOT, "%.${digits}f", this)

fun degrees(radians: Float): Float = Math.toDegrees(radians.toDouble()).toFloat()

fun DiagnosticsState.liveLines(): List<String> {
    val r = latest ?: return listOf("No input yet")
    val s = r.latest
    return listOf(
        "Tool: ${EventNames.toolType(r.toolType)}",
        "Action: ${EventNames.action(r.action)}, pointers ${r.pointerCount}",
        "Buttons: ${EventNames.buttons(r.buttonState)}",
        "Flags: ${EventNames.flags(r.flags)}",
        "Pressure: ${s.pressure.fixed(4)}",
        "Tilt: ${degrees(s.tilt).fixed(1)}°",
        "Orientation: ${degrees(s.orientation).fixed(1)}°",
        "Hover distance: ${s.distance.fixed(3)}",
        "Samples per second: ${samplesPerSecond?.fixed(0) ?: "-"}",
        "Samples in last event: ${r.samples.size}",
    )
}

fun DiagnosticsState.seenLines(): List<String> = buildList {
    tools.toSortedMap().forEach { (type, t) ->
        add(
            "${EventNames.toolType(type)}: pressure ${t.pressure.text(4)}, tilt ${t.tilt.angleText()}, " +
                "orientation ${t.orientation.angleText()}, hover ${if (t.hovered) "yes, distance ${t.hoverDistance.text(3)}" else "not seen"}, " +
                "max ${t.maxSamplesPerSecond?.fixed(0) ?: "-"} samples/s, max ${t.maxSamplesPerEvent} samples/event, " +
                "cancels ${t.cancels}, FLAG_CANCELED ${t.canceledFlags}",
        )
    }
    add("Motion buttons: ${buttonsSeen.ifEmpty { setOf("none seen") }.joinToString("; ")}")
    add("Keys: ${keysSeen.ifEmpty { setOf("none seen") }.joinToString("; ")}")
}

fun buildReport(state: DiagnosticsState, facts: DeviceFacts): String = buildString {
    fun section(title: String, lines: List<String>) {
        appendLine("## $title")
        lines.forEach { appendLine("- $it") }
        appendLine()
    }
    appendLine("# PadNotes pen report")
    appendLine()
    section("Tablet", facts.build)
    section("Display", facts.display)
    section("Seen", state.seenLines())
    section("Last event", state.liveLines())
    section("Input devices", facts.inputDevices)
    section("Event log, newest first", state.log)
}

private fun Range?.text(digits: Int) = if (this == null) "-" else "${min.fixed(digits)}..${max.fixed(digits)}"
private fun Range?.angleText() = if (this == null) "-" else "${degrees(min).fixed(1)}..${degrees(max).fixed(1)}°"
