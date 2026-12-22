package com.padnotes.app.ui

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import com.padnotes.app.MainActivity
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.pdf.samplePdf
import com.padnotes.app.pdf.usePdfBox
import com.padnotes.app.ui.library.LibraryViewModel
import com.padnotes.app.ui.library.PdfImport
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opening the result needs a real screen; that is tested on the emulator. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class PdfUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val viewModel get() = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
    private val uri = Uri.parse("content://files/tax")

    @Before
    fun engine() = usePdfBox()

    private fun offer(file: File) =
        shadowOf(compose.activity.contentResolver).registerInputStreamSupplier(uri) { file.inputStream() }

    private fun capture(name: String, dialog: Boolean = false) {
        File("build/screenshots").mkdirs()
        val image = compose.onAllNodes(if (dialog) isDialog() else isRoot()).onFirst().captureToImage().asAndroidBitmap()
        File("build/screenshots/$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun awaitText(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `a locked PDF asks for its password`() {
        offer(samplePdf(File(compose.activity.cacheDir, "in.pdf"), password = "right"))
        compose.runOnUiThread {
            Instrumentation().callActivityOnNewIntent(compose.activity, Intent(Intent.ACTION_VIEW, uri))
        }
        awaitText("This PDF needs a password")
        compose.onNode(hasSetTextAction()).performTextInput("wrong")
        compose.onNodeWithText("Open").performClick()
        awaitText("That password is not right.")
        capture("pdf-password", dialog = true)
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(null, viewModel.pdfImport.value)
        assertTrue(viewModel.content.value!!.notebooks.isEmpty())
    }

    @Test
    fun `a file that is no PDF is refused in words`() {
        offer(File(compose.activity.cacheDir, "in.pdf").apply { writeText("hello") })
        compose.runOnUiThread { viewModel.importPdf(uri) }
        awaitText("This PDF could not be added")
        assertEquals(PdfImport.Failed, viewModel.pdfImport.value)
        compose.onNodeWithText("OK").performClick()
        awaitText("No notebooks here yet.")
    }

    @Test
    fun `a notebook is shared as a PDF`() {
        viewModel.create("Physics", PaperTemplate.GRID) {}
        awaitText("Physics")
        compose.onNodeWithContentDescription("Options for Physics").performClick()
        compose.onNodeWithText("Share or save").performClick()
        capture("pdf-library")
        awaitText("All pages as a PDF")
        capture("pdf-export", dialog = true)
        compose.onNodeWithText("Share").performClick()
        var chooser: Intent? = null
        compose.waitUntil(10_000) {
            chooser = chooser ?: shadowOf(compose.activity.application).nextStartedActivity
            chooser != null
        }
        val sent = chooser!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("application/pdf", sent.type)
        val shared = sent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("Physics.pdf", shared.lastPathSegment)
        val bytes = compose.activity.contentResolver.openInputStream(shared)!!.use { it.readBytes() }
        assertEquals(1, PDDocument.load(bytes).use { it.numberOfPages })
    }
}
