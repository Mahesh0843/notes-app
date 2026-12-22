package com.padnotes.app.pdf

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.RenderParams
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.VisibleForTesting
import com.padnotes.app.editor.PageSize
import java.io.Closeable
import java.io.File
import kotlin.math.sqrt

/** One page of a stored PDF. */
data class PdfRef(val assetId: String, val index: Int)

/** An open PDF. Not for several threads at once. */
interface PdfSource : Closeable {
    val pageCount: Int

    /** In points, as the page is shown: turned and cropped. */
    fun size(index: Int): PageSize

    /** Draws a page onto [image]. For its size, [toImage] maps points, from the top left corner, to pixels. */
    fun draw(index: Int, image: Bitmap, toImage: (PageSize) -> Matrix)
}

/** Throws a [SecurityException] if the file needs a password. Local tests have no PDF engine and replace it. */
var openPdf: (File) -> PdfSource = ::PlatformPdf
    @VisibleForTesting set

private class PlatformPdf(file: File) : PdfSource {
    // The renderer closes the file, also when it fails to open it.
    private val renderer = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))

    override val pageCount get() = renderer.pageCount

    override fun size(index: Int) = renderer.openPage(index).use(::sizeOf)

    private fun sizeOf(page: PdfRenderer.Page) = PageSize(page.width.toFloat(), page.height.toFloat())

    override fun draw(index: Int, image: Bitmap, toImage: (PageSize) -> Matrix) = renderer.openPage(index).use { page ->
        val matrix = toImage(sizeOf(page))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // Older versions of Android leave out what other apps have marked in the PDF.
            val marks = RenderParams.FLAG_RENDER_TEXT_ANNOTATIONS or RenderParams.FLAG_RENDER_HIGHLIGHT_ANNOTATIONS
            val params = RenderParams.Builder(RenderParams.RENDER_MODE_FOR_DISPLAY).setRenderFlags(marks).build()
            page.render(image, null, matrix, params)
        } else {
            page.render(image, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    override fun close() = renderer.close()
}

/**
 * The size in page units of a page of [points]. Every page gets the area of an A4 page, whatever its real
 * size, so that pens are equally thick on slides, letters and posters.
 */
fun pageSizeOf(points: PageSize): PageSize {
    require(points.width > 0 && points.height > 0) { "An empty page" }
    val scale = sqrt(PageSize.A4.width * PageSize.A4.height / (points.width * points.height))
    return PageSize(points.width * scale, points.height * scale)
}
