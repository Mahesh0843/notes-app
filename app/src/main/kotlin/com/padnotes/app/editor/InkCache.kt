package com.padnotes.app.editor

data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val isEmpty get() = right <= left || bottom <= top

    fun intersect(o: Area) =
        Area(maxOf(left, o.left), maxOf(top, o.top), minOf(right, o.right), minOf(bottom, o.bottom))

    fun overlaps(o: Area) = left < o.right && o.left < right && top < o.bottom && o.top < bottom

    fun contains(o: Area, tolerance: Float) = left <= o.left + tolerance && top <= o.top + tolerance &&
        right >= o.right - tolerance && bottom >= o.bottom - tolerance
}

/** Which part of the page the finished-ink image covers, and at what zoom it was drawn. */
data class InkCache(val viewport: Viewport, val pageArea: Area) {

    fun isUsable(now: Viewport, limits: ViewportLimits, moving: Boolean): Boolean {
        // While pinching, a slightly soft image is better than a slow one. It is redrawn afterwards.
        if (!moving && now.scale != viewport.scale) return false
        val visible = visiblePageArea(now, limits, margin = 0f)
        return visible.isEmpty || pageArea.contains(visible, tolerance = 1f / now.scale)
    }

    companion object {
        /** Extra area on each side, as a part of the view size, so that small moves need no redraw. */
        private const val MARGIN = 0.25f

        fun plan(viewport: Viewport, limits: ViewportLimits) =
            InkCache(viewport, visiblePageArea(viewport, limits, MARGIN))

        private fun visiblePageArea(v: Viewport, limits: ViewportLimits, margin: Float): Area {
            val mx = limits.viewWidth * margin
            val my = limits.viewHeight * margin
            return Area(
                v.toPageX(-mx),
                v.toPageY(-my),
                v.toPageX(limits.viewWidth + mx),
                v.toPageY(limits.viewHeight + my),
            ).intersect(Area(0f, 0f, limits.page.width, limits.page.height))
        }
    }
}
