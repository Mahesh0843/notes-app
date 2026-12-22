package com.padnotes.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import com.padnotes.app.pdf.PdfStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Small pictures of pages. Each is drawn once for every state of its page and kept in [directory], which
 * may be emptied at any time.
 */
class Thumbnails(private val pages: PageRepository, private val pdfs: PdfStore, private val directory: File) {
    private val memory = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Few at a time, so that a fast scroll does not compete with itself for the processor. */
    private val turns = Semaphore(2)

    fun inMemory(pageId: String, updatedAt: Long): Bitmap? = memory[name(pageId, updatedAt)]

    /** Null when the page cannot be drawn. */
    suspend fun load(pageId: String, updatedAt: Long): Bitmap? {
        val name = name(pageId, updatedAt)
        memory[name]?.let { return it }
        return turns.withPermit {
            withContext(Dispatchers.IO) {
                try {
                    val file = File(directory, name)
                    val image = (if (file.exists()) BitmapFactory.decodeFile(file.path) else null)
                        ?: draw(pageId)?.also { store(it, file, pageId) }
                    image?.also { memory.put(name, it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("Thumbnails", "No picture for a page", e)
                    null
                }
            }
        }
    }

    /** Removes the pictures of pages that were erased for good. */
    suspend fun forget(pageIds: List<String>) = withContext(Dispatchers.IO) {
        for (id in pageIds) {
            memory.snapshot().keys.filter { it.startsWith("$id-") }.forEach { memory.remove(it) }
            filesOf(id).forEach { it.delete() }
        }
    }

    private suspend fun draw(pageId: String): Bitmap? {
        val page = pages.load(pageId) ?: return null
        // Only the top of a very long page, such as a receipt, is ever shown.
        return page.toBitmap(WIDTH / page.size.width, pdfs, maxHeight = page.size.width * TALLEST)
    }

    private fun store(image: Bitmap, file: File, pageId: String) {
        try {
            directory.mkdirs()
            val old = filesOf(pageId).filter { it.name != file.name }
            // Written under another name first: a half-written picture must never be shown.
            val temporary = File.createTempFile("new", null, directory)
            temporary.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!temporary.renameTo(file)) temporary.delete()
            old.forEach { it.delete() }
        } catch (e: IOException) {
            Log.w("Thumbnails", "Could not keep a picture", e) // It is drawn again next time.
        }
    }

    private fun filesOf(pageId: String) = directory.listFiles { _, name -> name.startsWith("$pageId-") }.orEmpty()

    private fun name(pageId: String, updatedAt: Long) = "$pageId-$updatedAt.png"

    private companion object {
        const val WIDTH = 400
        const val TALLEST = 1.5f
        const val MEMORY_BYTES = 48 * 1024 * 1024
    }
}
