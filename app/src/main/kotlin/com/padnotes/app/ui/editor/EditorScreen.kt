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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.data.SaveState
import com.padnotes.app.ink.InkSurfaceView
import com.padnotes.app.ui.common.ConfirmDialog
import com.padnotes.app.ui.common.Menu
import com.padnotes.app.ui.common.MenuItem
import com.padnotes.app.ui.common.PaperDialog
import com.padnotes.app.ui.common.ShowNotice
import com.padnotes.app.pdf.ExportTarget
import com.padnotes.app.ui.pdf.ExportDialog
import com.padnotes.app.ui.pdf.ExportHost
import com.padnotes.app.ui.pdf.ExportViewModel

private val SIDE_INSET = 88.dp

@Composable
fun EditorScreen(viewModel: EditorViewModel, exports: ExportViewModel, notebookId: String, onBack: () -> Unit, onSettings: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    var surface by remember { mutableStateOf<InkSurfaceView?>(null) }
    var zoom by remember { mutableIntStateOf(100) }
    var overview by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var choosePaper by rememberSaveable { mutableStateOf(false) }
    var chooseExport by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(notebookId) {
        viewModel.open(notebookId)
        onDispose { viewModel.close() }
    }
    // The last stroke may still be on its way from the pen layer to the page.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { surface?.finishWriting() }
    val leave = {
        surface?.finishWriting()
        onBack()
    }

    ShowNotice(notice, snackbars) { viewModel.notice.value = null }
    ExportHost(exports, snackbars)
    BackHandler(onBack = leave)
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (overview) {
            PagesScreen(viewModel, state) { overview = false }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(
                    viewModel,
                    state,
                    saveState,
                    zoom,
                    onBack = leave,
                    onFit = { surface?.fitPage() },
                    onOverview = {
                        surface?.finishWriting()
                        surface = null
                        overview = true
                    },
                    onPaper = { choosePaper = true },
                    onExport = {
                        surface?.finishWriting()
                        chooseExport = true
                    },
                    onClear = { confirmClear = true },
                    onSettings = {
                        surface?.finishWriting()
                        onSettings()
                    },
                )
                state.page?.let { page ->
                    WritingArea(viewModel, page, surface, { surface = it }, { zoom = it })
                }
            }
        }
        SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
    }

    if (choosePaper) PaperDialog(state.template, { choosePaper = false }, viewModel::setTemplate)
    state.page?.takeIf { chooseExport }?.let { page ->
        ExportDialog(
            listOf(
                ExportTarget.Notebook(notebookId) to stringResource(R.string.export_notebook),
                ExportTarget.Page(notebookId, page.id) to stringResource(R.string.export_page),
                ExportTarget.Picture(notebookId, page.id) to stringResource(R.string.export_picture),
            ),
            onDismiss = { chooseExport = false },
            onExport = exports::start,
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            stringResource(R.string.clear_page_title),
            stringResource(R.string.clear_page_text),
            stringResource(R.string.clear_page_confirm),
            onDismiss = { confirmClear = false },
        ) { viewModel.clear() }
    }
}

@Composable
private fun WritingArea(
    viewModel: EditorViewModel,
    page: OpenPage,
    surface: InkSurfaceView?,
    onSurface: (InkSurfaceView) -> Unit,
    onZoom: (Int) -> Unit,
) {
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    val selection by page.editor.selection.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val inset = with(LocalDensity.current) { SIDE_INSET.toPx() }
    val pageDescription = stringResource(R.string.page_description)
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AndroidView(
            factory = { context ->
                InkSurfaceView(
                    context,
                    page.editor,
                    viewModel.position,
                    inset,
                    tools = { viewModel.tools.value },
                    settings = { viewModel.settings.value },
                    onZoom,
                ).also(onSurface)
            },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = pageDescription },
            update = {
                it.show(page.editor)
            },
        )
        LaunchedEffect(selection) { surface?.redrawSelection() }
        val found by viewModel.found.collectAsStateWithLifecycle()
        LaunchedEffect(surface, page, found) {
            if (surface == null || found == null) return@LaunchedEffect
            if (found?.pageId == page.id) surface.showFound(found?.areas.orEmpty())
            viewModel.found.value = null
        }
        ToolBar(
            tools,
            viewModel::changeTools,
            // At the top, so that the tools stay in place when the number of options below them changes.
            Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 24.dp, bottom = 8.dp)
                .onGloballyPositioned {
                    val b = it.boundsInParent()
                    surface?.setToolbarArea(RectF(b.left, b.top, b.right, b.bottom))
                },
            onPaste = if (clipboard.isEmpty()) null else viewModel::paste,
        )
        if (selection.isNotEmpty()) {
            SelectionBar(
                selection,
                onColor = { tool, color -> viewModel.recolorSelection(tool, color) },
                onCopy = viewModel::copySelection,
                onCut = viewModel::cutSelection,
                onDelete = { viewModel.deleteSelection() },
                Modifier.align(Alignment.BottomCenter).padding(12.dp),
            )
        }
    }
}

@Composable
private fun TopBar(
    viewModel: EditorViewModel,
    state: EditorState,
    saveState: SaveState,
    zoom: Int,
    onBack: () -> Unit,
    onFit: () -> Unit,
    onOverview: () -> Unit,
    onPaper: () -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit,
    onSettings: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val fitDescription = stringResource(R.string.zoom_description, zoom)
    val ready = state.page != null
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        Column(Modifier.weight(1f)) {
            Text(
                state.title,
                Modifier.semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            Status(state, saveState)
        }
        BarButton(R.drawable.ic_undo, R.string.undo, state.canUndo) { viewModel.undo() }
        BarButton(R.drawable.ic_redo, R.string.redo, state.canRedo) { viewModel.redo() }
        BarButton(R.drawable.ic_previous, R.string.previous_page, state.index > 0) { viewModel.turnBy(-1) }
        if (ready) Text(stringResource(R.string.page_of, state.index + 1, state.pageIds.size))
        BarButton(R.drawable.ic_next, R.string.next_page, state.index < state.pageIds.lastIndex) { viewModel.turnBy(1) }
        BarButton(R.drawable.ic_add, R.string.add_page, ready) { viewModel.addPage() }
        TextButton(onClick = onFit, Modifier.semantics { contentDescription = fitDescription }) {
            Text(stringResource(R.string.zoom_percent, zoom))
        }
        TextButton(onClick = onOverview, enabled = ready) { Text(stringResource(R.string.pages)) }
        Box {
            BarButton(R.drawable.ic_more, R.string.more, ready) { menuOpen = true }
            Menu(
                menuOpen,
                buildList {
                    add(MenuItem(stringResource(R.string.export), onExport))
                    if (state.page?.fromPdf == false) add(MenuItem(stringResource(R.string.paper), onPaper))
                    add(MenuItem(stringResource(R.string.clear_page), onClear))
                    add(MenuItem(stringResource(R.string.trash_page)) { state.page?.let { viewModel.trashPage(it.id) } })
                    add(MenuItem(stringResource(R.string.settings), onSettings))
                },
            ) { menuOpen = false }
        }
    }
}

@Composable
private fun BarButton(icon: Int, label: Int, enabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick = onClick, enabled = enabled) { Icon(painterResource(icon), stringResource(label)) }

@Composable
private fun Status(state: EditorState, saveState: SaveState) {
    val unreadable = state.page?.unreadable ?: 0
    val problem = state.couldNotOpen || saveState == SaveState.FAILED || unreadable > 0
    Text(
        when {
            state.couldNotOpen -> stringResource(R.string.could_not_open)
            saveState == SaveState.FAILED -> stringResource(R.string.save_failed)
            unreadable > 0 -> pluralStringResource(R.plurals.unreadable, unreadable, unreadable)
            state.page == null -> stringResource(R.string.opening)
            saveState == SaveState.SAVING -> stringResource(R.string.saving)
            else -> stringResource(R.string.saved)
        },
        style = MaterialTheme.typography.bodySmall,
        color = if (problem) MaterialTheme.colorScheme.error else Color.Unspecified,
    )
}
