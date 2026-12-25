package com.padnotes.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ink.testStroke
import com.padnotes.app.pdf.PdfRef
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DatabaseUpgradeTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val file = context.getDatabasePath("old.db")

    /** Builds a database exactly as an older version of the app did, from its recorded schema. */
    private fun build(version: Int, fill: SQLiteDatabase.() -> Unit) {
        val schema = JSONObject(File("schemas/com.padnotes.app.data.PadDatabase/$version.json").readText()).getJSONObject("database")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                fun sql(from: JSONObject) = from.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName"))
                db.execSQL(sql(entity))
                entity.optJSONArray("indices")?.let { for (k in 0 until it.length()) db.execSQL(sql(it.getJSONObject(k))) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.fill()
            db.version = version
        }
    }

    @Test
    fun `the page of version 1 becomes a notebook with all its ink`() = runBlocking {
        val strokes = List(3) { i -> StrokeCodec.encode("p", testStroke("s$i", i.toLong()) { 100f + i * 50 }, time = 5) }
        build(1) {
            execSQL("INSERT INTO page VALUES ('p', 1000, 1414, 11, 22)")
            for (s in strokes) {
                execSQL(
                    "INSERT INTO stroke VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf<Any>(s.id, s.pageId, s.zOrder, s.brushFamily, s.colorArgb, s.size, s.epsilon, s.points, s.minX, s.minY, s.maxX, s.maxY, s.formatVersion, s.createdAt),
                )
            }
        }
        val database = openPadDatabase(context, "old.db")
        try {
            val notebook = LibraryRepository(database).notebooks.first().single()
            assertEquals("My notes", notebook.title)
            assertEquals("p", notebook.coverPageId)
            assertEquals(22, notebook.updatedAt)
            val stored = database.pages().strokes(database.pages().strokeIds("p"))
            assertEquals(listOf("s0", "s1", "s2"), stored.map { it.id })
            stored.zip(strokes).forEach { (new, old) -> assertArrayEquals(old.points, new.points) }

            val pages = PageRepository(database.pages(), CoroutineScope(SupervisorJob()), Dispatchers.IO)
            val page = pages.load("p")!!
            assertEquals(3, page.strokes.size)
            assertEquals(PaperTemplate.BLANK, page.template)

            // The stroke table must still follow the rebuilt page table.
            val library = LibraryRepository(database)
            library.trashNotebook(notebook.id)
            library.eraseNotebook(notebook.id)
            assertTrue(database.pages().strokeIds("p").isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun `an unused version 1 gives an empty library`() = runBlocking {
        build(1) { }
        val database = openPadDatabase(context, "old.db")
        assertTrue(LibraryRepository(database).notebooks.first().isEmpty())
        database.close()
    }

    @Test
    fun `notes of version 2 are unchanged and new pages can show a PDF`() = runBlocking {
        val strokes = List(3) { i -> StrokeCodec.encode("p", testStroke("s$i", i.toLong()) { 100f + i * 50 }, time = 5) }
        build(2) {
            execSQL("INSERT INTO notebook VALUES ('n', NULL, 'Physics', 1, 'p', 1, 2, NULL)")
            execSQL("INSERT INTO page VALUES ('p', 'n', 0, 1000, 1414, 'grid', 11, 22, NULL)")
            execSQL("INSERT INTO page VALUES ('q', 'n', 1, 1000, 1414, 'ruled', 11, 22, 33)")
            for (s in strokes) {
                execSQL(
                    "INSERT INTO stroke VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf<Any>(s.id, s.pageId, s.zOrder, s.brushFamily, s.colorArgb, s.size, s.epsilon, s.points, s.minX, s.minY, s.maxX, s.maxY, s.formatVersion, s.createdAt),
                )
            }
        }
        val database = openPadDatabase(context, "old.db")
        try {
            val library = LibraryRepository(database)
            assertEquals("Physics", library.notebooks.first().single().title)
            assertEquals(PageEntity("p", "n", 0, 1000f, 1414f, "grid", 11, 22, null), library.pages("n").single())
            assertEquals("q", library.trashedPages.first().single().id)
            val stored = database.pages().strokes(database.pages().strokeIds("p"))
            stored.zip(strokes).forEach { (new, old) -> assertArrayEquals(old.points, new.points) }
            assertEquals(3, stored.size)
            val added = library.createPdfNotebook("Slides", AssetEntity("a", "00", "application/pdf", "Slides", 1, 1), listOf(PageSize(1414f, 1000f)))
            assertEquals(PdfRef("a", 0), library.pages(added).single().pdf)
        } finally {
            database.close()
        }
    }

    @Test
    fun `notes of version 3 are unchanged and their text can be stored`() = runBlocking {
        build(3) {
            execSQL("INSERT INTO notebook VALUES ('n', NULL, 'Slides', 0, 'p', 1, 2, NULL)")
            execSQL("INSERT INTO asset VALUES ('a', '00', 'application/pdf', 'Slides', 1, 1)")
            execSQL("INSERT INTO page VALUES ('p', 'n', 0, 1000, 1414, 'grid', 11, 22, NULL, 'a', 7)")
        }
        val database = openPadDatabase(context, "old.db")
        try {
            val library = LibraryRepository(database)
            assertEquals(PageEntity("p", "n", 0, 1000f, 1414f, "grid", 11, 22, null, "a", 7), library.pages("n").single())
            assertEquals(listOf(UnreadPage("p", 22)), database.texts().observeUnread("en").first())
            val line = TextLineEntity(1, "p", 5, "Hello", "hello", 1f, 2f, 3f, 4f)
            database.texts().store(PageTextEntity("p", "en", 22), listOf(line))
            assertEquals(listOf(line), database.texts().lines("p"))
            assertTrue(database.texts().observeUnread("en").first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun `a damaged file is kept aside and reported`() = runBlocking {
        file.parentFile!!.mkdirs()
        val damaged = ByteArray(8_192) { (it * 7).toByte() }
        file.writeBytes(damaged)
        var reported = false
        val database = openPadDatabase(context, "old.db") { reported = true }
        assertTrue(LibraryRepository(database).notebooks.first().isEmpty())
        database.close()
        assertTrue(reported)
        val kept = file.parentFile!!.listFiles { _, name -> name.startsWith("old.db.damaged-") }!!.single()
        assertArrayEquals(damaged, kept.readBytes())
    }
}
