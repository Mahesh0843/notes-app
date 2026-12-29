package com.padnotes.app.ui.paint

import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.graphics.scale
import com.padnotes.app.R
import com.padnotes.app.paint.ColoringPage
import com.padnotes.app.paint.DrawingLesson
import com.padnotes.app.paint.PAINTING_HEIGHT
import com.padnotes.app.paint.PAINTING_WIDTH
import com.padnotes.app.paint.PaintingInfo
import com.padnotes.app.paint.PaintingKind
import com.padnotes.app.paint.Picture
import com.padnotes.app.paint.Tiles
import com.padnotes.app.paint.Layer
import com.padnotes.app.ui.common.ConfirmDialog
import com.padnotes.app.ui.common.Menu
import com.padnotes.app.ui.common.MenuItem
import com.padnotes.app.ui.common.NameDialog
import com.padnotes.app.ui.common.ShowNotice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val PAINTING_SHAPE = PAINTING_WIDTH / PAINTING_HEIGHT.toFloat()

/** All paintings of one kind. */
@Composable
fun PaintingsScreen(viewModel: PaintViewModel, kind: PaintingKind, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val all by viewModel.paintings.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<PaintingInfo?>(null) }
    var deleting by remember { mutableStateOf<PaintingInfo?>(null) }
    val untitled = stringResource(R.string.untitled_painting)
    val create = { start: PaintStart, name: String -> viewModel.create(name, kind, start, onOpen) }

    ShowNotice(notice, snackbars) { viewModel.notice.value = null }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(
                        stringResource(kind.label()) + if (kind == PaintingKind.PLAY) " 🎨" else "",
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        stringResource(
                            when (kind) {
                                PaintingKind.STUDIO -> R.string.studio_text
                                PaintingKind.PLAY -> R.string.play_text
                                PaintingKind.LEARN -> R.string.learn_text
                            },
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Button(onClick = { if (kind == PaintingKind.STUDIO) create(PaintStart.Blank(), untitled) else choosing = true }) {
                    Text(stringResource(if (kind == PaintingKind.LEARN) R.string.new_drawing else R.string.new_painting))
                }
            }
            val paintings = all?.filter { it.kind == kind }
            if (paintings?.isEmpty() == true) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (kind == PaintingKind.LEARN) R.string.no_drawings else R.string.no_paintings))
                }
            }
            LazyVerticalGrid(
                GridCells.Adaptive(260.dp),
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 72.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(paintings.orEmpty(), key = { it.id }) { painting ->
                    val copyName = stringResource(R.string.copy_of, painting.name)
                    PaintingCard(
                        viewModel,
                        painting,
                        listOf(
                            MenuItem(stringResource(R.string.rename)) { renaming = painting },
                            MenuItem(stringResource(R.string.duplicate)) { viewModel.duplicate(painting.id, copyName) },
                            otherPlace(painting).let { (place, label) ->
                                MenuItem(stringResource(label)) { viewModel.setKind(painting.id, place) }
                            },
                            MenuItem(stringResource(R.string.delete_forever)) { deleting = painting },
                        ),
                    ) { onOpen(painting.id) }
                }
            }
        }
        SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
    }

    if (choosing) {
        val start: (PaintStart, String?) -> Unit = { start, name -> create(start, name ?: untitled) }
        if (kind == PaintingKind.LEARN) LearnDialog({ choosing = false }, start) else StartDialog({ choosing = false }, start)
    }
    renaming?.let { painting ->
        val rename = stringResource(R.string.rename)
        NameDialog(rename, rename, painting.name, onDismiss = { renaming = null }) { name, _ -> viewModel.rename(painting.id, name) }
    }
    deleting?.let { painting ->
        ConfirmDialog(
            stringResource(R.string.erase_painting_title, painting.name),
            stringResource(R.string.erase_text),
            stringResource(R.string.delete_forever),
            onDismiss = { deleting = null },
        ) { viewModel.delete(painting.id) }
    }
}

/** Where else a painting can go. What was drawn while learning can return there, as only that shows its lines. */
private fun otherPlace(painting: PaintingInfo) = when {
    painting.kind != PaintingKind.STUDIO -> PaintingKind.STUDIO to R.string.open_in_studio
    painting.tracing != null -> PaintingKind.LEARN to R.string.open_in_learn
    else -> PaintingKind.PLAY to R.string.open_in_play
}

@Composable
private fun PaintingCard(viewModel: PaintViewModel, painting: PaintingInfo, menu: List<MenuItem>, onClick: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val picture by produceState<ImageBitmap?>(null, painting.id, painting.updatedAt) {
        withContext(Dispatchers.IO) { BitmapFactory.decodeFile(viewModel.previewOf(painting.id).path)?.forCompose() }?.let { value = it }
    }
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).combinedClickable(onLongClick = { menuOpen = true }, onClick = onClick).padding(8.dp),
    ) {
        PictureFrame { picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                painting.name,
                Modifier.weight(1f).padding(start = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.options_for, painting.name))
                }
                Menu(menuOpen, menu) { menuOpen = false }
            }
        }
    }
}

@Composable
private fun PictureFrame(color: Color = Color.White, content: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth().aspectRatio(PAINTING_SHAPE),
    shape = RoundedCornerShape(10.dp),
    color = color,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    content = content,
)

/** An empty page, something to colour in, or a photo that becomes something to colour in. */
@Composable
private fun StartDialog(onDismiss: () -> Unit, onStart: (PaintStart, name: String?) -> Unit) {
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            onDismiss()
            onStart(PaintStart.Photo(uri), null)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.play_what)) },
        text = {
            LazyVerticalGrid(
                GridCells.Adaptive(130.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                fun start(start: PaintStart, name: String?) {
                    onDismiss()
                    onStart(start, name)
                }
                item { StartCard(stringResource(R.string.start_blank), onClick = { start(PaintStart.Blank(), null) }) { Emoji("✏️") } }
                item {
                    StartCard(stringResource(R.string.start_night), Color(NIGHT), { start(PaintStart.Blank(NIGHT), null) }) { Emoji("🌙") }
                }
                item {
                    StartCard(
                        stringResource(R.string.start_photo),
                        onClick = { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    ) { Emoji("📷") }
                }
                for ((title, pages) in listOf(R.string.heroes to true, R.string.more_pictures to false)) {
                    heading(title)
                    items(ColoringPage.entries.filter { it.isCharacter == pages }) { page ->
                        val name = stringResource(page.label())
                        StartCard(name, onClick = { start(PaintStart.Page(page), name) }) {
                            val sample by produceState<ImageBitmap?>(null) {
                                value = withContext(Dispatchers.Default) {
                                    Picture(AndroidColor.WHITE, listOf(Layer(1, tiles = Tiles.of(page.toBitmap(1)))), 1).toBitmap(360).forCompose()
                                }
                            }
                            sample?.let { Image(it, null, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A photo whose outline is drawn over, or a lesson. */
@Composable
private fun LearnDialog(onDismiss: () -> Unit, onStart: (PaintStart, name: String?) -> Unit) {
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            onDismiss()
            onStart(PaintStart.Trace(uri), null)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learn_what)) },
        text = {
            LazyVerticalGrid(
                GridCells.Adaptive(130.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    StartCard(
                        stringResource(R.string.start_trace),
                        onClick = { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    ) { Emoji("📷") }
                }
                for ((title, characters) in listOf(R.string.heroes to true, R.string.first_steps to false)) {
                    heading(title)
                    items(DrawingLesson.entries.filter { it.isCharacter == characters }) { lesson ->
                        val name = stringResource(lesson.label())
                        StartCard(
                            name,
                            onClick = {
                                onDismiss()
                                onStart(PaintStart.Lesson(lesson), name)
                            },
                        ) {
                            val sample by produceState<ImageBitmap?>(null) {
                                value = withContext(Dispatchers.Default) { lesson.toBitmap().scale(360, 240).forCompose() }
                            }
                            sample?.let { Image(it, null, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun LazyGridScope.heading(title: Int) = item(span = { GridItemSpan(maxLineSpan) }) {
    Text(stringResource(title), Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun StartCard(name: String, color: Color = Color.White, onClick: () -> Unit, content: @Composable () -> Unit) =
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)) {
        PictureFrame(color, content)
        Text(name, Modifier.fillMaxWidth().padding(4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }

@Composable
private fun Emoji(text: String) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, fontSize = 34.sp) }

internal const val NIGHT = 0xFF15151F.toInt()
