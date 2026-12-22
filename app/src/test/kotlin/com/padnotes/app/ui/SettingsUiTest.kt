package com.padnotes.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.editor.ButtonAction
import com.padnotes.app.editor.PadSettings
import com.padnotes.app.editor.PenPressure
import com.padnotes.app.ui.settings.SettingsScreen
import com.padnotes.app.ui.settings.SettingsViewModel
import com.padnotes.app.ui.theme.PadNotesTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h854dp-land-xhdpi")
class SettingsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val store = RuntimeEnvironment.getApplication().getSharedPreferences("test", Context.MODE_PRIVATE)

    /** What the app reads the next time it starts. */
    private fun stored() = SettingsRepository(store).settings.value

    @Test
    fun `settings are kept`() {
        val viewModel = SettingsViewModel(SettingsRepository(store))
        compose.setContent { PadNotesTheme { SettingsScreen(viewModel, onBack = {}) } }
        compose.onNodeWithText("Medium").assertIsSelected()
        compose.onNodeWithText("High").performClick().assertIsSelected()
        compose.onNodeWithText("Draw with one finger").performClick().assertIsOn()
        compose.onNodeWithText("Tap to undo and redo").performClick()
        compose.onNodeWithText("First pen button").performScrollTo().performClick()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(
            PadSettings(
                PenPressure.HIGH, fingerDraws = true, tapGestures = false,
                buttons = mapOf("primary" to ButtonAction.UNDO, "secondary" to ButtonAction.HOLD_LASSO),
            ),
            stored(),
        )
    }

    @Test
    fun `an unknown button can be found and set up`() {
        val viewModel = SettingsViewModel(SettingsRepository(store))
        compose.setContent { PadNotesTheme { SettingsScreen(viewModel, onBack = {}) } }
        compose.onNodeWithText("Find a pen button").performScrollTo().performClick()
        compose.runOnIdle { viewModel.found("key:93") }
        compose.onNodeWithText("Switch between eraser and pen").performClick()
        compose.onNodeWithText("Pen button “", substring = true).performScrollTo() // Robolectric has no key names.
        assertFalse(viewModel.finding.value)
        assertEquals(ButtonAction.SWITCH_ERASER, stored().buttons["key:93"])
        val file = File("build/screenshots/settings.png").apply { parentFile!!.mkdirs() }
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `damaged settings fall back to the defaults`() {
        store.edit().putString("pressure", "NONSENSE").putString("finger_draws", "x").putString("button.primary", "?").commit()
        assertEquals(PadSettings().copy(buttons = PadSettings().buttons + ("primary" to ButtonAction.NOTHING)), stored())
    }
}
