package com.padnotes.app.ui.editor

import androidx.lifecycle.ViewModel
import com.padnotes.app.editor.ToolState
import com.padnotes.app.ink.PageDocument
import com.padnotes.app.ink.PagePosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class EditorViewModel : ViewModel() {
    val document = PageDocument()
    val position = PagePosition()

    private val _tools = MutableStateFlow(ToolState())
    val tools: StateFlow<ToolState> = _tools

    fun changeTools(change: ToolState.() -> ToolState) = _tools.update(change)
}
