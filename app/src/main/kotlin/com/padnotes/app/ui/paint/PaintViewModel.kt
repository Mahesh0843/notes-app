package com.padnotes.app.ui.paint

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padnotes.app.R
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.editor.ButtonAction
import com.padnotes.app.paint.ColoringPage
import com.padnotes.app.paint.CrazyOutline
import com.padnotes.app.paint.DrawingLesson
import com.padnotes.app.paint.Effect
import com.padnotes.app.paint.FillPattern
import com.padnotes.app.paint.Gallery
import com.padnotes.app.paint.Guide
import com.padnotes.app.paint.Layer
import com.padnotes.app.paint.LayerBlend
import com.padnotes.app.paint.LayerKind
import com.padnotes.app.paint.Music
import com.padnotes.app.paint.OutlineDetail
import com.padnotes.app.paint.PaintBrush
import com.padnotes.app.paint.PaintSession
import com.padnotes.app.paint.PaintTool
import com.padnotes.app.paint.PaintTools
import com.padnotes.app.paint.PaintingInfo
import com.padnotes.app.paint.PaintingKind
import com.padnotes.app.paint.PaintingStore
import com.padnotes.app.paint.Picture
import com.padnotes.app.paint.Pixels
import com.padnotes.app.paint.PAINTING_HEIGHT
import com.padnotes.app.paint.PAINTING_WIDTH
import com.padnotes.app.paint.Symmetry
import com.padnotes.app.paint.Tiles
import com.padnotes.app.paint.Timelapse
import com.padnotes.app.paint.Tracing
import com.padnotes.app.paint.fill
import com.padnotes.app.paint.outline
import com.padnotes.app.paint.with
import com.padnotes.app.ui.common.Notice
import com.padnotes.app.ui.common.reportFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a new painting starts with. */
sealed interface PaintStart {
    data class Blank(val paper: Int = Color.WHITE) : PaintStart
    data class Page(val page: ColoringPage) : PaintStart
    data class Photo(val uri: Uri) : PaintStart

    /** The outline of a photo to draw over. */
    data class Trace(val uri: Uri) : PaintStart
    data class Lesson(val lesson: DrawingLesson) : PaintStart
}

/** What helps while learning to draw: the [lines] to follow, if any, and the picture that it will become. */
data class Help(val tracing: Tracing, val lines: Bitmap?, val example: Bitmap, val working: Boolean = false)

class OpenPainting(val id: String, val session: PaintSession)

/** Something that another app should be offered. */
class Share(val uri: Uri, val type: String)

@HiltViewModel
class PaintViewModel @Inject constructor(
    private val store: PaintingStore,
    private val gallery: Gallery,
    private val settingsStore: SettingsRepository,
) : ViewModel() {
    val notice = MutableStateFlow<Notice?>(null)
    val share = MutableStateFlow<Share?>(null)
    val paintings: StateFlow<List<PaintingInfo>?> = store.paintings
    val unsaved: StateFlow<Set<String>> = store.unsaved
    val saveFailed: StateFlow<Boolean> = store.failed
    val settings = settingsStore.settings

    private val _open = MutableStateFlow<OpenPainting?>(null)
    val open: StateFlow<OpenPainting?> = _open

    private val _tools = MutableStateFlow(PaintTools())
    val tools: StateFlow<PaintTools> = _tools

    /** Newest first. */
    val recentColors = MutableStateFlow<List<Int>>(emptyList())

    /** Work that takes longer and does not change the painting, such as making a video. */
    val exporting = MutableStateFlow(false)

    private var opening: Job? = null
    private val heldButtons = LinkedHashMap<String, PaintTool>()
    private var beforeEraser = PaintTool.BRUSH
    private val music = Music()
    private var lastNote = -1
    private var lastNoteMs = 0L

    init {
        change { store.refresh() }
    }

    fun previewOf(id: String) = store.preview(id)

    private fun change(action: suspend () -> Unit) = viewModelScope.launch { notice.reportFailure(action) }

    // The list of paintings

    fun create(name: String, kind: PaintingKind, start: PaintStart, onCreated: (String) -> Unit) = change {
        val picture = withContext(Dispatchers.Default) { firstPicture(start) }
        val tracing = when (start) {
            is PaintStart.Trace -> Tracing.Photo(OutlineDetail.NORMAL)
            is PaintStart.Lesson -> Tracing.Lesson(start.lesson, step = 0)
            else -> null
        }
        val photo = (start as? PaintStart.Trace)?.let { withContext(Dispatchers.IO) { gallery.readPhoto(it.uri) } }
        onCreated(store.create(name, kind, picture, tracing, photo))
    }

    private fun firstPicture(start: PaintStart): Picture = when (start) {
        is PaintStart.Blank -> Picture.blank(start.paper)
        // What is followed is not part of the drawing.
        is PaintStart.Trace, is PaintStart.Lesson -> Picture.blank(Color.WHITE)
        is PaintStart.Page -> withLines(Tiles.of(start.page.toBitmap(Random.nextInt())))
        is PaintStart.Photo -> {
            val photo = Tiles.of(gallery.readPhoto(start.uri)).toPixels()
            withLines(Tiles.of(Pixels(PAINTING_WIDTH, PAINTING_HEIGHT, photo).lineArt().argb))
        }
    }

    /** The lines lie above the paint, so that colouring never covers them. */
    private fun withLines(lines: Tiles) =
        Picture(Color.WHITE, listOf(Layer(1), Layer(2, LayerKind.LINES, blend = LayerBlend.MULTIPLY, tiles = lines)), 1)

    fun rename(id: String, name: String) = change { store.rename(id, name) }
    fun setKind(id: String, kind: PaintingKind) = change { store.setKind(id, kind) }
    fun duplicate(id: String, name: String) = change { store.duplicate(id, name) }
    fun delete(id: String) = change { store.delete(id) }

    // The open painting

    fun open(id: String) {
        if (_open.value?.id == id) return
        opening?.cancel()
        _open.value = null
        opening = viewModelScope.launch {
            try {
                val picture = store.load(id)
                _open.value = OpenPainting(id, PaintSession(picture) { store.save(id, it) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PaintViewModel", "Could not open", e)
                notice.value = Notice(R.string.painting_failed, lasting = true)
            }
        }
    }

    fun close() {
        opening?.cancel()
        _open.value?.let { store.close(it.id) }
        _open.value = null
        heldButtons.clear()
        _tools.update { it.copy(held = null) }
    }

    fun flush() {
        viewModelScope.launch { store.flush() }
    }

    fun changeTools(change: PaintTools.() -> PaintTools) = _tools.update { it.change() }

    fun setColor(color: Int) {
        _tools.update { it.copy(color = color) }
    }

    /** Remembers the colour that was painted with, not every one that was tried. */
    private fun rememberColor() = recentColors.update { (listOf(tools.value.color) + (it - tools.value.color)).take(RECENT) }

    private fun work(compute: (Picture) -> Picture) {
        val session = _open.value?.session ?: return
        change { session.work { withContext(Dispatchers.Default) { compute(it) } } }
    }

    fun fill(x: Int, y: Int) {
        val t = tools.value
        rememberColor()
        work { it.fill(x, y, t.color or Color.BLACK, t.opacity, t.pattern) }
    }

    fun apply(effect: Effect) = work { it.with(effect) }

    fun outline(outline: CrazyOutline) {
        val color = tools.value.color or Color.BLACK
        work { before ->
            before.with(outline, color).also { if (it === before) notice.value = Notice(R.string.outline_no_space) }
        }
    }

    fun mergeDown() = work { it.mergeDown() }

    fun importPhoto(uri: Uri) = work { picture ->
        picture.addLayer(LayerKind.PHOTO, Tiles.of(gallery.readPhoto(uri)))
    }.also { changeTools { copy(tool = PaintTool.MOVE) } }

    fun refuse() {
        notice.value = Notice(R.string.hidden_layer)
    }

    // Learning to draw

    private val _help = MutableStateFlow<Help?>(null)
    val help: StateFlow<Help?> = _help
    private var helping: Job? = null
    private var storing: Job? = null
    private var toolsBefore: PaintTools? = null

    fun startLearning(id: String) {
        toolsBefore = tools.value
        changeTools { forLearning() }
        helping = change {
            // The list may still be loading when Android restores the app here.
            val tracing = paintings.filterNotNull().first().find { it.id == id }?.tracing ?: return@change
            val example = if (tracing is Tracing.Lesson) withContext(Dispatchers.Default) { tracing.lesson.toBitmap() } else store.readPhoto(id)
            _help.value = Help(tracing, null, example, working = true)
            showLines(tracing, example)
        }
    }

    /** The studio gets its own tools back. */
    fun stopLearning() {
        helping?.cancel()
        _help.value = null
        toolsBefore?.let { before -> changeTools { before.copy(held = held) } }
        toolsBefore = null
    }

    /** Another step of the lesson, or another outline of the same photo. */
    fun follow(tracing: Tracing) {
        val id = _open.value?.id ?: return
        val now = _help.value ?: return
        if (tracing == now.tracing) return
        helping?.cancel()
        // The choice shows at once, and the old lines stay until the new ones are there.
        _help.value = now.copy(tracing = tracing, working = true)
        val before = storing
        storing = change {
            before?.join() // Of several quick steps the last one must win.
            store.setTracing(id, tracing)
        }
        helping = change { showLines(tracing, now.example) }
    }

    private suspend fun showLines(tracing: Tracing, example: Bitmap) {
        val lines = withContext(Dispatchers.Default) {
            when (tracing) {
                is Tracing.Photo -> example.outline(tracing.detail)
                is Tracing.Lesson -> tracing.lesson.guide(tracing.step)
            }
        }
        _help.value = Help(tracing, lines, example)
    }

    // Leaving the app

    private fun export(action: suspend (Picture) -> Unit) {
        val picture = _open.value?.session?.picture ?: return
        if (exporting.value) return
        exporting.value = true
        change { action(picture) }.invokeOnCompletion { exporting.value = false }
    }

    private suspend fun writePicture(picture: Picture, name: String) =
        withContext(Dispatchers.IO) { gallery.savePicture(name, picture.toBitmap()) }

    fun savePicture(name: String) = export {
        writePicture(it, name)
        notice.value = Notice(R.string.picture_saved)
    }

    fun sharePicture(name: String) = export { share.value = Share(writePicture(it, name), "image/png") }

    fun saveTimelapse(name: String) {
        val id = _open.value?.id ?: return
        export { picture ->
            withContext(Dispatchers.IO) {
                store.flush()
                gallery.saveVideo(name, store.timelapse(id), picture.toBitmap(Timelapse.WIDTH))
            }
            notice.value = Notice(R.string.video_saved)
        }
    }

    // Pen buttons: as in the notebooks, where a painting has something similar

    val isOpen get() = _open.value != null

    private fun actionOf(button: String) = settings.value.buttons[button] ?: ButtonAction.NOTHING

    fun uses(button: String) = actionOf(button) != ButtonAction.NOTHING

    fun onPenButton(button: String, down: Boolean) {
        val holds = when (actionOf(button)) {
            ButtonAction.HOLD_ERASER -> PaintTool.ERASER
            ButtonAction.HOLD_LASSO -> PaintTool.PICK
            else -> null
        }
        if (down && holds != null) heldButtons[button] = holds else heldButtons.remove(button)
        _tools.update { it.copy(held = heldButtons.values.lastOrNull()) }
        if (!down) return
        when (actionOf(button)) {
            ButtonAction.UNDO -> _open.value?.session?.undo()
            ButtonAction.REDO -> _open.value?.session?.redo()
            ButtonAction.SWITCH_ERASER -> changeTools {
                if (tool == PaintTool.ERASER) copy(tool = beforeEraser) else copy(tool = PaintTool.ERASER).also { beforeEraser = tool }
            }
            else -> Unit
        }
    }

    // Play

    /** Called for every movement while painting. */
    fun onPaint(height: Float, playful: Boolean) {
        if (recentColors.value.firstOrNull() != tools.value.color) rememberColor()
        if (!playful || !settings.value.playSounds) return
        val note = ((1 - height) * Music.NOTES).toInt()
        val now = System.nanoTime() / 1_000_000
        // A new note when the pen reaches another height, and now and then while it stays there.
        val pause = if (note == lastNote) SAME_NOTE_MS else NEXT_NOTE_MS
        if (now - lastNoteMs < pause) return
        lastNote = note
        lastNoteMs = now
        music.play(1 - height)
    }

    fun toggleSound() = settingsStore.change { copy(playSounds = !playSounds) }

    fun cheer() {
        if (!settings.value.playSounds) return
        viewModelScope.launch {
            for (step in Music.FANFARE.indices) {
                music.fanfare(step)
                delay(90)
            }
        }
    }

    fun surprise() = changeTools {
        val brushes = PLAY_BRUSHES.map { it.second } - brush
        copy(
            tool = PaintTool.BRUSH,
            brush = brushes.random(),
            color = PLAY_COLORS.random(),
            symmetry = listOf(Symmetry.NONE, Symmetry.MIRROR, Symmetry.SPIN, Symmetry.KALEIDOSCOPE, Symmetry.MANDALA).random(),
            sticker = STICKERS.random(),
        )
    }

    override fun onCleared() = music.release()

    private companion object {
        const val RECENT = 8
        const val NEXT_NOTE_MS = 90L
        const val SAME_NOTE_MS = 350L
    }
}

internal val LEARN_BRUSHES = listOf(
    "✏️" to PaintBrush.PENCIL, "🖊️" to PaintBrush.PEN, "🖍️" to PaintBrush.CRAYON, "🖌️" to PaintBrush.WATERCOLOR, "✒️" to PaintBrush.INK,
)

/** A plain pencil, without what the studio may have left behind. */
private fun PaintTools.forLearning() = copy(
    tool = PaintTool.BRUSH,
    brush = PaintBrush.PENCIL,
    color = 0xFF1C1B1A.toInt(),
    opacity = 1f,
    symmetry = Symmetry.NONE,
    guide = Guide.FREE,
    pattern = FillPattern.PLAIN,
)

internal val PLAY_BRUSHES = listOf(
    "🖍️" to PaintBrush.CRAYON, "🌈" to PaintBrush.RAINBOW, "💡" to PaintBrush.RAINBOW_NEON, "✨" to PaintBrush.GLITTER,
    "⭐" to PaintBrush.STARS, "💖" to PaintBrush.HEARTS, "🔮" to PaintBrush.BUBBLES, "🌸" to PaintBrush.FLOWERS,
    "🍃" to PaintBrush.LEAVES, "❄️" to PaintBrush.SNOW, "🐻" to PaintBrush.FUR, "👾" to PaintBrush.PIXELS,
    "💨" to PaintBrush.SPRAY, "🔥" to PaintBrush.FIRE, "⚡" to PaintBrush.LIGHTNING, "🌌" to PaintBrush.GALAXY, "🍭" to PaintBrush.CANDY,
    "🐍" to PaintBrush.SNAKE, "🕶️" to PaintBrush.ANAGLYPH, "💥" to PaintBrush.SCREEN, "🏎️" to PaintBrush.SPEED, "🦄" to PaintBrush.STICKER,
)

internal val PLAY_COLORS = listOf(
    0xFFFF3B3B, 0xFFFF8A00, 0xFFFFD60A, 0xFF34C759, 0xFF00C2D1, 0xFF2F7BFF, 0xFF8B45FF, 0xFFFF4FB8, 0xFF8D5A34, 0xFF1C1B1A, 0xFFFFFFFF,
    0xFFC6FF00, 0xFF39FF14, 0xFF00FFA3, 0xFF00E5FF, 0xFFD500F9, 0xFFFF00C8,
).map { it.toInt() }

internal val STICKERS = listOf(
    "⭐", "🦄", "🐱", "🐶", "🐼", "🦖", "🐙", "🦋", "🐝", "🐠", "🌵", "🌻", "🍄", "🍕", "🍩", "🍦", "🍉", "🚀", "🛸", "🚗", "⚽", "🎸",
    "🎈", "👑", "💎", "😂", "😎", "🤩", "👻", "🤖", "💩", "🔥", "⚡", "🌙", "☀️", "🌈",
)
