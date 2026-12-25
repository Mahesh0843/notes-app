package com.padnotes.app.recognition

import com.padnotes.app.data.FoundLine
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.NotebookSummary
import com.padnotes.app.data.TextDao
import com.padnotes.app.editor.Area
import java.text.Normalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** A page on which the search found something. */
data class FoundPage(
    val pageId: String,
    val notebookId: String,
    val notebookTitle: String,
    val number: Int,
    val updatedAt: Long,
    val width: Float,
    val lines: List<FoundLine>,
) {
    val areas get() = lines.map { Area(it.left, it.top, it.right, it.bottom) }
}

data class SearchResults(val notebooks: List<NotebookSummary> = emptyList(), val pages: List<FoundPage> = emptyList())

/** Text as it is compared: without capitals and without the accents of Latin letters. */
fun folded(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "").let { Normalizer.normalize(it, Normalizer.Form.NFC) }

// Not all combining marks: in Hindi or Telugu, for example, these are the vowels.
private val ACCENTS = Regex("[\\u0300-\\u036f]")

fun wordsOf(query: String): List<String> = folded(query).split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()

class Search(private val library: LibraryRepository, private val texts: TextDao) {
    /** What contains all words of the [query]. Words may be parts of longer ones. Stays up to date. */
    fun find(query: String): Flow<SearchResults> {
        val words = wordsOf(query)
        require(words.isNotEmpty())
        val written = combine(words.map { texts.observeLinesWith(pattern(it)) }) { it.toList() }
        return combine(library.notebooks, written) { notebooks, linesOfWord ->
            SearchResults(
                notebooks.filter { notebook -> folded(notebook.title).let { title -> words.all { it in title } } },
                pagesWith(words, linesOfWord),
            )
        }
    }

    /** A word may also be in the title, so that "physics energy" finds the energy in the physics notes. */
    private fun pagesWith(words: List<String>, linesOfWord: List<List<FoundLine>>): List<FoundPage> {
        val pagesOfWord = linesOfWord.map { lines -> lines.mapTo(HashSet()) { it.pageId } }
        return linesOfWord.flatten().distinctBy { it.id }.groupBy { it.pageId }.values.filter { lines ->
            val title = folded(lines.first().notebookTitle)
            words.indices.all { lines.first().pageId in pagesOfWord[it] || words[it] in title }
        }.map { lines ->
            val first = lines.first()
            FoundPage(
                first.pageId, first.notebookId, first.notebookTitle, first.pageNumber, first.pageUpdatedAt, first.pageWidth,
                lines.sortedBy { it.top },
            )
        }.sortedWith(compareByDescending<FoundPage> { it.lines.first().notebookUpdatedAt }.thenBy { it.notebookId }.thenBy { it.number })
    }

    private fun pattern(word: String) = "%" + word.replace(Regex("[%_\\\\]")) { "\\" + it.value } + "%"
}
