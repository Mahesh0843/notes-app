package com.padnotes.app.ui.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.padnotes.app.R
import com.padnotes.app.diagnostics.DeviceFacts
import com.padnotes.app.diagnostics.DiagnosticsState
import com.padnotes.app.diagnostics.MotionReading
import com.padnotes.app.diagnostics.buildReport
import com.padnotes.app.diagnostics.liveLines
import com.padnotes.app.diagnostics.readDeviceFacts
import com.padnotes.app.diagnostics.seenLines
import kotlinx.coroutines.delay

@Composable
fun DiagnosticsScreen(viewModel: DiagnosticsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val facts = rememberDeviceFacts()
    var penView by remember { mutableStateOf<PenTestView?>(null) }

    BackHandler(onBack = onBack)
    DisposableEffect(viewModel) {
        viewModel.recording = true
        onDispose { viewModel.recording = false }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        TopBar(
            onBack = onBack,
            onClear = {
                viewModel.clear()
                penView?.clear()
            },
            report = { buildReport(viewModel.state.value, facts) },
        )
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = 8.dp)) {
            if (maxWidth > maxHeight) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TestPad(state.latest == null, viewModel::onMotion, { penView = it }, Modifier.weight(3f))
                    Readout(state, facts, Modifier.weight(2f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TestPad(state.latest == null, viewModel::onMotion, { penView = it }, Modifier.weight(1f))
                    Readout(state, facts, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit, onClear: () -> Unit, report: () -> String) {
    val context = LocalContext.current
    var copies by remember { mutableIntStateOf(0) }
    var showCopied by remember { mutableStateOf(false) }
    LaunchedEffect(copies) {
        if (copies > 0) {
            showCopied = true
            delay(2_000)
            showCopied = false
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        Text(
            stringResource(R.string.diagnostics_title),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        TextButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
        Button(
            onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("PadNotes pen report", report()))
                copies++
            },
        ) {
            Text(stringResource(if (showCopied) R.string.report_copied else R.string.copy_report))
        }
    }
}

@Composable
private fun TestPad(
    showHint: Boolean,
    onReading: (MotionReading) -> Unit,
    onViewCreated: (PenTestView) -> Unit,
    modifier: Modifier,
) {
    val description = stringResource(R.string.pad_description)
    Box(
        modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        if (showHint) Text(stringResource(R.string.pad_hint), color = Color(0xFF5F5D5A))
        AndroidView(
            factory = { PenTestView(it, onReading).also(onViewCreated) },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = description },
        )
    }
}

@Composable
private fun Readout(state: DiagnosticsState, facts: DeviceFacts, modifier: Modifier) {
    val live = stringResource(R.string.section_live)
    val seen = stringResource(R.string.section_seen)
    val display = stringResource(R.string.section_display)
    val devices = stringResource(R.string.section_devices)
    val log = stringResource(R.string.section_log)
    val empty = stringResource(R.string.log_empty)
    LazyColumn(
        modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        section(live, state.liveLines())
        section(seen, state.seenLines())
        section(log, state.log.take(VISIBLE_LOG_LINES).ifEmpty { listOf(empty) })
        section(display, facts.display)
        section(devices, facts.inputDevices)
    }
}

/** The copied report has the whole log; the screen shows recent lines so later sections stay reachable. */
private const val VISIBLE_LOG_LINES = 40

private fun LazyListScope.section(title: String, lines: List<String>) {
    item {
        Text(
            title,
            Modifier.fillMaxWidth().padding(top = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    items(lines) { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
}

/** Re-read whenever the refresh rate changes or an input device, such as the pen, connects. */
@Composable
private fun rememberDeviceFacts(): DeviceFacts {
    val context = LocalContext.current
    val view = LocalView.current
    var facts by remember { mutableStateOf(readDeviceFacts(view.display)) }
    DisposableEffect(context, view) {
        val displays = context.getSystemService(DisplayManager::class.java)
        val inputs = context.getSystemService(InputManager::class.java)
        val listener = FactsListener { facts = readDeviceFacts(view.display) }
        displays.registerDisplayListener(listener, null)
        inputs.registerInputDeviceListener(listener, null)
        onDispose {
            displays.unregisterDisplayListener(listener)
            inputs.unregisterInputDeviceListener(listener)
        }
    }
    return facts
}

private class FactsListener(private val refresh: () -> Unit) :
    DisplayManager.DisplayListener, InputManager.InputDeviceListener {
    override fun onDisplayAdded(displayId: Int) = refresh()
    override fun onDisplayRemoved(displayId: Int) = refresh()
    override fun onDisplayChanged(displayId: Int) = refresh()
    override fun onInputDeviceAdded(deviceId: Int) = refresh()
    override fun onInputDeviceRemoved(deviceId: Int) = refresh()
    override fun onInputDeviceChanged(deviceId: Int) = refresh()
}
