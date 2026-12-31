package com.padnotes.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.openPadDatabase
import com.padnotes.app.pdf.ExportTarget
import com.padnotes.app.pdf.Exporter
import com.padnotes.app.pdf.PdfStore
import com.padnotes.app.ui.editor.EditorViewModel
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** With Android's own PDF engine, which exists on devices only. */
@RunWith(AndroidJUnit4::class)
class PdfOnDeviceTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val emptyLibrary = EmptyLibrary()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val editor get() = ViewModelProvider(compose.activity)[EditorViewModel::class.java]
    private val viewport get() = editor.position.viewport!!
    private val hand by lazy { TabletHand(compose) }
    private val surface get() = hand.surface

    private fun writeLine(x0: Float, x1: Float, y: Float) = hand.write(FloatArray(41) { x0 + (x1 - x0) * it / 40 }, FloatArray(41) { y })

    /** The brightness at a point of the page, moved by some pixels. */
    private fun Bitmap.at(x: Float, y: Float, dx: Int = 0, dy: Int = 0): Float {
        val place = IntArray(2).also(surface::getLocationOnScreen)
        return Color.luminance(getPixel((viewport.toViewX(x) + place[0]).toInt() + dx, (viewport.toViewY(y) + place[1]).toInt() + dy))
    }

    /** Page i has a black square of 40 points, 20 points further to the right on each of ten pages. */
    private fun squareX(page: Int) = 100f + page % 10 * 20

    private fun offerPdf(pages: Int): Intent {
        PDFBoxResourceLoader.init(context)
        val file = File(context.cacheDir, "exports/sample/Slides.pdf").apply { parentFile!!.mkdirs() }
        PDDocument().use { document ->
            for (i in 0 until pages) {
                val page = PDPage(PDRectangle(PAGE_WIDTH, PAGE_HEIGHT))
                document.addPage(page)
                PDPageContentStream(document, page).use {
                    it.addRect(squareX(i), PAGE_HEIGHT - SQUARE_Y - 40, 40f, 40f)
                    it.fill()
                }
            }
            document.save(file)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").setClass(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun awaitPage(index: Int) = compose.waitUntil(30_000) {
        editor.state.value.index == index && hand.find(compose.activity.window.decorView)?.width != 0
    }

    @Test
    fun aHundredPagesAreReadWrittenOnAndExported() {
        val intent = offerPdf(100)
        compose.runOnUiThread { compose.activity.startActivity(intent) }
        compose.waitUntil(60_000) { editor.state.value.pageIds.size == 100 && editor.state.value.page != null }
        awaitPage(0)
        assertEquals("Slides", editor.state.value.title)
        val units = 1_000 / PAGE_WIDTH
        val left = squareX(0) * units
        val middle = (SQUARE_Y + 20) * units

        val fit = hand.screenshot("pdf-1-fit")
        assertTrue("the square is missing", fit.at(left + 20, middle) < 0.1f)
        assertTrue("the paper is missing", fit.at(left - 20, middle) > 0.9f)

        hand.pinchOpen(viewport.toViewX(left), viewport.toViewY(middle), 300f)
        assertTrue("not zoomed", viewport.scale / editor.position.limits!!.fitScale > 2f)
        val zoomed = hand.screenshot("pdf-2-zoomed")
        assertTrue("not sharp", zoomed.at(left, middle, dx = 3) < 0.1f && zoomed.at(left, middle, dx = -3) > 0.9f)

        writeLine(viewport.toViewX(left + 20), viewport.toViewX(left + 200), viewport.toViewY(middle + 60))
        compose.waitUntil(10_000) { editor.state.value.page!!.editor.document.strokes.size == 1 }
        assertTrue("the ink is missing", hand.screenshot("pdf-3-ink").at(left + 100, middle + 60) < 0.3f)

        // Every page is opened, as when leafing through a book.
        val ids = editor.state.value.pageIds
        var most = 0
        for (i in 1 until 100) {
            compose.runOnUiThread { editor.turnTo(ids[i]) }
            awaitPage(i)
            if (i % 20 == 0) most = maxOf(most, Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1_024)
        }
        compose.runOnUiThread { surface.fitPage() }
        val last = hand.screenshot("pdf-4-last")
        assertTrue("the last page is not shown", last.at(squareX(99) * units + 20, middle) < 0.1f)
        assertTrue("another page shows through", last.at(left, middle) > 0.9f)
        Log.i("PadNotesTest", "memory while leafing: $most MB")
        assertTrue("$most MB of memory", most in 1..400)

        val database = openPadDatabase(context)
        try {
            val library = LibraryRepository(database)
            val pages = PageRepository(database.pages(), CoroutineScope(SupervisorJob()), Dispatchers.IO)
            val exporter = Exporter(library, pages, PdfStore(File(context.filesDir, "pdf"), library), File(context.cacheDir, "exports"))
            val notebook = runBlocking { database.library().page(ids[0])!!.notebookId }
            val exported = runBlocking { exporter.export(ExportTarget.Notebook(notebook)) }
            PdfRenderer(ParcelFileDescriptor.open(exported, ParcelFileDescriptor.MODE_READ_ONLY)).use { result ->
                assertEquals(100, result.pageCount)
                result.openPage(0).use { page ->
                    val image = Bitmap.createBitmap(PAGE_WIDTH.toInt(), PAGE_HEIGHT.toInt(), Bitmap.Config.ARGB_8888)
                    image.eraseColor(Color.WHITE)
                    page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    fun dark(x: Float, y: Float) = (-1..1).minOf { Color.luminance(image.getPixel((x / units).toInt(), (y / units).toInt() + it)) }
                    assertTrue("the square is not in the file", dark(left + 20, middle) < 0.1f)
                    assertTrue("the ink is not where it was written", dark(left + 100, middle + 60) < 0.4f)
                    assertTrue("ink elsewhere", dark(left + 100, middle + 80) > 0.9f && dark(left + 100, middle + 45) > 0.9f)
                }
            }
        } finally {
            database.close()
        }
    }

    private companion object {
        // The proportions of A4, so that a page unit is the same everywhere: 0.6 points.
        const val PAGE_WIDTH = 600f
        const val PAGE_HEIGHT = 848.4f
        const val SQUARE_Y = 120f
    }
}
