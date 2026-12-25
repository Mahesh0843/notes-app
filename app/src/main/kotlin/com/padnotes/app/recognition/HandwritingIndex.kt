package com.padnotes.app.recognition

import android.util.Log
import com.padnotes.app.data.PageDao
import com.padnotes.app.data.PageTextEntity
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.data.StrokeCodec
import com.padnotes.app.data.TextDao
import com.padnotes.app.data.TextLineEntity
import com.padnotes.app.data.UnreadPage
import com.padnotes.app.data.UnreadableStroke
import com.padnotes.app.editor.Tool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface IndexState {
    data object Off : IndexState
    data object Downloading : IndexState
    data object Failed : IndexState

    /** So many pages are still to be read. */
    data class Reading(val pagesLeft: Int) : IndexState
}

/**
 * Reads the handwriting on all pages, so that it can be searched. A page is read again some time after it changed. What
 * was read is stored page by page, so the system can end the app at any time without harm.
 */
class HandwritingIndex(
    private val pages: PageDao,
    private val texts: TextDao,
    private val reader: HandwritingReader,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val rest: Long = 3_000,
) {
    private val _state = MutableStateFlow<IndexState>(IndexState.Off)
    val state: StateFlow<IndexState> = _state

    private val attempts = MutableStateFlow(0)
    private var started = false

    /** On the main thread. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            val language = settings.settings.map { it.handwriting }.distinctUntilChanged()
            var before: String? = null
            combine(language, attempts) { chosen, _ -> chosen }.collectLatest { chosen ->
                try {
                    if (chosen == null) turnedOff(clean = before != null) else keepReading(chosen) { before = chosen }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Handwriting cannot be read", e)
                    if (chosen != null) _state.value = IndexState.Failed
                }
            }
        }
    }

    /** Null turns the reading off and forgets what was read. On the main thread. */
    fun setLanguage(language: String?) = settings.change { copy(handwriting = language) }

    fun tryAgain() = attempts.update { it + 1 }

    private suspend fun turnedOff(clean: Boolean) {
        _state.value = IndexState.Off
        texts.forgetAll()
        if (clean) reader.removeOthers(keep = null)
    }

    private suspend fun keepReading(language: String, onUsed: () -> Unit) {
        _state.value = IndexState.Downloading
        onUsed()
        if (!reader.isReady(language)) reader.download(language)
        reader.removeOthers(keep = language)
        val name = "$language/$VERSION"
        // Pages that were dealt with, in the state they had then: a list can be a moment older than what was just stored.
        val done = MutableStateFlow(emptySet<UnreadPage>())
        var failures = 0
        coroutineScope {
            val waiting = combine(texts.observeUnread(name), done) { unread, done -> unread.filter { it !in done } }.stateIn(this)
            launch { waiting.collect { _state.value = IndexState.Reading(it.size) } }
            while (true) {
                val next = waiting.first { it.isNotEmpty() }.firstOrNull { it !in done.value && now() - it.updatedAt !in 0 until rest }
                if (next == null) {
                    delay(rest / 3) // Still being written on.
                    continue
                }
                try {
                    read(next, language, name)
                    failures = 0
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One page must not keep the others from being read. It is tried again after a change or a restart.
                    if (++failures == GIVE_UP_AFTER) throw e
                    Log.e(TAG, "Could not read a page", e)
                }
                done.update { it + next }
            }
        }
    }

    private suspend fun read(page: UnreadPage, language: String, name: String) {
        val known = if (texts.readerOf(page.id) == name) texts.lines(page.id).associateBy { it.inkKey } else emptyMap()
        var before = ""
        val lines = findLines(pathsOn(page.id)).map { line ->
            val entity = known[line.key]?.copy(id = 0) ?: read(line, page.id, language, before)
            entity.also { before = it.text }
        }
        texts.store(PageTextEntity(page.id, name, page.updatedAt), lines)
    }

    private suspend fun read(line: InkLine, pageId: String, language: String, before: String): TextLineEntity {
        val readings = reader.read(language, line, before)
        return TextLineEntity(
            pageId = pageId,
            inkKey = line.key,
            text = readings.firstOrNull().orEmpty(),
            // The right word is often the second guess. A line break keeps a search from matching across two of them.
            searchable = readings.map(::folded).distinct().joinToString("\n"),
            left = line.area.left,
            top = line.area.top,
            right = line.area.right,
            bottom = line.area.bottom,
        )
    }

    private suspend fun pathsOn(pageId: String): List<PenPath> =
        pages.strokeIds(pageId).chunked(READ_AT_ONCE).flatMap { ids ->
            pages.strokes(ids).mapNotNull { row ->
                try {
                    StrokeCodec.path(row)?.takeIf { it.first.tool != Tool.HIGHLIGHTER }?.second
                } catch (_: UnreadableStroke) {
                    null
                }
            }
        }

    private companion object {
        const val TAG = "HandwritingIndex"
        const val READ_AT_ONCE = 100
        const val GIVE_UP_AFTER = 3

        /** Raise this when lines are found or read differently, so that all pages are read again. */
        const val VERSION = 1
    }
}
