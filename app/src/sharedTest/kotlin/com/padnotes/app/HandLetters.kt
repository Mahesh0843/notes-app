package com.padnotes.app

import kotlin.random.Random

/** Writes words as a hand would, stroke by stroke, for tests of what is made of handwriting. */
object HandLetters {
    /**
     * Strokes are separated by a semicolon. The pen goes through the points in soft curves, or in straight lines if a
     * stroke starts with a slash. The line is at 0, small letters are 10 high.
     */
    private val LETTERS = mapOf(
        'a' to "8,8 5,10 1,7 1,2 4,0 7,3 8,8 8,3 9,0 11,1",
        'b' to "/1,19 1,0;1,6 4,10 8,8 8,3 5,0 1,2",
        'c' to "8,8 5,10 1,7 1,3 4,0 8,2",
        'd' to "8,8 5,10 1,7 1,2 4,0 8,3;/8,19 8,0",
        'e' to "1,5 5,5 8,7 6,10 3,9 1,5 2,1 5,0 8,2",
        'f' to "8,17 6,19 4,16 4,8 4,0;/1,10 8,10",
        'g' to "8,8 5,10 1,7 1,3 4,1 7,3 8,9 8,0 6,-7 2,-6",
        'h' to "/1,19 1,0;1,6 4,10 7,8 8,4 8,0",
        'i' to "/2,10 2,0;/2,14 2.3,14.4",
        'l' to "/2,19 2,0",
        'm' to "/1,10 1,0;1,6 4,10 6,7 6,0;6,6 9,10 11,7 11,0",
        'n' to "/1,10 1,0;1,6 4,10 7,8 8,4 8,0",
        'o' to "5,10 1,7 1,3 5,0 9,3 9,7 5,10",
        'p' to "/1,10 1,-8;1,7 4,10 8,8 8,3 5,0 1,2",
        'r' to "/1,10 1,0;1,5 3,9 7,9",
        's' to "8,8 5,10 2,8 4,5.5 7,4 7,1 4,0 1,2",
        't' to "3,16 3,8 3,2 5,0 8,1;/0,11 7,11",
        'u' to "1,10 1,3 4,0 7,2 8,10 8,3 9,0",
        'w' to "/0,10 3,0 6,8 9,0 12,10",
        'y' to "/0,10 4,1;/8,10 4,0 1,-8",
    )

    /** Each stroke as x and y. [height] is that of small letters; all are in the units of the page. */
    fun write(text: String, x: Float, line: Float, height: Float = 14f): List<Pair<FloatArray, FloatArray>> {
        val unsteady = Random(text.hashCode())
        val strokes = ArrayList<Pair<FloatArray, FloatArray>>()
        val scale = height / 10
        var left = x
        for (letter in text) {
            if (letter == ' ') {
                left += 10 * scale
                continue
            }
            val shape = LETTERS.getValue(letter).split(';')
            val lift = unsteady.nextFloat() - 0.5f
            for (stroke in shape) {
                val points = stroke.removePrefix("/").split(' ').map { point -> point.split(',').map(String::toFloat) }
                val path = if (stroke.startsWith("/")) straight(points) else curved(points)
                strokes += FloatArray(path.size) { left + (path[it].first + path[it].second * 0.12f) * scale } to
                    FloatArray(path.size) { line - (path[it].second + lift) * scale }
            }
            left += (shape.maxOf { s -> s.removePrefix("/").split(' ').maxOf { it.substringBefore(',').toFloat() } } + 2.5f) * scale
        }
        return strokes
    }

    private fun straight(points: List<List<Float>>) = points.zipWithNext().flatMap { (a, b) ->
        List(STEPS) { i -> (a[0] + (b[0] - a[0]) * i / STEPS) to (a[1] + (b[1] - a[1]) * i / STEPS) }
    } + (points.last()[0] to points.last()[1])

    /** A Catmull-Rom spline. */
    private fun curved(points: List<List<Float>>) = points.indices.toList().dropLast(1).flatMap { k ->
        val p = List(4) { points[(k - 1 + it).coerceIn(points.indices)] }
        List(STEPS) { i ->
            val t = i.toFloat() / STEPS
            fun on(axis: Int) = 0.5f * (
                2 * p[1][axis] + (p[2][axis] - p[0][axis]) * t +
                    (2 * p[0][axis] - 5 * p[1][axis] + 4 * p[2][axis] - p[3][axis]) * t * t +
                    (3 * p[1][axis] - p[0][axis] - 3 * p[2][axis] + p[3][axis]) * t * t * t
                )
            on(0) to on(1)
        }
    } + (points.last()[0] to points.last()[1])

    private const val STEPS = 6
}
