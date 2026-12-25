package com.padnotes.app.recognition

import android.content.Context
import androidx.room.Room
import com.padnotes.app.HandLetters
import com.padnotes.app.data.LibraryRepository
import com.padnotes.app.data.PadDatabase
import com.padnotes.app.data.PageRepository
import com.padnotes.app.data.SettingsRepository
import com.padnotes.app.editor.Edit
import com.padnotes.app.editor.Nib
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ink.penStroke
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Everything but the recognition itself, which only runs on Android. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HandwritingSearchTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val database = Room.inMemoryDatabaseBuilder(context, PadDatabase::class.java).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var clock = 1_000_000L
    private val library = LibraryRepository(database) { clock }
    private val pages = PageRepository(database.pages(), scope, Dispatchers.IO) { clock }
    private val settings = SettingsRepository(context.getSharedPreferences("test", Context.MODE_PRIVATE))
    private val search = Search(library, database.texts())

    /** Knows the text of a stroke by its name. */
    private class NamedReader : HandwritingReader {
        var ready = emptySet<String>()
        var offline = false
        var broken = false
        val read = ArrayList<String>()
        val others = HashMap<String, List<String>>()

        override suspend fun isReady(language: String) = language in ready
        override suspend fun download(language: String) {
            if (offline) throw IOException("offline")
            ready = ready + language
        }
        override suspend fun removeOthers(keep: String?) {
            ready = ready.filterTo(HashSet()) { it == keep }
        }
        override suspend fun read(language: String, line: InkLine, before: String): List<String> {
            if (broken) throw IOException("broken")
            val text = line.strokes.map { it.id.substringBefore('#') }.distinct().joinToString(" ")
            synchronized(read) { read += "$language:$text<$before" }
            return listOf(text) + others[text].orEmpty()
        }
    }

    private val reader = NamedReader()
    private val index = HandwritingIndex(database.pages(), database.texts(), reader, settings, scope, { clock }, rest = 90)

    @After
    fun close() {
        scope.cancel()
        database.close()
    }

    private fun strokes(pageId: String, text: String, line: Float, nib: Nib = Nib.PEN_MEDIUM) =
        HandLetters.write(text, 100f, line)
            .mapIndexed { i, (xs, ys) -> penStroke("$text#$i-$line-$pageId", line.toLong() * 1000 + i, xs, ys, nib) }

    private suspend fun write(pageId: String, text: String, line: Float, nib: Nib = Nib.PEN_MEDIUM) {
        clock += 10
        pages.save(pageId, Edit(added = strokes(pageId, text, line, nib)))
        pages.flush()
        clock += 1_000
    }

    private suspend fun allRead() = withTimeout(10_000) {
        do {
            delay(60) // The database tells of changes a moment later.
            index.state.first { it == IndexState.Reading(0) }
        } while (database.texts().observeUnread("${settings.settings.value.handwriting}/1").first().isNotEmpty())
    }

    private suspend fun find(query: String) = search.find(query).first()

    @Test
    fun `written words are found on their page with their place`() = runBlocking {
        val physics = library.createNotebook("Physics", PaperTemplate.RULED)
        val one = library.pages(physics).single().id
        val two = library.addPage(one)
        write(one, "the energy of light", 200f)
        write(two, "good things", 400f)
        write(two, "need more energy", 500f)
        write(two, "energy", 600f, Nib.HIGHLIGHTER)
        index.start()
        assertTrue(find("energy").pages.isEmpty())
        index.setLanguage("en-US")
        allRead()

        val found = find("ENERGY").pages
        assertEquals(listOf(one to 1, two to 2), found.map { it.pageId to it.number })
        assertEquals("the energy of light", found[0].lines.single().text)
        assertEquals("the highlighter is not read", "need more energy", found[1].lines.single().text)
        val area = found[1].areas.single()
        assertTrue("$area", area.left in 95f..105f && area.top in 465f..480f && area.bottom in 505f..520f)
        assertTrue("the line before helps", "en-US:need more energy<good things" in reader.read)

        assertEquals(listOf(two), find("things energy").pages.map { it.pageId })
        assertEquals("a part of a word", listOf(one, two), find("nerg").pages.map { it.pageId })
        assertEquals("a word may be in the title", 2, find("physics energy").pages.size)
        assertEquals(listOf("Physics"), find("phys").notebooks.map { it.title })
        assertTrue(find("phys").pages.isEmpty())
        assertTrue(find("energy moon").pages.isEmpty())
        assertTrue("signs have no meaning", find("%").pages.isEmpty() && find("e_e").pages.isEmpty())

        library.trashPage(one)
        assertEquals(listOf(two to 1), find("energy").pages.map { it.pageId to it.number })
        library.trashNotebook(physics)
        assertEquals(SearchResults(), find("energy"))
    }

    @Test
    fun `other likely readings are searched too`() = runBlocking {
        val page = library.pages(library.createNotebook("Notes", PaperTemplate.BLANK)).single().id
        reader.others["clear"] = listOf("dear", "Résumé")
        write(page, "clear", 200f)
        index.start()
        index.setLanguage("en-US")
        allRead()
        assertEquals("clear", find("dear").pages.single().lines.single().text)
        assertEquals(1, find("resume").pages.size)
        assertEquals("not across two readings", 0, find("clear dear x").pages.size)
    }

    @Test
    fun `after a change only the changed lines are read again`() = runBlocking {
        val page = library.pages(library.createNotebook("Notes", PaperTemplate.BLANK)).single().id
        write(page, "good things", 200f)
        write(page, "the light", 300f)
        index.start()
        index.setLanguage("en-US")
        allRead()
        assertEquals(2, reader.read.size)
        write(page, "one more", 400f)
        allRead()
        assertEquals(listOf("en-US:one more<the light"), reader.read.drop(2))
        assertEquals(1, find("things").pages.size)

        clock += 10
        pages.save(page, Edit(removed = strokes(page, "good things", 200f)))
        pages.flush()
        clock += 1_000
        allRead()
        assertTrue(find("things").pages.isEmpty())
        assertEquals(1, find("light").pages.size)
        assertEquals(3, reader.read.size)
    }

    @Test
    fun `a page is not read while it is being written`() = runBlocking {
        val page = library.pages(library.createNotebook("Notes", PaperTemplate.BLANK)).single().id
        index.start()
        index.setLanguage("en-US")
        clock += 1_000
        allRead()
        pages.save(page, Edit(added = strokes(page, "good", 200f)))
        pages.flush()
        delay(400)
        assertTrue(reader.read.isEmpty())
        assertEquals(IndexState.Reading(1), index.state.value)
        clock += 100
        allRead()
        assertEquals(1, find("good").pages.size)
    }

    @Test
    fun `the download can fail and be tried again, and everything can be turned off`() = runBlocking {
        val page = library.pages(library.createNotebook("Notes", PaperTemplate.BLANK)).single().id
        write(page, "good", 200f)
        reader.offline = true
        index.start()
        index.setLanguage("te")
        withTimeout(5_000) { index.state.first { it == IndexState.Failed } }
        reader.offline = false
        index.tryAgain()
        allRead()
        assertEquals(1, find("good").pages.size)

        index.setLanguage("en-US")
        withTimeout(5_000) { while (reader.read.size < 2) delay(20) }
        allRead()
        assertEquals("only one language is kept", setOf("en-US"), reader.ready)

        index.setLanguage(null)
        withTimeout(5_000) { while (reader.ready.isNotEmpty()) delay(20) }
        assertEquals(IndexState.Off, index.state.value)
        assertTrue(find("good").pages.isEmpty())
        assertNull(database.texts().readerOf(page))
    }

    @Test
    fun `reading continues after a restart`() = runBlocking {
        val page = library.pages(library.createNotebook("Notes", PaperTemplate.BLANK)).single().id
        write(page, "good", 200f)
        settings.change { copy(handwriting = "en-US") }
        val again = SettingsRepository(context.getSharedPreferences("test", Context.MODE_PRIVATE))
        assertEquals("en-US", again.settings.value.handwriting)
        index.start()
        allRead()
        assertEquals(1, find("good").pages.size)
    }

    @Test
    fun `a reader that always fails is reported`() = runBlocking {
        val first = library.pages(library.createNotebook("Notes", PaperTemplate.BLANK)).single().id
        write(first, "good", 200f)
        repeat(3) { write(library.addPage(first), "light", 200f) }
        reader.broken = true
        index.start()
        index.setLanguage("en-US")
        withTimeout(5_000) { index.state.first { it == IndexState.Failed } }
        reader.broken = false
        index.tryAgain()
        allRead()
        assertEquals(3, find("light").pages.size)
        assertEquals(1, find("good").pages.size)
    }

    @Test
    fun `text is compared without capitals and accents but with Indian vowels`() {
        assertEquals("resume uber", folded("Résumé ÜBER"))
        assertEquals("हिन्दी", folded("हिन्दी"))
        assertEquals("తెలుగు", folded("తెలుగు"))
        assertEquals(listOf("a", "b"), wordsOf("  A b a "))
    }

    @Test
    fun `erasing a page erases what was read`() = runBlocking {
        val page = library.pages(library.createNotebook("Notes", PaperTemplate.BLANK)).single().id
        write(page, "good", 200f)
        index.start()
        index.setLanguage("en-US")
        allRead()
        library.trashPage(page)
        library.erasePage(page)
        assertTrue(database.texts().lines(page).isEmpty())
        assertNull(database.texts().readerOf(page))
    }
}
