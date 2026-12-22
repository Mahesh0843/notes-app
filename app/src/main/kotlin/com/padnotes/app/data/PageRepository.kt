package com.padnotes.app.data

import android.util.Log
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ink.PageStroke
import com.padnotes.app.pdf.PdfRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [unreadable] strokes stay in the database but cannot be shown by this version of the app. */
class LoadedPage(
    val id: String,
    val size: PageSize,
    val template: PaperTemplate,
    val pdf: PdfRef?,
    val strokes: List<PageStroke>,
    val unreadable: Int,
)

enum class SaveState { SAVED, SAVING, FAILED }

/**
 * Loads and saves pages. Edits are written in the order they were made, by a single writer. One that
 * cannot be written, for example because storage is full, is kept and tried again; none is skipped.
 */
class PageRepository(
    private val dao: PageDao,
    scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Pending(val pageId: String, val edit: Edit<PageStroke>)

    /** Oldest first. The head stays in the list until it is safely stored. */
    private val queue = MutableStateFlow<List<Pending>>(emptyList())

    private val _saveState = MutableStateFlow(SaveState.SAVED)
    val saveState: StateFlow<SaveState> = _saveState

    init {
        scope.launch(io) {
            while (true) {
                write(queue.first { it.isNotEmpty() }.first())
            }
        }
    }

    /** Null if there is no such page. */
    suspend fun load(pageId: String): LoadedPage? = withContext(io) {
        // Strokes that are not stored yet would be missing.
        queue.first { waiting -> waiting.none { it.pageId == pageId } }
        val page = dao.page(pageId) ?: return@withContext null

        // Rebuilding the outlines is the slow part, so it is spread over the processor's cores.
        val strokes = coroutineScope {
            dao.strokeIds(page.id).chunked(LOAD_AT_ONCE).map { ids ->
                val rows = dao.strokes(ids)
                async(Dispatchers.Default) { rows.map(::decode) }
            }.awaitAll().flatten()
        }
        LoadedPage(
            page.id,
            PageSize(page.width, page.height),
            PaperTemplate.of(page.template),
            page.pdf,
            strokes.filterNotNull(),
            unreadable = strokes.count { it == null },
        )
    }

    private fun decode(row: StrokeEntity): PageStroke? = try {
        StrokeCodec.decode(row)
    } catch (e: UnreadableStroke) {
        Log.e(TAG, "Skipped a stroke that cannot be read", e)
        null
    }

    /** Returns at once; the writing happens in the background. */
    fun save(pageId: String, edit: Edit<PageStroke>) {
        _saveState.compareAndSet(SaveState.SAVED, SaveState.SAVING)
        queue.update { it + Pending(pageId, edit) }
    }

    /** Waits until everything saved so far is stored. */
    suspend fun flush() {
        queue.first { it.isEmpty() }
    }

    private suspend fun write(next: Pending) {
        try {
            val time = now()
            dao.change(
                next.pageId,
                removed = next.edit.removed.map { it.id },
                added = next.edit.added.map { StrokeCodec.encode(next.pageId, it, time) },
                time = time,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Could not save; trying again", e)
            _saveState.value = SaveState.FAILED
            delay(RETRY_MS)
            return
        }
        _saveState.value = SaveState.SAVING
        queue.update { it.drop(1) }
        if (queue.value.isEmpty()) _saveState.value = SaveState.SAVED
        // An edit may have arrived between the two lines above.
        if (queue.value.isNotEmpty()) _saveState.value = SaveState.SAVING
    }

    private companion object {
        const val TAG = "PageRepository"
        const val LOAD_AT_ONCE = 100
        const val RETRY_MS = 2_000L
    }
}
