package com.padnotes.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
import com.padnotes.app.ui.editor.ToolBar
import com.padnotes.app.ui.theme.PadNotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Only the toolbar: the ink library polls every frame, which never lets Robolectric's clock settle.
 * The whole editor is tested on an emulator, in androidTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h854dp-land-xhdpi")
class ToolBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `each tool remembers its colour and width`() {
        var state by mutableStateOf(ToolState())
        compose.setContent { PadNotesTheme { ToolBar(state, { state = state.it() }) } }
        fun tap(label: String) = compose.onNodeWithContentDescription(label).performClick()
        fun selected(label: String) = compose.onNodeWithContentDescription(label).assertIsSelected()

        tap("Blue")
        tap("Thick")
        tap("Highlighter")
        selected("Yellow")
        selected("Medium")
        assertEquals(Tool.HIGHLIGHTER, state.chosen)
        tap("Pink")
        tap("Pen")
        selected("Blue")
        selected("Thick")
        tap("Highlighter")
        selected("Pink")
        tap("Eraser")
        selected("Eraser")
        compose.onNodeWithContentDescription("Thick").assertDoesNotExist()
        tap("Pen")
        selected("Blue")
    }

    @Test
    fun `a held pen button shows its tool and pasting needs the lasso`() {
        var state by mutableStateOf(ToolState())
        var pasted = 0
        compose.setContent { PadNotesTheme { ToolBar(state, { state = state.it() }, onPaste = { pasted++ }) } }
        state = state.copy(held = Tool.ERASER)
        compose.onNodeWithContentDescription("Eraser").assertIsSelected()
        state = state.copy(held = null)
        compose.onNodeWithContentDescription("Pen").assertIsSelected()
        compose.onNodeWithContentDescription("Paste").assertDoesNotExist()
        compose.onNodeWithContentDescription("Lasso").performClick()
        compose.onNodeWithContentDescription("Paste").performClick()
        assertEquals(1, pasted)
    }
}
