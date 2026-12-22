package com.padnotes.app.diagnostics

/** One pen or finger position. Angles are in radians, as Android reports them. */
data class Sample(
    val timeMs: Long,
    val x: Float,
    val y: Float,
    val pressure: Float,
    val tilt: Float,
    val orientation: Float,
    val distance: Float,
)

/** A MotionEvent reduced to plain values. [samples] is oldest first and includes historical points. */
data class MotionReading(
    val action: Int,
    val actionButton: Int,
    val flags: Int,
    val buttonState: Int,
    val source: Int,
    val deviceId: Int,
    val deviceName: String,
    val toolType: Int,
    val pointerCount: Int,
    val samples: List<Sample>,
) {
    val latest: Sample get() = samples.last()
}

data class KeyReading(
    val timeMs: Long,
    val action: Int,
    val keyCode: Int,
    val scanCode: Int,
    val repeatCount: Int,
    val flags: Int,
    val source: Int,
    val deviceId: Int,
    val deviceName: String,
)
