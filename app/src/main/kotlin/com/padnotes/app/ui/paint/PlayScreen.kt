package com.padnotes.app.ui.paint

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.paint.CrazyOutline
import com.padnotes.app.paint.FillPattern
import com.padnotes.app.paint.PaintBrush
import com.padnotes.app.paint.PaintTool
import com.padnotes.app.paint.PaintTools
import com.padnotes.app.paint.Symmetry
import com.padnotes.app.paint.Tiles
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** For the child inside: big buttons, no settings, and nothing can go wrong. */
@Composable
fun PlayScreen(viewModel: PaintViewModel, id: String, onBack: () -> Unit) = PaintFrame(viewModel, id, onBack) { painting, leave ->
    val state by painting.session.state.collectAsStateWithLifecycle()
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var idea by remember { mutableStateOf<String?>(null) }
    var party by remember { mutableIntStateOf(0) }
    val who = stringArrayResource(R.array.idea_who)
    val what = stringArrayResource(R.array.idea_what)
    val where = stringArrayResource(R.array.idea_where)
    val ideaText = stringResource(R.string.idea)
    LaunchedEffect(Unit) { viewModel.changeTools { forPlay() } }

    Box(Modifier.fillMaxSize().background(Brush.linearGradient(SKY))) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(6.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(onClick = leave) { Text(stringResource(R.string.back), color = INK) }
                Toy("↩️", stringResource(R.string.play_undo), enabled = state.canUndo) { painting.session.undo() }
                Toy("↪️", stringResource(R.string.play_redo), enabled = state.canRedo) { painting.session.redo() }
                Toy("🎲", stringResource(R.string.play_surprise)) { viewModel.surprise() }
                Toy("💭", stringResource(R.string.play_idea)) { idea = ideaText.format(who.random(), what.random(), where.random()) }
                Toy(
                    "🦋",
                    stringResource(R.string.play_magic_mirror) + ": " + stringResource(tools.symmetry.label()),
                    lit = tools.symmetry != Symmetry.NONE,
                ) { viewModel.changeTools { copy(symmetry = Symmetry.entries[(symmetry.ordinal + 1) % Symmetry.entries.size]) } }
                Toy("🤯", stringResource(R.string.crazy_outline), enabled = !state.busy) { viewModel.outline(CrazyOutline.entries.random()) }
                Toy(
                    if (settings.playSounds) "🎵" else "🔇",
                    stringResource(if (settings.playSounds) R.string.play_sound_on else R.string.play_sound_off),
                ) { viewModel.toggleSound() }
                Toy("🧹", stringResource(R.string.play_clear)) { painting.session.change { withPixels(Tiles.EMPTY) } }
                Toy("🎉", stringResource(R.string.play_done)) {
                    party++
                    viewModel.cheer()
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                PaintCanvas(viewModel, painting, playful = true, Modifier.fillMaxSize())
                idea?.let { text ->
                    Text(
                        text,
                        Modifier.align(Alignment.TopCenter).padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFFFF3B0))
                            .clickable { idea = null }.padding(horizontal = 20.dp, vertical = 10.dp),
                        color = INK,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            ToyBox(viewModel, tools)
        }
        if (party > 0) Party(party)
    }
}

/** What the studio may have left behind that Play has no button for. */
private fun PaintTools.forPlay() = copy(
    tool = tool.takeIf { it == PaintTool.FILL || it == PaintTool.ERASER } ?: PaintTool.BRUSH,
    brush = brush.takeIf { b -> PLAY_BRUSHES.any { it.second == b } } ?: PaintBrush.RAINBOW,
    opacity = 1f,
)

@Composable
private fun ToyBox(viewModel: PaintViewModel, tools: PaintTools) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.75f)).padding(6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    val brushing = tools.tool == PaintTool.BRUSH
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PLAY_BRUSHES.forEach { (emoji, brush) ->
            Pick(stringResource(brush.label()), brushing && tools.brush == brush, { viewModel.changeTools { withBrush(brush) } }, 56.dp) {
                Text(emoji, fontSize = 28.sp)
            }
        }
        Pick(stringResource(R.string.tool_fill), tools.tool == PaintTool.FILL, { viewModel.changeTools { copy(tool = PaintTool.FILL) } }, 56.dp) {
            Text("🎨", fontSize = 28.sp)
        }
        Pick(stringResource(R.string.tool_eraser), tools.tool == PaintTool.ERASER, { viewModel.changeTools { copy(tool = PaintTool.ERASER) } }, 56.dp) {
            Text("🧽", fontSize = 28.sp)
        }
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            brushing && tools.brush == PaintBrush.STICKER -> STICKERS.forEach {
                Pick(it, tools.sticker == it, { viewModel.changeTools { copy(sticker = it) } }) { Text(it, fontSize = 26.sp) }
            }
            else -> {
                PLAY_COLORS.forEach { Swatch(it, 38.dp, tools.color == it) { viewModel.setColor(it) } }
                if (tools.tool == PaintTool.FILL) {
                    FillPattern.entries.forEach {
                        TextButton(onClick = { viewModel.changeTools { copy(pattern = it) } }) {
                            Text(stringResource(it.label()), color = INK, fontWeight = if (tools.pattern == it) FontWeight.Black else FontWeight.Normal)
                        }
                    }
                }
            }
        }
        if (tools.tool != PaintTool.FILL) {
            for ((label, dot, factor) in SIZES) {
                Pick(stringResource(label), tools.sizeFactor == factor, { viewModel.changeTools { withSize(factor) } }) {
                    Box(Modifier.size(dot.dp).background(INK, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun Toy(emoji: String, label: String, enabled: Boolean = true, lit: Boolean = false, onClick: () -> Unit) = Box(
    Modifier.size(52.dp).clip(CircleShape).background(if (lit) Color(0xFFFFD60A) else Color.White.copy(alpha = 0.75f))
        .clickable(enabled, onClickLabel = label, onClick = onClick).semantics { contentDescription = label }
        .alpha(if (enabled) 1f else 0.35f),
    contentAlignment = Alignment.Center,
) { Text(emoji, fontSize = 24.sp) }

private class Scrap(random: Random) {
    val x = random.nextFloat()
    val delay = random.nextFloat() * 0.35f
    val speed = 0.9f + random.nextFloat() * 0.8f
    val swing = random.nextFloat() * 6
    val turn = random.nextFloat() * 1_200 - 600
    val size = 10 + random.nextInt(16)
    val color = Color(PLAY_COLORS[random.nextInt(8)])
}

/** Confetti over everything, and a compliment. Touches go through to the painting. */
@Composable
private fun Party(number: Int) {
    val time = remember(number) { Animatable(0f) }
    val scraps = remember(number) { List(160) { Scrap(Random) } }
    val praise = stringArrayResource(R.array.praise).let { all -> remember(number) { all.random() } }
    var over by remember(number) { mutableStateOf(false) }
    LaunchedEffect(number) {
        // Timed on its own, so that the compliment can be read even if animations are switched off.
        launch { time.animateTo(1f, tween(PARTY_MS, easing = LinearEasing)) }
        delay(PARTY_MS.toLong())
        over = true
    }
    if (over) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            for (scrap in scraps) {
                val t = (time.value - scrap.delay) * scrap.speed * 1.7f
                if (t <= 0) continue
                val at = Offset(scrap.x * size.width + sin(t * 8 + scrap.swing) * 30.dp.toPx(), t * size.height * 1.1f - 30.dp.toPx())
                rotate(t * scrap.turn, at) { drawRect(scrap.color, at, Size(scrap.size.dp.toPx(), scrap.size.dp.toPx() * 0.6f)) }
            }
        }
        Text(
            praise,
            Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFFFFD60A)).padding(horizontal = 28.dp, vertical = 16.dp),
            color = INK,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
        )
    }
}

private const val PARTY_MS = 3_500
private val INK = Color(0xFF2A2440)
private val SKY = listOf(Color(0xFFFFC6E0), Color(0xFFFFE8B8), Color(0xFFBDEBFF))
private val SIZES = listOf(
    Triple(R.string.size_small, 10, 0.5f), Triple(R.string.size_medium, 18, 1f), Triple(R.string.size_large, 28, 2.2f),
)
