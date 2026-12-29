package com.padnotes.app.ui.paint

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.paint.BrushGroup
import com.padnotes.app.paint.Effect
import com.padnotes.app.paint.FillPattern
import com.padnotes.app.paint.Guide
import com.padnotes.app.paint.Layer
import com.padnotes.app.paint.LayerBlend
import com.padnotes.app.paint.LayerKind
import com.padnotes.app.paint.PaintBrush
import com.padnotes.app.paint.PaintSession
import com.padnotes.app.paint.PaintSurfaceView
import com.padnotes.app.paint.PaintTool
import com.padnotes.app.paint.PaintTools
import com.padnotes.app.paint.Picture
import com.padnotes.app.paint.Symmetry
import com.padnotes.app.paint.Tiles
import com.padnotes.app.ui.common.Menu
import com.padnotes.app.ui.common.MenuItem
import kotlin.math.ln
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class OpenPanel { NONE, BRUSHES, COLOR, LAYERS }

@Composable
fun StudioScreen(viewModel: PaintViewModel, id: String, onBack: () -> Unit) = PaintFrame(viewModel, id, onBack) { painting, leave ->
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    var panel by rememberSaveable { mutableStateOf(OpenPanel.NONE) }
    var view by remember { mutableStateOf<PaintSurfaceView?>(null) }
    val toggle = { wanted: OpenPanel -> panel = if (panel == wanted) OpenPanel.NONE else wanted }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(viewModel, painting, tools, leave, onFit = { view?.fit() }, panel == OpenPanel.LAYERS) { toggle(OpenPanel.LAYERS) }
        Row(Modifier.weight(1f)) {
            ToolColumn(tools, viewModel::changeTools, onBrushes = { toggle(OpenPanel.BRUSHES) }, onColor = { toggle(OpenPanel.COLOR) })
            Box(Modifier.weight(1f)) {
                PaintCanvas(
                    viewModel,
                    painting,
                    playful = false,
                    Modifier.fillMaxSize(),
                    onView = { view = it },
                    // These lie over the painting, and are not needed any more.
                    onPaint = { if (panel == OpenPanel.BRUSHES || panel == OpenPanel.COLOR) panel = OpenPanel.NONE },
                )
                if (tools.tool == PaintTool.MOVE) {
                    Panel(Modifier.align(Alignment.BottomCenter).padding(8.dp)) {
                        Text(stringResource(R.string.move_hint), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
                when (panel) {
                    OpenPanel.NONE -> Unit
                    OpenPanel.BRUSHES -> Panel(Modifier.padding(6.dp).width(300.dp)) { Brushes(tools, viewModel::changeTools) }
                    OpenPanel.COLOR -> Panel(Modifier.padding(6.dp).width(300.dp)) {
                        val recent by viewModel.recentColors.collectAsStateWithLifecycle()
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                            ColorPicker(tools.color, recent, viewModel::setColor)
                        }
                    }
                    OpenPanel.LAYERS -> Panel(Modifier.align(Alignment.TopEnd).padding(6.dp).width(300.dp)) {
                        Layers(painting.session, viewModel::mergeDown)
                    }
                }
            }
        }
        Sliders(tools, viewModel::changeTools)
    }
}

@Composable
private fun TopBar(
    viewModel: PaintViewModel,
    painting: OpenPainting,
    tools: PaintTools,
    onBack: () -> Unit,
    onFit: () -> Unit,
    layersShown: Boolean,
    onLayers: () -> Unit,
) {
    val state by painting.session.state.collectAsStateWithLifecycle()
    val all by viewModel.paintings.collectAsStateWithLifecycle()
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()
    val name = all?.find { it.id == painting.id }?.name.orEmpty()
    var menu by remember { mutableStateOf(false) }
    var outlines by remember { mutableStateOf(false) }
    var effects by remember { mutableStateOf(false) }
    var papers by remember { mutableStateOf(false) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) viewModel.importPhoto(it) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        Column(Modifier.weight(1f)) {
            Text(name, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            SaveState(viewModel, painting.id)
        }
        IconButton(onClick = { painting.session.undo() }, enabled = state.canUndo) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo)) }
        IconButton(onClick = { painting.session.redo() }, enabled = state.canRedo) { Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.redo)) }
        Options(R.drawable.ic_symmetry, R.string.symmetry, Symmetry.entries, tools.symmetry, Symmetry.NONE, { it.label() }) {
            viewModel.changeTools { copy(symmetry = it) }
        }
        Options(R.drawable.ic_shapes, R.string.shape, Guide.entries, tools.guide, Guide.FREE, { it.label() }) {
            viewModel.changeTools { copy(guide = it) }
        }
        IconButton(onClick = onLayers) {
            Icon(
                painterResource(R.drawable.ic_layers),
                stringResource(R.string.layers),
                tint = if (layersShown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
            Menu(
                menu,
                buildList {
                    add(MenuItem(stringResource(R.string.effects)) { effects = true })
                    add(MenuItem(stringResource(R.string.crazy_outline)) { outlines = true })
                    if (state.picture.canAddLayer) {
                        add(
                            MenuItem(stringResource(R.string.import_photo)) {
                                photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        )
                    }
                    add(MenuItem(stringResource(R.string.paper_color)) { papers = true })
                    add(MenuItem(stringResource(R.string.zoom_fit), onFit))
                    if (!exporting) {
                        add(MenuItem(stringResource(R.string.save_picture)) { viewModel.savePicture(name) })
                        add(MenuItem(stringResource(R.string.share_picture)) { viewModel.sharePicture(name) })
                        add(MenuItem(stringResource(R.string.save_timelapse)) { viewModel.saveTimelapse(name) })
                    }
                },
            ) { menu = false }
        }
    }
    if (outlines) OutlineDialog({ outlines = false }, viewModel::outline)
    if (effects) {
        AlertDialog(
            onDismissRequest = { effects = false },
            title = { Text(stringResource(R.string.effects)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.effects_text))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Effect.entries.forEach {
                            OutlinedButton(onClick = {
                                effects = false
                                viewModel.apply(it)
                            }) { Text(stringResource(it.label())) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { effects = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (papers) {
        AlertDialog(
            onDismissRequest = { papers = false },
            title = { Text(stringResource(R.string.paper_color)) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (PAPERS + (tools.color or AndroidColor.BLACK)).distinct().forEach { paper ->
                        Swatch(paper, 44.dp, state.picture.paper == paper) { painting.session.change { copy(paper = paper) } }
                    }
                    FilterChip(
                        AndroidColor.alpha(state.picture.paper) == 0,
                        onClick = { painting.session.change { copy(paper = 0) } },
                        label = { Text(stringResource(R.string.paper_clear)) },
                    )
                }
            },
            confirmButton = { TextButton(onClick = { papers = false }) { Text(stringResource(R.string.done)) } },
        )
    }
}

@Composable
internal fun SaveState(viewModel: PaintViewModel, id: String) {
    val unsaved by viewModel.unsaved.collectAsStateWithLifecycle()
    val failed by viewModel.saveFailed.collectAsStateWithLifecycle()
    Text(
        stringResource(
            when {
                failed -> R.string.save_failed
                id in unsaved -> R.string.saving
                else -> R.string.saved
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = if (failed) MaterialTheme.colorScheme.error else Color.Unspecified,
    )
}

/** A button that opens a list of choices. It is highlighted while something other than [normal] is chosen. */
@Composable
private fun <T> Options(icon: Int, label: Int, options: List<T>, chosen: T, normal: T, name: (T) -> Int, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = stringResource(label) + ": " + stringResource(name(chosen))
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                painterResource(icon),
                current,
                tint = if (chosen != normal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
        Menu(open, options.map { MenuItem((if (it == chosen) "✓ " else "") + stringResource(name(it))) { onChoose(it) } }) { open = false }
    }
}

@Composable
private fun ToolColumn(tools: PaintTools, onChange: (PaintTools.() -> PaintTools) -> Unit, onBrushes: () -> Unit, onColor: () -> Unit) =
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(4.dp).selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val current = tools.current
        for ((tool, icon, label) in TOOLS) {
            Pick(
                stringResource(label),
                current == tool,
                {
                    // The brush button opens the list of brushes when it is already chosen.
                    if (tool == PaintTool.BRUSH && tools.tool == tool) onBrushes()
                    onChange { copy(tool = tool) }
                },
            ) { Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurface) }
        }
        val color = stringResource(R.string.color)
        Box(Modifier.semantics { contentDescription = color }.clickable(role = Role.Button, onClick = onColor)) { Swatch(tools.color, 40.dp) }
        OutlinedButton(onClick = onBrushes, contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp), modifier = Modifier.width(56.dp)) {
            Text(stringResource(tools.brush.label()), maxLines = 2, fontSize = 10.sp, lineHeight = 12.sp, overflow = TextOverflow.Ellipsis)
        }
    }

private val TOOLS = listOf(
    Triple(PaintTool.BRUSH, R.drawable.ic_pen, R.string.tool_brush),
    Triple(PaintTool.ERASER, R.drawable.ic_eraser, R.string.tool_eraser),
    Triple(PaintTool.SMUDGE, R.drawable.ic_smudge, R.string.tool_smudge),
    Triple(PaintTool.FILL, R.drawable.ic_fill, R.string.tool_fill),
    Triple(PaintTool.PICK, R.drawable.ic_picker, R.string.tool_pick),
    Triple(PaintTool.MOVE, R.drawable.ic_move, R.string.tool_move),
)

@Composable
private fun Brushes(tools: PaintTools, onChange: (PaintTools.() -> PaintTools) -> Unit) =
    Column(Modifier.verticalScroll(rememberScrollState()).padding(10.dp).selectableGroup()) {
        val groups = listOf(
            BrushGroup.REAL to R.string.brushes_real, BrushGroup.COMIC to R.string.brushes_comic, BrushGroup.MAGIC to R.string.brushes_magic,
        )
        for ((group, title) in groups) {
            Text(stringResource(title), Modifier.padding(6.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            PaintBrush.entries.filter { it.group == group }.forEach { brush ->
                val chosen = tools.brush == brush
                val dark = MaterialTheme.colorScheme.onSurface
                val sample by produceState<ImageBitmap?>(null, brush, dark) {
                    val ink = AndroidColor.rgb(dark.red, dark.green, dark.blue)
                    // Colourful brushes need a colour to start from.
                    value = withContext(Dispatchers.Default) { brushSample(brush, if (group != BrushGroup.MAGIC) ink else 0xFF3A86FF.toInt()).forCompose() }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (chosen) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .selectable(chosen, role = Role.RadioButton) { onChange { withBrush(brush) } }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(brush.label()), Modifier.weight(1f))
                    Box(Modifier.size(120.dp, 44.dp)) { sample?.let { Image(it, null, Modifier.fillMaxSize()) } }
                }
                if (chosen && brush == PaintBrush.STICKER) StickerChoice(tools.sticker) { onChange { copy(sticker = it) } }
            }
        }
    }

@Composable
private fun StickerChoice(sticker: String, onSticker: (String) -> Unit) = Column(Modifier.padding(8.dp)) {
    OutlinedTextField(
        if (sticker in STICKERS) "" else sticker,
        onValueChange = { onSticker(it.take(MAX_WORDS).ifEmpty { STICKERS.first() }) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.sticker_text)) },
        singleLine = true,
    )
    FlowRow { STICKERS.forEach { Pick(it, it == sticker, { onSticker(it) }, 42.dp) { Text(it, fontSize = 22.sp) } } }
}

@Composable
private fun Sliders(tools: PaintTools, onChange: (PaintTools.() -> PaintTools) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).heightIn(min = 52.dp).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    val tool = tools.current
    if (tool == PaintTool.PICK || tool == PaintTool.MOVE) return@Row
    if (tool == PaintTool.FILL) {
        FillPattern.entries.forEach { FilterChip(tools.pattern == it, onClick = { onChange { copy(pattern = it) } }, label = { Text(stringResource(it.label())) }) }
    } else {
        BrushSize(tools, onChange)
    }
    LabelledSlider(R.string.opacity, percent(tools.opacity), tools.opacity, 0.05f..1f) { onChange { copy(opacity = it) } }
    if (tool == PaintTool.BRUSH && tools.guide == Guide.FREE) {
        LabelledSlider(R.string.steadiness, percent(tools.steadiness), tools.steadiness, 0f..1f) { onChange { copy(steadiness = it) } }
    }
}

@Composable
internal fun BrushSize(tools: PaintTools, onChange: (PaintTools.() -> PaintTools) -> Unit) {
    // Every step of the slider changes the size by the same factor.
    val range = ln(PaintTools.SMALLEST)..ln(PaintTools.LARGEST)
    val pixels = Math.round(tools.activeBrush.size * tools.sizeFactor)
    LabelledSlider(R.string.brush_size, "$pixels", ln(tools.sizeFactor), range) { onChange { withSize(Math.E.pow(it.toDouble()).toFloat()) } }
}

internal fun percent(value: Float) = "${Math.round(value * 100)}%"

@Composable
internal fun LabelledSlider(
    label: Int,
    value: String,
    at: Float,
    range: ClosedFloatingPointRange<Float>,
    width: Int = 200,
    onDone: () -> Unit = {},
    onChange: (Float) -> Unit,
) {
    val name = stringResource(label)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$name  $value", Modifier.width(120.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        val state = remember(range) { SliderState(at, trackRange = range) }
        if (state.value != at) state.value = at
        Slider(state, onChange, Modifier.width(width.dp).semantics { contentDescription = name }, onValueChangeFinished = onDone)
    }
}

@Composable
private fun Layers(session: PaintSession, onMerge: () -> Unit) {
    val state by session.state.collectAsStateWithLifecycle()
    val picture = state.picture
    val enabled = !state.busy
    Column(Modifier.verticalScroll(rememberScrollState()).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.layers), Modifier.weight(1f).padding(start = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { session.change { addLayer() } }, enabled = enabled && picture.canAddLayer) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_layer))
            }
        }
        // As on a stack of paper, the topmost comes first.
        for (layer in picture.layers.asReversed()) LayerRow(layer, layer.id == picture.activeId, picture.paper, session)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        LayerOptions(session, picture, enabled, onMerge)
    }
}

@Composable
private fun LayerRow(layer: Layer, active: Boolean, paper: Int, session: PaintSession) {
    val name = when (layer.kind) {
        LayerKind.PAINT -> stringResource(R.string.layer_paint, layer.id)
        LayerKind.LINES -> stringResource(R.string.layer_lines)
        LayerKind.PHOTO -> stringResource(R.string.layer_photo)
    }
    val picture by produceState<ImageBitmap?>(null, layer.tiles, paper) {
        value = withContext(Dispatchers.Default) { Picture(paper, listOf(Layer(1, tiles = layer.tiles)), 1).toBitmap(144).forCompose() }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .selectable(active, role = Role.RadioButton) { session.selectLayer(layer.id) }.padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = { session.change { changeLayer(layer.id) { copy(visible = !visible) } } }) {
            Icon(
                painterResource(if (layer.visible) R.drawable.ic_visible else R.drawable.ic_hidden),
                stringResource(if (layer.visible) R.string.layer_hide else R.string.layer_show, name),
            )
        }
        Box(Modifier.size(72.dp, 48.dp).clip(RoundedCornerShape(6.dp)).background(Color.LightGray)) {
            picture?.let { Image(it, null, Modifier.fillMaxSize()) }
        }
        Column {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(layer.blend.label()) + " · " + percent(layer.opacity), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LayerOptions(session: PaintSession, picture: Picture, enabled: Boolean, onMerge: () -> Unit) {
    val active = picture.active
    var blends by remember { mutableStateOf(false) }
    LabelledSlider(
        R.string.opacity, percent(active.opacity), active.opacity, 0f..1f, width = 140, onDone = session::stopAdjusting,
    ) { session.adjust(active.id) { changeLayer(active.id) { copy(opacity = it) } } }
    Box {
        TextButton(onClick = { blends = true }) { Text(stringResource(R.string.blend) + ": " + stringResource(active.blend.label())) }
        Menu(
            blends,
            LayerBlend.entries.map { blend ->
                MenuItem((if (blend == active.blend) "✓ " else "") + stringResource(blend.label())) {
                    session.change { changeLayer(active.id) { copy(blend = blend) } }
                }
            },
        ) { blends = false }
    }
    Row(
        Modifier.fillMaxWidth().toggleable(active.alphaLock, role = Role.Checkbox) { on ->
            session.change { changeLayer(active.id) { copy(alphaLock = on) } }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(active.alphaLock, onCheckedChange = null, Modifier.padding(12.dp))
        Text(stringResource(R.string.alpha_lock))
    }
    val at = picture.layers.indexOf(active)
    FlowRow {
        TextButton(onClick = { session.change { moveLayer(1) } }, enabled = enabled && at < picture.layers.lastIndex) { Text(stringResource(R.string.layer_up)) }
        TextButton(onClick = { session.change { moveLayer(-1) } }, enabled = enabled && at > 0) { Text(stringResource(R.string.layer_down)) }
        TextButton(onClick = { session.change { duplicateLayer() } }, enabled = enabled && picture.canAddLayer) { Text(stringResource(R.string.duplicate)) }
        TextButton(onClick = onMerge, enabled = enabled && picture.canMergeDown) { Text(stringResource(R.string.merge_down)) }
        TextButton(onClick = { session.change { withPixels(Tiles.EMPTY) } }, enabled = enabled) { Text(stringResource(R.string.clear_layer)) }
        TextButton(onClick = { session.change { deleteLayer() } }, enabled = enabled) { Text(stringResource(R.string.delete)) }
    }
}

private val PAPERS = listOf(0xFFFFFFFF, 0xFFFDF6E3, 0xFFE7E3DC, 0xFFBFDDF5, 0xFF2B2B2B, 0xFF15151F).map { it.toInt() }
private const val MAX_WORDS = 24
