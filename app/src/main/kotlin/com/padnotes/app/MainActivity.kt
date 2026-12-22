package com.padnotes.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.padnotes.app.diagnostics.toReading
import com.padnotes.app.editor.PenButtons
import com.padnotes.app.ui.diagnostics.DiagnosticsScreen
import com.padnotes.app.ui.diagnostics.DiagnosticsViewModel
import com.padnotes.app.ui.editor.EditorScreen
import com.padnotes.app.ui.editor.EditorViewModel
import com.padnotes.app.ui.library.LibraryScreen
import com.padnotes.app.ui.library.LibraryViewModel
import com.padnotes.app.ui.settings.SettingsScreen
import com.padnotes.app.ui.settings.SettingsViewModel
import com.padnotes.app.paint.PaintingKind
import com.padnotes.app.ui.paint.PaintViewModel
import com.padnotes.app.ui.paint.PaintingsScreen
import com.padnotes.app.ui.paint.PlayScreen
import com.padnotes.app.ui.paint.StudioScreen
import com.padnotes.app.ui.theme.PadNotesTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val library: LibraryViewModel by viewModels()
    private val editor: EditorViewModel by viewModels()
    private val diagnostics: DiagnosticsViewModel by viewModels()
    private val settings: SettingsViewModel by viewModels()
    private val paint: PaintViewModel by viewModels()

    private val penButtons = PenButtons { button, down ->
        if (settings.finding.value) {
            if (down) settings.found(button)
        } else if (editor.isOpen) {
            editor.onPenButton(button, down)
        } else if (paint.isOpen) {
            paint.onPenButton(button, down)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PadNotesTheme { PadNotesApp(library, editor, diagnostics, settings, paint) } }
    }

    override fun onStop() {
        super.onStop()
        editor.flush()
        paint.flush()
    }

    /** From here on the app may miss the release of a button. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) penButtons.releaseAll()
    }

    // Input is observed here, before any view can consume it, so that no pen button goes unnoticed.

    @SuppressLint("RestrictedApi") // Activity.dispatchKeyEvent is public; only AndroidX's override is marked.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (diagnostics.recording) diagnostics.onKey(event.toReading())
        if (event.keyCode !in SYSTEM_KEYS) {
            val button = PenButtons.nameOfKey(event.keyCode, event.scanCode)
            val used = settings.finding.value || (editor.isOpen && editor.uses(button)) || (paint.isOpen && paint.uses(button))
            penButtons.key(event.keyCode, event.scanCode, down = event.action == KeyEvent.ACTION_DOWN)
            if (used) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        observeButtons(event)
        return super.dispatchTouchEvent(event)
    }

    /** Hover, button and other non-touch motion. For diagnostics, touch is observed by the test area itself. */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (diagnostics.recording) diagnostics.onMotion(event.toReading())
        observeButtons(event)
        return super.dispatchGenericMotionEvent(event)
    }

    private fun observeButtons(event: MotionEvent) {
        val fromPen = (0 until event.pointerCount).any {
            event.getToolType(it) == MotionEvent.TOOL_TYPE_STYLUS || event.getToolType(it) == MotionEvent.TOOL_TYPE_ERASER
        }
        if (fromPen) penButtons.motion(event.buttonState)
    }

    private companion object {
        val SYSTEM_KEYS = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        )
    }
}

private enum class Screen { LIBRARY, EDITOR, DIAGNOSTICS, SETTINGS, PAINTINGS, PAINTING }

@Composable
private fun PadNotesApp(
    library: LibraryViewModel,
    editor: EditorViewModel,
    diagnostics: DiagnosticsViewModel,
    settings: SettingsViewModel,
    paint: PaintViewModel,
) {
    var screen by rememberSaveable { mutableStateOf(Screen.LIBRARY) }
    var beforeSettings by rememberSaveable { mutableStateOf(Screen.LIBRARY) }
    var notebook by rememberSaveable { mutableStateOf("") }
    var painting by rememberSaveable { mutableStateOf("") }
    var paintingKind by rememberSaveable { mutableStateOf(PaintingKind.STUDIO) }
    val goHome = { screen = Screen.LIBRARY }
    val openSettings = {
        beforeSettings = screen
        screen = Screen.SETTINGS
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (screen) {
            Screen.LIBRARY -> LibraryScreen(
                library,
                onOpen = {
                    notebook = it
                    screen = Screen.EDITOR
                },
                onOpenDiagnostics = { screen = Screen.DIAGNOSTICS },
                onOpenSettings = openSettings,
                onOpenPaintings = {
                    paintingKind = it
                    screen = Screen.PAINTINGS
                },
            )
            Screen.EDITOR -> EditorScreen(editor, notebook, onBack = goHome, onSettings = openSettings)
            Screen.DIAGNOSTICS -> DiagnosticsScreen(diagnostics, onBack = goHome)
            Screen.PAINTINGS -> PaintingsScreen(
                paint,
                paintingKind,
                onOpen = {
                    painting = it
                    screen = Screen.PAINTING
                },
                onBack = goHome,
            )
            Screen.PAINTING -> when (paintingKind) {
                PaintingKind.STUDIO -> StudioScreen(paint, painting, onBack = { screen = Screen.PAINTINGS })
                PaintingKind.PLAY -> PlayScreen(paint, painting, onBack = { screen = Screen.PAINTINGS })
            }
            Screen.SETTINGS -> SettingsScreen(settings, onBack = { screen = beforeSettings })
        }
    }
}
