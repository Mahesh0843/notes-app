package com.padnotes.app.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import com.padnotes.app.data.AssetEntity
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.editor.Area
import com.padnotes.app.editor.PageSize
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.ceil
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The PDF cannot be opened without a password, or not with the one given ([wrong]). */
class PasswordNeeded(val wrong: Boolean) : Exception()

/** Keeps the PDFs that notebooks were made from, each once, and draws their pages. */
class PdfStore(
    private val directory: File,
    private val library: LibraryRepository,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Files only come and go one at a time, so that none can be removed while it is being added. */
    private val changing = Mutex()

    private val drawing = Mutex()
    private var openId: String? = null
    private var open: PdfSource? = null

    /**
     * Copies a PDF and makes a notebook of it. A PDF with a password is stored without it, as the password
     * would otherwise be needed for every page that is drawn.
     */
    suspend fun import(
        title: String,
        password: String? = null,
        folderId: String? = null,
        favorite: Boolean = false,
        source: () -> InputStream,
    ): String = withContext(io) {
        changing.withLock {
            directory.mkdirs()
            directory.listFiles { _, name -> name.startsWith(INCOMING) }?.forEach { it.delete() }
            val received = File.createTempFile(INCOMING, null, directory)
            val unlocked = File.createTempFile(INCOMING, null, directory)
            try {
                source().use { from ->
                    FileOutputStream(received).use { to ->
                        val buffer = ByteArray(1 shl 16)
                        while (true) {
                            ensureActive()
                            val count = from.read(buffer)
                            if (count < 0) break
                            to.write(buffer, 0, count)
                        }
                        to.fd.sync()
                    }
                }
                if (password != null) unlock(received, password, unlocked)
                val incoming = if (password != null) unlocked else received
                val sizes = try {
                    openPdf(incoming).use { pdf ->
                        List(pdf.pageCount) {
                            ensureActive()
                            pageSizeOf(pdf.size(it))
                        }
                    }
                } catch (_: SecurityException) {
                    throw PasswordNeeded(wrong = password != null)
                }
                if (sizes.isEmpty()) throw IOException("A PDF without pages")
                val sha256 = sha256(incoming)
                val asset = AssetEntity(UUID.randomUUID().toString(), sha256, TYPE, title, incoming.length(), System.currentTimeMillis())
                val file = fileOf(sha256)
                val isNew = !file.exists()
                if (isNew && !incoming.renameTo(file)) throw IOException("Could not store the PDF")
                try {
                    library.createPdfNotebook(title, asset, sizes, folderId, favorite)
                } catch (e: Exception) {
                    if (isNew) file.delete()
                    throw e
                }
            } finally {
                received.delete()
                unlocked.delete()
            }
        }
    }

    private fun unlock(from: File, password: String, to: File) {
        try {
            PDDocument.load(from, password, scratch(directory)).use {
                it.keepRestrictions()
                it.save(to)
            }
        } catch (_: InvalidPasswordException) {
            throw PasswordNeeded(wrong = true)
        }
    }

    /** Deletes the files of pages that were erased for good. */
    suspend fun clean() = withContext(io) {
        // Only files known to be unused: after a damaged database was set aside, its files must stay.
        changing.withLock { library.forgetUnusedAssets().forEach { fileOf(it.sha256).delete() } }
    }

    suspend fun file(assetId: String): File =
        fileOf(library.asset(assetId)?.sha256 ?: throw IOException("Unknown file"))

    private fun fileOf(sha256: String) = File(directory, "$sha256.pdf")

    /** Draws the [area] of a page, both in page units, with [scale] pixels per unit. */
    suspend fun draw(ref: PdfRef, page: PageSize, area: Area, scale: Float): Bitmap = withContext(io) {
        drawing.withLock {
            ensureActive() // It may have waited long enough to be no longer needed.
            val pdf = opened(ref.assetId)
            val image = createBitmap(maxOf(1, ceil(area.width * scale).toInt()), maxOf(1, ceil(area.height * scale).toInt()))
            image.eraseColor(Color.WHITE)
            pdf.draw(ref.index, image) { points ->
                Matrix().apply {
                    setScale(page.width * scale / points.width, page.height * scale / points.height)
                    postTranslate(-area.left * scale, -area.top * scale)
                }
            }
            image
        }
    }

    private suspend fun opened(assetId: String): PdfSource {
        open?.let { if (openId == assetId) return it }
        open?.close()
        open = null
        return openPdf(file(assetId)).also {
            open = it
            openId = assetId
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val TYPE = "application/pdf"
        private const val INCOMING = "incoming"
    }
}

/** Large PDFs are worked on in a file, not in memory. */
internal fun scratch(directory: File): MemoryUsageSetting = MemoryUsageSetting.setupTempFileOnly().setTempDir(directory)

/**
 * Makes a protected PDF savable without its password. What its author does not allow, such as printing,
 * stays forbidden.
 */
internal fun PDDocument.keepRestrictions() {
    if (!isEncrypted) return
    val allowed = currentAccessPermission
    if (allowed.isOwnerPermission) {
        isAllSecurityToBeRemoved = true
    } else {
        protect(
            StandardProtectionPolicy(UUID.randomUUID().toString(), "", allowed).apply {
                encryptionKeyLength = 128
                isPreferAES = true
            },
        )
    }
}
