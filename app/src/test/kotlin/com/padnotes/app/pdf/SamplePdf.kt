package com.padnotes.app.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.padnotes.app.editor.PageSize
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.rendering.PDFRenderer
import java.io.File
import org.robolectric.RuntimeEnvironment

/** Stands in for Android's PDF engine, which exists on real devices only. */
class PdfBoxSource(file: File) : PdfSource {
    private val document = try {
        PDDocument.load(file)
    } catch (_: InvalidPasswordException) {
        throw SecurityException("password required")
    }

    override val pageCount get() = document.numberOfPages

    override fun size(index: Int) = document.getPage(index).let {
        val turned = it.rotation % 180 != 0
        if (turned) PageSize(it.cropBox.height, it.cropBox.width) else PageSize(it.cropBox.width, it.cropBox.height)
    }

    override fun draw(index: Int, image: Bitmap, toImage: (PageSize) -> Matrix) {
        val sharp = PDFRenderer(document).renderImage(index, 2f)
        val matrix = Matrix(toImage(size(index))).apply { preScale(0.5f, 0.5f) }
        Canvas(image).drawBitmap(sharp, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    override fun close() = document.close()
}

fun usePdfBox() {
    PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication())
    openPdf = ::PdfBoxSource
}

/** Each page says "Page 1" and so on, and has a grey field with its corner at 100, 500 points. */
fun samplePdf(
    file: File,
    pages: Int = 1,
    password: String? = null,
    permission: AccessPermission? = null,
    change: (Int, PDPage) -> Unit = { _, _ -> },
): File {
    PDDocument().use { document ->
        for (i in 0 until pages) {
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use {
                it.setNonStrokingColor(200, 200, 200)
                it.addRect(100f, 500f, 80f, 40f)
                it.fill()
                it.setNonStrokingColor(0, 0, 0)
                it.beginText()
                it.setFont(PDType1Font.HELVETICA, 24f)
                it.newLineAtOffset(100f, 600f)
                it.showText("Page ${i + 1}")
                it.endText()
            }
            change(i, page)
        }
        if (password != null || permission != null) {
            document.protect(StandardProtectionPolicy("owner", password.orEmpty(), permission ?: AccessPermission()))
        }
        file.parentFile?.mkdirs()
        document.save(file)
    }
    return file
}
