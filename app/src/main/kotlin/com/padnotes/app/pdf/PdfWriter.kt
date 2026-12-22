package com.padnotes.app.pdf

import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import androidx.ink.geometry.MutableVec
import com.padnotes.app.data.LoadedPage
import com.padnotes.app.data.PageEntity
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ink.PageStroke
import com.padnotes.app.ink.Paper
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.PDPageTree
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlin.math.round
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Writes pages as a PDF. Pages that come from a PDF are taken over unchanged and the ink is added on top, so
 * their text can still be searched and copied. Ink and paper are shapes, not pictures, and sharp at any zoom.
 */
class PdfWriter(private val scratch: File) {
    /** One for each opacity, shared by all pages. */
    private val opacities = HashMap<Int, PDExtendedGraphicsState>()

    /** [original] is the PDF that pages refer to. All of them must refer to the same one. */
    suspend fun write(
        title: String,
        pages: List<PageEntity>,
        original: File?,
        load: suspend (PageEntity) -> LoadedPage,
        to: File,
        onPage: (done: Int) -> Unit = {},
    ) {
        val document = if (original != null) PDDocument.load(original, scratch(scratch)) else PDDocument(scratch(scratch))
        document.use {
            document.keepRestrictions()
            val originals = document.pages.toList()
            originals.forEach { it.standAlone() }
            if (original == null) document.documentInformation.title = title
            document.documentCatalog.cosObject.setItem(COSName.PAGES, PDPageTree().cosObject)
            pages.forEachIndexed { i, entity ->
                currentCoroutineContext().ensureActive()
                val loaded = load(entity)
                val page = entity.pdf?.let { originals[it.index] } ?: PDPage(sheet(loaded.size))
                document.addPage(page)
                document.draw(loaded, page)
                onPage(i + 1)
            }
            val used = pages.mapNotNullTo(HashSet()) { it.pdf?.index }
            document.forget(originals.filterIndexed { i, _ -> i !in used })
            currentCoroutineContext().ensureActive()
            document.save(to)
        }
    }

    /** What a page inherits from the tree of pages would be lost with the tree. */
    private fun PDPage.standAlone() {
        resources = resources ?: PDResources()
        mediaBox = mediaBox
        cropBox = cropBox
        rotation = rotation
    }

    /**
     * Pages that were left out must not be found in the file. Links, forms and bookmarks can still point to
     * them, so they are emptied and the lists that describe their content are dropped.
     */
    private fun PDDocument.forget(pages: List<PDPage>) {
        if (pages.isEmpty()) return
        for (page in pages) {
            val dictionary = page.cosObject
            dictionary.getCOSArray(COSName.ANNOTS)?.toList()?.forEach { (it?.cosObject as? COSDictionary)?.clear() }
            dictionary.clear()
            dictionary.setItem(COSName.TYPE, COSName.PAGE)
        }
        for (name in listOf(COSName.OUTLINES, COSName.ACRO_FORM, COSName.STRUCT_TREE_ROOT)) {
            documentCatalog.cosObject.removeItem(name)
        }
    }

    private fun sheet(size: PageSize) = PDRectangle(size.width * POINTS, size.height * POINTS)

    private fun PDDocument.draw(loaded: LoadedPage, page: PDPage) {
        val blank = loaded.pdf != null || loaded.template == PaperTemplate.BLANK
        if (blank && loaded.strokes.isEmpty()) return
        val place = Placement(loaded.size, page.cropBox, page.rotation)
        val leftOpen = isolate(page)
        PDPageContentStream(this, page, AppendMode.APPEND, true, true).use { content ->
            repeat(leftOpen) { content.restoreGraphicsState() }
            if (!blank) content.print(loaded, place)
            for (stroke in loaded.strokes) content.fill(stroke, place)
        }
    }

    /**
     * A page may change the scale, for example, and never change it back. That must not reach the ink.
     * PDFBox encloses the page in one saved state, which is enough only if the page's own are in balance.
     * Returns how many are still open at its end.
     */
    private fun PDDocument.isolate(page: PDPage): Int {
        if (!page.hasContents()) return 0
        var open = 0
        var fewest = 0
        try {
            val parser = PDFStreamParser(page)
            while (true) {
                when (((parser.parseNextToken() ?: break) as? Operator)?.name) {
                    "q" -> open++
                    "Q" -> fewest = minOf(fewest, --open)
                }
            }
        } catch (e: IOException) {
            Log.w("PdfWriter", "Part of a page cannot be read", e) // Readers will stop here too.
        }
        if (fewest < 0) {
            val saves = PDStream(this, ByteArrayInputStream("q\n".repeat(-fewest).toByteArray()))
            page.setContents(listOf(saves) + page.contentStreams.asSequence())
        }
        return open - fewest
    }

    private fun PDPageContentStream.print(page: LoadedPage, place: Placement) {
        val dots = page.template == PaperTemplate.DOTTED
        val paint: Paint = if (dots) Paper.dot else Paper.line
        val color = paint.color
        setStrokingColor(Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f)
        setGraphicsStateParameters(opacity(Color.alpha(color)))
        setLineWidth(paint.strokeWidth * POINTS)
        val print = Paper.printOf(page.size, page.template)
        if (dots) setLineCapStyle(ROUND)
        for (i in print.indices step if (dots) 2 else 4) {
            // A dot is a line without length and with round ends.
            val end = if (dots) i else i + 2
            moveTo(place.x(print[i], print[i + 1]), place.y(print[i], print[i + 1]))
            lineTo(place.x(print[end], print[end + 1]), place.y(print[end], print[end + 1]))
        }
        if (print.isNotEmpty()) stroke()
    }

    /** The same outlines, filled in the same way, as the ink library itself uses where it draws paths. */
    private fun PDPageContentStream.fill(stroke: PageStroke, place: Placement) {
        val color = stroke.stroke.brush.colorIntArgb
        val shape = stroke.stroke.shape
        setNonStrokingColor(Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f)
        setGraphicsStateParameters(opacity(Color.alpha(color)))
        val point = MutableVec()
        for (group in 0 until shape.getRenderGroupCount()) {
            var drawn = false
            for (outline in 0 until shape.getOutlineCount(group)) {
                val count = shape.getOutlineVertexCount(group, outline)
                var lastX = Float.NaN
                var lastY = Float.NaN
                for (i in 0 until count) {
                    shape.populateOutlinePosition(group, outline, i, point)
                    val x = place.x(point.x, point.y)
                    val y = place.y(point.x, point.y)
                    if (i == 0) moveTo(x, y) else if (x != lastX || y != lastY) lineTo(x, y)
                    lastX = x
                    lastY = y
                }
                if (count == 0) continue
                closePath()
                drawn = true
            }
            if (drawn) fill()
        }
    }

    private fun opacity(alpha: Int) = opacities.getOrPut(alpha) {
        PDExtendedGraphicsState().apply {
            nonStrokingAlphaConstant = alpha / 255f
            strokingAlphaConstant = alpha / 255f
        }
    }

    /**
     * Where a point of the page lies in the PDF, whose own axes start at the bottom left of a page that may
     * be cropped and turned.
     */
    private class Placement(private val size: PageSize, private val box: PDRectangle, rotation: Int) {
        private val turns = Math.floorMod(rotation, 360) / 90

        fun x(x: Float, y: Float): Float {
            val u = x / size.width
            val v = y / size.height
            return rounded(box.lowerLeftX + box.width * when (turns) { 0 -> u; 1 -> v; 2 -> 1 - u; else -> 1 - v })
        }

        fun y(x: Float, y: Float): Float {
            val u = x / size.width
            val v = y / size.height
            return rounded(box.lowerLeftY + box.height * when (turns) { 0 -> 1 - v; 1 -> u; 2 -> v; else -> 1 - u })
        }

        /** To 0.0035 mm, which keeps the file small. */
        private fun rounded(value: Float) = round(value * 100) / 100
    }

    private companion object {
        /** The size of a page unit on paper. */
        const val POINTS = 595.276f / 1_000

        const val ROUND = 1
    }
}
