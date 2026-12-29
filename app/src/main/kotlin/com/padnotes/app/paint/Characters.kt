package com.padnotes.app.paint

import com.padnotes.app.paint.Figure.Companion.INK
import com.padnotes.app.paint.Figure.Companion.WHITE

/** Characters made for this app. Numbers of steps belong to the sentences in the texts of the app. */
internal object Characters {
    private fun rgb(value: Int) = value or (0xFF shl 24)

    private val LIME = rgb(0xA6E22E)
    private val VIOLET = rgb(0x5B2A9D)
    private val ORANGE = rgb(0xFF8A1F)
    private val YELLOW = rgb(0xFFD93D)
    private val PINK = rgb(0xFF5FA8)
    private val TEAL = rgb(0x16C2B5)
    private val NAVY = rgb(0x26306B)
    private val CREAM = rgb(0xFFF1D6)
    private val LIGHT_SKIN = rgb(0xFFDCC2)
    private val BROWN_SKIN = rgb(0xA8683F)
    private val BLUSH = rgb(0xFFB0A6)
    private val STONE = rgb(0x8E94A8)

    val EYES = Figure {
        step(1)
        sketch { moveTo(120f, 420f); lineTo(1_080f, 420f); moveTo(600f, 180f); lineTo(600f, 660f) }
        step(2)
        both {
            shape(WHITE) { moveTo(205f, 425f); cubicTo(235f, 250f, 470f, 210f, 505f, 420f); cubicTo(485f, 600f, 250f, 610f, 205f, 425f) }
            step(3)
            oval(270f, 285f, 450f, 565f, VIOLET)
            shape(PINK) { moveTo(285f, 490f); quadTo(360f, 420f, 435f, 490f); quadTo(405f, 562f, 360f, 565f); quadTo(315f, 562f, 285f, 490f) }
            oval(318f, 355f, 402f, 490f, INK)
            step(4)
            circle(322f, 350f, 34f, WHITE)
            circle(405f, 500f, 18f, WHITE)
            step(5)
            shape(INK) {
                moveTo(130f, 390f); quadTo(175f, 385f, 195f, 350f); lineTo(150f, 325f); quadTo(195f, 330f, 222f, 310f)
                cubicTo(310f, 205f, 490f, 215f, 512f, 425f); cubicTo(455f, 265f, 290f, 265f, 205f, 432f); quadTo(170f, 425f, 130f, 390f)
            }
            shape { moveTo(275f, 590f); quadTo(360f, 625f, 440f, 580f) }
            step(6)
            shape(INK) { moveTo(190f, 215f); quadTo(330f, 110f, 505f, 170f); quadTo(340f, 145f, 190f, 215f) }
            star(545f, 640f, 34f, YELLOW, points = 4)
        }
    }

    /** A climber with the feet and the tail of a gecko, on a roof at night. */
    val GECKO = Figure {
        step(7)
        circle(600f, 330f, 300f, rgb(0xFFF3B8))
        circle(420f, 210f, 26f, rgb(0xF6DE8D)); circle(790f, 400f, 34f, rgb(0xF6DE8D)); circle(760f, 180f, 18f, rgb(0xF6DE8D))
        for ((x, y) in listOf(140f to 140f, 1_060f to 130f, 110f to 460f, 1_090f to 560f)) star(x, y, 24f, YELLOW, points = 4)
        box(170f, 676f, 1_030f, 770f, STONE, 6f)
        line(170f, 722f, 1_030f, 722f)
        for (x in listOf(290f, 510f, 730f, 950f)) line(x, 678f, x, 722f)
        for (x in listOf(230f, 400f, 620f, 840f)) line(x, 722f, x, 768f)
        step(6)
        shape(LIME) {
            moveTo(640f, 590f); cubicTo(850f, 670f, 1_040f, 540f, 985f, 400f); cubicTo(950f, 320f, 845f, 340f, 850f, 420f)
            cubicTo(855f, 475f, 925f, 470f, 915f, 415f); cubicTo(955f, 510f, 830f, 560f, 660f, 520f)
        }
        shape(ORANGE) { moveTo(540f, 370f); cubicTo(450f, 330f, 390f, 420f, 230f, 340f); lineTo(262f, 392f); lineTo(215f, 420f); cubicTo(380f, 490f, 460f, 410f, 545f, 410f) }
        step(5)
        both {
            shape(VIOLET) {
                moveTo(545f, 500f); cubicTo(480f, 400f, 375f, 385f, 345f, 445f); cubicTo(322f, 500f, 365f, 590f, 392f, 655f); lineTo(462f, 655f)
                cubicTo(445f, 610f, 432f, 570f, 440f, 540f); cubicTo(470f, 580f, 510f, 605f, 560f, 605f)
            }
            circle(362f, 672f, 24f, LIME); circle(458f, 674f, 24f, LIME); circle(410f, 682f, 27f, LIME)
        }
        step(4)
        shape(VIOLET) { moveTo(520f, 380f); cubicTo(488f, 450f, 498f, 545f, 535f, 605f); lineTo(665f, 605f); cubicTo(702f, 545f, 712f, 450f, 680f, 380f) }
        shape(LIME) { moveTo(550f, 400f); cubicTo(535f, 480f, 560f, 560f, 600f, 590f); cubicTo(640f, 560f, 665f, 480f, 650f, 400f) }
        shape { moveTo(552f, 470f); quadTo(600f, 492f, 648f, 470f); moveTo(562f, 520f); quadTo(600f, 542f, 638f, 520f) }
        both {
            shape(VIOLET) { moveTo(528f, 395f); cubicTo(468f, 450f, 478f, 560f, 494f, 652f); lineTo(552f, 652f); cubicTo(540f, 570f, 535f, 500f, 562f, 440f) }
            box(484f, 598f, 562f, 640f, ORANGE, 14f)
            circle(488f, 668f, 21f, LIME); circle(560f, 668f, 21f, LIME); circle(524f, 678f, 24f, LIME)
        }
        shape(ORANGE) { moveTo(500f, 350f); quadTo(600f, 400f, 700f, 350f); quadTo(722f, 400f, 690f, 418f); quadTo(600f, 455f, 510f, 418f); quadTo(478f, 400f, 500f, 350f) }
        step(3)
        both { shape(ORANGE) { moveTo(505f, 175f); quadTo(490f, 95f, 535f, 60f); quadTo(570f, 95f, 575f, 150f) } }
        shape(ORANGE) { moveTo(562f, 145f); quadTo(570f, 55f, 600f, 25f); quadTo(630f, 55f, 638f, 145f) }
        step(2)
        shape(LIME) { moveTo(462f, 255f); cubicTo(455f, 95f, 745f, 95f, 738f, 255f); cubicTo(732f, 340f, 670f, 392f, 600f, 392f); cubicTo(530f, 392f, 468f, 340f, 462f, 255f) }
        shape { moveTo(540f, 335f); quadTo(600f, 372f, 660f, 335f); moveTo(532f, 328f); lineTo(546f, 342f); moveTo(668f, 328f); lineTo(654f, 342f) }
        step(3)
        circle(600f, 160f, 13f, VIOLET); circle(560f, 172f, 8f, VIOLET); circle(640f, 172f, 8f, VIOLET)
        shape(VIOLET) { moveTo(462f, 225f); quadTo(600f, 195f, 738f, 225f); lineTo(737f, 268f); quadTo(600f, 240f, 463f, 268f) }
        both {
            circle(535f, 252f, 60f, ORANGE)
            circle(535f, 252f, 44f, YELLOW)
            oval(525f, 218f, 545f, 286f, INK)
            circle(518f, 234f, 9f, WHITE)
        }
        step(1)
        sketch { addCircle(600f, 250f, 140f, android.graphics.Path.Direction.CW); moveTo(440f, 252f); lineTo(760f, 252f); moveTo(600f, 392f); lineTo(600f, 605f) }
    }

    /** Hair like a cloud, a cape, and one fist in the sky. */
    val COMET = Figure {
        fun android.graphics.Path.cloud(x: Float, y: Float, r: Float, bumps: Int) {
            for (i in 0..bumps) {
                val turn = 2 * Math.PI * i / bumps
                val px = x + (r * kotlin.math.cos(turn)).toFloat()
                val py = y + (r * kotlin.math.sin(turn)).toFloat()
                if (i == 0) { moveTo(px, py); continue }
                val middle = turn - Math.PI / bumps
                quadTo(x + (r * 1.5f * kotlin.math.cos(middle)).toFloat(), y + (r * 1.5f * kotlin.math.sin(middle)).toFloat(), px, py)
            }
        }
        step(7)
        for ((i, y) in listOf(200f, 300f, 400f).withIndex()) shape(listOf(PINK, YELLOW, TEAL)[i]) {
            moveTo(60f, y + 250); quadTo(260f, y + 120, 330f, y - 60); quadTo(290f, y + 150, 60f, y + 292)
        }
        for ((x, y) in listOf(130f to 130f, 990f to 330f, 1_060f to 600f, 960f to 110f)) star(x, y, 34f, YELLOW)
        step(6)
        shape(PINK) {
            moveTo(530f, 400f); cubicTo(440f, 500f, 400f, 620f, 330f, 720f); quadTo(400f, 700f, 440f, 750f); quadTo(500f, 700f, 550f, 745f)
            quadTo(600f, 700f, 650f, 745f); quadTo(700f, 700f, 760f, 750f); quadTo(800f, 700f, 870f, 720f); cubicTo(800f, 620f, 760f, 500f, 670f, 400f)
        }
        step(3)
        shape(rgb(0x7A2BE2)) { cloud(600f, 205f, 138f, 11) }
        step(5)
        both {
            shape(TEAL) { moveTo(548f, 555f); lineTo(536f, 690f); lineTo(596f, 690f); lineTo(600f, 575f) }
            box(520f, 672f, 599f, 750f, ORANGE, 18f)
            line(522f, 696f, 597f, 696f)
        }
        shape(YELLOW) {
            moveTo(548f, 415f); cubicTo(470f, 425f, 400f, 480f, 404f, 516f); cubicTo(418f, 556f, 490f, 566f, 550f, 562f); lineTo(550f, 520f)
            cubicTo(505f, 522f, 476f, 516f, 468f, 506f); cubicTo(484f, 484f, 512f, 470f, 550f, 468f)
        }
        shape(YELLOW) { moveTo(645f, 415f); cubicTo(730f, 410f, 800f, 340f, 800f, 235f); lineTo(858f, 238f); cubicTo(862f, 370f, 780f, 470f, 650f, 480f) }
        box(784f, 214f, 874f, 254f, TEAL, 14f)
        box(788f, 130f, 870f, 216f, ORANGE, 26f)
        shape { moveTo(808f, 134f); lineTo(808f, 168f); moveTo(829f, 132f); lineTo(829f, 168f); moveTo(850f, 134f); lineTo(850f, 168f); moveTo(792f, 178f); quadTo(830f, 168f, 846f, 188f) }
        step(4)
        shape(YELLOW) { moveTo(535f, 400f); quadTo(552f, 480f, 545f, 562f); lineTo(655f, 562f); quadTo(648f, 480f, 665f, 400f) }
        star(600f, 478f, 38f, PINK)
        box(540f, 540f, 660f, 572f, ORANGE, 8f)
        step(1)
        sketch { addCircle(600f, 270f, 140f, android.graphics.Path.Direction.CW); moveTo(440f, 275f); lineTo(760f, 275f); moveTo(600f, 415f); lineTo(600f, 750f) }
        step(2)
        shape(BROWN_SKIN) { moveTo(482f, 240f); cubicTo(480f, 350f, 540f, 415f, 600f, 415f); cubicTo(660f, 415f, 720f, 350f, 718f, 240f); cubicTo(700f, 140f, 500f, 140f, 482f, 240f) }
        step(2)
        shape(TEAL) { moveTo(462f, 222f); quadTo(600f, 250f, 738f, 222f); quadTo(735f, 325f, 665f, 322f); quadTo(620f, 318f, 600f, 288f); quadTo(580f, 318f, 535f, 322f); quadTo(465f, 325f, 462f, 222f) }
        both { eye(540f, 275f, rgb(0xE0348B), 0.55f) }
        shape(WHITE) { moveTo(560f, 350f); quadTo(600f, 364f, 640f, 350f); quadTo(630f, 392f, 600f, 392f); quadTo(570f, 392f, 560f, 350f) }
        shape { moveTo(592f, 330f); quadTo(600f, 336f, 608f, 330f) }
        step(3)
        shape(rgb(0x7A2BE2)) {
            moveTo(478f, 232f); quadTo(455f, 160f, 520f, 130f); quadTo(600f, 90f, 680f, 130f); quadTo(745f, 160f, 722f, 232f)
            quadTo(700f, 238f, 680f, 208f); quadTo(650f, 235f, 625f, 205f); quadTo(600f, 232f, 575f, 205f); quadTo(550f, 235f, 520f, 208f); quadTo(500f, 238f, 478f, 232f)
        }
    }

    /** A giant robot with the horns of a ram. */
    val MECHA = Figure {
        step(6)
        both {
            shape(ORANGE) { moveTo(500f, 330f); lineTo(230f, 90f); lineTo(215f, 210f); lineTo(275f, 240f); lineTo(262f, 330f); lineTo(400f, 420f) }
            line(275f, 240f, 420f, 340f)
        }
        step(5)
        both {
            poly(CREAM, 515f, 600f, 592f, 600f, 588f, 690f, 480f, 690f)
            poly(TEAL, 470f, 682f, 592f, 682f, 594f, 765f, 430f, 765f)
            box(488f, 636f, 572f, 676f, ORANGE, 12f)
            line(452f, 726f, 592f, 726f)
        }
        poly(NAVY, 500f, 545f, 700f, 545f, 665f, 632f, 535f, 632f)
        step(4)
        both {
            box(352f, 440f, 432f, 520f, STONE, 16f)
            box(330f, 640f, 442f, 722f, STONE, 24f)
            for (x in listOf(358f, 386f, 414f)) line(x, 676f, x, 718f)
            poly(CREAM, 318f, 505f, 456f, 505f, 470f, 650f, 304f, 650f)
            box(346f, 540f, 428f, 612f, TEAL, 14f)
            circle(395f, 385f, 98f, TEAL)
            circle(395f, 385f, 56f, CREAM)
            star(395f, 385f, 34f, ORANGE, points = 4)
        }
        step(3)
        poly(CREAM, 455f, 310f, 745f, 310f, 712f, 480f, 680f, 560f, 520f, 560f, 488f, 480f)
        poly(NAVY, 540f, 310f, 660f, 310f, 635f, 345f, 565f, 345f)
        circle(600f, 430f, 62f, ORANGE)
        circle(600f, 430f, 40f, YELLOW)
        shape { moveTo(582f, 420f); quadTo(588f, 402f, 606f, 402f) }
        both { shape { moveTo(478f, 350f); lineTo(528f, 350f); moveTo(484f, 374f); lineTo(524f, 374f) } }
        step(1)
        box(515f, 150f, 685f, 318f, CREAM, 44f)
        step(2)
        both {
            shape(ORANGE) {
                moveTo(530f, 160f); cubicTo(450f, 70f, 350f, 130f, 372f, 220f); cubicTo(390f, 290f, 480f, 280f, 478f, 225f)
                cubicTo(474f, 185f, 422f, 190f, 430f, 225f); cubicTo(405f, 175f, 465f, 145f, 520f, 215f)
            }
            line(452f, 112f, 462f, 158f); line(385f, 158f, 420f, 178f); line(380f, 238f, 428f, 230f)
        }
        poly(ORANGE, 585f, 150f, 615f, 150f, 625f, 90f, 600f, 60f, 575f, 90f)
        box(532f, 196f, 668f, 256f, NAVY, 26f)
        both { shape(YELLOW) { moveTo(548f, 214f); lineTo(588f, 230f); quadTo(570f, 246f, 552f, 238f) } }
        for (y in listOf(276f, 292f)) line(566f, y, 634f, y)
    }

    /** An anime portrait with a large hat. */
    val WITCH = Figure {
        val hair = rgb(0x5FE0C2)
        step(5)
        shape(hair) { moveTo(420f, 235f); cubicTo(360f, 520f, 400f, 650f, 310f, 775f); quadTo(600f, 720f, 890f, 775f); cubicTo(800f, 650f, 840f, 520f, 780f, 235f) }
        step(6)
        shape(LIGHT_SKIN) { moveTo(555f, 530f); lineTo(645f, 530f); lineTo(655f, 640f); lineTo(545f, 640f) }
        shape(VIOLET) { moveTo(548f, 605f); quadTo(400f, 620f, 372f, 790f); lineTo(828f, 790f); quadTo(800f, 620f, 652f, 605f); quadTo(600f, 660f, 548f, 605f) }
        both { shape(PINK) { moveTo(600f, 665f); lineTo(545f, 598f); quadTo(490f, 610f, 455f, 640f); lineTo(520f, 725f) } }
        star(600f, 680f, 42f, YELLOW)
        step(1)
        sketch { addCircle(600f, 340f, 172f, android.graphics.Path.Direction.CW); moveTo(600f, 170f); lineTo(600f, 590f); moveTo(420f, 410f); lineTo(780f, 410f) }
        step(2)
        shape(LIGHT_SKIN) { moveTo(430f, 330f); cubicTo(430f, 480f, 505f, 545f, 600f, 588f); cubicTo(695f, 545f, 770f, 480f, 770f, 330f); cubicTo(755f, 200f, 445f, 200f, 430f, 330f) }
        step(3)
        both {
            oval(470f, 468f, 530f, 496f, BLUSH, lined = false)
            eye(515f, 412f, VIOLET, 0.95f)
        }
        step(4)
        shape { moveTo(596f, 478f); lineTo(604f, 482f) }
        shape(PINK) { moveTo(570f, 508f); quadTo(600f, 522f, 630f, 508f); quadTo(622f, 545f, 600f, 545f); quadTo(578f, 545f, 570f, 508f) }
        both { shape { moveTo(468f, 345f); quadTo(510f, 325f, 552f, 342f) } }
        step(5)
        both { shape(hair) { moveTo(430f, 235f); cubicTo(380f, 430f, 395f, 560f, 430f, 665f); cubicTo(462f, 580f, 458f, 480f, 442f, 400f); lineTo(462f, 235f) } }
        shape(hair) {
            moveTo(422f, 385f); cubicTo(375f, 150f, 825f, 150f, 778f, 385f); quadTo(758f, 340f, 745f, 290f); quadTo(720f, 335f, 668f, 348f); quadTo(676f, 315f, 666f, 280f)
            quadTo(630f, 340f, 562f, 348f); quadTo(582f, 310f, 572f, 280f); quadTo(535f, 335f, 474f, 345f); quadTo(486f, 315f, 480f, 288f); quadTo(445f, 330f, 422f, 385f)
        }
        step(7)
        shape(NAVY) { moveTo(440f, 245f); cubicTo(490f, 130f, 580f, 60f, 760f, 25f); cubicTo(700f, 65f, 690f, 90f, 720f, 130f); quadTo(750f, 180f, 760f, 245f) }
        shape { moveTo(655f, 62f); quadTo(660f, 95f, 700f, 98f) }
        shape(PINK) { moveTo(440f, 245f); quadTo(448f, 215f, 462f, 195f); quadTo(600f, 140f, 746f, 190f); quadTo(756f, 215f, 760f, 245f) }
        star(600f, 178f, 44f, YELLOW)
        shape(NAVY) { moveTo(290f, 290f); quadTo(600f, 120f, 910f, 290f); quadTo(600f, 230f, 290f, 290f) }
    }

    /** An anime portrait with hair in the wind, and a bolt of lightning in it. */
    val SWORDSMAN = Figure {
        val hair = rgb(0x2D6BE0)
        step(7)
        shape(rgb(0x7C4A2D)) { moveTo(790f, 560f); lineTo(925f, 290f); lineTo(972f, 314f); lineTo(838f, 584f) }
        for (i in 1..5) line(790f + i * 22, 560f - i * 44, 838f + (i + 0.5f) * 22, 584f - (i + 0.5f) * 44)
        shape(YELLOW) { moveTo(745f, 545f); lineTo(870f, 607f); lineTo(855f, 638f); lineTo(730f, 576f) }
        step(6)
        shape(LIGHT_SKIN) { moveTo(545f, 520f); lineTo(655f, 520f); lineTo(665f, 700f); lineTo(600f, 760f); lineTo(535f, 700f) }
        both {
            shape(NAVY) { moveTo(470f, 625f); quadTo(330f, 650f, 290f, 790f); lineTo(600f, 790f); lineTo(520f, 640f) }
            shape(ORANGE) { moveTo(462f, 520f); quadTo(500f, 560f, 545f, 640f); lineTo(600f, 780f); quadTo(500f, 740f, 440f, 650f) }
        }
        step(2)
        both {
            shape(LIGHT_SKIN) { moveTo(446f, 365f); cubicTo(400f, 340f, 402f, 450f, 456f, 462f) }
            shape { moveTo(424f, 385f); quadTo(432f, 410f, 442f, 420f) }
        }
        shape(LIGHT_SKIN) { moveTo(440f, 320f); cubicTo(440f, 470f, 500f, 535f, 575f, 588f); lineTo(625f, 588f); cubicTo(700f, 535f, 760f, 470f, 760f, 320f); cubicTo(745f, 190f, 455f, 190f, 440f, 320f) }
        step(1)
        sketch { addCircle(600f, 335f, 165f, android.graphics.Path.Direction.CW); moveTo(600f, 165f); lineTo(600f, 590f); moveTo(425f, 415f); lineTo(775f, 415f) }
        step(3)
        both { eye(518f, 418f, rgb(0xF2A900), 0.88f, open = 0.66f) }
        step(4)
        both { shape(INK) { moveTo(448f, 352f); lineTo(562f, 380f); lineTo(556f, 394f); quadTo(500f, 372f, 448f, 352f) } }
        shape { moveTo(598f, 462f); lineTo(588f, 488f); lineTo(602f, 490f); moveTo(556f, 532f); quadTo(605f, 540f, 648f, 520f); moveTo(588f, 552f); lineTo(614f, 551f) }
        step(5)
        shape(hair) {
            moveTo(432f, 400f); quadTo(385f, 310f, 420f, 235f); lineTo(355f, 240f); quadTo(410f, 135f, 500f, 115f); lineTo(462f, 62f); quadTo(560f, 50f, 632f, 92f)
            quadTo(660f, 50f, 715f, 25f); quadTo(715f, 85f, 748f, 122f); quadTo(800f, 105f, 865f, 112f); quadTo(805f, 165f, 808f, 218f); quadTo(850f, 225f, 900f, 262f)
            quadTo(815f, 280f, 770f, 400f); quadTo(772f, 335f, 742f, 285f); quadTo(735f, 340f, 690f, 365f); quadTo(695f, 315f, 672f, 275f); quadTo(640f, 345f, 566f, 368f)
            quadTo(592f, 320f, 584f, 275f); quadTo(535f, 340f, 474f, 352f); quadTo(494f, 312f, 488f, 278f); quadTo(448f, 320f, 432f, 400f)
        }
        poly(YELLOW, 628f, 105f, 560f, 178f, 602f, 178f, 578f, 262f, 668f, 158f, 622f, 160f, 664f, 108f)
    }

    /** From old tales: the more tails a fox has, the wiser it is. */
    val FOX = Figure {
        val fur = rgb(0xFF9A3D)
        val flame = rgb(0x46C7FF)
        step(6)
        both {
            shape(fur) { moveTo(560f, 700f); cubicTo(400f, 770f, 210f, 690f, 235f, 440f); cubicTo(300f, 560f, 430f, 540f, 540f, 600f) }
            shape(flame) { moveTo(235f, 440f); quadTo(215f, 560f, 255f, 628f); quadTo(280f, 590f, 305f, 612f); quadTo(312f, 570f, 339f, 531f); cubicTo(297f, 514f, 261f, 488f, 235f, 440f) }
            shape(fur) { moveTo(560f, 660f); cubicTo(380f, 620f, 270f, 440f, 330f, 230f); cubicTo(380f, 390f, 480f, 480f, 560f, 540f) }
            shape(flame) { moveTo(330f, 230f); quadTo(282f, 350f, 312f, 452f); quadTo(340f, 415f, 368f, 440f); quadTo(372f, 400f, 409f, 391f); cubicTo(378f, 347f, 350f, 294f, 330f, 230f) }
        }
        step(5)
        shape(fur) { moveTo(510f, 480f); cubicTo(440f, 600f, 450f, 700f, 480f, 760f); lineTo(720f, 760f); cubicTo(750f, 700f, 760f, 600f, 690f, 480f) }
        shape(CREAM) { moveTo(535f, 500f); quadTo(530f, 580f, 560f, 600f); lineTo(572f, 640f); lineTo(600f, 612f); lineTo(628f, 640f); lineTo(640f, 600f); quadTo(670f, 580f, 665f, 500f) }
        both {
            shape(fur) { moveTo(520f, 640f); quadTo(505f, 700f, 520f, 740f); lineTo(592f, 740f); quadTo(598f, 700f, 585f, 650f) }
            oval(500f, 715f, 596f, 772f, INK)
        }
        step(2)
        both {
            shape(fur) { moveTo(415f, 270f); quadTo(385f, 120f, 412f, 35f); quadTo(510f, 80f, 562f, 180f) }
            shape(PINK) { moveTo(440f, 228f); quadTo(420f, 140f, 434f, 88f); quadTo(490f, 120f, 520f, 178f) }
        }
        step(1)
        shape(fur) { moveTo(600f, 150f); cubicTo(740f, 150f, 830f, 250f, 850f, 400f); cubicTo(760f, 420f, 720f, 520f, 600f, 535f); cubicTo(480f, 520f, 440f, 420f, 350f, 400f); cubicTo(370f, 250f, 460f, 150f, 600f, 150f) }
        step(3)
        both { shape(CREAM) { moveTo(350f, 400f); quadTo(440f, 340f, 520f, 410f); quadTo(575f, 440f, 600f, 535f); cubicTo(480f, 520f, 440f, 420f, 350f, 400f) } }
        both { eye(488f, 362f, flame, 0.85f) }
        step(4)
        shape(INK) { moveTo(576f, 446f); quadTo(600f, 434f, 624f, 446f); quadTo(616f, 470f, 600f, 474f); quadTo(584f, 470f, 576f, 446f) }
        shape { moveTo(600f, 474f); quadTo(592f, 500f, 566f, 492f); moveTo(600f, 474f); quadTo(608f, 500f, 634f, 492f) }
        shape(flame) { moveTo(600f, 290f); cubicTo(560f, 260f, 580f, 225f, 600f, 185f); cubicTo(620f, 225f, 640f, 260f, 600f, 290f) }
        both { circle(558f, 268f, 11f, WHITE); circle(532f, 290f, 7f, WHITE) }
    }
}
