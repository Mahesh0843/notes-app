package com.padnotes.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import com.padnotes.app.MainActivity
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ui.library.LibraryViewModel
import com.padnotes.app.ui.library.Section
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class LibraryUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val viewModel get() = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]

    private fun count() = viewModel.content.value?.notebooks?.size

    private fun add(vararg titles: String) {
        // Not opened: the editor needs a real screen.
        for (title in titles) {
            val before = count() ?: 0
            viewModel.create(title, PaperTemplate.entries[before % 4]) {}
            compose.waitUntil(5_000) { count() == before + 1 }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun menu(title: String, item: String) {
        compose.onNodeWithContentDescription("Options for $title").performClick()
        tap(item)
    }

    private fun awaitText(text: String, shown: Boolean = true) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() == shown }

    private fun capture(name: String) {
        File("build/screenshots").mkdirs()
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots/$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `a deleted notebook can be restored`() {
        awaitText("No notebooks here yet.")
        add("Physics", "Meeting")
        menu("Physics", "Move to trash")
        awaitText("Physics", shown = false)
        tap("Trash")
        awaitText("Physics")
        menu("Physics", "Restore")
        awaitText("The trash is empty.")
        tap("All notes")
        awaitText("Physics")
        awaitText("Meeting")
    }

    @Test
    fun `trashing offers undo, and erasing asks first`() {
        add("Physics")
        menu("Physics", "Move to trash")
        awaitText("Notebook moved to trash")
        tap("Undo")
        awaitText("Physics")
        menu("Physics", "Move to trash")
        tap("Trash")
        awaitText("Physics")
        menu("Physics", "Delete forever")
        tap("Cancel")
        awaitText("Physics")
        menu("Physics", "Delete forever")
        tap("Delete forever")
        awaitText("The trash is empty.")
    }

    @Test
    fun `rename, favourite and folder`() {
        add("Physics", "Meeting")
        menu("Physics", "Rename")
        compose.onNode(hasSetTextAction()).performTextInput("New ")
        compose.onNode(hasText("Rename") and androidx.compose.ui.test.hasClickAction()).performClick()
        compose.waitUntil(5_000) { viewModel.content.value!!.notebooks.none { it.title == "Physics" } }
        menu("Meeting", "Add to favourites")
        tap("Favourites")
        compose.waitUntil(5_000) { viewModel.content.value!!.notebooksIn(Section.Favorites).size == 1 }
        awaitText("Meeting")

        tap("New folder")
        compose.onNode(hasSetTextAction()).performTextInput("College")
        tap("Create")
        awaitText("No notebooks here yet.")
        tap("All notes")
        menu("Meeting", "Move to folder")
        compose.onNode(hasText("College") and androidx.compose.ui.test.hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(5_000) { viewModel.content.value!!.notebooks.any { it.folderId != null } }
        compose.onNodeWithText("College").performClick()
        awaitText("Meeting")
        menu("College", "Delete folder")
        compose.onNode(hasText("Delete folder") and androidx.compose.ui.test.hasClickAction()).performClick()
        awaitText("College", shown = false)
        awaitText("Meeting")
    }

    @Test
    fun `50 notebooks can all be reached`() {
        add(*Array(50) { "Notebook $it" })
        capture("library")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Notebook 0"))
        compose.onNodeWithText("Notebook 0").assertExists()
        assertEquals(50, count())
    }
}
