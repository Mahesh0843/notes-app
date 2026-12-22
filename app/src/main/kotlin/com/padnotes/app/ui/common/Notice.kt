package com.padnotes.app.ui.common

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.padnotes.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow

/** A short message at the bottom of the screen, with an optional way back. */
class Notice(@param:StringRes val text: Int, val lasting: Boolean = false, val undo: (() -> Unit)? = null)

@Composable
fun ShowNotice(notice: Notice?, host: SnackbarHostState, onShown: () -> Unit) {
    if (notice == null) return
    val text = stringResource(notice.text)
    val undo = notice.undo?.let { stringResource(R.string.undo) }
    LaunchedEffect(notice) {
        val duration = if (notice.lasting) SnackbarDuration.Indefinite else SnackbarDuration.Long
        val result = host.showSnackbar(text, undo, withDismissAction = notice.lasting, duration = duration)
        if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
        onShown()
    }
}

/** Runs a change to the library. If it fails, for example because storage is full, the user is told. */
suspend fun MutableStateFlow<Notice?>.reportFailure(change: suspend () -> Unit) {
    try {
        change()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("PadNotes", "A change failed", e)
        value = Notice(R.string.action_failed)
    }
}
