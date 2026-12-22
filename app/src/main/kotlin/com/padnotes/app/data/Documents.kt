package com.padnotes.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Files of other apps that the user has chosen. */
class Documents(private val context: Context) {
    fun open(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw IOException("The file cannot be read")

    /** Without the ending. Not every app tells a name. */
    fun nameOf(uri: Uri): String {
        val name = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (e: Exception) {
            Log.w("Documents", "No name", e)
            null
        }
        return name?.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")?.trim()?.take(MAX_NAME)?.ifEmpty { null } ?: "PDF"
    }

    /** Fills a file that was just created. If that fails, no half of a file is left. */
    fun write(from: File, to: Uri) {
        try {
            val stream = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("The file cannot be written")
            stream.use { out -> from.inputStream().use { it.copyTo(out) } }
        } catch (e: Exception) {
            delete(to)
            throw e
        }
    }

    fun delete(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
    }

    private companion object {
        const val MAX_NAME = 100
    }
}
