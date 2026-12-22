package com.padnotes.app.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.room.Room
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.PadDatabase
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.Thumbnails
import com.padnotes.app.data.toBitmap
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
import com.padnotes.app.editor.Viewport
import com.padnotes.app.editor.ViewportLimits
import com.padnotes.app.ink.testStroke
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PadDatabase::class.java).build()
    private val library = LibraryRepository(database)
    private val pages = PageRepository(database.pages(), CoroutineScope(SupervisorJob()), Dispatchers.IO)
    private val stored by lazy { File(temporary.root, "pdf") }
    private val pdfs by lazy { PdfStore(stored, library) }
    private val exporter by lazy { Exporter(library, pages, pdfs, File(temporary.root, "exports")) }
    private var strokes = 0

    @Before
    fun engine() = usePdfBox()

    @After
    fun close() = database.close()

    private suspend fun import(file: File, password: String? = null) = pdfs.import("Sample", password) { file.inputStream() }

    /** A wave of ink from x = 100 to 900 at the given height. */
    private suspend fun write(pageId: String, height: Float, tools: ToolState = ToolState()) {
        val stroke = testStroke("ink${strokes++}", strokes.toLong(), tools) { height + 30 * sin(it / 10f) }
        pages.save(pageId, Edit(added = listOf(stroke)))
        pages.flush()
    }

    private fun save(image: Bitmap, name: String) {
        File("build/screenshots").mkdirs()
        File("build/screenshots/$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Of all points that are dark in one picture, the part that is light around the same place in the other. */
    private fun missing(from: Bitmap, inOther: Bitmap): Float {
        var dark = 0
        var absent = 0
        for (y in 4 until minOf(from.height, inOther.height) - 4 step 2) for (x in 4 until from.width - 4 step 2) {
            if (Color.luminance(from.getPixel(x, y)) > 0.3f) continue
            dark++
            val near = (-2..2).any { dy -> (-2..2).any { dx -> Color.luminance(inOther.getPixel(x + dx, y + dy)) < 0.5f } }
            if (!near) absent++
        }
        assertTrue("$dark dark points", dark > 200)
        return absent / dark.toFloat()
    }

    private fun textOf(file: File) = PDDocument.load(file).use { PDFTextStripper().getText(it) }

    @Test
    fun `ink and text lie in the exported PDF as on screen, also on turned and cropped pages`() = runBlocking {
        val file = samplePdf(File(temporary.root, "in.pdf"), pages = 8) { i, page ->
            page.rotation = i % 4 * 90
            if (i >= 4) page.cropBox = PDRectangle(60f, 150f, 420f, 600f)
        }
        val notebook = import(file)
        val all = library.pages(notebook)
        assertEquals(8, all.size)
        for (page in all) {
            write(page.id, 300f)
            write(page.id, 700f, ToolState(Tool.HIGHLIGHTER))
        }
        val exported = exporter.export(ExportTarget.Notebook(notebook))
        exported.copyTo(File("build/pdf-check/turned.pdf"), overwrite = true)
        PdfBoxSource(exported).use { result ->
            all.forEachIndexed { i, page ->
                val shown = pages.load(page.id)!!.toBitmap(1f, pdfs)
                val written = Bitmap.createBitmap(shown.width, shown.height, Bitmap.Config.ARGB_8888)
                result.drawAll(i, written, page.width, page.height)
                save(shown, "pdf-$i-shown")
                save(written, "pdf-$i-written")
                assertEquals("page $i on screen only", 0f, missing(shown, written), 0.01f)
                assertEquals("page $i in the file only", 0f, missing(written, shown), 0.01f)
            }
        }
        assertEquals("all text is still text", textOf(file), textOf(exported))
    }

    @Test
    fun `a page that leaves its drawing state in disorder does not move the ink`() = runBlocking {
        val file = samplePdf(File(temporary.root, "in.pdf"), pages = 3)
        val disorder = listOf("q 0.5 0 0 0.5 50 50 cm q q", "Q Q 0.5 0 0 0.5 50 50 cm", "Q 0.5 0 0 0.5 50 50 cm q 1 0 0 1 9 9 cm")
        PDDocument.load(file).use { document ->
            document.pages.forEachIndexed { i, page ->
                val old = page.contents.use { it.readBytes() }
                page.setContents(PDStream(document, (disorder[i] + "\n").toByteArray().plus(old).inputStream()))
            }
            document.save(file)
        }
        val notebook = import(file)
        val all = library.pages(notebook)
        for (page in all) write(page.id, 300f)
        val exported = exporter.export(ExportTarget.Notebook(notebook))
        exported.copyTo(File("build/pdf-check/disorder.pdf"), overwrite = true)
        PdfBoxSource(exported).use { result ->
            all.forEachIndexed { i, page ->
                val shown = pages.load(page.id)!!.toBitmap(1f, pdfs)
                save(shown, "disorder-$i-shown")
                val written = Bitmap.createBitmap(shown.width, shown.height, Bitmap.Config.ARGB_8888)
                result.drawAll(i, written, page.width, page.height)
                assertEquals("page $i on screen only", 0f, missing(shown, written), 0.01f)
                assertEquals("page $i in the file only", 0f, missing(written, shown), 0.01f)
            }
        }
    }

    @Test
    fun `notes on every paper become a PDF`() = runBlocking {
        val notebook = library.createNotebook("Notes: a/b", PaperTemplate.RULED)
        for (template in listOf(PaperTemplate.GRID, PaperTemplate.DOTTED, PaperTemplate.BLANK)) {
            library.setTemplate(library.addPage(library.pages(notebook).last().id), template)
        }
        val all = library.pages(notebook)
        for (page in all) {
            write(page.id, 400f)
            write(page.id, 420f, ToolState(Tool.HIGHLIGHTER))
        }
        val exported = exporter.export(ExportTarget.Notebook(notebook))
        exported.copyTo(File("build/pdf-check/notes.pdf"), overwrite = true)
        assertEquals("Notes_ a_b.pdf", exported.name)
        PdfBoxSource(exported).use { result ->
            assertEquals(4, result.pageCount)
            assertEquals(595.276f, result.size(0).width, 0.01f)
            all.forEachIndexed { i, page ->
                val shown = pages.load(page.id)!!.toBitmap(1f, pdfs)
                save(shown, "paper-$i-shown")
                for ((x, y) in listOf(300f to 400f, 48f to 48f, 500f to 1_200f)) {
                    // The colour around the point: what is ink, a line or a dot in one is so in the other.
                    val a = darkest(shown, x, y)
                    val b = darkest(exportedPage(result, i, page.width, page.height), x, y)
                    assertTrue("page $i at $x, $y: $a and $b", abs(a - b) < 0.2f)
                }
            }
        }
    }

    private fun PdfSource.drawAll(i: Int, image: Bitmap, width: Float, height: Float) =
        draw(i, image) { points -> Matrix().apply { setScale(width / points.width, height / points.height) } }

    private fun exportedPage(pdf: PdfSource, i: Int, width: Float, height: Float): Bitmap {
        return Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888).also {
            pdf.drawAll(i, it, width, height)
            save(it, "paper-$i-written")
        }
    }

    private fun darkest(image: Bitmap, x: Float, y: Float) =
        (-20..20).minOf { dy -> (-20..20).minOf { dx -> Color.luminance(image.getPixel(x.toInt() + dx, y.toInt() + dy)) } }

    @Test
    fun `a page that was left out is not in the file`() = runBlocking {
        val file = samplePdf(File(temporary.root, "in.pdf"), pages = 3)
        PDDocument.load(file).use { document ->
            // Page 1 links to page 2, which would carry it along.
            document.getPage(0).annotations = listOf(
                PDAnnotationLink().apply {
                    rectangle = PDRectangle(100f, 600f, 50f, 20f)
                    destination = PDPageFitDestination().apply { page = document.getPage(1) }
                },
            )
            document.save(file)
        }
        val notebook = import(file)
        val all = library.pages(notebook)
        library.trashPage(all[1].id)
        write(all[2].id, 300f)
        val exported = exporter.export(ExportTarget.Notebook(notebook))
        assertEquals(listOf("Page 1", "Page 3"), textOf(exported).lines().filter { it.isNotBlank() })
        PDDocument.load(exported).use { document ->
            val pagesInFile = document.document.objects.map { it.`object` }
                .filterIsInstance<com.tom_roush.pdfbox.cos.COSDictionary>()
                .filter { it.getCOSName(COSName.TYPE) == COSName.PAGE && it.containsKey(COSName.CONTENTS) }
            assertEquals(2, pagesInFile.size)
        }
        val single = exporter.export(ExportTarget.Page(notebook, all[2].id))
        assertEquals("Sample 2.pdf", single.name)
        assertEquals("Page 3", textOf(single).trim())
        assertTrue("without the ink of others", single.length() < exported.length())
    }

    @Test
    fun `a PDF is stored once, and goes when its last page is erased`() = runBlocking {
        val file = samplePdf(File(temporary.root, "in.pdf"), pages = 2)
        val first = import(file)
        val second = import(file)
        assertEquals(1, stored.listFiles()!!.size)
        val thumbnails = Thumbnails(pages, pdfs, File(temporary.root, "thumbnails"))
        val cover = library.notebooks.first().first()
        assertTrue(thumbnails.load(cover.coverPageId!!, 1)!!.sameAs(thumbnails.load(library.pages(second)[0].id, 1)))

        library.trashNotebook(first)
        library.eraseNotebook(first)
        pdfs.clean()
        assertEquals(1, stored.listFiles()!!.size)
        library.trashNotebook(second)
        pdfs.clean()
        assertEquals("the trash still needs it", 1, stored.listFiles()!!.size)
        library.eraseNotebook(second)
        pdfs.clean()
        assertEquals(0, stored.listFiles()!!.size)
        import(file)
        assertEquals("added again", 1, stored.listFiles()!!.size)
    }

    @Test
    fun `a file whose notebook is not known is never deleted`() = runBlocking {
        stored.mkdirs()
        val other = File(stored, "abc.pdf").apply { writeText("belongs to a database that was set aside") }
        import(samplePdf(File(temporary.root, "in.pdf")))
        pdfs.clean()
        assertTrue(other.exists())
    }

    @Test
    fun `a PDF with a password asks for it and is stored without`() = runBlocking {
        val file = samplePdf(File(temporary.root, "in.pdf"), password = "tax2026")
        for (password in listOf(null, "wrong")) {
            try {
                import(file, password)
                fail("opened with $password")
            } catch (e: PasswordNeeded) {
                assertEquals(password != null, e.wrong)
            }
        }
        assertTrue(library.notebooks.first().isEmpty())
        assertEquals(0, stored.listFiles()!!.size)
        val notebook = import(file, "tax2026")
        assertEquals("only the copy without a password is kept", 1, stored.listFiles()!!.size)
        write(library.pages(notebook)[0].id, 300f)
        assertEquals("Page 1", textOf(exporter.export(ExportTarget.Notebook(notebook))).trim())
    }

    @Test
    fun `what the author forbids stays forbidden`() = runBlocking {
        val file = samplePdf(File(temporary.root, "in.pdf"), permission = AccessPermission().apply { setCanPrint(false) })
        val notebook = import(file)
        write(library.pages(notebook)[0].id, 300f)
        val exported = exporter.export(ExportTarget.Notebook(notebook))
        PDDocument.load(exported).use {
            assertFalse(it.currentAccessPermission.canPrint())
            assertTrue(it.currentAccessPermission.canExtractContent())
        }
    }

    @Test
    fun `a file that is no PDF leaves nothing behind`() = runBlocking {
        val file = File(temporary.root, "in.pdf").apply { writeText("not a PDF") }
        try {
            import(file)
            fail("accepted")
        } catch (_: IOException) {
        }
        assertTrue(library.notebooks.first().isEmpty())
        assertEquals(0, stored.listFiles()!!.size)
    }

    @Test
    fun `a zoomed page becomes sharp, and only the part on screen is drawn`() = runBlocking {
        val notebook = import(samplePdf(File(temporary.root, "in.pdf")))
        val page = library.pages(notebook)[0]
        val size = PageSize(page.width, page.height)
        val paper = PdfPaper.open(pdfs, page.pdf!!, size, this)
        val limits = ViewportLimits(1_000f, 800f, 0f, size)
        val zoomed = Viewport(5f, -700f, -1_850f) // "Page 1"
        fun shown() = Bitmap.createBitmap(1_000, 800, Bitmap.Config.ARGB_8888).also { paper.draw(Canvas(it), zoomed) }
        val sharp = pdfs.draw(page.pdf!!, size, com.padnotes.app.editor.Area(140f, 370f, 340f, 530f), 5f)
        fun greys(image: Bitmap) = (0 until 800 step 4).sumOf { y -> (0 until 1_000 step 4).count { Color.luminance(image.getPixel(it, y)) in 0.1f..0.9f } }
        fun difference(a: Bitmap) = (0 until 800 step 4).sumOf { y ->
            (0 until 1_000 step 4).count { abs(Color.luminance(a.getPixel(it, y)) - Color.luminance(sharp.getPixel(it, y))) > 0.3f }
        }
        val soft = shown()
        val changed = CompletableDeferred<Unit>()
        val redraw = { changed.complete(Unit); Unit }
        paper.onChange = redraw
        paper.show(zoomed, limits, moving = true)
        assertFalse(changed.isCompleted)
        paper.show(zoomed, limits, moving = false)
        withTimeout(20_000) { changed.await() }
        val crisp = shown()
        save(crisp, "pdf-zoomed")
        assertTrue(greys(sharp) > 0)
        assertEquals("exactly as drawn at this zoom", 0, difference(crisp))
        assertTrue("blurred before", greys(soft) > greys(crisp))
        paper.hide {}
        assertTrue("not hidden by another view", shown().sameAs(crisp))
        paper.hide(redraw)
        assertTrue(shown().sameAs(soft))
    }

    @Test
    fun `a page full of handwriting makes a small file`() = runBlocking {
        val notebook = library.createNotebook("Full", PaperTemplate.RULED)
        val page = library.pages(notebook)[0].id
        // 40 lines of 25 short strokes, each as detailed as a letter.
        val strokes = List(1_000) { n ->
            testStroke("s$n", n.toLong(), endX = 128f) { 60f + n / 25 * 33 + 10 * sin(it / 12f + n) }
                .moved(com.padnotes.app.editor.Move(1f, n % 25 * 32f, 0f))
        }
        pages.save(page, Edit(added = strokes))
        pages.flush()
        val start = System.nanoTime()
        val file = exporter.export(ExportTarget.Notebook(notebook))
        println("1000 strokes: ${file.length() / 1_024} KB in ${(System.nanoTime() - start) / 1_000_000} ms")
        assertTrue("${file.length()} bytes", file.length() < 1_500_000)
    }

    @Test
    fun `pens are equally thick on pages of any size`() {
        assertEquals(PageSize.A4, pageSizeOf(PageSize(1_000f, 1_414f)))
        val slide = pageSizeOf(PageSize(960f, 540f))
        assertEquals(960f / 540, slide.width / slide.height, 0.001f)
        assertEquals(1_414_000f, slide.width * slide.height, 10f)
    }

    @Test
    fun `a page added after a PDF page has the same size and no print`() = runBlocking {
        val notebook = import(samplePdf(File(temporary.root, "in.pdf")) { _, page -> page.rotation = 90 })
        val first = library.pages(notebook)[0]
        library.addPage(first.id)
        val added = library.pages(notebook)[1]
        assertEquals(first.width, added.width)
        assertEquals(null, added.pdf)
        assertEquals(2, PDDocument.load(exporter.export(ExportTarget.Notebook(notebook))).use { it.numberOfPages })
    }

    @Test
    fun `the picture of a page has paper, print and ink`() = runBlocking {
        val notebook = import(samplePdf(File(temporary.root, "in.pdf")))
        write(library.pages(notebook)[0].id, 300f)
        val file = exporter.export(ExportTarget.Picture(notebook, library.pages(notebook)[0].id))
        val image = android.graphics.BitmapFactory.decodeFile(file.path)
        assertEquals("Sample 1.png", file.name)
        assertEquals(8_000_000f, image.width * image.height.toFloat(), 20_000f)
        assertTrue(darkest(image, 0.5f * image.width, 284f / 1_414 * image.height) < 0.2f)
    }
}
