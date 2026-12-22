package com.padnotes.app.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.ui.common.MenuItem
import com.padnotes.app.ui.common.PageCard

/** All pages of the open notebook. */
@Composable
fun PagesScreen(viewModel: EditorViewModel, state: EditorState, onDone: () -> Unit) {
    val pages by remember { viewModel.observePages() }.collectAsStateWithLifecycle(emptyList())
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = state.index.coerceAtLeast(0))
    BackHandler(onBack = onDone)
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDone) { Text(stringResource(R.string.back)) }
            Text(
                stringResource(R.string.pages_of, state.title),
                Modifier.weight(1f).semantics { heading() },
                maxLines = 1,
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = { pages.lastOrNull()?.let { viewModel.addPage(it.id) } }) {
                Text(stringResource(R.string.add_page))
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(180.dp),
            Modifier.fillMaxSize(),
            grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 72.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(pages, key = { _, page -> page.id }, contentType = { _, _ -> "card" }) { i, page ->
                PageCard(
                    page.id,
                    page.updatedAt,
                    viewModel.thumbnails,
                    stringResource(R.string.page_number, i + 1),
                    subtitle = null,
                    menu = buildList {
                        if (i > 0) add(MenuItem(stringResource(R.string.move_earlier)) { viewModel.movePage(page.id, -1) })
                        if (i < pages.lastIndex) add(MenuItem(stringResource(R.string.move_later)) { viewModel.movePage(page.id, 1) })
                        add(MenuItem(stringResource(R.string.add_page_after)) { viewModel.addPage(page.id) })
                        add(MenuItem(stringResource(R.string.move_to_trash)) { viewModel.trashPage(page.id) })
                    },
                    modifier = Modifier.animateItem(),
                    selected = page.id == state.page?.id,
                    onClick = {
                        viewModel.turnTo(page.id)
                        onDone()
                    },
                )
            }
        }
    }
}
