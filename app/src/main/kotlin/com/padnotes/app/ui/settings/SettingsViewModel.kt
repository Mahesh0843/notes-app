package com.padnotes.app.ui.settings

import androidx.lifecycle.ViewModel
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.editor.ButtonAction
import com.padnotes.app.editor.PadSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repository: SettingsRepository) : ViewModel() {
    val settings: StateFlow<PadSettings> = repository.settings

    /** While true, the next pen button that is pressed is set up. */
    val finding = MutableStateFlow(false)

    /** The button whose action is being chosen. */
    val choosing = MutableStateFlow<String?>(null)

    fun change(change: PadSettings.() -> PadSettings) = repository.change(change)

    fun found(button: String) {
        finding.value = false
        // Kept in the list even if no action is chosen now.
        setAction(button, settings.value.buttons[button] ?: ButtonAction.NOTHING)
        choosing.value = button
    }

    fun setAction(button: String, action: ButtonAction) = change { copy(buttons = buttons + (button to action)) }
}
