package com.padnotes.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import com.padnotes.app.ink.InkSurfaceView
import java.io.File
import org.junit.rules.ExternalResource

/** Every test starts with an empty library. Must run before the app is opened. */
class EmptyLibrary : ExternalResource() {
    override fun before() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val file = context.getDatabasePath("padnotes.db")
        if (file.exists()) {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).use {
                for (table in listOf("text_line", "page_text", "stroke", "page", "notebook", "folder", "asset")) it.execSQL("DELETE FROM $table")
            }
        }
        File(context.filesDir, "pdf").deleteRecursively()
    }
}

/** Writes and moves the page with synthetic touches. All places are in pixels of the writing surface. */
class TabletHand(private val compose: AndroidComposeTestRule<*, MainActivity>) {
    private var downTime = 0L

    val surface get() = find(compose.activity.window.decorView)!!

    fun find(view: View): InkSurfaceView? = when (view) {
        is InkSurfaceView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
        else -> null
    }

    /** Touches: pointer ID, x and y. */
    private fun send(action: Int, tool: Int, vararg at: Triple<Int, Float, Float>) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val properties = at.map { MotionEvent.PointerProperties().apply { id = it.first; toolType = tool } }.toTypedArray()
        val coords = at.map { MotionEvent.PointerCoords().apply { x = it.second; y = it.third; pressure = 0.5f; size = 0.1f } }.toTypedArray()
        val event = MotionEvent.obtain(
            downTime, now, action, at.size, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        compose.runOnUiThread {
            val place = IntArray(2).also(surface::getLocationInWindow)
            event.offsetLocation(place[0].toFloat(), place[1].toFloat())
            surface.rootView.dispatchTouchEvent(event)
        }
        event.recycle()
        SystemClock.sleep(8)
    }

    fun write(xs: FloatArray, ys: FloatArray) {
        val pen = MotionEvent.TOOL_TYPE_STYLUS
        send(MotionEvent.ACTION_DOWN, pen, Triple(0, xs[0], ys[0]))
        for (i in 1 until xs.size) send(MotionEvent.ACTION_MOVE, pen, Triple(0, xs[i], ys[i]))
        send(MotionEvent.ACTION_UP, pen, Triple(0, xs.last(), ys.last()))
    }

    fun pinchOpen(x: Float, y: Float, by: Float) {
        val finger = MotionEvent.TOOL_TYPE_FINGER
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        fun both(d: Float) = arrayOf(Triple(0, x - 100 - d, y), Triple(1, x + 100 + d, y))
        send(MotionEvent.ACTION_DOWN, finger, both(0f)[0])
        send(MotionEvent.ACTION_POINTER_DOWN or second, finger, *both(0f))
        for (i in 1..30) send(MotionEvent.ACTION_MOVE, finger, *both(by * i / 30))
        send(MotionEvent.ACTION_POINTER_UP or second, finger, *both(by))
        send(MotionEvent.ACTION_UP, finger, both(by)[0])
    }

    fun screenshot(name: String): Bitmap {
        compose.waitForIdle()
        SystemClock.sleep(700) // Pictures of pages follow a little later.
        val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { dir ->
            File(dir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return shot
    }
}
