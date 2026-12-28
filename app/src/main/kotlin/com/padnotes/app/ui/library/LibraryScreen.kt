package com.padnotes.app.ui.library

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.BuildConfig
import com.padnotes.app.R
import com.padnotes.app.data.NotebookSummary
import com.padnotes.app.paint.PaintingKind
import com.padnotes.app.ui.common.ChoiceDialog
import com.padnotes.app.ui.common.ConfirmDialog
import com.padnotes.app.ui.common.Menu
import com.padnotes.app.ui.common.MenuItem
import com.padnotes.app.ui.common.NameDialog
import com.padnotes.app.ui.common.PageCard
import com.padnotes.app.ui.common.ShowNotice
import com.padnotes.app.pdf.ExportTarget
import com.padnotes.app.pdf.PdfStore
import com.padnotes.app.ui.pdf.ExportDialog
import com.padnotes.app.ui.pdf.ExportHost
import com.padnotes.app.ui.pdf.ExportViewModel

/** A question that is open on top of the library. */
private sealed interface Ask {
    data object NewNotebook : Ask
    data object NewFolder : Ask
    data object EmptyTrash : Ask
    class Rename(val notebook: NotebookSummary) : Ask
    class Export(val notebook: NotebookSummary) : Ask
    class Move(val notebook: NotebookSummary) : Ask
    class EraseNotebook(val notebook: NotebookSummary) : Ask
    class ErasePage(val id: String) : Ask
    class RenameFolder(val id: String, val name: String) : Ask
    class DeleteFolder(val id: String, val name: String) : Ask
}

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    exports: ExportViewModel,
    onOpen: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPaintings: (PaintingKind) -> Unit,
) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val chosen by viewModel.section.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    var ask by remember { mutableStateOf<Ask?>(null) }

    val choosePdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importPdf(uri)
    }

    ShowNotice(notice, snackbars) { viewModel.notice.value = null }
    ExportHost(exports, snackbars)
    BackHandler(enabled = chosen != Section.All) { viewModel.section.value = Section.All }

    val library = content
    val folder = (chosen as? Section.Folder)?.let { s -> library?.folders?.find { it.id == s.id } }
    val section = if (chosen is Section.Folder && library != null && folder == null) Section.All else chosen
    val sections = buildList {
        add(Section.All to stringResource(R.string.all_notes))
        add(Section.Favorites to stringResource(R.string.favorites))
        library?.folders?.forEach { add(Section.Folder(it.id) to it.name) }
        add(Section.Trash to stringResource(R.string.trash))
    }
    val select = { it: Section -> viewModel.section.value = it }

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) Sidebar(sections, section, select, { ask = Ask.NewFolder }, onOpenDiagnostics, onOpenSettings, onOpenPaintings)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Header(
                        title = sections.firstOrNull { it.first == section }?.second.orEmpty(),
                        menu = folder?.let {
                            listOf(
                                MenuItem(stringResource(R.string.rename)) { ask = Ask.RenameFolder(it.id, it.name) },
                                MenuItem(stringResource(R.string.delete_folder)) { ask = Ask.DeleteFolder(it.id, it.name) },
                            )
                        },
                    ) {
                        if (section != Section.Trash) {
                            IconButton(onClick = onSearch) { Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search)) }
                            TextButton(onClick = { choosePdf.launch(arrayOf(PdfStore.TYPE)) }) { Text(stringResource(R.string.import_pdf)) }
                            Button(onClick = { ask = Ask.NewNotebook }) { Text(stringResource(R.string.new_notebook)) }
                        } else if (library?.trashIsEmpty == false) {
                            TextButton(onClick = { ask = Ask.EmptyTrash }) { Text(stringResource(R.string.empty_trash)) }
                        }
                    }
                    if (!wide) NarrowSections(sections, section, select, { ask = Ask.NewFolder }, onOpenSettings, onOpenPaintings)
                    if (library != null) Shelf(viewModel, library, section, onOpen) { ask = it }
                }
            }
        }
        SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
    }
    ask?.let { question -> library?.let { Question(question, it, viewModel, exports, onOpen) { ask = null } } }
}

@Composable
private fun Sidebar(
    sections: List<Pair<Section, String>>,
    selected: Section,
    onSelect: (Section) -> Unit,
    onNewFolder: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPaintings: (PaintingKind) -> Unit,
) = Column(Modifier.width(240.dp).padding(12.dp)) {
    Text(
        stringResource(R.string.app_name),
        Modifier.padding(16.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).selectableGroup()) {
        sections.forEach { (section, name) ->
            NavigationDrawerItem(
                label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                selected = section == selected,
                onClick = { onSelect(section) },
            )
        }
        TextButton(onClick = onNewFolder) { Text(stringResource(R.string.new_folder)) }
    }
    PaintingKind.entries.forEach { kind ->
        FilledTonalButton(onClick = { onOpenPaintings(kind) }, Modifier.fillMaxWidth()) { Text(paintLabel(kind)) }
    }
    TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.settings)) }
    TextButton(onClick = onOpenDiagnostics) { Text(stringResource(R.string.open_diagnostics)) }
    Text(
        stringResource(R.string.version, BuildConfig.VERSION_NAME),
        Modifier.padding(horizontal = 12.dp),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun paintLabel(kind: PaintingKind) = when (kind) {
    PaintingKind.STUDIO -> "🖌️ " + stringResource(R.string.art_studio)
    PaintingKind.PLAY -> "🦄 " + stringResource(R.string.play)
    PaintingKind.LEARN -> "✏️ " + stringResource(R.string.learn)
}

/** For a split screen, where a sidebar would leave too little room. */
@Composable
private fun NarrowSections(
    sections: List<Pair<Section, String>>,
    selected: Section,
    onSelect: (Section) -> Unit,
    onNewFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPaintings: (PaintingKind) -> Unit,
) = LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    items(sections) { (section, name) ->
        FilterChip(section == selected, onClick = { onSelect(section) }, label = { Text(name) })
    }
    item { TextButton(onClick = onNewFolder) { Text(stringResource(R.string.new_folder)) } }
    items(PaintingKind.entries) { kind -> TextButton(onClick = { onOpenPaintings(kind) }) { Text(paintLabel(kind)) } }
    item { TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.settings)) } }
}

@Composable
private fun Header(title: String, menu: List<MenuItem>?, action: @Composable () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                Modifier.weight(1f, fill = false).semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.headlineSmall,
            )
            if (menu != null) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.options_for, title))
                    }
                    Menu(menuOpen, menu) { menuOpen = false }
                }
            }
        }
        action()
    }
}

@Composable
private fun Shelf(viewModel: LibraryViewModel, library: Library, section: Section, onOpen: (String) -> Unit, onAsk: (Ask) -> Unit) {
    val notebooks = remember(library, section) { library.notebooksIn(section) }
    val inTrash = section == Section.Trash
    if (notebooks.isEmpty() && !(inTrash && library.trashedPages.isNotEmpty())) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                stringResource(
                    when (section) {
                        Section.Trash -> R.string.trash_is_empty
                        Section.Favorites -> R.string.no_favorites
                        else -> R.string.no_notebooks
                    },
                ),
            )
        }
        return
    }
    val restore = stringResource(R.string.restore)
    val erase = stringResource(R.string.delete_forever)
    LazyVerticalGrid(
        GridCells.Adaptive(180.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 72.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(notebooks, key = { it.id }, contentType = { "card" }) { notebook ->
            PageCard(
                notebook.coverPageId,
                notebook.coverUpdatedAt ?: 0,
                viewModel.thumbnails,
                notebook.title,
                subtitle = date(notebook.updatedAt) + " · " +
                    pluralStringResource(R.plurals.pages, notebook.pageCount, notebook.pageCount),
                menu = if (inTrash) {
                    listOf(
                        MenuItem(restore) { viewModel.restoreNotebook(notebook.id) },
                        MenuItem(erase) { onAsk(Ask.EraseNotebook(notebook)) },
                    )
                } else {
                    listOf(
                        MenuItem(stringResource(R.string.rename)) { onAsk(Ask.Rename(notebook)) },
                        MenuItem(stringResource(if (notebook.favorite) R.string.remove_favorite else R.string.add_favorite)) {
                            viewModel.setFavorite(notebook.id, !notebook.favorite)
                        },
                        MenuItem(stringResource(R.string.move_to_folder)) { onAsk(Ask.Move(notebook)) },
                        MenuItem(stringResource(R.string.export)) { onAsk(Ask.Export(notebook)) },
                        MenuItem(stringResource(R.string.move_to_trash)) { viewModel.trash(notebook.id) },
                    )
                },
                favorite = notebook.favorite,
                onClick = if (inTrash) null else ({ onOpen(notebook.id) }),
            )
        }
        if (inTrash) {
            items(library.trashedPages, key = { it.id }, contentType = { "card" }) { page ->
                PageCard(
                    page.id,
                    page.updatedAt,
                    viewModel.thumbnails,
                    stringResource(R.string.page_from, page.notebookTitle),
                    subtitle = date(page.deletedAt),
                    menu = listOf(
                        MenuItem(restore) { viewModel.restorePage(page.id) },
                        MenuItem(erase) { onAsk(Ask.ErasePage(page.id)) },
                    ),
                    onClick = null,
                )
            }
        }
    }
}

@Composable
private fun Question(ask: Ask, library: Library, viewModel: LibraryViewModel, exports: ExportViewModel, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    val rename = stringResource(R.string.rename)
    val create = stringResource(R.string.create)
    val erase = stringResource(R.string.delete_forever)
    when (ask) {
        Ask.NewNotebook -> NameDialog(
            stringResource(R.string.new_notebook), create, fallback = stringResource(R.string.untitled), paper = true,
            onDismiss = onDismiss,
        ) { title, template -> viewModel.create(title, template, onOpen) }
        Ask.NewFolder -> NameDialog(stringResource(R.string.new_folder), create, onDismiss = onDismiss) { name, _ ->
            viewModel.createFolder(name)
        }
        is Ask.Rename -> NameDialog(rename, rename, ask.notebook.title, onDismiss = onDismiss) { title, _ ->
            viewModel.rename(ask.notebook.id, title)
        }
        is Ask.RenameFolder -> NameDialog(rename, rename, ask.name, onDismiss = onDismiss) { name, _ ->
            viewModel.renameFolder(ask.id, name)
        }
        is Ask.Export -> ExportDialog(
            listOf(ExportTarget.Notebook(ask.notebook.id) to stringResource(R.string.export_notebook)), onDismiss, exports::start,
        )
        is Ask.Move -> ChoiceDialog(
            stringResource(R.string.move_to_folder),
            listOf(null to stringResource(R.string.no_folder)) + library.folders.map { it.id to it.name },
            ask.notebook.folderId,
            onDismiss,
        ) { viewModel.moveToFolder(ask.notebook.id, it) }
        is Ask.DeleteFolder -> ConfirmDialog(
            stringResource(R.string.delete_folder_title, ask.name),
            stringResource(R.string.delete_folder_text),
            stringResource(R.string.delete_folder),
            onDismiss,
        ) { viewModel.deleteFolder(ask.id) }
        is Ask.EraseNotebook -> ConfirmDialog(
            stringResource(R.string.erase_notebook_title, ask.notebook.title), stringResource(R.string.erase_text), erase, onDismiss,
        ) { viewModel.eraseNotebook(ask.notebook.id) }
        is Ask.ErasePage -> ConfirmDialog(
            stringResource(R.string.erase_page_title), stringResource(R.string.erase_text), erase, onDismiss,
        ) { viewModel.erasePage(ask.id) }
        Ask.EmptyTrash -> ConfirmDialog(
            stringResource(R.string.empty_trash_title), stringResource(R.string.erase_text), erase, onDismiss,
        ) { viewModel.emptyTrash(library) }
    }
}

/** "Today", "Yesterday", then dates. */
@Composable
private fun date(time: Long) = remember(time) {
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
}
