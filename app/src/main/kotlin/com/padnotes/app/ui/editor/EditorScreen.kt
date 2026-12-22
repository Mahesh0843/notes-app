package com.padnotes.app.ui.editor

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.data.SaveState
import com.padnotes.app.ink.InkSurfaceView

private val SIDE_INSET = 88.dp

@Composable
fun EditorScreen(viewModel: EditorViewModel, onBack: () -> Unit) {
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()
    var surface by remember { mutableStateOf<InkSurfaceView?>(null) }
    var zoom by remember { mutableIntStateOf(100) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val inset = with(LocalDensity.current) { SIDE_INSET.toPx() }
    val pageDescription = stringResource(R.string.page_description)

    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(
            zoom,
            state,
            saveState,
            onBack,
            onUndo = viewModel.editor::undo,
            onRedo = viewModel.editor::redo,
            onFit = { surface?.fitPage() },
            onClear = { confirmClear = true },
        )
        if (!state.loaded) return@Column
        Box(Modifier.fillMaxSize().clipToBounds()) {
            AndroidView(
                factory = { context ->
                    InkSurfaceView(context, viewModel.editor, viewModel.position, inset) { zoom = it }
                        .also { surface = it }
                },
                modifier = Modifier.fillMaxSize().semantics { contentDescription = pageDescription },
                update = { it.tools = tools },
            )
            ToolBar(
                tools,
                viewModel::changeTools,
                // At the top, so that the tools stay in place when the number of options below them changes.
                Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 24.dp, bottom = 8.dp)
                    .onGloballyPositioned {
                        val b = it.boundsInParent()
                        surface?.setToolbarArea(RectF(b.left, b.top, b.right, b.bottom))
                    },
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_page_title)) },
            text = { Text(stringResource(R.string.clear_page_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.editor.clear()
                        confirmClear = false
                    },
                ) { Text(stringResource(R.string.clear_page_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun TopBar(
    zoom: Int,
    state: EditorState,
    saveState: SaveState,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFit: () -> Unit,
    onClear: () -> Unit,
) {
    val fitDescription = stringResource(R.string.zoom_description, zoom)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.test_page),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Status(state, saveState)
        }
        IconButton(onClick = onUndo, enabled = state.canUndo) {
            Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo))
        }
        IconButton(onClick = onRedo, enabled = state.canRedo) {
            Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.redo))
        }
        TextButton(onClick = onFit, Modifier.semantics { contentDescription = fitDescription }) {
            Text(stringResource(R.string.zoom_percent, zoom))
        }
        TextButton(onClick = onClear) { Text(stringResource(R.string.clear_page)) }
    }
}

@Composable
private fun Status(state: EditorState, saveState: SaveState) {
    val problem = state.couldNotOpen || saveState == SaveState.FAILED || state.unreadable > 0
    Text(
        when {
            state.couldNotOpen -> stringResource(R.string.could_not_open)
            saveState == SaveState.FAILED -> stringResource(R.string.save_failed)
            state.unreadable > 0 -> pluralStringResource(R.plurals.unreadable, state.unreadable, state.unreadable)
            !state.loaded -> stringResource(R.string.opening)
            saveState == SaveState.SAVING -> stringResource(R.string.saving)
            else -> stringResource(R.string.saved)
        },
        style = MaterialTheme.typography.bodySmall,
        color = if (problem) MaterialTheme.colorScheme.error else Color.Unspecified,
    )
}
