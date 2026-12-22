package com.padnotes.app.ui.pdf

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.pdf.ExportTarget
import com.padnotes.app.pdf.PdfStore
import com.padnotes.app.ui.common.ShowNotice
import com.padnotes.app.ui.library.LibraryViewModel
import com.padnotes.app.ui.library.PdfImport

/** A PDF can arrive from another app at any time, so these belong to no single screen. */
@Composable
fun ImportDialogs(viewModel: LibraryViewModel) {
    val state by viewModel.pdfImport.collectAsStateWithLifecycle()
    when (val now = state) {
        null -> Unit
        PdfImport.Working -> WorkingDialog(stringResource(R.string.importing), ExportProgress(), viewModel::cancelImport)
        PdfImport.Failed -> AlertDialog(
            onDismissRequest = viewModel::cancelImport,
            title = { Text(stringResource(R.string.import_failed_title)) },
            text = { Text(stringResource(R.string.import_failed_text)) },
            confirmButton = { TextButton(onClick = viewModel::cancelImport) { Text(stringResource(R.string.ok)) } },
        )
        is PdfImport.Locked -> PasswordDialog(now.wrong, viewModel::cancelImport) { viewModel.importPdf(now.uri, it) }
    }
}

@Composable
private fun PasswordDialog(wrong: Boolean, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    var password by remember { mutableStateOf("") } // Not saved anywhere.
    val open = { if (password.isNotEmpty()) onOpen(password) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.password_text))
                OutlinedTextField(
                    password,
                    onValueChange = { password = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.password)) },
                    supportingText = if (wrong) ({ Text(stringResource(R.string.password_wrong)) }) else null,
                    isError = wrong,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { open() }),
                )
            }
        },
        confirmButton = { TextButton(onClick = open, enabled = password.isNotEmpty()) { Text(stringResource(R.string.open)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks what to export, if there is a choice, and whether to share or to save it. */
@Composable
fun ExportDialog(options: List<Pair<ExportTarget, String>>, onDismiss: () -> Unit, onExport: (ExportTarget, share: Boolean) -> Unit) {
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val export = { share: Boolean ->
        onDismiss()
        onExport(options[chosen].first, share)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export)) },
        text = {
            Column(Modifier.selectableGroup()) {
                if (options.size == 1) Text(options.single().second)
                else options.forEachIndexed { i, (_, name) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(i == chosen, role = Role.RadioButton) { chosen = i },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(i == chosen, onClick = null)
                        Text(name)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { export(false) }) { Text(stringResource(R.string.save)) }
            TextButton(onClick = { export(true) }) { Text(stringResource(R.string.share)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Shows the progress of an export and hands over the result. */
@Composable
fun ExportHost(viewModel: ExportViewModel, snackbars: SnackbarHostState) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val choosePlace = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PdfStore.TYPE), viewModel::saveTo)

    ShowNotice(notice, snackbars) { viewModel.notice.value = null }
    progress?.let { WorkingDialog(stringResource(R.string.export_working), it, viewModel::cancel) }
    LaunchedEffect(ready) {
        val result = ready ?: return@LaunchedEffect
        viewModel.ready.value = null
        if (!result.share) {
            choosePlace.launch(result.file.name)
            return@LaunchedEffect
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", result.file)
        val send = Intent(Intent.ACTION_SEND).setType(result.type).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null))
    }
}

/** Only the button closes it, as a palm on the screen could otherwise cancel the work. */
@Composable
private fun WorkingDialog(title: String, progress: ExportProgress, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(title) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (progress.of > 1) {
                LinearProgressIndicator({ progress.done / progress.of.toFloat() }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.export_progress, progress.done, progress.of))
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    },
    confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    properties = DialogProperties(dismissOnClickOutside = false),
)
