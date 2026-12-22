package com.padnotes.app.ui.editor

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.SaveState
import com.padnotes.app.editor.ToolState
import com.padnotes.app.ink.PageEditor
import com.padnotes.app.ink.PagePosition
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

data class EditorState(
    /** Writing is possible only after loading, so that new strokes are placed after the stored ones. */
    val loaded: Boolean = false,
    val couldNotOpen: Boolean = false,
    val unreadable: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
)

@HiltViewModel
class EditorViewModel @Inject constructor(private val pages: PageRepository) : ViewModel() {
    private var pageId: String? = null
    val editor = PageEditor { edit -> pageId?.let { pages.save(it, edit) } }
    val position = PagePosition()
    val saveState: StateFlow<SaveState> = pages.saveState

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state

    private val _tools = MutableStateFlow(ToolState())
    val tools: StateFlow<ToolState> = _tools

    init {
        editor.onHistoryChange = { undo, redo -> _state.update { it.copy(canUndo = undo, canRedo = redo) } }
        viewModelScope.launch {
            val page = try {
                pages.openFirstPage()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("EditorViewModel", "Could not open the page", e)
                _state.update { it.copy(couldNotOpen = true) }
                return@launch
            }
            pageId = page.id
            editor.load(page.strokes)
            _state.update { it.copy(loaded = true, unreadable = page.unreadable) }
        }
    }

    fun changeTools(change: ToolState.() -> ToolState) = _tools.update(change)

    /**
     * Called when the app goes to the background, after which the system may end it at any time.
     * Usually there is nothing left to write. The time limit keeps a failing disk from freezing the app.
     */
    fun flush() {
        runBlocking { withTimeoutOrNull(FLUSH_LIMIT_MS) { pages.flush() } }
    }

    private companion object {
        const val FLUSH_LIMIT_MS = 1_000L
    }
}
