package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.padnotes.app.ui.paint.texts
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LearnTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun store() = PaintingStore(folder.root, CoroutineScope(SupervisorJob() + Dispatchers.IO), Dispatchers.IO)

    /** The sheets in build/screenshots are for looking at. */
    @Test
    fun `every step of a lesson has a sentence and something to draw`() {
        val texts = ApplicationProvider.getApplicationContext<android.content.Context>().resources
        File("build/screenshots").mkdirs()
        for (lesson in DrawingLesson.entries) {
            assertEquals(lesson.name, lesson.steps.size, texts.getStringArray(lesson.texts()).size)
            val sheet = Bitmap.createBitmap(1_720, 1_160, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }
            val canvas = Canvas(sheet)
            for (step in 0..lesson.steps.size) {
                val image = lesson.guide(step) ?: lesson.toBitmap().also { assertEquals(lesson.steps.size, step) }
                val left = 5 + step % 3 * 575
                val top = 5 + step / 3 * 385
                canvas.drawRect(left.toFloat(), top.toFloat(), left + 565f, top + 377f, android.graphics.Paint().apply { color = Color.WHITE })
                canvas.drawBitmap(Bitmap.createScaledBitmap(image, 565, 377, true), left.toFloat(), top.toFloat(), null)
            }
            File("build/screenshots/lesson-${lesson.key}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertNull(lesson.guide(lesson.steps.size))
        }
    }

    @Test
    fun `a drawing remembers its photo and its step`() = runBlocking {
        val photo = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val first = store()
        val traced = first.create("A", PaintingKind.LEARN, Picture.blank(Color.WHITE), Tracing.Photo(OutlineDetail.NORMAL), photo)
        val lesson = first.create("B", PaintingKind.LEARN, Picture.blank(Color.WHITE), Tracing.Lesson(DrawingLesson.CAT, 0))
        first.setTracing(traced, Tracing.Photo(OutlineDetail.FINE))
        first.setTracing(lesson, Tracing.Lesson(DrawingLesson.CAT, 3))
        // Saving the drawing itself keeps what it follows.
        first.load(lesson)
        first.save(lesson, Picture.blank(Color.YELLOW))
        first.flush()
        val second = store().apply { refresh() }
        val found = second.paintings.value!!.associate { it.id to it.tracing }
        assertEquals(Tracing.Photo(OutlineDetail.FINE), found[traced])
        assertEquals(Tracing.Lesson(DrawingLesson.CAT, 3), found[lesson])
        assertEquals(Color.RED, second.readPhoto(traced).getPixel(5, 5))
    }

    @Test
    fun `an unknown lesson does not hide the drawing`() {
        assertNull(tracingOf(JSONObject().put("lesson", "from the future").put("step", 2)))
        assertEquals(Tracing.Lesson(DrawingLesson.FISH, 5), tracingOf(JSONObject().put("lesson", "fish").put("step", 99)))
        assertNotNull(tracingOf(Tracing.Photo(OutlineDetail.SIMPLE).toJson()))
    }

    @Test
    fun `the outline of a photo lies where its edges are`() {
        val photo = Bitmap.createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        Canvas(photo).drawRect(500f, 300f, 1_500f, 1_200f, android.graphics.Paint().apply { color = Color.rgb(20, 60, 120) })
        val lines = photo.outline(OutlineDetail.NORMAL)
        assertEquals(PAINTING_WIDTH, lines.width)
        assertTrue((494..506).any { Color.alpha(lines.getPixel(it, 700)) > 200 })
        assertFalse((600..1_400 step 10).any { Color.alpha(lines.getPixel(it, 700)) > 0 })
    }
}
