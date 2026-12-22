package com.padnotes.app

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.openPadDatabase
import com.padnotes.app.ink.InkSurfaceView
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
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/** With Android's own PDF engine, which exists on devices only. */
@RunWith(AndroidJUnit4::class)
class PdfOnDeviceTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val emptyLibrary = object : ExternalResource() {
        override fun before() {
            context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
            val file = context.getDatabasePath("padnotes.db")
            if (file.exists()) {
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).use {
                    for (table in listOf("stroke", "page", "notebook", "folder", "asset")) it.execSQL("DELETE FROM $table")
                }
            }
            File(context.filesDir, "pdf").deleteRecursively()
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val editor get() = ViewModelProvider(compose.activity)[EditorViewModel::class.java]
    private val viewport get() = editor.position.viewport!!
    private var downTime = 0L

    private fun find(view: View): InkSurfaceView? = when (view) {
        is InkSurfaceView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    private val surface get() = find(compose.activity.window.decorView)!!

    /** Points of the view: pointer ID, x and y. */
    private fun send(action: Int, tool: Int, vararg at: Triple<Int, Float, Float>) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val properties = at.map { MotionEvent.PointerProperties().apply { id = it.first; toolType = tool } }.toTypedArray()
        val coords = at.map { MotionEvent.PointerCoords().apply { x = it.second; y = it.third; pressure = 0.5f; size = 0.1f } }.toTypedArray()
        val event = MotionEvent.obtain(
            downTime, now, action, at.size, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        compose.runOnUiThread {
            val place = IntArray(2).also(surface::getLocationInWindow)
            event.offsetLocation(place[0].toFloat(), place[1].toFloat())
            surface.rootView.dispatchTouchEvent(event)
        }
        event.recycle()
        SystemClock.sleep(8)
    }

    private fun writeLine(x0: Float, x1: Float, y: Float) {
        val pen = MotionEvent.TOOL_TYPE_STYLUS
        send(MotionEvent.ACTION_DOWN, pen, Triple(0, x0, y))
        for (i in 1..40) send(MotionEvent.ACTION_MOVE, pen, Triple(0, x0 + (x1 - x0) * i / 40, y))
        send(MotionEvent.ACTION_UP, pen, Triple(0, x1, y))
    }

    private fun pinchOpen(x: Float, y: Float, by: Float) {
        val finger = MotionEvent.TOOL_TYPE_FINGER
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        fun both(d: Float) = arrayOf(Triple(0, x - 100 - d, y), Triple(1, x + 100 + d, y))
        send(MotionEvent.ACTION_DOWN, finger, both(0f)[0])
        send(MotionEvent.ACTION_POINTER_DOWN or second, finger, *both(0f))
        for (i in 1..30) send(MotionEvent.ACTION_MOVE, finger, *both(by * i / 30))
        send(MotionEvent.ACTION_POINTER_UP or second, finger, *both(by))
        send(MotionEvent.ACTION_UP, finger, both(by)[0])
    }

    private fun screenshot(name: String): Bitmap {
        compose.waitForIdle()
        SystemClock.sleep(700) // The sharp picture of the visible part follows a little later.
        val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { dir ->
            File(dir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return shot
    }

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
        editor.state.value.index == index && find(compose.activity.window.decorView)?.width != 0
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

        val fit = screenshot("pdf-1-fit")
        assertTrue("the square is missing", fit.at(left + 20, middle) < 0.1f)
        assertTrue("the paper is missing", fit.at(left - 20, middle) > 0.9f)

        pinchOpen(viewport.toViewX(left), viewport.toViewY(middle), 300f)
        assertTrue("not zoomed", viewport.scale / editor.position.limits!!.fitScale > 2f)
        val zoomed = screenshot("pdf-2-zoomed")
        assertTrue("not sharp", zoomed.at(left, middle, dx = 3) < 0.1f && zoomed.at(left, middle, dx = -3) > 0.9f)

        writeLine(viewport.toViewX(left + 20), viewport.toViewX(left + 200), viewport.toViewY(middle + 60))
        compose.waitUntil(10_000) { editor.state.value.page!!.editor.document.strokes.size == 1 }
        assertTrue("the ink is missing", screenshot("pdf-3-ink").at(left + 100, middle + 60) < 0.3f)

        // Every page is opened, as when leafing through a book.
        val ids = editor.state.value.pageIds
        var most = 0
        for (i in 1 until 100) {
            compose.runOnUiThread { editor.turnTo(ids[i]) }
            awaitPage(i)
            if (i % 20 == 0) most = maxOf(most, Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1_024)
        }
        compose.runOnUiThread { surface.fitPage() }
        val last = screenshot("pdf-4-last")
        assertTrue("the last page is not shown", last.at(squareX(99) * units + 20, middle) < 0.1f)
        assertTrue("another page shows through", last.at(left, middle) > 0.9f)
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
