package com.padnotes.app

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.padnotes.app.editor.PaperTemplate
import com.padnotes.app.recognition.IndexState
import com.padnotes.app.recognition.LANGUAGES
import com.padnotes.app.recognition.MlKitReader
import com.padnotes.app.recognition.PenPath
import com.padnotes.app.recognition.findLines
import com.padnotes.app.recognition.folded
import com.padnotes.app.ui.editor.EditorViewModel
import com.padnotes.app.ui.library.LibraryViewModel
import com.padnotes.app.ui.search.SearchViewModel
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** With the real text recognition, which needs the internet for its first download. */
@RunWith(AndroidJUnit4::class)
class SearchOnDeviceTest {
    @get:Rule(order = 0)
    val emptyLibrary = EmptyLibrary()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val hand by lazy { TabletHand(compose) }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val editor get() = ViewModelProvider(compose.activity)[EditorViewModel::class.java]
    private val search get() = ViewModelProvider(compose.activity)[SearchViewModel::class.java]

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command))
            .use { it.readBytes().decodeToString().trim() }

    private fun airplaneMode(on: Boolean) {
        shell("cmd connectivity airplane-mode " + if (on) "enable" else "disable")
        assertEquals(if (on) "enabled" else "disabled", shell("cmd connectivity airplane-mode"))
    }

    @After
    fun online() = airplaneMode(false)

    private fun note(text: String) = Log.i("PadNotesTest", text)

    private fun awaitText(text: String, time: Long = 10_000) =
        compose.waitUntil(time) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun awaitRead(pageCount: Int) = compose.waitUntil(120_000) {
        check(search.reading.value != IndexState.Failed) { "The reading failed" }
        search.reading.value == IndexState.Reading(0) && stored("SELECT COUNT(*) FROM page_text t JOIN page p ON p.id = t.pageId AND p.updatedAt = t.sourceUpdatedAt") == listOf("$pageCount")
    }

    private fun stored(query: String): List<String> =
        SQLiteDatabase.openDatabase(
            context.getDatabasePath("padnotes.db").path, null, SQLiteDatabase.OPEN_READONLY,
        ).use { db -> db.rawQuery(query, null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } } }

    /** At the given line of the page, in page units. */
    private fun write(text: String, line: Float) {
        compose.waitUntil(10_000) { editor.state.value.page != null && hand.find(compose.activity.window.decorView)?.width.let { it != null && it > 0 } }
        val before = editor.state.value.page!!.editor.document.strokes.size
        val v = editor.position.viewport!!
        val strokes = HandLetters.write(text, 200f, line, height = 22f)
        for ((xs, ys) in strokes) hand.write(FloatArray(xs.size) { v.toViewX(xs[it]) }, FloatArray(ys.size) { v.toViewY(ys[it]) })
        compose.waitUntil(10_000) { editor.state.value.page!!.editor.document.strokes.size == before + strokes.size }
    }

    private fun type(query: String) {
        compose.onAllNodesWithText("Clear search").fetchSemanticsNodes().firstOrNull()?.let { compose.onNodeWithText("Clear search").performClick() }
        compose.onNode(hasSetTextAction()).performTextInput(query)
    }

    private fun Bitmap.yellow(x: Float, y: Float): Boolean {
        val v = editor.position.viewport!!
        val place = IntArray(2).also(hand.surface::getLocationOnScreen)
        val color = getPixel((v.toViewX(x) + place[0]).toInt(), (v.toViewY(y) + place[1]).toInt())
        return Color.blue(color) < 210 && Color.red(color) > 230
    }

    @Test
    fun handwritingIsFoundEvenInAirplaneMode() {
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[LibraryViewModel::class.java].create("Physics", PaperTemplate.BLANK) {}
        }
        awaitText("Physics")
        compose.onNodeWithText("Physics").performClick()
        write("the energy of light", 300f)
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithContentDescription("Search").performClick()
        type("energy")
        awaitText("Nothing found.")
        val start = System.currentTimeMillis()
        compose.onNodeWithText("Turn on").performClick()
        awaitRead(1)
        note("download and first page: ${System.currentTimeMillis() - start} ms")
        note("read: " + stored("SELECT searchable FROM text_line").joinToString(" / ").replace('\n', '|'))
        awaitText("Physics · page 1")
        hand.screenshot("search-1-found")

        airplaneMode(true)
        compose.onNodeWithText("Physics · page 1").performClick()
        compose.waitUntil(10_000) { editor.state.value.page != null }
        val marked = hand.screenshot("search-2-page")
        assertTrue("the line is not marked", marked.yellow(195f, 290f))
        assertTrue("too much is marked", !marked.yellow(195f, 200f) && !marked.yellow(195f, 400f))
        write("good things happen", 420f)
        assertTrue("the mark stays while writing", !hand.screenshot("search-3-written").yellow(195f, 290f))
        compose.onNodeWithText("Back").performClick()
        type("happen")
        awaitRead(1)
        note("read offline: " + stored("SELECT searchable FROM text_line").joinToString(" / ").replace('\n', '|'))
        awaitText("Physics · page 1")
        hand.screenshot("search-4-offline")

        // A new start of the app must not need the internet either.
        val reader = MlKitReader(context, Executors.newSingleThreadExecutor())
        val texts = listOf("we all learn by reading", "then write it down again", "the sun is a star", "no more tea in the pot")
        runBlocking {
            assertTrue(reader.isReady("en-US"))
            var right = 0
            for (text in texts) {
                val paths = HandLetters.write(text, 100f, 200f, height = 14f).mapIndexed { i, (xs, ys) -> PenPath("$i", xs, ys) }
                val from = System.nanoTime()
                val readings = reader.read("en-US", findLines(paths).single(), before = "")
                note("\"$text\" read as $readings in ${(System.nanoTime() - from) / 1_000_000} ms")
                if (readings.any { folded(it) == text }) right++
            }
            assertTrue("only $right of ${texts.size} are right", right >= 2)
        }
        val files = context.dataDir.walk().filter { it.isFile && it.length() > 1_000_000 }.toList()
        note("files: " + files.joinToString { "${it.relativeTo(context.dataDir)} ${it.length() / 1_000_000} MB" })
        compose.onNodeWithText("Clear search").performClick()
        compose.onNodeWithText("Turn off").performClick()
        awaitText("Turn on")
        compose.waitUntil(20_000) { runBlocking { !reader.isReady("en-US") } && stored("SELECT id FROM text_line").isEmpty() }
        for (language in LANGUAGES) DigitalInkRecognitionModelIdentifier.fromLanguageTag(language) ?: error("$language is unknown")
    }
}
