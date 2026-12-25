package com.padnotes.app.ui.editor

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padnotes.app.R
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.PageEntity
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.SaveState
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.data.Thumbnails
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.ButtonAction
import com.padnotes.app.editor.PadSettings
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
import com.padnotes.app.ink.PageDocument
import com.padnotes.app.ink.PageEditor
import com.padnotes.app.ink.PagePosition
import com.padnotes.app.ink.PageStroke
import com.padnotes.app.pdf.PdfPaper
import com.padnotes.app.pdf.PdfRef
import com.padnotes.app.pdf.PdfStore
import com.padnotes.app.ui.common.Notice
import com.padnotes.app.ui.common.reportFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** A page that is ready for writing. [unreadable] strokes are stored but cannot be shown. */
class OpenPage(val id: String, val editor: PageEditor, val unreadable: Int, val fromPdf: Boolean)

/** Places on a page that a search found. */
class Found(val pageId: String, val areas: List<Area>)

data class EditorState(
    val title: String = "",
    val pageIds: List<String> = emptyList(),
    /** Null until loaded: new strokes must be placed after the stored ones. */
    val page: OpenPage? = null,
    val template: PaperTemplate = PaperTemplate.BLANK,
    val couldNotOpen: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
) {
    val index get() = pageIds.indexOf(page?.id)
}

/** The open notebook. All functions are for the main thread. */
@HiltViewModel
class EditorViewModel @Inject constructor(
    private val pages: PageRepository,
    private val library: LibraryRepository,
    private val pdfs: PdfStore,
    val thumbnails: Thumbnails,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    val position = PagePosition()
    val saveState: StateFlow<SaveState> = pages.saveState
    val notice = MutableStateFlow<Notice?>(null)

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state

    private val _tools = MutableStateFlow(ToolState())
    val tools: StateFlow<ToolState> = _tools

    val settings: StateFlow<PadSettings> = settingsRepository.settings

    /** Copied strokes. They can be pasted on any page until the app is closed. */
    private val _clipboard = MutableStateFlow<List<PageStroke>>(emptyList())
    val clipboard: StateFlow<List<PageStroke>> = _clipboard

    /** Pen buttons that are down, with the tool each one stands for. The latest is last. */
    private val heldButtons = LinkedHashMap<String, Tool>()

    /** Where the eraser button of the pen switches back to. */
    private var beforeEraser = Tool.PEN

    /** What to show when the notebook opens. Null once it is shown. */
    val found = MutableStateFlow<Found?>(null)

    val isOpen get() = following?.isActive == true

    private var notebookId: String? = null
    private var following: Job? = null
    private var loading: Job? = null
    private var livePages: List<PageEntity> = emptyList()

    /** The page to show as soon as it is in the notebook. */
    private var wanted: String? = null
    private var shownIndex = 0

    /** Recently shown pages, which keep their undo history. The latest is last. */
    private val recent = LinkedHashMap<String, OpenPage>(8, 0.75f, true)

    fun open(id: String) {
        if (id == notebookId && following?.isActive == true) return
        following?.cancel()
        loading?.cancel()
        if (id != notebookId) recent.clear()
        notebookId = id
        livePages = emptyList()
        _state.value = EditorState()
        following = viewModelScope.launch {
            try {
                val notebook = checkNotNull(library.notebook(id)) { "No such notebook" }
                wanted = found.value?.pageId ?: notebook.lastPageId
                shownIndex = 0
                _state.update { it.copy(title = notebook.title) }
                // Writing changes the time of a page, which does not matter here.
                library.observePages(id).distinctUntilChangedBy { list -> list.map { it.id to it.template } }.collect {
                    livePages = it
                    showRightPage()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not open the notebook", e)
                _state.update { it.copy(couldNotOpen = true) }
            }
        }
    }

    /** Called when the editor is left. */
    fun close() {
        following?.cancel()
        loading?.cancel()
        editor?.deselect()
        releaseButtons()
        // Otherwise this page would show for a moment when the next notebook is opened.
        _state.value = EditorState()
    }

    /** With the times of the pages, for their pictures. */
    fun observePages(): Flow<List<PageEntity>> = library.observePages(checkNotNull(notebookId))

    fun turnTo(pageId: String) {
        wanted = pageId
        showRightPage()
    }

    fun turnBy(pages: Int) {
        // Counted from the page asked for last, so that quick taps add up.
        val ids = livePages.map { it.id }
        val from = ids.indexOf(wanted).takeIf { it >= 0 } ?: _state.value.index
        ids.getOrNull(from + pages)?.let(::turnTo)
    }

    /** The wanted page, or else the one shown, or else one next to where that was. */
    private fun showRightPage() {
        if (livePages.isEmpty()) return
        val shown = _state.value.page?.id
        val target = livePages.find { it.id == wanted }
            ?: livePages.find { it.id == shown }
            ?: livePages[shownIndex.coerceIn(livePages.indices)]
        for (page in livePages) recent[page.id]?.editor?.document?.template = PaperTemplate.of(page.template)
        _state.update { s ->
            s.copy(
                pageIds = livePages.map { it.id },
                template = PaperTemplate.of((livePages.find { it.id == s.page?.id } ?: target).template),
            )
        }
        loading?.cancel()
        if (target.id == shown) {
            shownIndex = _state.value.index
            return
        }
        recent[target.id]?.let { return show(it) }
        loading = viewModelScope.launch {
            try {
                val loaded = checkNotNull(pages.load(target.id)) { "No such page" }
                val print = loaded.pdf?.let { openPrint(it, loaded.size) }
                val editor = PageEditor(PageDocument(loaded.size, loaded.template, print)) { edit -> pages.save(target.id, edit) }
                editor.load(loaded.strokes)
                editor.onHistoryChange = { if (_state.value.page?.editor === editor) updateHistory(editor) }
                val page = OpenPage(target.id, editor, loaded.unreadable, fromPdf = loaded.pdf != null)
                recent[target.id] = page
                if (recent.size > KEEP_PAGES) recent.remove(recent.keys.first())
                show(page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not open a page", e)
                if (_state.value.page == null) _state.update { it.copy(couldNotOpen = true) }
                notice.value = Notice(R.string.could_not_open)
                wanted = null
            }
        }
    }

    /** The ink is still shown, and can be added to, when the page of the PDF cannot be. */
    private suspend fun openPrint(pdf: PdfRef, size: PageSize): PdfPaper? = try {
        PdfPaper.open(pdfs, pdf, size, viewModelScope)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Could not draw a page of a PDF", e)
        notice.value = Notice(R.string.pdf_page_failed)
        null
    }

    private val editor get() = _state.value.page?.editor

    private fun show(page: OpenPage) {
        editor?.deselect()
        _state.update { it.copy(page = page, template = page.editor.document.template, couldNotOpen = false) }
        updateHistory(page.editor)
        shownIndex = _state.value.index
        wanted = page.id
        val notebook = notebookId ?: return
        viewModelScope.launch { notice.reportFailure { library.setLastPage(notebook, page.id) } }
    }

    private fun updateHistory(editor: PageEditor) =
        _state.update { it.copy(canUndo = editor.canUndo, canRedo = editor.canRedo) }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch { notice.reportFailure(action) }
    }

    fun undo() = editor?.undo()

    fun redo() = editor?.redo()

    fun clear() = editor?.clear()

    fun copySelection() {
        editor?.let { _clipboard.value = it.selection.value }
    }

    fun cutSelection() {
        copySelection()
        editor?.deleteSelection()
    }

    fun deleteSelection() = editor?.deleteSelection()

    fun recolorSelection(tool: Tool, color: Int) = editor?.recolorSelection(tool, color)

    fun paste() {
        val editor = editor ?: return
        editor.paste(clipboard.value, position.visible)
        // Pasting again continues from here, so that the copies do not lie on top of each other.
        _clipboard.value = editor.selection.value
    }

    fun addPage(after: String? = _state.value.page?.id) = change { if (after != null) turnTo(library.addPage(after)) }

    fun movePage(id: String, by: Int) = change { library.movePage(id, by) }

    fun setTemplate(template: PaperTemplate) = change { _state.value.page?.let { library.setTemplate(it.id, template) } }

    fun trashPage(id: String) = change {
        if (wanted == id) wanted = null
        library.trashPage(id)
        notice.value = Notice(R.string.page_trashed) {
            change {
                library.restorePage(id)
                turnTo(id)
            }
        }
    }

    fun changeTools(change: ToolState.() -> ToolState) {
        val before = _tools.value.chosen
        _tools.update(change)
        if (_tools.value.chosen == before) return
        if (before != Tool.ERASER) beforeEraser = before
        editor?.deselect()
    }

    private fun actionOf(button: String) = settings.value.buttons[button] ?: ButtonAction.NOTHING

    fun uses(button: String) = actionOf(button) != ButtonAction.NOTHING

    fun onPenButton(button: String, down: Boolean) {
        val action = actionOf(button)
        val holds = action.holds
        if (down && holds != null) heldButtons[button] = holds else heldButtons.remove(button)
        _tools.update { it.copy(held = heldButtons.values.lastOrNull()) }
        if (down) {
            when (action) {
                ButtonAction.UNDO -> undo()
                ButtonAction.REDO -> redo()
                ButtonAction.SWITCH_ERASER -> changeTools {
                    if (chosen == Tool.ERASER) copy(chosen = beforeEraser) else copy(chosen = Tool.ERASER)
                }
                else -> Unit
            }
        }
    }

    private fun releaseButtons() {
        heldButtons.clear()
        _tools.update { it.copy(held = null) }
    }

    /**
     * Called when the app goes to the background, after which the system may end it at any time.
     * Usually there is nothing left to write. The time limit keeps a failing disk from freezing the app.
     */
    fun flush() {
        runBlocking { withTimeoutOrNull(FLUSH_LIMIT_MS) { pages.flush() } }
    }

    private companion object {
        const val TAG = "EditorViewModel"
        const val FLUSH_LIMIT_MS = 1_000L
        const val KEEP_PAGES = 5
    }
}
