package com.padnotes.app.ui.diagnostics

import androidx.lifecycle.ViewModel
import com.padnotes.app.diagnostics.DiagnosticsRecorder
import com.padnotes.app.diagnostics.DiagnosticsState
import com.padnotes.app.diagnostics.KeyReading
import com.padnotes.app.diagnostics.MotionReading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class DiagnosticsViewModel : ViewModel() {
    private val recorder = DiagnosticsRecorder()
    private val _state = MutableStateFlow(recorder.state)
    val state: StateFlow<DiagnosticsState> = _state

    /** Input is recorded only while the diagnostics screen is open. */
    var recording = false

    fun onMotion(reading: MotionReading) = update { onMotion(reading) }

    fun onKey(reading: KeyReading) = update { onKey(reading) }

    fun clear() {
        recorder.clear()
        _state.value = recorder.state
    }

    private fun update(change: DiagnosticsRecorder.() -> Unit) {
        if (!recording) return
        recorder.change()
        _state.value = recorder.state
    }
}
