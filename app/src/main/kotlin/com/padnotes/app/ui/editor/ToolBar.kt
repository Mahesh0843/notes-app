package com.padnotes.app.ui.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.padnotes.app.R
import com.padnotes.app.editor.InkColor
import com.padnotes.app.editor.NamedColor
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
import com.padnotes.app.ink.InkSurfaceView
import com.padnotes.app.ink.PageStroke

@Composable
fun ToolBar(
    state: ToolState,
    onChange: (ToolState.() -> ToolState) -> Unit,
    modifier: Modifier = Modifier,
    onPaste: (() -> Unit)? = null,
) {
    Surface(
        modifier,
        shape = RoundedCornerShape(InkSurfaceView.TOOLBAR_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.selectableGroup()) {
                ToolChoice(R.drawable.ic_pen, R.string.tool_pen, state.tool == Tool.PEN) {
                    onChange { copy(chosen = Tool.PEN) }
                }
                ToolChoice(R.drawable.ic_highlighter, R.string.tool_highlighter, state.tool == Tool.HIGHLIGHTER) {
                    onChange { copy(chosen = Tool.HIGHLIGHTER) }
                }
                ToolChoice(R.drawable.ic_eraser, R.string.tool_eraser, state.tool == Tool.ERASER) {
                    onChange { copy(chosen = Tool.ERASER) }
                }
                ToolChoice(R.drawable.ic_lasso, R.string.tool_lasso, state.tool == Tool.LASSO) {
                    onChange { copy(chosen = Tool.LASSO) }
                }
            }
            if (state.tool == Tool.LASSO && onPaste != null) {
                Divider()
                IconButton(onClick = onPaste) { Icon(painterResource(R.drawable.ic_paste), stringResource(R.string.paste)) }
            }
            val style = state.style ?: return@Column
            Divider()
            Column(Modifier.selectableGroup()) {
                state.colors.forEach { color ->
                    ColorChoice(color, style.color == color.argb) { onChange { withStyle { copy(color = color.argb) } } }
                }
            }
            Divider()
            Column(Modifier.selectableGroup()) {
                state.sizes.forEachIndexed { i, size ->
                    Choice(stringResource(WIDTH_LABELS[i]), style.size == size, { onChange { withStyle { copy(size = size) } } }) {
                        Box(Modifier.size(24.dp, (2 + 3 * i).dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
                    }
                }
            }
        }
    }
}

/** What can be done with the selected ink. The colours are for pen strokes or, if there are none, highlights. */
@Composable
fun SelectionBar(
    selection: List<PageStroke>,
    onColor: (Tool, Int) -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tool = if (selection.any { it.nib.tool == Tool.PEN }) Tool.PEN else Tool.HIGHLIGHTER
    val used = selection.filter { it.nib.tool == tool }.map { it.stroke.brush.colorIntArgb }.distinct()
    Surface(
        modifier,
        shape = RoundedCornerShape(InkSurfaceView.TOOLBAR_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.selectableGroup()) {
                ToolState(chosen = tool).colors.forEach { color ->
                    ColorChoice(color, used.singleOrNull() == color.argb) { onColor(tool, color.argb) }
                }
            }
            TextButton(onClick = onCopy) { Text(stringResource(R.string.copy)) }
            TextButton(onClick = onCut) { Text(stringResource(R.string.cut)) }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}

private val WIDTH_LABELS = listOf(R.string.width_thin, R.string.width_medium, R.string.width_thick)

@StringRes
private fun InkColor.label() = when (this) {
    InkColor.BLACK -> R.string.color_black
    InkColor.BLUE -> R.string.color_blue
    InkColor.RED -> R.string.color_red
    InkColor.GREEN -> R.string.color_green
    InkColor.YELLOW -> R.string.color_yellow
    InkColor.PINK -> R.string.color_pink
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.width(40.dp).padding(vertical = 4.dp))

@Composable
private fun ColorChoice(color: NamedColor, selected: Boolean, onClick: () -> Unit) =
    Choice(stringResource(color.name.label()), selected, onClick) {
        // Shown opaque, so that highlighter colours can be told apart in both themes.
        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(color.argb).copy(alpha = 1f)))
    }

@Composable
private fun ToolChoice(@DrawableRes icon: Int, @StringRes label: Int, selected: Boolean, onClick: () -> Unit) =
    Choice(stringResource(label), selected, onClick) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(4.dp)
            .border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}
