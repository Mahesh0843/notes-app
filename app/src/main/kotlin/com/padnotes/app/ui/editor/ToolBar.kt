package com.padnotes.app.ui.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.padnotes.app.editor.Tool
import com.padnotes.app.editor.ToolState
import com.padnotes.app.ink.InkSurfaceView

@Composable
fun ToolBar(state: ToolState, onChange: (ToolState.() -> ToolState) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier,
        shape = RoundedCornerShape(InkSurfaceView.TOOLBAR_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.selectableGroup()) {
                ToolChoice(R.drawable.ic_pen, R.string.tool_pen, state.tool == Tool.PEN) {
                    onChange { copy(tool = Tool.PEN) }
                }
                ToolChoice(R.drawable.ic_highlighter, R.string.tool_highlighter, state.tool == Tool.HIGHLIGHTER) {
                    onChange { copy(tool = Tool.HIGHLIGHTER) }
                }
                ToolChoice(R.drawable.ic_eraser, R.string.tool_eraser, state.tool == Tool.ERASER) {
                    onChange { copy(tool = Tool.ERASER) }
                }
            }
            val style = state.style ?: return@Column
            Divider()
            Column(Modifier.selectableGroup()) {
                state.colors.forEach { color ->
                    Choice(stringResource(color.name.label()), style.color == color.argb, { onChange { withStyle { copy(color = color.argb) } } }) {
                        // Shown opaque, so that highlighter colours can be told apart in both themes.
                        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(color.argb).copy(alpha = 1f)))
                    }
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
