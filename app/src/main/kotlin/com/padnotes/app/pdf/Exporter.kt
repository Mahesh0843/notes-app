package com.padnotes.app.pdf

import android.graphics.Bitmap
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.PageEntity
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.toBitmap
import java.io.File
import java.io.IOException
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What to give to another app. */
sealed interface ExportTarget {
    data class Notebook(val id: String) : ExportTarget
    data class Page(val notebookId: String, val pageId: String) : ExportTarget
    data class Picture(val notebookId: String, val pageId: String) : ExportTarget
}

/** Makes files of notebooks in [directory], which may be emptied at any time. */
class Exporter(
    private val library: LibraryRepository,
    private val pages: PageRepository,
    private val pdfs: PdfStore,
    private val directory: File,
) {
    /** [onProgress] is told how many pages are done, and out of how many. */
    suspend fun export(target: ExportTarget, onProgress: (Int, Int) -> Unit = { _, _ -> }): File = withContext(Dispatchers.IO) {
        val folder = newFolder()
        when (target) {
            is ExportTarget.Notebook -> writePdf(target.id, null, folder, onProgress)
            is ExportTarget.Page -> writePdf(target.notebookId, target.pageId, folder, onProgress)
            is ExportTarget.Picture -> writePicture(target, folder)
        }
    }

    private suspend fun writePdf(notebookId: String, onlyPage: String?, folder: File, onProgress: (Int, Int) -> Unit): File {
        val title = titleOf(notebookId)
        val all = library.pages(notebookId)
        val chosen = if (onlyPage == null) all else all.filter { it.id == onlyPage }
        if (chosen.isEmpty()) throw IOException("No pages to export")
        val original = chosen.mapNotNull { it.pdfAssetId }.distinct().let {
            check(it.size <= 1) { "A notebook has pages of one PDF at most" }
            it.firstOrNull()?.let { asset -> pdfs.file(asset) }
        }
        val name = if (onlyPage == null) title else "$title ${all.indexOfFirst { it.id == onlyPage } + 1}"
        val file = File(folder, fileName(name, "pdf"))
        onProgress(0, chosen.size)
        PdfWriter(folder).write(title, chosen, original, ::load, file) { onProgress(it, chosen.size) }
        return file
    }

    private suspend fun writePicture(target: ExportTarget.Picture, folder: File): File {
        val all = library.pages(target.notebookId)
        val page = load(all.find { it.id == target.pageId } ?: throw IOException("No such page"))
        val image = page.toBitmap(sqrt(PICTURE_PIXELS / (page.size.width * page.size.height)), pdfs)
        val number = all.indexOfFirst { it.id == target.pageId } + 1
        val file = File(folder, fileName("${titleOf(target.notebookId)} $number", "png"))
        file.outputStream().use { if (!image.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Could not write") }
        return file
    }

    private suspend fun titleOf(notebookId: String) =
        library.notebook(notebookId)?.title ?: throw IOException("No such notebook")

    private suspend fun load(page: PageEntity) = pages.load(page.id) ?: throw IOException("No such page")

    /** Earlier files are kept for a day, as another app may still be reading them. */
    private fun newFolder(): File {
        val old = System.currentTimeMillis() - DAY_MS
        directory.listFiles { file -> file.lastModified() < old }?.forEach { it.deleteRecursively() }
        val folder = File(directory, System.nanoTime().toString())
        if (!folder.mkdirs()) throw IOException("Could not make a folder")
        return folder
    }

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1_000L

        /** About 2380 x 3370 for A4: 300 dots per inch would be too large for some apps. */
        private const val PICTURE_PIXELS = 8_000_000f

        fun fileName(title: String, ending: String): String {
            val safe = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().trimStart('.').take(80)
            return safe.ifBlank { "PadNotes" } + ".$ending"
        }
    }
}
