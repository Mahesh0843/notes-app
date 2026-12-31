package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import kotlin.math.sin
import kotlin.random.Random

/** Line drawings to colour in. They are drawn on a sheet of 1200 by 800, with closed outlines. */
enum class ColoringPage(private val draw: Sheet.() -> Unit) {
    MANDALA({
        val petals = listOf(8, 10, 12, 16).random(random)
        val radii = generateSequence(40f) { it + random.nextInt(55, 90) }.takeWhile { it < 390 }.toList()
        // From the outside in, as every circle clears what is inside it.
        for ((radius, next) in radii.zipWithNext().reversed()) {
            circle(600f, 400f, next)
            val style = random.nextInt(4)
            for (i in 0 until petals) canvas.withRotation(i * 360f / petals, 600f, 400f) {
                val half = (radius + next) / 2 * sin(Math.PI / petals).toFloat() * 0.95f
                val middle = 400 - (radius + next) / 2
                when (style) {
                    0 -> path { moveTo(600f, 400 - radius); quadTo(600 - 2 * half, middle, 600f, 400 - next); quadTo(600 + 2 * half, middle, 600f, 400 - radius); close() }
                    1 -> circle(600f, middle, minOf(half, (next - radius) / 2) * 0.9f)
                    2 -> path { moveTo(600 - half, 400 - radius); lineTo(600f, 400 - next); lineTo(600 + half, 400 - radius); close() }
                    else -> path { moveTo(600f, 400 - radius); lineTo(600 - half, middle); lineTo(600f, 400 - next); lineTo(600 + half, middle); close() }
                }
            }
        }
        circle(600f, 400f, radii.first())
    }),
    CAT({
        // Tail, body, paws
        path { moveTo(770f, 640f); cubicTo(960f, 640f, 960f, 420f, 860f, 400f); cubicTo(810f, 390f, 800f, 450f, 840f, 465f); cubicTo(870f, 500f, 850f, 570f, 760f, 560f); close() }
        path { moveTo(450f, 720f); cubicTo(420f, 520f, 500f, 430f, 600f, 430f); cubicTo(700f, 430f, 800f, 520f, 770f, 720f); close() }
        oval(540f, 560f, 660f, 720f)
        oval(440f, 680f, 570f, 750f)
        oval(640f, 680f, 770f, 750f)
        // Ears, head
        path { moveTo(425f, 250f); lineTo(420f, 90f); lineTo(550f, 170f); close() }
        path { moveTo(775f, 250f); lineTo(780f, 90f); lineTo(650f, 170f); close() }
        path { moveTo(450f, 210f); lineTo(445f, 130f); lineTo(515f, 175f); close() }
        path { moveTo(750f, 210f); lineTo(755f, 130f); lineTo(685f, 175f); close() }
        oval(400f, 140f, 800f, 480f)
        // Face
        for (x in listOf(510f, 690f)) { oval(x - 42, 240f, x + 42, 340f); dot(x, 295f, 24f) }
        path { moveTo(575f, 360f); lineTo(625f, 360f); lineTo(600f, 388f); close() }
        path { moveTo(600f, 388f); quadTo(590f, 425f, 550f, 412f); moveTo(600f, 388f); quadTo(610f, 425f, 650f, 412f) }
        for (side in listOf(-1, 1)) for (y in listOf(350f, 380f, 410f)) line(600f + side * 120, 375f, 600f + side * 260, y + (y - 380) * 0.8f)
        ball(990f, 670f)
    }),
    ROCKET({
        for ((x, y, r) in listOf(Triple(180f, 180f, 40f), Triple(1010f, 160f, 60f), Triple(1050f, 560f, 32f), Triple(210f, 600f, 55f))) circle(x, y, r)
        oval(910f, 135f, 1110f, 185f)
        for ((x, y) in listOf(330f to 110f, 860f to 90f, 120f to 390f, 930f to 390f, 360f to 460f)) star(x, y, 30f)
        path { moveTo(510f, 600f); quadTo(500f, 720f, 600f, 780f); quadTo(700f, 720f, 690f, 600f); close() }
        path { moveTo(560f, 600f); quadTo(550f, 670f, 600f, 710f); quadTo(650f, 670f, 640f, 600f); close() }
        path { moveTo(490f, 400f); quadTo(380f, 480f, 390f, 620f); lineTo(510f, 560f); close() }
        path { moveTo(710f, 400f); quadTo(820f, 480f, 810f, 620f); lineTo(690f, 560f); close() }
        path { moveTo(600f, 40f); cubicTo(740f, 150f, 740f, 420f, 690f, 600f); lineTo(510f, 600f); cubicTo(460f, 420f, 460f, 150f, 600f, 40f); close() }
        path { moveTo(507f, 180f); quadTo(600f, 220f, 693f, 180f) }
        circle(600f, 310f, 62f)
        circle(600f, 310f, 42f)
        path { moveTo(487f, 480f); quadTo(600f, 520f, 713f, 480f) }
    }),
    FISH({
        path { moveTo(820f, 400f); cubicTo(900f, 260f, 1000f, 230f, 1040f, 220f); quadTo(980f, 400f, 1040f, 580f); cubicTo(1000f, 570f, 900f, 540f, 820f, 400f); close() }
        path { moveTo(470f, 240f); cubicTo(540f, 100f, 680f, 110f, 750f, 270f); close() }
        path { moveTo(560f, 570f); quadTo(600f, 690f, 720f, 680f); lineTo(700f, 540f); close() }
        path { moveTo(220f, 400f); cubicTo(330f, 180f, 700f, 170f, 850f, 400f); cubicTo(700f, 630f, 330f, 620f, 220f, 400f); close() }
        path { moveTo(430f, 246f); quadTo(500f, 400f, 430f, 554f) }
        path { moveTo(570f, 230f); quadTo(650f, 400f, 570f, 570f) }
        path { moveTo(700f, 266f); quadTo(770f, 400f, 700f, 534f) }
        circle(350f, 350f, 36f)
        dot(342f, 350f, 16f)
        path { moveTo(262f, 455f); quadTo(310f, 470f, 340f, 440f) }
        for ((x, y, r) in listOf(Triple(170f, 260f, 26f), Triple(130f, 180f, 36f), Triple(190f, 95f, 20f))) circle(x, y, r)
        for (x in listOf(120f, 220f, 980f, 1090f)) path { moveTo(x, 780f); cubicTo(x - 60, 720f, x + 40, 680f, x, 610f); cubicTo(x + 90, 680f, x, 720f, x + 50, 780f); close() }
    }),
    BUTTERFLY({
        for (side in listOf(1f, -1f)) canvas.withSave {
            scale(side, 1f, 600f, 400f)
            path { moveTo(620f, 370f); cubicTo(700f, 100f, 1050f, 60f, 1060f, 220f); cubicTo(1070f, 380f, 820f, 440f, 620f, 400f); close() }
            path { moveTo(620f, 410f); cubicTo(800f, 440f, 980f, 480f, 930f, 620f); cubicTo(880f, 740f, 690f, 680f, 620f, 450f); close() }
            path { moveTo(700f, 340f); cubicTo(760f, 190f, 960f, 150f, 970f, 230f); cubicTo(975f, 330f, 820f, 370f, 700f, 340f); close() }
            circle(800f, 555f, 55f)
            circle(800f, 555f, 26f)
            circle(895f, 235f, 32f)
            circle(1010f, 200f, 20f)
            path { moveTo(610f, 270f); cubicTo(620f, 180f, 670f, 130f, 710f, 130f) }
            circle(718f, 130f, 12f)
        }
        oval(570f, 300f, 630f, 640f)
        for (y in listOf(420f, 480f, 540f)) line(573f, y, 627f, y)
        circle(600f, 285f, 42f)
        dot(585f, 278f, 6f)
        dot(615f, 278f, 6f)
        path { moveTo(584f, 298f); quadTo(600f, 314f, 616f, 298f) }
    }),
    ROBOT({
        line(600f, 110f, 600f, 60f)
        star(600f, 45f, 34f)
        for (x in listOf(395f, 755f)) box(x, 170f, x + 50, 270f)
        box(440f, 110f, 760f, 330f, 40f)
        circle(530f, 205f, 48f); circle(670f, 205f, 48f)
        dot(530f, 205f, 18f); dot(670f, 205f, 18f)
        box(510f, 275f, 690f, 308f, 14f)
        for (x in listOf(555f, 600f, 645f)) line(x, 275f, x, 308f)
        box(560f, 330f, 640f, 365f)
        box(400f, 365f, 800f, 640f, 30f)
        path { moveTo(600f, 545f); cubicTo(470f, 460f, 540f, 380f, 600f, 440f); cubicTo(660f, 380f, 730f, 460f, 600f, 545f); close() }
        for ((i, x) in listOf(450f, 525f, 600f, 675f, 750f).withIndex()) if (i % 2 == 0) circle(x, 595f, 22f) else box(x - 20, 575f, x + 20, 615f, 4f)
        for (side in listOf(1f, -1f)) canvas.withSave {
            scale(side, 1f, 600f, 400f)
            path { moveTo(800f, 400f); lineTo(920f, 340f); lineTo(945f, 395f); lineTo(800f, 465f); close() }
            circle(960f, 340f, 48f)
            box(640f, 640f, 720f, 710f)
            box(620f, 710f, 760f, 760f, 20f)
        }
    }),
    GARDEN({
        circle(1050f, 130f, 70f)
        for (i in 0 until 12) canvas.withRotation(i * 30f, 1050f, 130f) { path { moveTo(1038f, 48f); lineTo(1050f, 15f); lineTo(1062f, 48f); close() } }
        for ((x, y) in listOf(180f to 150f, 620f to 110f)) path {
            moveTo(x - 90, y + 40); cubicTo(x - 150, y + 30, x - 110, y - 50, x - 50, y - 25)
            cubicTo(x - 30, y - 80, x + 60, y - 70, x + 50, y - 20); cubicTo(x + 130, y - 40, x + 140, y + 40, x + 80, y + 40); close()
        }
        path { moveTo(20f, 690f); quadTo(300f, 600f, 600f, 680f); quadTo(900f, 750f, 1180f, 660f); lineTo(1180f, 780f); lineTo(20f, 780f); close() }
        for ((i, flower) in listOf(Triple(190f, 400f, 6), Triple(420f, 330f, 8), Triple(660f, 400f, 5), Triple(900f, 370f, 7)).withIndex()) {
            val (x, y, petals) = flower
            path { moveTo(x - 9, y); lineTo(x - 9, 650f); lineTo(x + 9, 650f); lineTo(x + 9, y); close() }
            for (side in listOf(-1f, 1f)) path { moveTo(x + side * 9, 600f); quadTo(x + side * 40, 520f, x + side * 110, 520f); quadTo(x + side * 90, 600f, x + side * 9, 600f); close() }
            for (p in 0 until petals) canvas.withRotation(p * 360f / petals, x, y) { oval(x - 32, y - 118, x + 32, y - 30) }
            circle(x, y, 40f)
            if (i % 2 == 0) { dot(x - 13, y - 8, 5f); dot(x + 13, y - 8, 5f); path { moveTo(x - 14, y + 8); quadTo(x, y + 24, x + 14, y + 8) } }
        }
    }),
    CASTLE({
        path { moveTo(20f, 700f); quadTo(600f, 600f, 1180f, 700f); lineTo(1180f, 785f); lineTo(20f, 785f); close() }
        for (x in listOf(300f, 780f)) {
            box(x, 330f, x + 120, 660f)
            path { moveTo(x - 25, 330f); lineTo(x + 60, 150f); lineTo(x + 145, 330f); close() }
            line(x + 60, 150f, x + 60, 80f)
            path { moveTo(x + 60, 80f); lineTo(x + 130, 105f); lineTo(x + 60, 130f); close() }
            path { moveTo(x + 35, 470f); lineTo(x + 35, 420f); quadTo(x + 60, 380f, x + 85, 420f); lineTo(x + 85, 470f); close() }
        }
        path { moveTo(420f, 660f); lineTo(420f, 420f); for (i in 0 until 4) { val x = 420f + i * 103; lineTo(x, 380f); lineTo(x + 51, 380f); lineTo(x + 51, 420f); if (i < 3) lineTo(x + 103, 420f) }; lineTo(780f, 420f); lineTo(780f, 660f); close() }
        path { moveTo(530f, 665f); lineTo(530f, 560f); quadTo(600f, 460f, 670f, 560f); lineTo(670f, 665f); close() }
        line(600f, 512f, 600f, 665f)
        dot(585f, 600f, 7f); dot(615f, 600f, 7f)
        for (x in listOf(120f, 1080f)) { box(x - 15, 600f, x + 15, 690f); path { moveTo(x - 80, 610f); lineTo(x, 430f); lineTo(x + 80, 610f); close() } }
        path { moveTo(560f, 290f); quadTo(590f, 250f, 600f, 285f); quadTo(610f, 250f, 640f, 290f) }
    }),
    GECKO({ Characters.GECKO.drawLines(canvas) }),
    COMET({ Characters.COMET.drawLines(canvas) }),
    MECHA({ Characters.MECHA.drawLines(canvas) }),
    WITCH({ Characters.WITCH.drawLines(canvas) }),
    SWORDSMAN({ Characters.SWORDSMAN.drawLines(canvas) }),
    FOX({ Characters.FOX.drawLines(canvas) }),
    JELLY({ Characters.JELLY.drawLines(canvas) }),
    CACTUS({ Characters.CACTUS.drawLines(canvas) }),
    HUMMINGBIRD({ Characters.HUMMINGBIRD.drawLines(canvas) }),
    OWL({ Characters.OWL.drawLines(canvas) }),
    DRAGON({ Characters.DRAGON.drawLines(canvas) }),
    PILOT({ Characters.PILOT.drawLines(canvas) });

    val isCharacter get() = ordinal >= GECKO.ordinal

    /** Black lines on a clear background, as large as a painting. [seed] changes the mandala. */
    /** A preview with a small [width] is drawn small, as each full sheet takes 14 MB. */
    fun toBitmap(seed: Int, width: Int = PAINTING_WIDTH): Bitmap = createBitmap(width, width * PAINTING_HEIGHT / PAINTING_WIDTH).also {
        val canvas = Canvas(it)
        canvas.scale(it.width / 1_200f, it.height / 800f)
        Sheet(canvas, Random(seed)).draw()
    }

    /** Each shape is cleared inside before its outline is drawn, so later shapes are in front of earlier ones. */
    class Sheet(val canvas: Canvas, val random: Random) {
        private val inside = Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = android.graphics.BlendMode.CLEAR }
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(28, 27, 26)
            style = Paint.Style.STROKE
            strokeWidth = 6f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = outline.color }

        fun path(build: Path.() -> Unit) = shape(Path().apply(build), closed = null)
        fun circle(x: Float, y: Float, r: Float) = oval(x - r, y - r, x + r, y + r)
        fun oval(l: Float, t: Float, r: Float, b: Float) = shape(Path().apply { addOval(RectF(l, t, r, b), Path.Direction.CW) }, true)
        fun box(l: Float, t: Float, r: Float, b: Float, round: Float = 10f) =
            shape(Path().apply { addRoundRect(RectF(l, t, r, b), round, round, Path.Direction.CW) }, true)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = canvas.drawLine(x1, y1, x2, y2, outline)
        fun dot(x: Float, y: Float, r: Float) = canvas.drawCircle(x, y, r, solid)
        fun star(x: Float, y: Float, r: Float) = path { starPath(x, y, r) }
        fun ball(x: Float, y: Float) {
            circle(x, y, 60f)
            path { moveTo(x - 55, y - 20); quadTo(x, y + 20, x + 55, y - 20) }
            path { moveTo(x - 55, y + 20); quadTo(x, y + 60, x + 50, y + 25) }
        }

        private fun shape(path: Path, closed: Boolean?) {
            // Only outlines that return to their start have an inside.
            if (closed ?: isClosed(path)) canvas.drawPath(path, inside)
            canvas.drawPath(path, outline)
        }

        private fun isClosed(path: Path) = android.graphics.PathMeasure(path, false).run { isClosed && !nextContour() }
    }
}
