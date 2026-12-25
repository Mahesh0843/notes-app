package com.padnotes.app.ui.settings

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.editor.ButtonAction
import com.padnotes.app.editor.PenButtons
import com.padnotes.app.editor.PenPressure
import com.padnotes.app.ui.common.ChoiceDialog

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, handwriting: @Composable () -> Unit = {}, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val finding by viewModel.finding.collectAsStateWithLifecycle()
    val choosing by viewModel.choosing.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)
    DisposableEffect(viewModel) { onDispose { viewModel.finding.value = false } }

    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Text(
                stringResource(R.string.settings),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        Column(Modifier.widthIn(max = 640.dp).padding(horizontal = 12.dp)) {
            Title(R.string.pressure_title)
            Explanation(R.string.pressure_text)
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PenPressure.entries.forEach {
                    FilterChip(
                        it == settings.pressure,
                        onClick = { viewModel.change { copy(pressure = it) } },
                        label = { Text(stringResource(it.label())) },
                    )
                }
            }

            Title(R.string.touch_title)
            Toggle(R.string.finger_draws, R.string.finger_draws_text, settings.fingerDraws) {
                viewModel.change { copy(fingerDraws = it) }
            }
            Toggle(R.string.tap_gestures, R.string.tap_gestures_text, settings.tapGestures) {
                viewModel.change { copy(tapGestures = it) }
            }

            handwriting()

            Title(R.string.buttons_title)
            Explanation(R.string.buttons_text)
            settings.buttons.forEach { (button, action) ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { viewModel.choosing.value = button }
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(nameOf(button), Modifier.weight(1f))
                    Text(stringResource(action.label()), color = MaterialTheme.colorScheme.primary)
                }
            }
            if (finding) {
                Text(
                    stringResource(R.string.find_button_hint),
                    Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                OutlinedButton(onClick = { viewModel.finding.value = false }) { Text(stringResource(R.string.cancel)) }
            } else {
                OutlinedButton(onClick = { viewModel.finding.value = true }) { Text(stringResource(R.string.find_button)) }
            }
        }
    }

    choosing?.let { button ->
        ChoiceDialog(
            nameOf(button),
            ButtonAction.entries.map { it.name to stringResource(it.label()) },
            selected = (settings.buttons[button] ?: ButtonAction.NOTHING).name,
            onDismiss = { viewModel.choosing.value = null },
        ) { chosen -> viewModel.setAction(button, ButtonAction.valueOf(checkNotNull(chosen))) }
    }
}

@Composable
private fun Title(@StringRes text: Int) = Text(
    stringResource(text),
    Modifier.padding(top = 24.dp, bottom = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)

@Composable
private fun Explanation(@StringRes text: Int) = Text(
    stringResource(text),
    Modifier.padding(bottom = 4.dp),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Toggle(@StringRes label: Int, @StringRes text: Int, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(label))
        Explanation(text)
    }
    Switch(on, onCheckedChange = null)
}

@Composable
private fun nameOf(button: String): String = when (button) {
    PenButtons.PRIMARY -> stringResource(R.string.button_primary)
    PenButtons.SECONDARY -> stringResource(R.string.button_secondary)
    PenButtons.TERTIARY -> stringResource(R.string.button_tertiary)
    PenButtons.TAIL -> stringResource(R.string.button_tail)
    else -> {
        val key = button.removePrefix("key:").takeIf { it != button }?.toIntOrNull()
        val name = key?.let { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") } ?: button
        stringResource(R.string.button_other, name)
    }
}

@StringRes
private fun PenPressure.label() = when (this) {
    PenPressure.OFF -> R.string.pressure_off
    PenPressure.LOW -> R.string.pressure_low
    PenPressure.MEDIUM -> R.string.pressure_medium
    PenPressure.HIGH -> R.string.pressure_high
}

@StringRes
private fun ButtonAction.label() = when (this) {
    ButtonAction.NOTHING -> R.string.action_nothing
    ButtonAction.HOLD_ERASER -> R.string.action_hold_eraser
    ButtonAction.HOLD_LASSO -> R.string.action_hold_lasso
    ButtonAction.HOLD_HIGHLIGHTER -> R.string.action_hold_highlighter
    ButtonAction.SWITCH_ERASER -> R.string.action_switch_eraser
    ButtonAction.UNDO -> R.string.undo
    ButtonAction.REDO -> R.string.redo
}
