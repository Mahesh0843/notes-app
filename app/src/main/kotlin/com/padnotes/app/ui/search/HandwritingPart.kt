package com.padnotes.app.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.recognition.IndexState
import com.padnotes.app.recognition.LANGUAGES
import com.padnotes.app.ui.common.ChoiceDialog
import java.util.Locale

/** Turns the reading of handwriting on and off, and tells how far it is. */
@Composable
fun HandwritingPart(viewModel: SearchViewModel, modifier: Modifier = Modifier) {
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    val used by viewModel.language.collectAsStateWithLifecycle()
    var chosen by rememberSaveable(used) { mutableStateOf(used) }
    var choosing by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.handwriting_title),
            Modifier.padding(top = 24.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        if (reading == IndexState.Off) {
            Explanation(stringResource(R.string.handwriting_offer))
            Explanation(stringResource(R.string.handwriting_privacy))
        } else {
            Progress(reading)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { choosing = true }) { Text(nameOf(chosen)) }
            when (reading) {
                IndexState.Off -> Button(onClick = { viewModel.turnOn(chosen) }) { Text(stringResource(R.string.handwriting_turn_on)) }
                IndexState.Failed -> Button(onClick = viewModel::tryAgain) { Text(stringResource(R.string.handwriting_try_again)) }
                else -> Unit
            }
            if (reading != IndexState.Off) TextButton(onClick = viewModel::turnOff) { Text(stringResource(R.string.handwriting_turn_off)) }
        }
    }

    if (choosing) {
        ChoiceDialog(
            stringResource(R.string.handwriting_language),
            remember { LANGUAGES.map { it to nameOf(it) } },
            chosen,
            onDismiss = { choosing = false },
        ) {
            chosen = checkNotNull(it)
            if (reading != IndexState.Off) viewModel.turnOn(chosen)
        }
    }
}

@Composable
fun Progress(reading: IndexState) {
    val text = when (reading) {
        IndexState.Off -> return
        IndexState.Downloading -> stringResource(R.string.handwriting_downloading)
        IndexState.Failed -> stringResource(R.string.handwriting_failed)
        is IndexState.Reading -> if (reading.pagesLeft == 0) {
            stringResource(R.string.handwriting_ready)
        } else {
            pluralStringResource(R.plurals.handwriting_reading, reading.pagesLeft, reading.pagesLeft)
        }
    }
    val failed = reading == IndexState.Failed
    Text(
        text,
        // Not while pages are counted down, which would never stop talking.
        if (reading is IndexState.Reading) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (reading == IndexState.Downloading) LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
private fun Explanation(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun nameOf(language: String) = Locale.forLanguageTag(language).displayName
