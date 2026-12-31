package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import kotlin.math.cos
import kotlin.math.sin

/** One thing to draw. A [sketch] is only a help for the next steps, and is erased at the end. */
class LessonStep(val sketch: Boolean = false, val draw: Path.() -> Unit)

/**
 * Pictures to draw step by step, from easy to hard. They are drawn on a sheet of 1200 by 800. Every step has a
 * sentence in the texts of the app. [key] is stored, so it must not change. Characters have a [figure], which has
 * an example in colour.
 */
enum class DrawingLesson(val key: String, private val figure: Figure?, private vararg val steps: LessonStep) {
    SHAPES(
        "shapes",
        LessonStep { for (y in listOf(90f, 150f, 210f)) line(150f, y, 1_050f, y) },
        LessonStep { moveTo(150f, 330f); for (i in 0 until 9) quadTo(200f + i * 100, if (i % 2 == 0) 250f else 410f, 250f + i * 100, 330f) },
        LessonStep { for (x in listOf(240f, 480f, 720f, 960f)) circle(x, 500f, 70f) },
        LessonStep { addRect(170f, 610f, 310f, 750f, Path.Direction.CW); moveTo(480f, 610f); lineTo(565f, 750f); lineTo(395f, 750f); close() },
        LessonStep {
            moveTo(720f, 680f)
            for (i in 1..90) {
                val turn = i * 0.21f
                lineTo(720 + i * 0.78f * cos(turn), 680 + i * 0.78f * sin(turn))
            }
            moveTo(870f, 750f)
            for (x in listOf(900f, 940f, 980f, 1_020f)) { lineTo(x, 610f); lineTo(x + 20, 750f) }
        },
    ),
    APPLE(
        "apple",
        LessonStep {
            moveTo(600f, 290f); cubicTo(520f, 215f, 330f, 230f, 330f, 430f); cubicTo(330f, 620f, 470f, 725f, 555f, 705f); quadTo(600f, 690f, 645f, 705f)
            cubicTo(730f, 725f, 870f, 620f, 870f, 430f); cubicTo(870f, 230f, 680f, 215f, 600f, 290f); close()
        },
        LessonStep { moveTo(596f, 330f); quadTo(585f, 220f, 630f, 140f); lineTo(655f, 152f); quadTo(615f, 230f, 612f, 330f) },
        LessonStep { moveTo(622f, 235f); cubicTo(660f, 130f, 780f, 110f, 850f, 150f); cubicTo(810f, 235f, 710f, 270f, 622f, 235f); close() },
        LessonStep { moveTo(622f, 235f); quadTo(730f, 175f, 850f, 150f); moveTo(395f, 440f); quadTo(395f, 340f, 470f, 310f) },
    ),
    FISH(
        "fish",
        LessonStep { moveTo(250f, 400f); cubicTo(370f, 200f, 680f, 200f, 820f, 400f); cubicTo(680f, 600f, 370f, 600f, 250f, 400f); close() },
        LessonStep { moveTo(820f, 400f); cubicTo(880f, 320f, 950f, 260f, 1_020f, 240f); quadTo(950f, 400f, 1_020f, 560f); cubicTo(950f, 540f, 880f, 480f, 820f, 400f); close() },
        LessonStep { circle(380f, 365f, 30f); circle(372f, 365f, 10f); moveTo(287f, 445f); quadTo(325f, 462f, 350f, 432f) },
        LessonStep {
            moveTo(465f, 260f); quadTo(535f, 400f, 465f, 540f)
            moveTo(500f, 252f); cubicTo(540f, 150f, 660f, 140f, 720f, 205f); quadTo(690f, 240f, 690f, 287f)
            moveTo(540f, 549f); quadTo(560f, 640f, 660f, 640f); quadTo(625f, 595f, 630f, 533f)
        },
        LessonStep {
            for ((x, y) in listOf(570f to 340f, 570f to 430f, 640f to 385f, 640f to 470f, 710f to 340f, 710f to 430f)) { moveTo(x, y - 32); quadTo(x + 42, y, x, y + 32) }
            circle(190f, 300f, 24f); circle(150f, 215f, 34f); circle(205f, 135f, 18f)
        },
    ),
    FLOWER(
        "flower",
        LessonStep { circle(600f, 280f, 55f) },
        LessonStep {
            for (i in 0 until 6) {
                val petal = Path().apply { moveTo(577f, 230f); cubicTo(522f, 135f, 530f, 70f, 600f, 70f); cubicTo(670f, 70f, 678f, 135f, 623f, 230f) }
                petal.transform(Matrix().apply { setRotate(i * 60f, 600f, 280f) })
                addPath(petal)
            }
        },
        LessonStep { moveTo(588f, 488f); quadTo(560f, 620f, 590f, 760f); moveTo(612f, 488f); quadTo(588f, 620f, 616f, 760f) },
        LessonStep {
            moveTo(573f, 640f); cubicTo(500f, 520f, 400f, 510f, 330f, 540f); cubicTo(380f, 640f, 480f, 680f, 576f, 670f)
            moveTo(603f, 690f); cubicTo(670f, 580f, 770f, 560f, 850f, 590f); cubicTo(800f, 690f, 700f, 730f, 608f, 720f)
        },
        LessonStep {
            for (i in 0 until 6) {
                val turn = Math.toRadians(i * 60.0)
                line(600 + 85 * sin(turn).toFloat(), 280 - 85 * cos(turn).toFloat(), 600 + 140 * sin(turn).toFloat(), 280 - 140 * cos(turn).toFloat())
            }
            for ((x, y) in listOf(580f to 262f, 620f to 262f, 600f to 285f, 578f to 304f, 622f to 304f)) circle(x, y, 6f)
            moveTo(573f, 655f); quadTo(460f, 580f, 330f, 540f); moveTo(606f, 705f); quadTo(720f, 630f, 850f, 590f)
        },
    ),
    GIFT(
        "gift",
        LessonStep { addRect(330f, 350f, 700f, 720f, Path.Direction.CW) },
        LessonStep { line(330f, 350f, 480f, 230f); line(700f, 350f, 850f, 230f); line(700f, 720f, 850f, 600f) },
        LessonStep { line(480f, 230f, 850f, 230f); line(850f, 230f, 850f, 600f) },
        LessonStep {
            line(485f, 350f, 485f, 720f); line(545f, 350f, 545f, 720f)
            line(485f, 350f, 635f, 230f); line(545f, 350f, 695f, 230f)
        },
        LessonStep {
            moveTo(590f, 285f); cubicTo(480f, 230f, 400f, 130f, 470f, 110f); cubicTo(540f, 95f, 585f, 200f, 590f, 285f); close()
            moveTo(590f, 285f); cubicTo(700f, 230f, 780f, 130f, 710f, 110f); cubicTo(640f, 95f, 595f, 200f, 590f, 285f); close()
        },
    ),
    CAT(
        "cat",
        LessonStep(sketch = true) { circle(600f, 360f, 230f); line(600f, 130f, 600f, 590f); line(370f, 370f, 830f, 370f) },
        LessonStep {
            moveTo(430f, 205f); lineTo(400f, 50f); quadTo(480f, 80f, 528f, 142f); quadTo(600f, 118f, 672f, 142f); quadTo(720f, 80f, 800f, 50f); lineTo(770f, 205f)
            cubicTo(860f, 320f, 850f, 590f, 600f, 590f); cubicTo(350f, 590f, 340f, 320f, 430f, 205f); close()
        },
        LessonStep {
            for (x in listOf(500f, 700f)) {
                moveTo(x - 50, 370f); quadTo(x, 305f, x + 50, 370f); quadTo(x, 425f, x - 50, 370f); close()
                addOval(RectF(x - 12, 340f, x + 12, 396f), Path.Direction.CW)
            }
        },
        LessonStep {
            moveTo(572f, 440f); lineTo(628f, 440f); lineTo(600f, 470f); close()
            moveTo(600f, 470f); quadTo(595f, 515f, 545f, 508f); moveTo(600f, 470f); quadTo(605f, 515f, 655f, 508f)
        },
        LessonStep {
            for (side in listOf(-1f, 1f)) {
                for (i in -1..1) line(600 + side * 100, 470f + i * 16, 600 + side * 300, 460f + i * 50)
                moveTo(600 + side * 162, 185f); lineTo(600 + side * 178, 92f); quadTo(600 + side * 130, 112f, 600 + side * 105, 150f)
            }
        },
        LessonStep { moveTo(440f, 545f); cubicTo(360f, 620f, 340f, 700f, 350f, 780f); moveTo(760f, 545f); cubicTo(840f, 620f, 860f, 700f, 850f, 780f); moveTo(530f, 780f); quadTo(535f, 690f, 600f, 690f); quadTo(665f, 690f, 670f, 780f) },
    ),
    BIRD(
        "bird",
        LessonStep(sketch = true) { circle(420f, 270f, 105f); addOval(RectF(350f, 270f, 790f, 590f), Path.Direction.CW) },
        LessonStep {
            moveTo(318f, 250f); cubicTo(335f, 150f, 480f, 130f, 520f, 230f); cubicTo(560f, 310f, 700f, 330f, 775f, 420f)
            lineTo(1_010f, 505f); lineTo(985f, 545f); lineTo(1_005f, 580f); lineTo(755f, 512f)
            cubicTo(680f, 610f, 440f, 630f, 365f, 490f); cubicTo(335f, 430f, 345f, 370f, 325f, 300f)
        },
        LessonStep { moveTo(318f, 250f); lineTo(235f, 285f); lineTo(325f, 300f); moveTo(235f, 285f); lineTo(330f, 276f); circle(395f, 235f, 16f); circle(391f, 233f, 6f) },
        LessonStep {
            moveTo(480f, 385f); cubicTo(560f, 330f, 690f, 380f, 780f, 470f); cubicTo(690f, 530f, 500f, 540f, 480f, 385f); close()
            moveTo(560f, 420f); quadTo(620f, 440f, 690f, 475f); moveTo(545f, 455f); quadTo(590f, 480f, 650f, 492f)
        },
        LessonStep {
            for (x in listOf(500f, 590f)) { line(x, 594f, x - 5, 690f); moveTo(x - 45, 705f); lineTo(x - 5, 688f); lineTo(x + 35, 705f); moveTo(x - 5, 688f); lineTo(x - 5, 712f) }
            moveTo(200f, 715f); quadTo(550f, 690f, 960f, 725f); moveTo(200f, 750f); quadTo(550f, 725f, 960f, 755f)
        },
    ),
    FACE(
        "face",
        LessonStep(sketch = true) { addOval(RectF(400f, 80f, 800f, 640f), Path.Direction.CW); line(600f, 60f, 600f, 660f); line(390f, 360f, 810f, 360f) },
        LessonStep(sketch = true) { line(480f, 465f, 720f, 465f); line(500f, 535f, 700f, 535f) },
        LessonStep {
            for (x in listOf(505f, 695f)) {
                moveTo(x - 50, 362f); quadTo(x, 318f, x + 50, 362f); quadTo(x, 392f, x - 50, 362f); close()
                circle(x, 357f, 19f); circle(x, 357f, 7f)
            }
        },
        LessonStep {
            moveTo(582f, 390f); quadTo(570f, 440f, 556f, 455f); quadTo(562f, 478f, 583f, 470f); quadTo(600f, 484f, 617f, 470f); quadTo(638f, 478f, 644f, 455f); quadTo(630f, 440f, 618f, 390f)
        },
        LessonStep {
            moveTo(515f, 535f); quadTo(570f, 512f, 600f, 522f); quadTo(630f, 512f, 685f, 535f); quadTo(600f, 595f, 515f, 535f); close()
            moveTo(515f, 535f); quadTo(600f, 552f, 685f, 535f)
        },
        LessonStep {
            for (side in listOf(-1f, 1f)) {
                moveTo(600 + side * 42, 305f); quadTo(600 + side * 95, 272f, 600 + side * 155, 305f)
                moveTo(600 + side * 199, 345f); cubicTo(600 + side * 250, 310f, 600 + side * 250, 440f, 600 + side * 186, 465f)
            }
            moveTo(401f, 345f); cubicTo(405f, 500f, 480f, 640f, 600f, 640f); cubicTo(720f, 640f, 795f, 500f, 799f, 345f)
        },
        LessonStep {
            moveTo(401f, 345f); cubicTo(330f, 120f, 480f, 25f, 610f, 35f); cubicTo(760f, 25f, 870f, 130f, 799f, 345f)
            moveTo(401f, 345f); cubicTo(430f, 260f, 470f, 210f, 540f, 165f); cubicTo(620f, 230f, 740f, 220f, 799f, 345f)
            moveTo(520f, 618f); quadTo(525f, 690f, 440f, 725f); moveTo(680f, 618f); quadTo(675f, 690f, 760f, 725f)
        },
    ),
    ANIME_EYES("anime_eyes", Characters.EYES),
    FOX("fox", Characters.FOX),
    GECKO("gecko", Characters.GECKO),
    COMET("comet", Characters.COMET),
    MECHA("mecha", Characters.MECHA),
    WITCH("witch", Characters.WITCH),
    SWORDSMAN("swordsman", Characters.SWORDSMAN),
    JELLY("jelly", Characters.JELLY),
    CACTUS("cactus", Characters.CACTUS),
    HUMMINGBIRD("hummingbird", Characters.HUMMINGBIRD),
    OWL("owl", Characters.OWL),
    DRAGON("dragon", Characters.DRAGON),
    PILOT("pilot", Characters.PILOT);

    constructor(key: String, vararg steps: LessonStep) : this(key, null, *steps)

    val stepCount = figure?.stepCount ?: steps.size
    val isCharacter get() = figure != null

    /** What to draw in [step] stands out from what is already there. After the last step there is nothing left to show. */
    fun guide(step: Int): Bitmap? {
        if (step !in 0 until stepCount) return null
        return sheet { canvas ->
            figure?.drawStep(canvas, step, NOW, BEFORE)
            for ((i, part) in steps.withIndex()) {
                // At the end the helping lines are erased.
                if (i > step || (part.sketch && i < step && step == steps.lastIndex)) continue
                canvas.drawStep(part, if (i == step) NOW else BEFORE, if (i == step) 8f else 5f)
            }
        }
    }

    /** The finished picture. A preview with a small [width] is drawn small, as each full sheet takes 14 MB. */
    fun toBitmap(width: Int = PAINTING_WIDTH): Bitmap = sheet(width) { canvas ->
        figure?.drawColored(canvas)
        for (part in steps) if (!part.sketch) canvas.drawStep(part, Color.rgb(28, 27, 26), 6f)
    }

    private inline fun sheet(width: Int = PAINTING_WIDTH, draw: (Canvas) -> Unit) = createBitmap(width, width * PAINTING_HEIGHT / PAINTING_WIDTH).also {
        val canvas = Canvas(it)
        canvas.scale(it.width / 1_200f, it.height / 800f)
        draw(canvas)
    }

    private fun Canvas.drawStep(step: LessonStep, ink: Int, width: Float) = drawPath(
        Path().apply(step.draw),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            if (step.sketch) pathEffect = DashPathEffect(floatArrayOf(16f, 14f), 0f)
        },
    )

    private companion object {
        val NOW = Color.rgb(47, 123, 255)
        val BEFORE = Color.rgb(150, 160, 175)
    }
}

private fun Path.circle(x: Float, y: Float, r: Float) = addCircle(x, y, r, Path.Direction.CW)

private fun Path.line(x1: Float, y1: Float, x2: Float, y2: Float) {
    moveTo(x1, y1)
    lineTo(x2, y2)
}
