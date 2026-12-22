package com.padnotes.app.diagnostics

import android.view.KeyEvent
import android.view.MotionEvent

data class Range(val min: Float, val max: Float) {
    fun include(value: Float) = Range(minOf(min, value), maxOf(max, value))
}

fun Range?.including(value: Float): Range = this?.include(value) ?: Range(value, value)

/** What one tool type (pen, finger, eraser...) has reported since the last clear. */
data class ToolSummary(
    val pressure: Range? = null,
    val tilt: Range? = null,
    val orientation: Range? = null,
    val hoverDistance: Range? = null,
    val hovered: Boolean = false,
    val maxSamplesPerSecond: Float? = null,
    val maxSamplesPerEvent: Int = 0,
    val cancels: Int = 0,
    val canceledFlags: Int = 0,
)

data class DiagnosticsState(
    val latest: MotionReading? = null,
    val samplesPerSecond: Float? = null,
    val tools: Map<Int, ToolSummary> = emptyMap(),
    val buttonsSeen: Set<String> = emptySet(),
    val keysSeen: Set<String> = emptySet(),
    /** Newest first. */
    val log: List<String> = emptyList(),
)

/** Turns raw input into the state shown on screen. Plain Kotlin; call it from one thread. */
class DiagnosticsRecorder(private val maxLog: Int = 400) {
    var state = DiagnosticsState()
        private set

    private var rate = RateMeter()
    private var rateTool = -1
    private var lastButtonState = 0
    private var firstTimeMs = -1L

    fun clear() {
        state = DiagnosticsState()
        rate = RateMeter()
        rateTool = -1
        lastButtonState = 0
        firstTimeMs = -1L
    }

    fun onMotion(reading: MotionReading) {
        if (reading.toolType != rateTool) {
            rate = RateMeter()
            rateTool = reading.toolType
        }
        // Only movement counts: a DOWN or UP can repeat the time and place of a neighbouring move.
        val moving = reading.action == MotionEvent.ACTION_MOVE || reading.action == MotionEvent.ACTION_HOVER_MOVE
        if (moving) reading.samples.forEach { rate.add(it.timeMs) }
        val perSecond = rate.perSecond()

        val previous = state.tools[reading.toolType] ?: ToolSummary()
        state = state.copy(
            latest = reading,
            samplesPerSecond = perSecond,
            tools = state.tools + (reading.toolType to previous.updatedWith(reading, perSecond)),
        )

        if (reading.buttonState != lastButtonState || reading.actionButton != 0) {
            val seen = listOf(reading.buttonState, reading.actionButton)
                .filter { it != 0 }
                .map { "${EventNames.buttons(it)} (${EventNames.hex(it)}) from ${EventNames.toolType(reading.toolType)}" }
            state = state.copy(buttonsSeen = state.buttonsSeen + seen)
        }
        if (!moving || reading.buttonState != lastButtonState) log(reading.latest.timeMs, describe(reading))
        lastButtonState = reading.buttonState
    }

    fun onKey(key: KeyReading) {
        val name = EventNames.key(key.keyCode)
        state = state.copy(
            keysSeen = state.keysSeen + "$name scan=${key.scanCode} source=${EventNames.source(key.source)} device=${key.deviceName}",
        )
        val action = when (key.action) {
            KeyEvent.ACTION_DOWN -> "DOWN"
            KeyEvent.ACTION_UP -> "UP"
            else -> "ACTION_${key.action}"
        }
        log(
            key.timeMs,
            "KEY $action $name scan=${key.scanCode} repeat=${key.repeatCount} flags=${EventNames.hex(key.flags)} " +
                "source=${EventNames.source(key.source)} device=${key.deviceName}#${key.deviceId}",
        )
    }

    private fun ToolSummary.updatedWith(reading: MotionReading, perSecond: Float?): ToolSummary {
        val hovering = reading.action in HOVER_ACTIONS
        val touching = reading.action == MotionEvent.ACTION_DOWN || reading.action == MotionEvent.ACTION_MOVE
        return copy(
            pressure = if (touching) reading.samples.fold(pressure) { r, s -> r.including(s.pressure) } else pressure,
            tilt = reading.samples.fold(tilt) { r, s -> r.including(s.tilt) },
            orientation = reading.samples.fold(orientation) { r, s -> r.including(s.orientation) },
            hoverDistance = if (hovering) reading.samples.fold(hoverDistance) { r, s -> r.including(s.distance) } else hoverDistance,
            hovered = hovered || hovering,
            maxSamplesPerSecond = listOfNotNull(maxSamplesPerSecond, perSecond).maxOrNull(),
            maxSamplesPerEvent = maxOf(maxSamplesPerEvent, reading.samples.size),
            cancels = cancels + if (reading.action == MotionEvent.ACTION_CANCEL) 1 else 0,
            canceledFlags = canceledFlags + if (reading.flags and MotionEvent.FLAG_CANCELED != 0) 1 else 0,
        )
    }

    private fun describe(r: MotionReading): String {
        val s = r.latest
        val button = if (r.actionButton != 0) " changed=${EventNames.buttons(r.actionButton)}" else ""
        return "${EventNames.action(r.action)} ${EventNames.toolType(r.toolType)} pointers=${r.pointerCount} " +
            "buttons=${EventNames.buttons(r.buttonState)}$button flags=${EventNames.flags(r.flags)} " +
            "p=${s.pressure.fixed(3)} dist=${s.distance.fixed(2)} source=${EventNames.source(r.source)} device=${r.deviceName}#${r.deviceId}"
    }

    private fun log(timeMs: Long, text: String) {
        if (firstTimeMs < 0) firstTimeMs = timeMs
        val seconds = ((timeMs - firstTimeMs) / 1_000f).fixed(3)
        state = state.copy(log = (listOf("+${seconds}s $text") + state.log).take(maxLog))
    }

    private companion object {
        val HOVER_ACTIONS = setOf(
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE,
            MotionEvent.ACTION_HOVER_EXIT,
        )
    }
}
