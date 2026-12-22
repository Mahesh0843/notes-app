package com.padnotes.app.ui

import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties

fun penEvent(action: Int, time: Long, x: Float, y: Float, pressure: Float = 0.5f, buttons: Int = 0): MotionEvent =
    MotionEvent.obtain(
        0L, time, action, 1,
        arrayOf(PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_STYLUS }),
        arrayOf(coords(x, y, pressure)),
        0, buttons, 1f, 1f, 0, 0,
        InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_TOUCHSCREEN, 0,
    )

fun coords(x: Float, y: Float, pressure: Float) = PointerCoords().apply {
    this.x = x
    this.y = y
    this.pressure = pressure
    setAxisValue(MotionEvent.AXIS_TILT, 0.5f)
}
