package com.padnotes.app.paint

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.withSave
import com.padnotes.app.editor.PadSettings
import com.padnotes.app.editor.PageSize
import com.padnotes.app.editor.PanZoom
import com.padnotes.app.editor.PenPressure
import com.padnotes.app.editor.Pointer
import com.padnotes.app.editor.TouchRouter
import com.padnotes.app.editor.Viewport
import com.padnotes.app.editor.ViewportLimits
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Shows a painting and paints on it. In the studio the pen paints and fingers move the painting, as in the
 * notebooks. When [playful], every finger paints at the same time and the painting stays where it is.
 */
@SuppressLint("ViewConstructor")
class PaintSurfaceView(
    context: Context,
    private val session: PaintSession,
    private val playful: Boolean,
    private val tools: () -> PaintTools,
    private val settings: () -> PadSettings,
    private val actions: Actions,
) : View(context), TouchRouter.Actions {
    interface Actions {
        fun fill(x: Int, y: Int)
        fun pick(color: Int)

        /** The pen is at this height of the painting, from 0 at the top to 1. */
        fun onPaint(height: Float)

        /** The painting may be shown but not changed at the moment. */
        fun onRefused()
    }

    private val density = resources.displayMetrics.density
    private val page = PageSize(PAINTING_WIDTH.toFloat(), PAINTING_HEIGHT.toFloat())
    private val router = TouchRouter(this)
    private val panZoom = PanZoom(ViewConfiguration.get(context).scaledTouchSlop.toFloat())
    private var limits: ViewportLimits? = null
    var viewport: Viewport? = null
        private set
    private var beforeMoving: Viewport? = null
    private var event: MotionEvent? = null
    private var xs = FloatArray(10)
    private var ys = FloatArray(10)

    /** While a shape is drawn, its start and end in the painting. */
    private var shape: FloatArray? = null
    private var shapeStyle: StrokeStyle? = null
    private var moving: LayerMove? = null
    private var lastPenMs = 0L

    private val checks = Paint().apply {
        val side = 16
        val tile = createBitmap(side * 2, side * 2, Bitmap.Config.ARGB_8888)
        tile.eraseColor(Color.rgb(222, 222, 222))
        Canvas(tile).drawRect(0f, 0f, side.toFloat(), side.toFloat(), Paint().apply { color = Color.WHITE })
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var lines: Bitmap? = null

    /** Darkens what is below, so that paint never hides the lines and they never cover a drawn one. */
    private val linesPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.MULTIPLY }

    /** Shows [lines] to draw over. They are not part of the painting. */
    fun follow(lines: Bitmap?, strength: Float) {
        this.lines = lines
        linesPaint.alpha = Math.round(strength * 255)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        val new = ViewportLimits(w.toFloat(), h.toFloat(), INSET_DP * density, page, whole = true)
        val shown = viewport
        val old = limits
        limits = new
        viewport = if (shown == null || old == null) new.fit() else new.carryOver(shown, old)
    }

    fun fit() {
        viewport = limits?.fit()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val v = viewport ?: return
        val picture = session.picture
        canvas.withSave {
            translate(v.offsetX, v.offsetY)
            scale(v.scale, v.scale)
            clipRect(0f, 0f, page.width, page.height)
            if (Color.alpha(picture.paper) < 255) drawPaint(checks)
            drawColor(picture.paper)
            for (layer in picture.layers) {
                if (!layer.visible) continue
                val move = moving
                when {
                    layer.id != picture.activeId -> layer.tiles.draw(this, layer.paint())
                    move != null -> withSave {
                        concat(move.matrix)
                        // One image, as turned tiles would show thin lines between them.
                        drawBitmap(move.image, 0f, 0f, layer.paint())
                    }
                    else -> session.painter.drawPreview(this, layer)
                }
            }
            lines?.let { drawBitmap(it, 0f, 0f, linesPaint) }
            drawGuides(this, v)
        }
    }

    private fun drawGuides(canvas: Canvas, v: Viewport) {
        val symmetry = tools().symmetry
        if (symmetry != Symmetry.NONE && !playful) {
            hint.color = 0x553A86FF
            hint.strokeWidth = density / v.scale
            for (copy in symmetry.copies) canvas.withSave {
                rotate(copy.degrees, page.width / 2, page.height / 2)
                drawLine(page.width / 2, page.height / 2, page.width / 2, -page.width, hint)
            }
        }
        val s = shape ?: return
        val style = shapeStyle ?: return
        hint.color = style.color
        hint.alpha = 160
        hint.strokeWidth = maxOf(density / v.scale, style.size * 0.5f)
        val path = Path().apply {
            forEachShapePoint(tools().guide, s) { x, y, first -> if (first) moveTo(x, y) else lineTo(x, y) }
        }
        for (copy in style.symmetry.copies) canvas.withSave {
            if (copy.degrees != 0f) rotate(copy.degrees, page.width / 2, page.height / 2)
            if (copy.flipped) scale(-1f, 1f, page.width / 2, page.height / 2)
            drawPath(path, hint)
        }
    }

    // Input

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val pen = pointerType(event.getToolType(0)) == Pointer.PEN
        if (pen) {
            lastPenMs = event.eventTime
            if (!playful) router.penHover(event.eventTime)
        }
        return pen
    }

    @SuppressLint("ClickableViewAccessibility") // A drawing surface has no click action.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        this.event = event
        if (playful) play(event) else route(event)
        this.event = null
        return true
    }

    private fun route(event: MotionEvent) {
        router.fingersDraw = settings().fingerDraws
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                router.down(event.getPointerId(index), pointerType(event.getToolType(index)), event.eventTime)
            MotionEvent.ACTION_MOVE -> router.move(event.eventTime)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                router.up(event.getPointerId(index), event.flags and MotionEvent.FLAG_CANCELED != 0, event.eventTime)
            MotionEvent.ACTION_CANCEL -> router.cancel(event.eventTime)
        }
    }

    private val playing = HashSet<Int>()

    /** Every pointer paints. But a hand that lies on the screen while the pen is used does not. */
    private fun play(event: MotionEvent) {
        val index = event.actionIndex
        val id = event.getPointerId(index)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val pen = pointerType(event.getToolType(index)) == Pointer.PEN
                if (!pen && lastPenMs != 0L && event.eventTime - lastPenMs < PALM_MS) return
                if (pen) {
                    lastPenMs = event.eventTime
                    if (playing.isNotEmpty()) cancelPlay()
                }
                if (startPainting(id, onlyBrush = playing.isNotEmpty())) playing += id
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    if (pointerType(event.getToolType(i)) == Pointer.PEN) lastPenMs = event.eventTime
                }
                for (finger in playing) extendStroke(finger)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> if (playing.remove(id)) finishStroke(id)
            MotionEvent.ACTION_CANCEL -> cancelPlay()
        }
    }

    private fun cancelPlay() {
        playing.clear()
        session.painter.cancel()
        invalidate()
    }

    private fun pointerType(toolType: Int) = when (toolType) {
        MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> Pointer.PEN
        MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_MOUSE -> Pointer.FINGER
        else -> Pointer.OTHER
    }

    private fun pressure(index: Int, history: Int = -1): Float {
        val event = event ?: return 1f
        // What a finger reports as pressure means nothing.
        val real = pointerType(event.getToolType(index)) == Pointer.PEN && settings().pressure != PenPressure.OFF
        if (!real) return FINGER_PRESSURE
        return (if (history < 0) event.getPressure(index) else event.getHistoricalPressure(index, history)).coerceIn(0f, 1f)
    }

    override fun startStroke(pointerId: Int) {
        startPainting(pointerId, onlyBrush = false)
    }

    private fun startPainting(pointerId: Int, onlyBrush: Boolean): Boolean {
        val event = event ?: return false
        val v = viewport ?: return false
        if (session.busy) return false
        val index = event.findPointerIndex(pointerId)
        val x = v.toPageX(event.getX(index))
        val y = v.toPageY(event.getY(index))
        val tools = tools()
        val eraser = event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER
        val layer = session.picture.active
        if (tools.current == PaintTool.PICK && !eraser) {
            if (!onlyBrush) pick(x, y)
            return !onlyBrush
        }
        if (!layer.visible) {
            actions.onRefused()
            return false
        }
        if (!eraser && tools.current == PaintTool.FILL) {
            if (!onlyBrush) actions.fill(x.toInt(), y.toInt())
            return false
        }
        if (!eraser && tools.current == PaintTool.MOVE) {
            if (!onlyBrush) startLayerMove(x, y)
            return !onlyBrush
        }
        requestUnbufferedDispatch(event)
        val style = tools.style(eraser)
        if (tools.guide != Guide.FREE && !playful) {
            shape = floatArrayOf(x, y, x, y)
            shapeStyle = style
        } else {
            session.painter.start(pointerId, style, layer, x, y, pressure(index))
            actions.onPaint(y / page.height)
        }
        invalidate()
        return true
    }

    override fun extendStroke(pointerId: Int) {
        val event = event ?: return
        val v = viewport ?: return
        val index = event.findPointerIndex(pointerId)
        if (index < 0) return
        val x = v.toPageX(event.getX(index))
        val y = v.toPageY(event.getY(index))
        if (tools().current == PaintTool.PICK && !session.painter.isPainting && shape == null) return pick(x, y)
        val move = moving
        val shape = shape
        if (move != null) {
            move.follow(event, v)
        } else if (shape != null) {
            shape[2] = x
            shape[3] = y
        } else {
            for (h in 0 until event.historySize) {
                session.painter.move(
                    pointerId, v.toPageX(event.getHistoricalX(index, h)), v.toPageY(event.getHistoricalY(index, h)), pressure(index, h),
                )
            }
            session.painter.move(pointerId, x, y, pressure(index))
            if (session.painter.isPainting) actions.onPaint(y / page.height)
        }
        invalidate()
    }

    override fun finishStroke(pointerId: Int) {
        val move = moving
        val shape = shape
        if (move != null) {
            finishLayerMove(move)
        } else if (shape != null) {
            paintShape(shape)
        } else if (session.painter.finish(pointerId)) {
            commit()
        }
        invalidate()
    }

    private fun commit() {
        val tiles = session.painter.result(session.picture.active.tiles)
        session.change { withPixels(tiles) }
    }

    private fun paintShape(points: FloatArray) {
        val style = shapeStyle ?: return
        shape = null
        shapeStyle = null
        if (hypot(points[2] - points[0], points[3] - points[1]) < 4) return
        forEachShapePoint(tools().guide, points) { x, y, first ->
            if (first) {
                session.painter.start(0, style, session.picture.active, x, y, SHAPE_PRESSURE)
            } else {
                session.painter.move(0, x, y, SHAPE_PRESSURE)
            }
        }
        if (session.painter.finish(0)) commit()
    }

    /** Many points on straight sides, so that the smoothing of the brush does not round the corners. */
    private fun steps(length: Float) = (length / 6).toInt().coerceIn(1, 600)

    private inline fun forEachShapePoint(guide: Guide, p: FloatArray, point: (x: Float, y: Float, first: Boolean) -> Unit) {
        val (x1, y1, x2, y2) = p
        point(if (guide == Guide.ELLIPSE) x2 else x1, if (guide == Guide.ELLIPSE) (y1 + y2) / 2 else y1, true)
        when (guide) {
            Guide.FREE -> Unit
            Guide.LINE -> steps(hypot(x2 - x1, y2 - y1)).let { n -> for (i in 1..n) point(x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n, false) }
            Guide.RECTANGLE -> {
                val corners = floatArrayOf(x1, y1, x2, y1, x2, y2, x1, y2, x1, y1)
                for (c in 0 until 4) {
                    val ax = corners[c * 2]
                    val ay = corners[c * 2 + 1]
                    val bx = corners[c * 2 + 2]
                    val by = corners[c * 2 + 3]
                    val n = steps(hypot(bx - ax, by - ay))
                    for (i in 1..n) point(ax + (bx - ax) * i / n, ay + (by - ay) * i / n, false)
                }
            }
            Guide.ELLIPSE -> for (i in 1..180) {
                val turn = 2 * Math.PI * i / 180
                point(((x1 + x2) / 2 + (x2 - x1) / 2 * cos(turn)).toFloat(), ((y1 + y2) / 2 + (y2 - y1) / 2 * sin(turn)).toFloat(), false)
            }
        }
    }

    override fun cancelStroke(pointerId: Int) {
        session.painter.cancel()
        shape = null
        shapeStyle = null
        moving = null
        invalidate()
    }

    /** Ends a stroke at once, for example because the app goes to the background. */
    fun finishPainting() {
        playing.clear()
        router.cancel(SystemClock.uptimeMillis())
        cancelStroke(0)
    }

    private var picking: Bitmap? = null
    private var pickingFrom: Picture? = null

    private fun pick(x: Float, y: Float) {
        if (x < 0 || y < 0 || x >= page.width || y >= page.height) return
        if (pickingFrom !== session.picture) {
            pickingFrom = session.picture
            picking = session.picture.toBitmap(PAINTING_WIDTH / 4)
        }
        picking?.let { actions.pick(it[x.toInt() / 4, y.toInt() / 4] or Color.BLACK) }
    }

    // Moving what is on a layer

    /** Every gesture starts again from the original pixels, so that several of them do not blur it more and more. */
    private class Moved(val original: Tiles, val matrix: Matrix, val result: Tiles)

    private var moved: Moved? = null

    private fun startLayerMove(x: Float, y: Float) {
        val tiles = session.picture.active.tiles
        val before = moved?.takeIf { it.result === tiles }
        moving = LayerMove(before?.original ?: tiles, Matrix(before?.matrix ?: Matrix()), x, y)
    }

    private fun finishLayerMove(move: LayerMove) {
        moving = null
        if (!move.changed) return
        val result = move.original.transformed(move.matrix)
        moved = Moved(move.original, move.matrix, result)
        session.change { withPixels(result) }
    }

    private class LayerMove(val original: Tiles, val matrix: Matrix, private var lastX: Float, private var lastY: Float) {
        val image: Bitmap = original.toBitmap()
        var changed = false

        fun follow(event: MotionEvent, v: Viewport) {
            val x = v.toPageX(event.x)
            val y = v.toPageY(event.y)
            if (x == lastX && y == lastY) return
            matrix.postTranslate(x - lastX, y - lastY)
            changed = true
            lastX = x
            lastY = y
        }

        fun pinch(scale: Float, degrees: Float, x: Float, y: Float, dx: Float, dy: Float) {
            matrix.postScale(scale, scale, x, y)
            matrix.postRotate(degrees, x, y)
            matrix.postTranslate(dx, dy)
            changed = true
        }
    }

    private var pinchAngle = 0f
    private var pinchSpread = 0f
    private var pinchX = 0f
    private var pinchY = 0f

    private fun readPinch(apply: Boolean) {
        val v = viewport ?: return
        val x = v.toPageX((xs[0] + xs[1]) / 2)
        val y = v.toPageY((ys[0] + ys[1]) / 2)
        val spread = hypot(xs[1] - xs[0], ys[1] - ys[0])
        val angle = Math.toDegrees(atan2(ys[1] - ys[0], xs[1] - xs[0]).toDouble()).toFloat()
        if (apply && pinchSpread > 0) moving?.pinch(spread / pinchSpread, angle - pinchAngle, pinchX, pinchY, x - pinchX, y - pinchY)
        pinchX = x
        pinchY = y
        pinchSpread = spread
        pinchAngle = angle
    }

    // TouchRouter.Actions: moving the page, or the layer with two fingers

    private val movesLayer get() = tools().current == PaintTool.MOVE && !session.busy && session.picture.active.visible

    override fun startMoving() {
        beforeMoving = viewport
        panZoom.start()
    }

    override fun fingersChanged() {
        val count = readFingers()
        if (count > 0) panZoom.rebase(xs, ys, count)
        if (count == 2 && movesLayer && moving == null) startLayerMove(0f, 0f) // Where it starts matters for one finger only.
        if (count == 2) readPinch(apply = false)
    }

    override fun move(): Boolean {
        val count = readFingers()
        if (count == 0) return false
        val old = viewport ?: return false
        val new = panZoom.move(old, limits ?: return false, xs, ys, count)
        if (moving != null) {
            if (count == 2) readPinch(apply = panZoom.passedSlop)
        } else {
            viewport = new
        }
        invalidate()
        return panZoom.passedSlop
    }

    override fun stopMoving(undo: Boolean) {
        moving?.let { if (undo) moving = null else finishLayerMove(it) }
        if (undo) viewport = beforeMoving
        invalidate()
    }

    override fun tap(fingers: Int) {
        if (!settings().tapGestures) return
        if (fingers == 2) session.undo() else if (fingers == 3) session.redo()
    }

    private fun readFingers(): Int {
        val event = event ?: return 0
        var count = 0
        for (id in router.fingers) {
            val index = event.findPointerIndex(id)
            if (index < 0 || count == xs.size) continue
            xs[count] = event.getX(index)
            ys[count++] = event.getY(index)
        }
        return count
    }

    private companion object {
        const val INSET_DP = 12f
        const val FINGER_PRESSURE = 0.6f
        const val SHAPE_PRESSURE = 0.6f
        const val PALM_MS = 600L
    }
}
