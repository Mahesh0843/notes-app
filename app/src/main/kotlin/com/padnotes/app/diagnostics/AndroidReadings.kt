package com.padnotes.app.diagnostics

import android.annotation.SuppressLint
import android.os.Build
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent

/**
 * Copies the event, because Android recycles it afterwards. For events that concern one pointer that
 * pointer is read; for moves, a pen is preferred over fingers.
 */
fun MotionEvent.toReading(): MotionReading {
    val pointer = when (actionMasked) {
        MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> actionIndex
        else -> (0 until pointerCount).firstOrNull {
            getToolType(it) == MotionEvent.TOOL_TYPE_STYLUS || getToolType(it) == MotionEvent.TOOL_TYPE_ERASER
        } ?: 0
    }
    val samples = ArrayList<Sample>(historySize + 1)
    for (h in 0 until historySize) {
        samples += Sample(
            timeMs = getHistoricalEventTime(h),
            x = getHistoricalX(pointer, h),
            y = getHistoricalY(pointer, h),
            pressure = getHistoricalPressure(pointer, h),
            tilt = getHistoricalAxisValue(MotionEvent.AXIS_TILT, pointer, h),
            orientation = getHistoricalOrientation(pointer, h),
            distance = getHistoricalAxisValue(MotionEvent.AXIS_DISTANCE, pointer, h),
        )
    }
    samples += Sample(
        timeMs = eventTime,
        x = getX(pointer),
        y = getY(pointer),
        pressure = getPressure(pointer),
        tilt = getAxisValue(MotionEvent.AXIS_TILT, pointer),
        orientation = getOrientation(pointer),
        distance = getAxisValue(MotionEvent.AXIS_DISTANCE, pointer),
    )
    return MotionReading(
        action = actionMasked,
        actionButton = actionButton,
        flags = flags,
        buttonState = buttonState,
        source = source,
        deviceId = deviceId,
        deviceName = device?.name ?: "unknown",
        toolType = getToolType(pointer),
        pointerCount = pointerCount,
        samples = samples,
    )
}

fun KeyEvent.toReading() = KeyReading(
    timeMs = eventTime,
    action = action,
    keyCode = keyCode,
    scanCode = scanCode,
    repeatCount = repeatCount,
    flags = flags,
    source = source,
    deviceId = deviceId,
    deviceName = device?.name ?: "unknown",
)

fun readDeviceFacts(display: Display?): DeviceFacts = DeviceFacts(
    build = listOf(
        "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
        "Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}, build ${Build.DISPLAY}",
    ),
    display = display?.let(::displayLines) ?: listOf("unavailable"),
    inputDevices = InputDevice.getDeviceIds().toList()
        .mapNotNull(InputDevice::getDevice)
        .filterNot { it.isVirtual }
        .map(::inputDeviceLine),
)

private fun displayLines(display: Display): List<String> {
    val mode = display.mode
    return listOf(
        "Now: ${mode.physicalWidth} x ${mode.physicalHeight}, mode ${mode.refreshRate.fixed(1)} Hz, given to this app ${display.refreshRate.fixed(1)} Hz",
        "Supported: " + display.supportedModes
            .map { "${it.physicalWidth}x${it.physicalHeight}@${it.refreshRate.fixed(1)}" }
            .distinct().joinToString(", "),
    )
}

private fun inputDeviceLine(device: InputDevice): String {
    val ranges = device.motionRanges
        .distinctBy { it.axis }
        .joinToString(", ") {
            val axis = MotionEvent.axisToString(it.axis).removePrefix("AXIS_")
            "$axis ${it.min.fixed(3)}..${it.max.fixed(3)} (resolution ${it.resolution.fixed(2)})"
        }
        .ifEmpty { "no motion axes" }
    val keys = STYLUS_KEYS.filterIndexed { i, _ -> device.hasKeys(*STYLUS_KEYS)[i] }
        .joinToString(", ") { EventNames.key(it) }
        .ifEmpty { "none" }
    return "${device.name}#${device.id}: ${EventNames.source(device.sources)}; $ranges; stylus keys: $keys"
}

@SuppressLint("InlinedApi") // Plain numbers; a tablet on Android 13 just reports not having them.
private val STYLUS_KEYS = intArrayOf(
    KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY,
    KeyEvent.KEYCODE_STYLUS_BUTTON_SECONDARY,
    KeyEvent.KEYCODE_STYLUS_BUTTON_TERTIARY,
    KeyEvent.KEYCODE_STYLUS_BUTTON_TAIL,
)
