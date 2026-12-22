package com.padnotes.app.ui.pdf

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padnotes.app.R
import com.padnotes.app.data.Documents
import com.padnotes.app.paint.Gallery
import com.padnotes.app.pdf.ExportTarget
import com.padnotes.app.pdf.Exporter
import com.padnotes.app.ui.common.Notice
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How far an export is. [of] is 0 while that is not known. */
data class ExportProgress(val done: Int = 0, val of: Int = 0)

/** A finished file, to be shared, or else to be saved where the user chooses. */
class Exported(val file: File, val share: Boolean) {
    val isPicture get() = file.extension == "png"
    val type get() = if (isPicture) "image/png" else "application/pdf"
}

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val exporter: Exporter,
    private val gallery: Gallery,
    private val documents: Documents,
) : ViewModel() {
    val progress = MutableStateFlow<ExportProgress?>(null)
    val ready = MutableStateFlow<Exported?>(null)
    val notice = MutableStateFlow<Notice?>(null)

    private var working: Job? = null

    /** Waits for the user to choose a place. */
    private var toSave: File? = null

    fun start(target: ExportTarget, share: Boolean) {
        if (working?.isActive == true) return
        progress.value = ExportProgress()
        working = viewModelScope.launch {
            attempt {
                val file = exporter.export(target) { done, of -> progress.value = ExportProgress(done, of) }
                val result = Exported(file, share)
                if (result.isPicture && !share) {
                    withContext(Dispatchers.IO) { gallery.savePicture(file) }
                    notice.value = Notice(R.string.exported_picture)
                } else {
                    if (!share) toSave = file
                    ready.value = result
                }
            }
            progress.value = null
        }
    }

    fun cancel() {
        working?.cancel()
        progress.value = null
    }

    /** Null if the user changed their mind. */
    fun saveTo(uri: Uri?) {
        val file = toSave
        toSave = null
        if (uri == null) return
        viewModelScope.launch {
            attempt {
                withContext(Dispatchers.IO) {
                    // The system may have ended the app while the user was choosing.
                    if (file == null) {
                        documents.delete(uri)
                        error("The file to save is gone")
                    }
                    documents.write(file, uri)
                }
                notice.value = Notice(R.string.exported)
            }
        }
    }

    private suspend fun attempt(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ExportViewModel", "Could not export", e)
            notice.value = Notice(R.string.export_failed, lasting = true)
        }
    }
}
