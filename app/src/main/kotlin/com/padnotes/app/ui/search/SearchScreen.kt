package com.padnotes.app.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.data.Thumbnails
import com.padnotes.app.recognition.FoundPage
import com.padnotes.app.recognition.IndexState
import com.padnotes.app.recognition.SearchResults
import com.padnotes.app.ui.common.Marks
import com.padnotes.app.ui.common.PageCard
import com.padnotes.app.ui.editor.Found

@Composable
fun SearchScreen(viewModel: SearchViewModel, thumbnails: Thumbnails, onOpen: (String, Found?) -> Unit, onBack: () -> Unit) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val field = remember { FocusRequester() }
    // Not when coming back from a page that was found.
    LaunchedEffect(Unit) { if (viewModel.query.value.isEmpty()) field.requestFocus() }

    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(
            Modifier.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            OutlinedTextField(
                query,
                onValueChange = { viewModel.query.value = it },
                Modifier.weight(1f).widthIn(max = 640.dp).focusRequester(field),
                label = { Text(stringResource(R.string.search)) },
                placeholder = {
                    Text(stringResource(if (reading == IndexState.Off) R.string.search_hint_titles else R.string.search_hint))
                },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                trailingIcon = {
                    if (query.isNotEmpty()) TextButton(onClick = {
                        viewModel.query.value = ""
                        field.requestFocus()
                    }) { Text(stringResource(R.string.clear_search)) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            )
        }
        val left = (reading as? IndexState.Reading)?.pagesLeft ?: 0
        if (results != null && left > 0) {
            Text(
                pluralStringResource(R.plurals.handwriting_reading, left, left),
                Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Results(viewModel, results, reading, thumbnails) { notebook, found ->
            keyboard?.hide()
            onOpen(notebook, found)
        }
    }
}

@Composable
private fun Results(
    viewModel: SearchViewModel,
    results: SearchResults?,
    reading: IndexState,
    thumbnails: Thumbnails,
    onOpen: (String, Found?) -> Unit,
) = LazyVerticalGrid(
    GridCells.Adaptive(180.dp),
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    if (results != null) {
        if (results.notebooks.isEmpty() && results.pages.isEmpty()) {
            wide { Text(stringResource(R.string.search_nothing), Modifier.padding(12.dp)) }
        }
        if (results.notebooks.isNotEmpty()) wide { Heading(stringResource(R.string.notebooks)) }
        items(results.notebooks, key = { "n" + it.id }, contentType = { "card" }) { notebook ->
            PageCard(
                notebook.coverPageId,
                notebook.coverUpdatedAt ?: 0,
                thumbnails,
                notebook.title,
                subtitle = pluralStringResource(R.plurals.pages, notebook.pageCount, notebook.pageCount),
                menu = emptyList(),
                favorite = notebook.favorite,
                onClick = { onOpen(notebook.id, null) },
            )
        }
        if (results.pages.isNotEmpty()) wide { Heading(stringResource(R.string.pages)) }
        items(results.pages, key = { "p" + it.pageId }, contentType = { "card" }) { FoundPageCard(it, thumbnails, onOpen) }
    }
    // Always offered while it is off, and explained as long as there is nothing else to see.
    if (reading == IndexState.Off || reading == IndexState.Failed || results == null) {
        wide { HandwritingPart(viewModel, Modifier.widthIn(max = 640.dp).padding(horizontal = 12.dp)) }
    }
}

@Composable
private fun FoundPageCard(page: FoundPage, thumbnails: Thumbnails, onOpen: (String, Found?) -> Unit) = PageCard(
    page.pageId,
    page.updatedAt,
    thumbnails,
    stringResource(R.string.found_on, page.notebookTitle, page.number),
    subtitle = page.lines.first().text,
    menu = emptyList(),
    marks = Marks(page.width, page.areas),
    onClick = { onOpen(page.notebookId, Found(page.pageId, page.areas)) },
)

private fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Heading(text: String) = Text(
    text,
    Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)
