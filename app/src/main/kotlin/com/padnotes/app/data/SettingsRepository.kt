package com.padnotes.app.data

import android.content.SharedPreferences
import androidx.core.content.edit
import com.padnotes.app.editor.ButtonAction
import com.padnotes.app.editor.PadSettings
import com.padnotes.app.editor.PenPressure
import com.padnotes.app.recognition.LANGUAGES
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Keeps the settings. Use on the main thread. */
class SettingsRepository(private val store: SharedPreferences) {
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<PadSettings> = _settings

    fun change(change: PadSettings.() -> PadSettings) {
        val new = _settings.value.change()
        _settings.value = new
        store.edit {
            putString(PRESSURE, new.pressure.name)
            putBoolean(FINGER, new.fingerDraws)
            putBoolean(TAPS, new.tapGestures)
            putBoolean(SOUNDS, new.playSounds)
            putString(HANDWRITING, new.handwriting)
            for ((button, action) in new.buttons) putString(BUTTON + button, action.name)
        }
    }

    /** Values that this version does not know, or that are missing, are replaced by the defaults. */
    private fun read(): PadSettings {
        val defaults = PadSettings()
        val stored = store.all
        val buttons = stored.keys.filter { it.startsWith(BUTTON) }.associate { key ->
            val button = key.removePrefix(BUTTON)
            button to (ButtonAction.entries.find { it.name == stored[key] } ?: ButtonAction.NOTHING)
        }
        return PadSettings(
            pressure = PenPressure.entries.find { it.name == stored[PRESSURE] } ?: defaults.pressure,
            fingerDraws = stored[FINGER] as? Boolean ?: defaults.fingerDraws,
            tapGestures = stored[TAPS] as? Boolean ?: defaults.tapGestures,
            playSounds = stored[SOUNDS] as? Boolean ?: defaults.playSounds,
            handwriting = (stored[HANDWRITING] as? String)?.takeIf { it in LANGUAGES },
            buttons = defaults.buttons + buttons,
        )
    }

    private companion object {
        const val PRESSURE = "pressure"
        const val HANDWRITING = "handwriting"
        const val FINGER = "finger_draws"
        const val TAPS = "tap_gestures"
        const val SOUNDS = "play_sounds"
        const val BUTTON = "button."
    }
}
