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
import com.padnotes.app.ui.home.HomeScreen
import com.padnotes.app.ui.theme.PadNotesTheme

class MainActivity : ComponentActivity() {
    private val diagnostics: DiagnosticsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PadNotesTheme { PadNotesApp(diagnostics) } }
    }

    // Observed here, before any view can consume them, so that no pen button goes unnoticed.
    // Events always continue to the normal handling.
    @SuppressLint("RestrictedApi") // Activity.dispatchKeyEvent is public; only AndroidX's override is marked.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        diagnostics.onKey(event.toReading())
        return super.dispatchKeyEvent(event)
    }

    /** Hover, button and other non-touch motion. Touch is observed by the test area itself. */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        diagnostics.onMotion(event.toReading())
        return super.dispatchGenericMotionEvent(event)
    }
}

@Composable
private fun PadNotesApp(diagnostics: DiagnosticsViewModel) {
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (showDiagnostics) {
            DiagnosticsScreen(diagnostics, onBack = { showDiagnostics = false })
        } else {
            HomeScreen(onOpenDiagnostics = { showDiagnostics = true })
        }
    }
}
