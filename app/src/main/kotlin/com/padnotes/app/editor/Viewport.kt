package com.padnotes.app.editor

/** Page size in page units. All ink is stored in these units, whatever the zoom or screen. */
data class PageSize(val width: Float, val height: Float) {
    companion object {
        /** A4 proportions. One unit is 0.21 mm of A4 paper. */
        val A4 = PageSize(1_000f, 1_414f)
    }
}

/** Maps page units to view pixels: `view = page * scale + offset`. */
data class Viewport(val scale: Float, val offsetX: Float, val offsetY: Float) {
    fun toPageX(viewX: Float) = (viewX - offsetX) / scale
    fun toPageY(viewY: Float) = (viewY - offsetY) / scale
    fun toViewX(pageX: Float) = pageX * scale + offsetX
    fun toViewY(pageY: Float) = pageY * scale + offsetY
}

/**
 * The limits within which a page can be moved and zoomed in a view of the given pixel size.
 * [inset] is the space kept free at the sides, so that the page can be moved clear of the toolbar.
 */
data class ViewportLimits(
    val viewWidth: Float,
    val viewHeight: Float,
    val inset: Float,
    val page: PageSize,
    /** Whether the page fits when all of it is visible, not just its width. */
    val whole: Boolean = false,
) {
    /** Page width fills the space between the insets. This is what the UI calls 100%. */
    val fitScale: Float = minOf(
        (viewWidth - 2 * inset).coerceAtLeast(viewWidth / 4) / page.width,
        if (whole) (viewHeight - 2 * inset).coerceAtLeast(viewHeight / 4) / page.height else Float.MAX_VALUE,
    )
    private val minScale = minOf(fitScale, viewHeight / page.height)
    private val maxScale = fitScale * MAX_ZOOM

    fun fit(): Viewport = clamp(Viewport(fitScale, (viewWidth - page.width * fitScale) / 2, inset / 4))

    fun pan(from: Viewport, dx: Float, dy: Float): Viewport =
        clamp(from.copy(offsetX = from.offsetX + dx, offsetY = from.offsetY + dy))

    /** Zooms so that the page point under ([focusX], [focusY]) stays there, unless a limit is reached. */
    fun zoom(from: Viewport, factor: Float, focusX: Float, focusY: Float): Viewport {
        val scale = (from.scale * factor).coerceIn(minScale, maxScale)
        return clamp(
            Viewport(scale, focusX - from.toPageX(focusX) * scale, focusY - from.toPageY(focusY) * scale),
        )
    }

    /** Keeps the zoom relative to fit, and the page point at the centre, when the view is resized. */
    fun carryOver(viewport: Viewport, old: ViewportLimits): Viewport {
        val scale = (viewport.scale / old.fitScale * fitScale).coerceIn(minScale, maxScale)
        val centerX = viewport.toPageX(old.viewWidth / 2)
        val centerY = viewport.toPageY(old.viewHeight / 2)
        return clamp(Viewport(scale, viewWidth / 2 - centerX * scale, viewHeight / 2 - centerY * scale))
    }

    fun clamp(v: Viewport) = v.copy(
        offsetX = clampAxis(v.offsetX, page.width * v.scale, viewWidth),
        offsetY = clampAxis(v.offsetY, page.height * v.scale, viewHeight),
    )

    private fun clampAxis(offset: Float, length: Float, view: Float): Float =
        if (length + 2 * inset <= view) (view - length) / 2 else offset.coerceIn(view - length - inset, inset)

    private companion object {
        const val MAX_ZOOM = 5f
    }
}
