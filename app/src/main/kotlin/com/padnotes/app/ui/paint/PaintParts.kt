package com.padnotes.app.ui.paint

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.paint.CrazyOutline
import com.padnotes.app.paint.Layer
import com.padnotes.app.paint.PaintBrush
import com.padnotes.app.paint.PaintSurfaceView
import com.padnotes.app.paint.Painter
import com.padnotes.app.paint.StrokeStyle
import com.padnotes.app.paint.Tiles
import com.padnotes.app.ui.common.Notice
import com.padnotes.app.ui.common.ShowNotice
import kotlin.math.sin
import kotlin.random.Random

/** What both ways of painting have in common: opening, closing, messages and sharing. */
@Composable
internal fun PaintFrame(viewModel: PaintViewModel, id: String, onBack: () -> Unit, content: @Composable (OpenPainting, leave: () -> Unit) -> Unit) {
    val open by viewModel.open.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val share by viewModel.share.collectAsStateWithLifecycle()
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val context = LocalContext.current

    DisposableEffect(id) {
        viewModel.open(id)
        onDispose { viewModel.close() }
    }
    LaunchedEffect(share) {
        val offer = share ?: return@LaunchedEffect
        viewModel.share.value = null
        val send = Intent(Intent.ACTION_SEND).setType(offer.type).putExtra(Intent.EXTRA_STREAM, offer.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null))
    }
    LaunchedEffect(saveFailed) { if (saveFailed) viewModel.notice.value = Notice(R.string.save_failed, lasting = true) }
    ShowNotice(notice, snackbars) { viewModel.notice.value = null }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize()) {
        open?.takeIf { it.id == id }?.let { painting ->
            key(painting) {
                content(painting, onBack)
                val state by painting.session.state.collectAsStateWithLifecycle()
                if (state.busy || exporting) Working(Modifier.align(Alignment.TopCenter))
            }
        }
        SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun Working(modifier: Modifier) {
    val description = stringResource(R.string.working)
    LinearProgressIndicator(modifier.fillMaxWidth().semantics { contentDescription = description })
}

@Composable
internal fun PaintCanvas(
    viewModel: PaintViewModel,
    painting: OpenPainting,
    playful: Boolean,
    modifier: Modifier = Modifier,
    onView: (PaintSurfaceView) -> Unit = {},
    onPaint: () -> Unit = {},
    lines: Bitmap? = null,
    linesStrength: Float = 1f,
) {
    val state by painting.session.state.collectAsStateWithLifecycle()
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    val description = stringResource(R.string.painting_description)
    var view by remember { mutableStateOf<PaintSurfaceView?>(null) }
    val painted by rememberUpdatedState(onPaint)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { view?.finishPainting() }
    AndroidView(
        factory = { context ->
            val actions = object : PaintSurfaceView.Actions {
                override fun fill(x: Int, y: Int) = viewModel.fill(x, y)
                override fun pick(color: Int) = viewModel.setColor(color)
                override fun onPaint(height: Float) {
                    viewModel.onPaint(height, playful)
                    painted()
                }
                override fun onRefused() = viewModel.refuse()
            }
            PaintSurfaceView(
                context, painting.session, playful, { viewModel.tools.value }, { viewModel.settings.value }, actions,
            ).also {
                view = it
                onView(it)
            }
        },
        modifier = modifier.clipToBounds().semantics { contentDescription = description },
    )
    // The view reads both by itself, but has to be told when to draw again.
    LaunchedEffect(state.picture, tools.symmetry) { view?.invalidate() }
    LaunchedEffect(view, lines, linesStrength) { view?.follow(lines, linesStrength) }
}

/** One of several things to choose from, with a ring around the chosen one. */
@Composable
internal fun Pick(label: String, selected: Boolean, onClick: () -> Unit, size: Dp = 48.dp, content: @Composable () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fill = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(fill)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .border(2.dp, ring, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun Swatch(color: Int, size: Dp, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val label = stringResource(R.string.color) + " #%06X".format(java.util.Locale.ROOT, color and 0xFFFFFF)
    Box(
        Modifier.size(size + 8.dp).clip(CircleShape)
            .then(if (onClick != null) Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label } else Modifier)
            .border(3.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
            .padding(4.dp)
            .background(Color(color), CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}

/** Hue on a strip, strength and brightness in a square, and a palette. */
@Composable
internal fun ColorPicker(color: Int, recent: List<Int>, onColor: (Int) -> Unit) {
    // Kept here, as grey and black do not remember their hue.
    var hsv by remember { mutableStateOf(hsvOf(color)) }
    if (AndroidColor.HSVToColor(hsv) != color) hsv = hsvOf(color)
    val current by rememberUpdatedState(onColor)
    fun set(hue: Float = hsv[0], strength: Float = hsv[1], light: Float = hsv[2]) {
        hsv = floatArrayOf(hue, strength, light)
        current(AndroidColor.HSVToColor(hsv))
    }
    val pure = Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], 1f, 1f)))
    val hueLabel = stringResource(R.string.hue)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)).pointerInput(Unit) {
                followFinger { at, size -> set(strength = at.x / size.width, light = 1 - at.y / size.height) }
            },
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val at = Offset(hsv[1] * size.width, (1 - hsv[2]) * size.height)
            drawCircle(Color.Black, 11.dp.toPx(), at, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, 10.dp.toPx(), at, style = Stroke(2.dp.toPx()))
        }
        Canvas(
            Modifier.fillMaxWidth().height(32.dp).clip(CircleShape).semantics { contentDescription = hueLabel }.pointerInput(Unit) {
                followFinger { at, size -> set(hue = (at.x / size.width * 360).coerceAtMost(359.9f)) }
            },
        ) {
            drawRect(Brush.horizontalGradient(List(13) { Color(AndroidColor.HSVToColor(floatArrayOf(it * 30f % 360, 1f, 1f))) }))
            drawCircle(Color.White, size.height / 2 - 3.dp.toPx(), Offset(hsv[0] / 360 * size.width, size.height / 2), style = Stroke(3.dp.toPx()))
        }
        var palette by rememberSaveable { mutableStateOf(Palette.BASIC) }
        Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Palette.entries.forEach { FilterChip(it == palette, onClick = { palette = it }, label = { Text(stringResource(it.label())) }) }
        }
        FlowRow { (recent + palette.colors).distinct().forEach { Swatch(it, 28.dp, it == color) { onColor(it) } } }
    }
}

/** Draws an outline around everything that is visible. */
@Composable
internal fun OutlineDialog(onDismiss: () -> Unit, onChoose: (CrazyOutline) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.crazy_outline)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.crazy_outline_text))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CrazyOutline.entries.forEach {
                    OutlinedButton(onClick = {
                        onDismiss()
                        onChoose(it)
                    }) { Text(stringResource(it.label())) }
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
)

private fun hsvOf(color: Int) = FloatArray(3).also { AndroidColor.colorToHSV(color, it) }

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.followFinger(action: (Offset, IntSize) -> Unit) = awaitEachGesture {
    fun at(p: Offset) = action(Offset(p.x.coerceIn(0f, size.width.toFloat()), p.y.coerceIn(0f, size.height.toFloat())), size)
    val down = awaitFirstDown()
    down.consume()
    at(down.position)
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) break
        change.consume()
        at(change.position)
    }
}

internal enum class Palette(vararg values: Long) {
    BASIC(
        0xFF1C1B1A, 0xFF7A7672, 0xFFFFFFFF, 0xFFE8505B, 0xFFFF8A3D, 0xFFFFD166, 0xFF3BB273, 0xFF00A8B5, 0xFF1E6FD9, 0xFF6C4AB6, 0xFFE056A0,
        0xFF8D5A34, 0xFFF2C9A1, 0xFFB5E2C4, 0xFFBFDDF5, 0xFFF9C6D9,
    ),
    NEON(0xFFFF1744, 0xFFFF6D00, 0xFFFFEA00, 0xFFC6FF00, 0xFF39FF14, 0xFF00FFA3, 0xFF00E5FF, 0xFF2979FF, 0xFF651FFF, 0xFFD500F9, 0xFFFF00C8, 0xFFFF4081),
    HERO(0xFFA6E22E, 0xFF5B2A9D, 0xFFFF8A1F, 0xFFFFD93D, 0xFFFF5FA8, 0xFF16C2B5, 0xFF7A2BE2, 0xFF26306B, 0xFFFFF1D6, 0xFF8E94A8, 0xFF3A3F55, 0xFF1C1B1A),
    ANIME(0xFFFFDCC2, 0xFFF3BE9A, 0xFFD69468, 0xFFA8683F, 0xFF6B3F2A, 0xFFFFB0A6, 0xFFFFC2E2, 0xFFD9C7FF, 0xFFB5E8FF, 0xFF5FE0C2, 0xFFFFF0A8, 0xFF2D6BE0),
    FIRE(0xFFFFFBD0, 0xFFFFF06A, 0xFFFFD21F, 0xFFFFA51F, 0xFFFF7A00, 0xFFF23A1D, 0xFFE5203A, 0xFFA8122E, 0xFF5C0A1F, 0xFF1F0A0A),
    ICE(0xFFFFFFFF, 0xFFE3FBFF, 0xFFB5F0FF, 0xFF7DDFFF, 0xFF46C7FF, 0xFF1E9BE8, 0xFF1C6CC4, 0xFF1C4494, 0xFFA5FFE9, 0xFFC9D6FF),
    GALAXY(0xFF120A33, 0xFF2B0A5E, 0xFF4B1FA8, 0xFF7A2BE2, 0xFFB04BFF, 0xFFFF2ED1, 0xFFFF7AD9, 0xFF2F7BFF, 0xFF00D4FF, 0xFFFFF3B8);

    val colors = values.map { it.toInt() }
}

/** Paints a short stroke with the real brush. */
internal fun brushSample(brush: PaintBrush, color: Int): Bitmap {
    val painter = Painter(Random(3))
    val size = minOf(brush.size, 34f).let { if (brush == PaintBrush.STICKER) 60f else it }
    painter.start(0, StrokeStyle(brush, color, size), Layer(1), 24f, 44f, 0.1f)
    for (i in 1..24) {
        val t = i / 24f
        painter.move(0, 24 + 192 * t, 44 + 14 * sin(t * 6.28f), sin(t * 3.14f))
    }
    painter.finish(0)
    val image = createBitmap(240, 88)
    painter.result(Tiles.EMPTY).draw(Canvas(image), null)
    return image
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Surface(
    modifier,
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = 4.dp,
    content = content,
)

internal fun Bitmap.forCompose() = asImageBitmap()
