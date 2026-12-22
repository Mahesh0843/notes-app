package com.padnotes.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.padnotes.app.BuildConfig
import com.padnotes.app.R

@Composable
fun HomeScreen(onOpenPage: () -> Unit, onOpenDiagnostics: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.app_name),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall,
        )
        Text(
            stringResource(R.string.home_status, BuildConfig.VERSION_NAME),
            Modifier.widthIn(max = 420.dp),
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOpenPage) { Text(stringResource(R.string.open_page)) }
        TextButton(onClick = onOpenDiagnostics) { Text(stringResource(R.string.open_diagnostics)) }
    }
}
