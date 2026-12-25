package com.padnotes.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import com.padnotes.app.HandLetters
import com.padnotes.app.MainActivity
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.PadDatabase
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.data.Thumbnails
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ink.penStroke
import com.padnotes.app.pdf.PdfStore
import com.padnotes.app.recognition.HandwritingIndex
import com.padnotes.app.recognition.HandwritingReader
import com.padnotes.app.recognition.InkLine
import com.padnotes.app.recognition.Search
import com.padnotes.app.ui.editor.Found
import com.padnotes.app.ui.library.LibraryViewModel
import com.padnotes.app.ui.search.SearchScreen
import com.padnotes.app.ui.search.SearchViewModel
import com.padnotes.app.ui.theme.PadNotesTheme
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class SearchUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        compose.waitForIdle()
        File("build/screenshots").mkdirs()
        val image = compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        File("build/screenshots/$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun awaitText(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `a notebook is found by its title, and back leads to the search`() {
        val library = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
        library.create("Physics", PaperTemplate.GRID) {}
        library.create("Cooking", PaperTemplate.GRID) {}
        awaitText("Cooking")
        compose.onNodeWithContentDescription("Search").performClick()
        awaitText("Handwriting search")
        capture("search-start")
        compose.onNode(hasSetTextAction()).performTextInput("PHYS")
        awaitText("Physics")
        assertTrue(compose.onAllNodesWithText("Cooking").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Physics").performClick()
        awaitText("Saved")
        compose.onNodeWithText("Back").performClick()
        awaitText("Notebooks")
        compose.onNode(hasSetTextAction() and hasText("PHYS")).assertExists()
        compose.onNodeWithText("Clear search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("zebra")
        awaitText("Nothing found.")
        compose.onNodeWithText("Back").performClick()
        awaitText("All notes")
    }

    /** Knows only one line, and is offline at first. */
    private class OneLineReader : HandwritingReader {
        var ready = false
        var offline = true
        override suspend fun isReady(language: String) = ready
        override suspend fun download(language: String) {
            if (offline) throw IOException()
            ready = true
        }
        override suspend fun removeOthers(keep: String?) = Unit
        override suspend fun read(language: String, line: InkLine, before: String) =
            listOf(if (line.area.top > 380) "the energy of light" else "something else")
    }

    @Test
    fun `turning it on, finding a word and opening its page`() {
        val context: Context = compose.activity
        val database = Room.inMemoryDatabaseBuilder(context, PadDatabase::class.java).build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val library = LibraryRepository(database)
        val pages = PageRepository(database.pages(), scope, Dispatchers.IO)
        val settings = SettingsRepository(context.getSharedPreferences("search-test", Context.MODE_PRIVATE))
        val reader = OneLineReader()
        val index = HandwritingIndex(database.pages(), database.texts(), reader, settings, scope, rest = 100)
        val viewModel = SearchViewModel(Search(library, database.texts()), index, settings)
        val thumbnails = Thumbnails(pages, PdfStore(File(context.filesDir, "p"), library), File(context.cacheDir, "t"))
        val page = runBlocking {
            val page = library.pages(library.createNotebook("Physics", PaperTemplate.RULED)).single().id
            val strokes = listOf("something else" to 300f, "the energy of light" to 490f).flatMap { (text, line) ->
                HandLetters.write(text, 150f, line, height = 24f).mapIndexed { i, (xs, ys) -> penStroke("$line-$i", line.toLong() * 100 + i, xs, ys) }
            }
            pages.save(page, Edit(added = strokes))
            pages.flush()
            page
        }
        var opened: Found? = null
        index.start()
        compose.runOnUiThread {
            compose.activity.setContent { PadNotesTheme { SearchScreen(viewModel, thumbnails, { _, found -> opened = found }) {} } }
        }
        compose.onNodeWithText("Turn on").performClick()
        awaitText("That did not work. Check the internet connection and the free storage.")
        capture("search-offline")
        reader.offline = false
        compose.onNodeWithText("Try again").performClick()
        awaitText("All pages have been read.")
        compose.onNode(hasSetTextAction()).performTextInput("energy")
        awaitText("Physics · page 1")
        compose.onNodeWithText("the energy of light").assertExists()
        Thread.sleep(1_500) // The picture of the page.
        capture("search-found")
        compose.onNodeWithText("Physics · page 1").performClick()
        compose.waitForIdle()
        assertEquals(page, opened!!.pageId)
        assertTrue(opened!!.areas.single().top > 380)
        database.close()
    }
}
