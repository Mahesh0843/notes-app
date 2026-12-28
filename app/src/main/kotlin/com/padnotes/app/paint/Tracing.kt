package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import org.json.JSONObject

/** What a drawing follows. Its lines are shown over the drawing, but they are never part of it. */
sealed interface Tracing {
    data class Photo(val detail: OutlineDetail) : Tracing

    /** After the last step the lesson is finished. */
    data class Lesson(val lesson: DrawingLesson, val step: Int) : Tracing
}

internal fun Tracing.toJson(): JSONObject = when (this) {
    is Tracing.Photo -> JSONObject().put("photo", detail.key)
    is Tracing.Lesson -> JSONObject().put("lesson", lesson.key).put("step", step)
}

/** Null if this version does not know it: the drawing itself can still be opened. */
internal fun tracingOf(json: JSONObject): Tracing? {
    OutlineDetail.entries.find { it.key == json.optString("photo") }?.let { return Tracing.Photo(it) }
    val lesson = DrawingLesson.entries.find { it.key == json.optString("lesson") } ?: return null
    return Tracing.Lesson(lesson, json.optInt("step").coerceIn(0, lesson.steps.size))
}

/** The outline of a photo that is as large as a painting, on a clear background of the same size. */
fun Bitmap.outline(detail: OutlineDetail): Bitmap {
    val all = Rect(0, 0, OUTLINE_WIDTH, OUTLINE_HEIGHT)
    val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    val small = createBitmap(OUTLINE_WIDTH, OUTLINE_HEIGHT)
    Canvas(small).drawBitmap(this, null, all, smooth)
    val pixels = Pixels(OUTLINE_WIDTH, OUTLINE_HEIGHT)
    small.getPixels(pixels.argb, 0, OUTLINE_WIDTH, 0, 0, OUTLINE_WIDTH, OUTLINE_HEIGHT)
    val lines = Bitmap.createBitmap(pixels.outline(detail, GUIDE_COLOR).argb, OUTLINE_WIDTH, OUTLINE_HEIGHT, Bitmap.Config.ARGB_8888)
    return createBitmap(PAINTING_WIDTH, PAINTING_HEIGHT).also {
        Canvas(it).drawBitmap(lines, all, Rect(0, 0, PAINTING_WIDTH, PAINTING_HEIGHT), smooth)
    }
}

/** Blue, as it is easy to tell from pencil and ink. */
private val GUIDE_COLOR = Color.rgb(47, 123, 255)
