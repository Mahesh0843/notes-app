package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Where a painting is shown, and which tools open it. [key] is stored. */
enum class PaintingKind(val key: String) { STUDIO("studio"), PLAY("play"), LEARN("learn") }

data class PaintingInfo(
    val id: String,
    val name: String,
    val kind: PaintingKind,
    val updatedAt: Long,
    /** Only for drawings that follow something. */
    val tracing: Tracing? = null,
)

/**
 * Paintings as folders of files: one image for every layer and a description that names them. Changed layers
 * get new files, and the description is replaced last in one step. So a crash leaves the state before or after
 * a save, never something in between.
 */
class PaintingStore(private val directory: File, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val _paintings = MutableStateFlow<List<PaintingInfo>?>(null)

    /** Newest first. Null until [refresh]. */
    val paintings: StateFlow<List<PaintingInfo>?> = _paintings

    /** Paintings whose latest change is not stored yet, or could not be. */
    val unsaved = MutableStateFlow<Set<String>>(emptySet())
    val failed = MutableStateFlow(false)

    private val disk = Mutex()
    private val waiting = LinkedHashMap<String, Picture>()
    private val nextFrame = LinkedHashMap<String, Picture>()

    /** The pixels that each layer file holds, by painting and layer, so that only changes are written. */
    private val stored = HashMap<String, Map<Int, Pair<Tiles, String>>>()

    private val retrying = HashSet<String>()

    fun preview(id: String) = File(folder(id), "preview.png")
    private fun photo(id: String) = File(folder(id), "photo.png")
    fun timelapse(id: String) = Timelapse(File(folder(id), "timelapse"))
    private fun folder(id: String) = File(directory, id)
    private fun description(id: String) = AtomicFile(File(folder(id), "painting.json"))

    suspend fun refresh() = withContext(io) { disk.withLock { list() } }

    private fun list() {
        _paintings.value = directory.listFiles().orEmpty().mapNotNull { folder ->
            try {
                info(folder.name)
            } catch (e: Exception) {
                Log.e("PaintingStore", "Unreadable painting ${folder.name}", e)
                null
            }
        }.sortedByDescending { it.updatedAt }
    }

    private fun read(id: String) = JSONObject(description(id).readFully().decodeToString())

    private fun info(id: String): PaintingInfo {
        val json = read(id)
        val kind = PaintingKind.entries.first { it.key == json.getString("kind") }
        return PaintingInfo(id, json.getString("name"), kind, json.getLong("updatedAt"), json.optJSONObject("tracing")?.let(::tracingOf))
    }

    /** [photo] is the one that [tracing] follows, if any. */
    suspend fun create(
        name: String,
        kind: PaintingKind,
        picture: Picture,
        tracing: Tracing? = null,
        photo: Bitmap? = null,
    ): String = withContext(io) {
        val id = UUID.randomUUID().toString()
        disk.withLock {
            if (!folder(id).mkdirs()) throw IOException("Could not create a folder")
            photo?.let { photo(id).writeImage(it) }
            write(id, picture, JSONObject().put("name", name).put("kind", kind.key).putOpt("tracing", tracing?.toJson()))
            list()
        }
        id
    }

    /** Throws when a layer cannot be read, as opening the rest and saving it would lose that layer. */
    suspend fun load(id: String): Picture = withContext(io) {
        disk.withLock {
            store(id)
            val json = read(id)
            val layers = json.getJSONArray("layers").let { array -> List(array.length()) { array.getJSONObject(it) } }
            val files = HashMap<Int, Pair<Tiles, String>>()
            val picture = Picture(
                json.getInt("paper"),
                layers.map { l ->
                    val name = l.optString("file")
                    val tiles = if (name.isEmpty()) Tiles.EMPTY else {
                        val image = BitmapFactory.decodeFile(File(folder(id), name).path) ?: throw IOException("Unreadable layer")
                        Tiles.of(image)
                    }
                    Layer(
                        l.getInt("id"),
                        LayerKind.entries.first { it.key == l.getString("kind") },
                        l.getBoolean("visible"),
                        l.getDouble("opacity").toFloat(),
                        LayerBlend.entries.first { it.key == l.getString("blend") },
                        l.getBoolean("alphaLock"),
                        tiles,
                    ).also { files[it.id] = tiles to name }
                },
                json.getInt("active"),
            )
            stored[id] = files
            picture
        }
    }

    /** Returns at once. Of several changes in quick succession only the last one may be written. */
    fun save(id: String, picture: Picture) {
        synchronized(waiting) {
            waiting[id] = picture
            nextFrame[id] = picture
        }
        unsaved.update { it + id }
        scope.launch(io) {
            disk.withLock { addFrame(id) }
            delay(SAVE_AFTER_MS)
            disk.withLock { store(id) }
        }
    }

    /** The video is an extra: a problem with it must not get in the way of saving. */
    private fun addFrame(id: String) {
        val picture = synchronized(waiting) { nextFrame.remove(id) } ?: return
        if (!folder(id).exists()) return
        try {
            timelapse(id).add(picture)
        } catch (e: IOException) {
            Log.w("PaintingStore", "No time-lapse frame", e)
        }
    }

    /** Waits until everything given to [save] is stored, or has failed. */
    suspend fun flush() = withContext(io) { disk.withLock { synchronized(waiting) { waiting.keys.toList() }.forEach(::store) } }

    /** Stores what is left and then forgets the pixels, which would otherwise stay in memory. */
    fun close(id: String) {
        scope.launch(io) {
            disk.withLock {
                store(id)
                stored.remove(id)
            }
        }
    }

    private fun store(id: String) {
        val picture = synchronized(waiting) { waiting[id] } ?: return
        try {
            write(id, picture, read(id))
            val done = synchronized(waiting) { waiting.remove(id, picture) }
            if (done) unsaved.update { it - id }
            failed.value = false
            list()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("PaintingStore", "Could not save", e)
            failed.value = true
            tryAgain(id)
        }
    }

    /** Until it works, as storage may be freed at any time. Runs only once for each painting. */
    private fun tryAgain(id: String) {
        if (!retrying.add(id)) return
        scope.launch(io) {
            delay(RETRY_AFTER_MS)
            disk.withLock {
                retrying.remove(id)
                store(id)
            }
        }
    }

    private fun write(id: String, picture: Picture, json: JSONObject) {
        val folder = folder(id)
        val before = stored[id].orEmpty()
        val files = picture.layers.associate { layer ->
            val old = before[layer.id]
            layer.id to when {
                old != null && old.first === layer.tiles -> old
                layer.tiles.isEmpty -> layer.tiles to ""
                else -> {
                    val name = "layer-${UUID.randomUUID()}.png"
                    File(folder, name).writeImage(layer.tiles.toBitmap())
                    layer.tiles to name
                }
            }
        }
        json.put("version", 1).put("updatedAt", System.currentTimeMillis())
            .put("paper", picture.paper).put("active", picture.activeId)
            .put(
                "layers",
                JSONArray(
                    picture.layers.map {
                        JSONObject().put("id", it.id).put("kind", it.kind.key).put("visible", it.visible)
                            .put("opacity", it.opacity.toDouble()).put("blend", it.blend.key)
                            .put("alphaLock", it.alphaLock).put("file", files.getValue(it.id).second)
                    },
                ),
            )
        // The preview can be made again at any time, so it does not need to match exactly after a crash.
        preview(id).writeImage(picture.toBitmap(PREVIEW_WIDTH))
        writeDescription(id, json)
        stored[id] = files
        val used = files.values.mapTo(HashSet()) { it.second }
        folder.listFiles { _, name -> name.startsWith("layer-") && name !in used }?.forEach { it.delete() }
    }

    private fun writeDescription(id: String, json: JSONObject) {
        val file = description(id)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        }
    }

    suspend fun rename(id: String, name: String) = describe(id) { put("name", name) }
    suspend fun setKind(id: String, kind: PaintingKind) = describe(id) { put("kind", kind.key) }

    suspend fun setTracing(id: String, tracing: Tracing) = describe(id) { put("tracing", tracing.toJson()) }

    /** The photo that a drawing follows. */
    suspend fun readPhoto(id: String): Bitmap = withContext(io) {
        BitmapFactory.decodeFile(photo(id).path) ?: throw IOException("Unreadable photo")
    }

    private suspend fun describe(id: String, change: JSONObject.() -> Unit) = withContext(io) {
        disk.withLock {
            writeDescription(id, read(id).apply(change))
            list()
        }
    }

    suspend fun duplicate(id: String, name: String) = withContext(io) {
        disk.withLock {
            store(id)
            val copy = UUID.randomUUID().toString()
            folder(id).copyRecursively(folder(copy))
            writeDescription(copy, read(copy).put("name", name).put("updatedAt", System.currentTimeMillis()))
            list()
        }
    }

    /** Deletes for good. */
    suspend fun delete(id: String) = withContext(io) {
        disk.withLock {
            synchronized(waiting) {
                waiting.remove(id)
                nextFrame.remove(id)
            }
            unsaved.update { it - id }
            stored.remove(id)
            folder(id).deleteRecursively()
            list()
        }
    }

    private companion object {
        const val PREVIEW_WIDTH = 576
        const val SAVE_AFTER_MS = 700L
        const val RETRY_AFTER_MS = 3_000L
    }
}

/** Written completely or not at all: a full disk makes this throw. */
private fun File.writeImage(image: Bitmap) {
    val temporary = File(parentFile, "$name.new")
    try {
        temporary.outputStream().use {
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Could not write $name")
            it.fd.sync()
        }
        if (!temporary.renameTo(this)) throw IOException("Could not rename $name")
    } finally {
        temporary.delete()
    }
}
