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
import com.padnotes.app.ui.diagnostics.DiagnosticsScreen
import com.padnotes.app.ui.diagnostics.DiagnosticsViewModel
import com.padnotes.app.ui.editor.EditorScreen
import com.padnotes.app.ui.editor.EditorViewModel
import com.padnotes.app.ui.library.LibraryScreen
import com.padnotes.app.ui.library.LibraryViewModel
import com.padnotes.app.ui.theme.PadNotesTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val library: LibraryViewModel by viewModels()
    private val editor: EditorViewModel by viewModels()
    private val diagnostics: DiagnosticsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PadNotesTheme { PadNotesApp(library, editor, diagnostics) } }
    }

    override fun onStop() {
        super.onStop()
        editor.flush()
    }

    // Observed here, before any view can consume them, so that no pen button goes unnoticed.
    // Events always continue to the normal handling.
    @SuppressLint("RestrictedApi") // Activity.dispatchKeyEvent is public; only AndroidX's override is marked.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (diagnostics.recording) diagnostics.onKey(event.toReading())
        return super.dispatchKeyEvent(event)
    }

    /** Hover, button and other non-touch motion. Touch is observed by the test area itself. */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (diagnostics.recording) diagnostics.onMotion(event.toReading())
        return super.dispatchGenericMotionEvent(event)
    }
}

private enum class Screen { LIBRARY, EDITOR, DIAGNOSTICS }

@Composable
private fun PadNotesApp(library: LibraryViewModel, editor: EditorViewModel, diagnostics: DiagnosticsViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.LIBRARY) }
    var notebook by rememberSaveable { mutableStateOf("") }
    val goHome = { screen = Screen.LIBRARY }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (screen) {
            Screen.LIBRARY -> LibraryScreen(
                library,
                onOpen = {
                    notebook = it
                    screen = Screen.EDITOR
                },
                onOpenDiagnostics = { screen = Screen.DIAGNOSTICS },
            )
            Screen.EDITOR -> EditorScreen(editor, notebook, onBack = goHome)
            Screen.DIAGNOSTICS -> DiagnosticsScreen(diagnostics, onBack = goHome)
        }
    }
}
