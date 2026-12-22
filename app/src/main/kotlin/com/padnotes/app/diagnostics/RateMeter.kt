package com.padnotes.app.diagnostics

/**
 * Average rate of samples within the last [windowMs] of event time.
 * A gap longer than [maxGapMs] starts again, so pauses between strokes do not lower the result.
 */
class RateMeter(private val windowMs: Long = 1_000, private val maxGapMs: Long = 100) {
    private val times = ArrayDeque<Long>()

    fun add(timeMs: Long) {
        val last = times.lastOrNull()
        if (last != null && (timeMs < last || timeMs - last > maxGapMs)) times.clear()
        times.addLast(timeMs)
        while (timeMs - times.first() > windowMs) times.removeFirst()
    }

    /** Samples per second, or null until there is at least [MIN_SPAN_MS] of continuous data. */
    fun perSecond(): Float? {
        if (times.size < 2) return null
        val span = times.last() - times.first()
        return if (span < MIN_SPAN_MS) null else (times.size - 1) * 1_000f / span
    }

    private companion object {
        const val MIN_SPAN_MS = 200
    }
}
