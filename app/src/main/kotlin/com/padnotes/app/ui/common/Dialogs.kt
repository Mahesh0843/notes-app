package com.padnotes.app.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.padnotes.app.R
import com.padnotes.app.editor.PaperTemplate

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

/** Asks for a name. With [paper], also for the kind of paper. An empty name becomes [fallback]. */
@Composable
fun NameDialog(
    title: String,
    confirm: String,
    initial: String = "",
    fallback: String? = null,
    paper: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String, PaperTemplate) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    var template by rememberSaveable { mutableStateOf(PaperTemplate.RULED) }
    val result = name.trim().ifEmpty { fallback }
    val done = {
        if (result != null) {
            onDismiss()
            onConfirm(result, template)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    name,
                    onValueChange = { name = it.take(MAX_NAME) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.name)) },
                    placeholder = fallback?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { done() }),
                )
                if (paper) PaperChoice(template) { template = it }
            }
        },
        confirmButton = { TextButton(onClick = done, enabled = result != null) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PaperDialog(current: PaperTemplate, onDismiss: () -> Unit, onChange: (PaperTemplate) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.paper)) },
    text = { PaperChoice(current, onChange) },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
)

@Composable
private fun PaperChoice(selected: PaperTemplate, onSelect: (PaperTemplate) -> Unit) =
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PaperTemplate.entries.forEach {
            FilterChip(it == selected, onClick = { onSelect(it) }, label = { Text(stringResource(it.label())) })
        }
    }

@StringRes
private fun PaperTemplate.label() = when (this) {
    PaperTemplate.BLANK -> R.string.paper_blank
    PaperTemplate.RULED -> R.string.paper_ruled
    PaperTemplate.GRID -> R.string.paper_grid
    PaperTemplate.DOTTED -> R.string.paper_dotted
}

/** One choice out of [options], given as ID and name. */
@Composable
fun ChoiceDialog(
    title: String,
    options: List<Pair<String?, String>>,
    selected: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
            options.forEach { (id, name) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(id == selected, role = Role.RadioButton) {
                        onDismiss()
                        onSelect(id)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(id == selected, onClick = null)
                    Text(name)
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
)

private const val MAX_NAME = 100
