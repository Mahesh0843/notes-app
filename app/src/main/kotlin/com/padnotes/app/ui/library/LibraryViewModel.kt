package com.padnotes.app.ui.library

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padnotes.app.R
import com.padnotes.app.data.DatabaseHealth
import com.padnotes.app.data.Documents
import com.padnotes.app.data.FolderEntity
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.NotebookSummary
import com.padnotes.app.data.Thumbnails
import com.padnotes.app.data.TrashedPage
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.pdf.PasswordNeeded
import com.padnotes.app.pdf.PdfStore
import com.padnotes.app.ui.common.Notice
import com.padnotes.app.ui.common.reportFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the library shows. */
sealed interface Section {
    data object All : Section
    data object Favorites : Section
    data object Trash : Section
    data class Folder(val id: String) : Section
}

data class Library(
    val folders: List<FolderEntity>,
    val notebooks: List<NotebookSummary>,
    val trashedNotebooks: List<NotebookSummary>,
    val trashedPages: List<TrashedPage>,
) {
    val trashIsEmpty get() = trashedNotebooks.isEmpty() && trashedPages.isEmpty()

    /** The notebooks of a section. A folder that no longer exists is shown as all notes. */
    fun notebooksIn(section: Section) = when (section) {
        Section.All -> notebooks
        Section.Favorites -> notebooks.filter { it.favorite }
        Section.Trash -> trashedNotebooks
        is Section.Folder -> notebooks.filter { it.folderId == section.id }
    }
}

/** What is happening to a PDF that is being added. */
sealed interface PdfImport {
    data object Working : PdfImport
    class Locked(val uri: Uri, val wrong: Boolean) : PdfImport
    data object Failed : PdfImport
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val pdfs: PdfStore,
    private val documents: Documents,
    val thumbnails: Thumbnails,
    health: DatabaseHealth,
) : ViewModel() {
    val notice = MutableStateFlow<Notice?>(null)
    val section = MutableStateFlow<Section>(Section.All)

    /** Null while loading. */
    val content: StateFlow<Library?> =
        combine(library.folders, library.notebooks, library.trashedNotebooks, library.trashedPages, ::Library)
            .orReport().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            health.damaged.collect {
                if (it) notice.value = Notice(R.string.database_damaged, lasting = true)
                health.damaged.value = false
            }
        }
    }

    private fun <T> Flow<T>.orReport() = catch { notice.reportFailure { throw it } }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch { notice.reportFailure(action) }
    }

    /** New notebooks go where the user is looking. */
    fun create(title: String, template: PaperTemplate, onCreated: (String) -> Unit) = change {
        val here = section.value
        val id = library.createNotebook(title, template, (here as? Section.Folder)?.id, favorite = here == Section.Favorites)
        onCreated(id)
    }

    // PDFs

    val pdfImport = MutableStateFlow<PdfImport?>(null)

    /** The notebook that was just made from a PDF and should be opened. */
    val imported = MutableStateFlow<String?>(null)

    private var importing: Job? = null

    /** Copies a PDF from another app, so that it stays even if the original is deleted. */
    fun importPdf(uri: Uri, password: String? = null) {
        importing?.cancel()
        pdfImport.value = PdfImport.Working
        val here = section.value
        importing = viewModelScope.launch {
            try {
                val title = withContext(Dispatchers.IO) { documents.nameOf(uri) }
                imported.value = pdfs.import(title, password, (here as? Section.Folder)?.id, favorite = here == Section.Favorites) {
                    documents.open(uri)
                }
                pdfImport.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: PasswordNeeded) {
                pdfImport.value = PdfImport.Locked(uri, e.wrong)
            } catch (e: Exception) {
                Log.e("LibraryViewModel", "Could not add a PDF", e)
                pdfImport.value = PdfImport.Failed
            }
        }
    }

    fun cancelImport() {
        importing?.cancel()
        pdfImport.value = null
    }

    fun rename(id: String, title: String) = change { library.renameNotebook(id, title) }

    fun setFavorite(id: String, favorite: Boolean) = change { library.setFavorite(id, favorite) }

    fun moveToFolder(id: String, folderId: String?) = change { library.moveToFolder(id, folderId) }

    fun trash(id: String) = change {
        library.trashNotebook(id)
        notice.value = Notice(R.string.notebook_trashed) { restoreNotebook(id) }
    }

    fun restoreNotebook(id: String) = change { library.restoreNotebook(id) }

    fun restorePage(id: String) = change { library.restorePage(id) }

    fun eraseNotebook(id: String) = change {
        thumbnails.forget(library.eraseNotebook(id))
        pdfs.clean()
    }

    fun erasePage(id: String) = change {
        library.erasePage(id)
        thumbnails.forget(listOf(id))
        pdfs.clean()
    }

    /** Erases what the user saw when confirming, not what may have been added since. */
    fun emptyTrash(seen: Library) = change {
        seen.trashedNotebooks.forEach { thumbnails.forget(library.eraseNotebook(it.id)) }
        seen.trashedPages.forEach {
            library.erasePage(it.id)
            thumbnails.forget(listOf(it.id))
        }
        pdfs.clean()
    }

    fun createFolder(name: String) = change { section.value = Section.Folder(library.createFolder(name)) }

    fun renameFolder(id: String, name: String) = change { library.renameFolder(id, name) }

    fun deleteFolder(id: String) = change {
        library.deleteFolder(id)
        section.value = Section.All
    }
}
