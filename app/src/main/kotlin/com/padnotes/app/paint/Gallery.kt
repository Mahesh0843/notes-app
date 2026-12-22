package com.padnotes.app.paint

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Canvas
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException

/** The tablet's own photo gallery: saves finished work there and reads photos chosen by the user. */
class Gallery(private val context: Context) {
    fun savePicture(name: String, image: Bitmap): Uri = save(
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), name, "image/png", Environment.DIRECTORY_PICTURES,
    ) { uri ->
        context.contentResolver.openOutputStream(uri)?.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
    }

    /** A finished PNG file. */
    fun savePicture(file: File): Uri = save(
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), file.name, "image/png", Environment.DIRECTORY_PICTURES,
    ) { uri ->
        context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } != null
    }

    fun saveVideo(name: String, timelapse: Timelapse, last: Bitmap): Uri = save(
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), name, "video/mp4", Environment.DIRECTORY_MOVIES,
    ) { uri ->
        context.contentResolver.openFileDescriptor(uri, "rw")?.use { timelapse.writeVideo(it.fileDescriptor, last) } != null
    }

    /** Hidden from other apps until it is complete. */
    private fun save(collection: Uri, name: String, type: String, folder: String, write: (Uri) -> Boolean): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/PadNotes")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: throw IOException("The gallery takes no files")
        try {
            if (!write(uri)) throw IOException("Could not write to the gallery")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** The photo as large as fits, in the middle of an otherwise clear painting. */
    fun readPhoto(uri: Uri): Bitmap {
        val photo = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val shrink = minOf(PAINTING_WIDTH / info.size.width.toFloat(), PAINTING_HEIGHT / info.size.height.toFloat(), 1f)
            decoder.setTargetSize(maxOf(1, (info.size.width * shrink).toInt()), maxOf(1, (info.size.height * shrink).toInt()))
        }
        val scale = minOf(PAINTING_WIDTH / photo.width.toFloat(), PAINTING_HEIGHT / photo.height.toFloat())
        val place = Matrix().apply {
            setScale(scale, scale)
            postTranslate((PAINTING_WIDTH - photo.width * scale) / 2, (PAINTING_HEIGHT - photo.height * scale) / 2)
        }
        return createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT).also {
            Canvas(it).drawBitmap(photo, place, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
    }
}
