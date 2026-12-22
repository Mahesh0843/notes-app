package com.padnotes.app.diagnostics

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent

/** Readable names for Android's input constants. Unknown bits are always kept, shown as hex. */
object EventNames {

    fun action(action: Int): String = MotionEvent.actionToString(action).removePrefix("ACTION_")

    fun toolType(type: Int): String = when (type) {
        MotionEvent.TOOL_TYPE_UNKNOWN -> "UNKNOWN"
        MotionEvent.TOOL_TYPE_FINGER -> "FINGER"
        MotionEvent.TOOL_TYPE_STYLUS -> "STYLUS"
        MotionEvent.TOOL_TYPE_MOUSE -> "MOUSE"
        MotionEvent.TOOL_TYPE_ERASER -> "ERASER"
        else -> "TYPE_$type"
    }

    fun buttons(state: Int): String = bits(
        state,
        MotionEvent.BUTTON_PRIMARY to "PRIMARY",
        MotionEvent.BUTTON_SECONDARY to "SECONDARY",
        MotionEvent.BUTTON_TERTIARY to "TERTIARY",
        MotionEvent.BUTTON_BACK to "BACK",
        MotionEvent.BUTTON_FORWARD to "FORWARD",
        MotionEvent.BUTTON_STYLUS_PRIMARY to "STYLUS_PRIMARY",
        MotionEvent.BUTTON_STYLUS_SECONDARY to "STYLUS_SECONDARY",
    )

    fun flags(flags: Int): String = bits(
        flags,
        MotionEvent.FLAG_WINDOW_IS_OBSCURED to "OBSCURED",
        MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED to "PARTIALLY_OBSCURED",
        MotionEvent.FLAG_CANCELED to "CANCELED",
    )

    fun source(source: Int): String {
        val names = listOf(
            InputDevice.SOURCE_KEYBOARD to "KEYBOARD",
            InputDevice.SOURCE_DPAD to "DPAD",
            InputDevice.SOURCE_GAMEPAD to "GAMEPAD",
            InputDevice.SOURCE_TOUCHSCREEN to "TOUCHSCREEN",
            InputDevice.SOURCE_MOUSE to "MOUSE",
            InputDevice.SOURCE_STYLUS to "STYLUS",
            InputDevice.SOURCE_BLUETOOTH_STYLUS to "BLUETOOTH_STYLUS",
            InputDevice.SOURCE_TOUCHPAD to "TOUCHPAD",
        ).filter { (bit, _) -> source and bit == bit }.map { it.second }
        return (names + hex(source)).joinToString(" ")
    }

    fun key(keyCode: Int): String = "${KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")}($keyCode)"

    fun hex(value: Int): String = "0x" + value.toUInt().toString(16)

    private fun bits(value: Int, vararg known: Pair<Int, String>): String {
        if (value == 0) return "none"
        val names = known.filter { (bit, _) -> value and bit != 0 }.map { it.second }
        val rest = known.fold(value) { left, (bit, _) -> left and bit.inv() }
        return (if (rest == 0) names else names + hex(rest)).joinToString("+")
    }
}
