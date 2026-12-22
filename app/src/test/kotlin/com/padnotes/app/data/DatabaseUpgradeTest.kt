package com.padnotes.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.ink.testStroke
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

    /** Builds a database exactly as version 1 of the app did, from its recorded schema. */
    private fun version1(fill: SQLiteDatabase.() -> Unit) {
        val schema = JSONObject(File("schemas/com.padnotes.app.data.PadDatabase/1.json").readText()).getJSONObject("database")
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
            db.version = 1
        }
    }

    @Test
    fun `the page of version 1 becomes a notebook with all its ink`() = runBlocking {
        val strokes = List(3) { i -> StrokeCodec.encode("p", testStroke("s$i", i.toLong()) { 100f + i * 50 }, time = 5) }
        version1 {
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
        version1 { }
        val database = openPadDatabase(context, "old.db")
        assertTrue(LibraryRepository(database).notebooks.first().isEmpty())
        database.close()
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
