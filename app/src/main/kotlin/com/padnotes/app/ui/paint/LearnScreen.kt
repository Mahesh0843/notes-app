package com.padnotes.app.ui.paint

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.paint.OutlineDetail
import com.padnotes.app.paint.PaintTool
import com.padnotes.app.paint.PaintTools
import com.padnotes.app.paint.Tracing
import com.padnotes.app.ui.common.Menu
import com.padnotes.app.ui.common.MenuItem

/** Drawing over the outline of a photo, or a picture step by step. The lines to follow can be faded and hidden. */
@Composable
fun LearnScreen(viewModel: PaintViewModel, id: String, onBack: () -> Unit) = PaintFrame(viewModel, id, onBack) { painting, leave ->
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    val help by viewModel.help.collectAsStateWithLifecycle()
    var linesShown by rememberSaveable { mutableStateOf(true) }
    var strength by rememberSaveable { mutableFloatStateOf(0.6f) }
    var exampleShown by rememberSaveable { mutableStateOf(false) }
    var colors by remember { mutableStateOf(false) }
    DisposableEffect(painting) {
        viewModel.startLearning(painting.id)
        onDispose(viewModel::stopLearning)
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(viewModel, painting, leave, linesShown, { linesShown = !linesShown }, exampleShown) { exampleShown = !exampleShown }
        Row(Modifier.weight(1f)) {
            LearnTools(tools, viewModel::changeTools) { colors = !colors }
            Box(Modifier.weight(1f)) {
                PaintCanvas(
                    viewModel,
                    painting,
                    playful = false,
                    Modifier.fillMaxSize(),
                    onPaint = { colors = false },
                    lines = help?.lines.takeIf { linesShown },
                    linesStrength = strength,
                )
                if (colors) {
                    Panel(Modifier.padding(6.dp).width(300.dp)) {
                        val recent by viewModel.recentColors.collectAsStateWithLifecycle()
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) { ColorPicker(tools.color, recent, viewModel::setColor) }
                    }
                }
                val example = help?.example
                if (exampleShown && example != null) {
                    val description = stringResource(R.string.example)
                    Panel(Modifier.align(Alignment.TopEnd).padding(6.dp).width(320.dp)) {
                        Image(
                            remember(example) { example.forCompose() },
                            description,
                            Modifier.fillMaxWidth().aspectRatio(PAINTING_SHAPE).background(Color.White),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BrushSize(tools, viewModel::changeTools)
            LabelledSlider(R.string.lines_strength, percent(strength), strength, 0.1f..1f) {
                strength = it
                linesShown = true
            }
            (help?.tracing as? Tracing.Photo)?.let { photo -> Details(photo.detail) { viewModel.follow(Tracing.Photo(it)) } }
        }
        (help?.tracing as? Tracing.Lesson)?.let { Steps(it, viewModel::follow) }
    }
    if (help?.working == true) Box(Modifier.fillMaxSize()) { Working(Modifier.align(Alignment.TopCenter)) }
}

@Composable
private fun TopBar(
    viewModel: PaintViewModel,
    painting: OpenPainting,
    onBack: () -> Unit,
    linesShown: Boolean,
    onLines: () -> Unit,
    exampleShown: Boolean,
    onExample: () -> Unit,
) {
    val state by painting.session.state.collectAsStateWithLifecycle()
    val all by viewModel.paintings.collectAsStateWithLifecycle()
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()
    val name = all?.find { it.id == painting.id }?.name.orEmpty()
    var menu by remember { mutableStateOf(false) }
    var outlines by remember { mutableStateOf(false) }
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
        FilterChip(exampleShown, onClick = onExample, label = { Text(stringResource(R.string.example)) })
        IconButton(onClick = onLines) {
            Icon(
                painterResource(if (linesShown) R.drawable.ic_visible else R.drawable.ic_hidden),
                stringResource(if (linesShown) R.string.lines_hide else R.string.lines_show),
            )
        }
        IconButton(onClick = { painting.session.undo() }, enabled = state.canUndo) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo)) }
        IconButton(onClick = { painting.session.redo() }, enabled = state.canRedo) { Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.redo)) }
        Box {
            IconButton(onClick = { menu = true }, enabled = !exporting) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
            Menu(
                menu,
                listOf(
                    MenuItem(stringResource(R.string.crazy_outline)) { outlines = true },
                    MenuItem(stringResource(R.string.save_picture)) { viewModel.savePicture(name) },
                    MenuItem(stringResource(R.string.share_picture)) { viewModel.sharePicture(name) },
                    MenuItem(stringResource(R.string.save_timelapse)) { viewModel.saveTimelapse(name) },
                ),
            ) { menu = false }
        }
    }
    if (outlines) OutlineDialog({ outlines = false }, viewModel::outline)
}

@Composable
private fun LearnTools(tools: PaintTools, onChange: (PaintTools.() -> PaintTools) -> Unit, onColor: () -> Unit) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(4.dp).selectableGroup(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    LEARN_BRUSHES.forEach { (emoji, brush) ->
        Pick(stringResource(brush.label()), tools.current == PaintTool.BRUSH && tools.brush == brush, { onChange { withBrush(brush) } }) {
            Text(emoji, fontSize = 24.sp)
        }
    }
    for ((tool, icon, label) in LEARN_TOOLS) {
        Pick(stringResource(label), tools.current == tool, { onChange { copy(tool = tool) } }) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
    val color = stringResource(R.string.color)
    Box(Modifier.semantics { contentDescription = color }.clickable(role = Role.Button, onClick = onColor)) { Swatch(tools.color, 40.dp) }
}

private val LEARN_TOOLS = listOf(
    Triple(PaintTool.ERASER, R.drawable.ic_eraser, R.string.tool_eraser),
    Triple(PaintTool.FILL, R.drawable.ic_fill, R.string.tool_fill),
)

@Composable
private fun Details(chosen: OutlineDetail, onChoose: (OutlineDetail) -> Unit) = Row(
    Modifier.selectableGroup(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(stringResource(R.string.outline_detail), style = MaterialTheme.typography.labelLarge)
    OutlineDetail.entries.forEach { FilterChip(it == chosen, onClick = { onChoose(it) }, label = { Text(stringResource(it.label())) }) }
}

@Composable
private fun Steps(at: Tracing.Lesson, onChange: (Tracing) -> Unit) = Row(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val texts = stringArrayResource(at.lesson.texts())
    val last = at.lesson.stepCount
    val finished = at.step == last
    Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(
            if (finished) stringResource(R.string.lesson_finished) else stringResource(R.string.lesson_step, at.step + 1, last),
            style = MaterialTheme.typography.labelLarge,
        )
        Text(if (finished) stringResource(R.string.lesson_finished_text) else texts[at.step], style = MaterialTheme.typography.titleMedium)
    }
    OutlinedButton(onClick = { onChange(at.copy(step = at.step - 1)) }, enabled = at.step > 0) { Text(stringResource(R.string.lesson_before)) }
    if (finished) {
        Button(onClick = { onChange(at.copy(step = 0)) }) { Text(stringResource(R.string.lesson_again)) }
    } else {
        Button(onClick = { onChange(at.copy(step = at.step + 1)) }) {
            Text(stringResource(if (at.step == last - 1) R.string.lesson_done else R.string.lesson_next))
        }
    }
}
