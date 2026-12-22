package com.padnotes.app.ink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.strokes.Stroke
import androidx.input.motionprediction.MotionEventPredictor
import com.padnotes.app.editor.PanZoom
import com.padnotes.app.editor.Pointer
import com.padnotes.app.editor.ToolState
import com.padnotes.app.editor.TouchRouter
import com.padnotes.app.editor.Viewport
import com.padnotes.app.editor.ViewportLimits

/** Where the page is shown. Kept outside the view so that it survives the view being recreated. */
class PagePosition {
    var viewport: Viewport? = null
    var limits: ViewportLimits? = null
}

/**
 * The writing surface: finished ink below, and on top the low-latency layer with the stroke being drawn.
 * Input goes through [TouchRouter]; this class only carries out its decisions.
 */
@SuppressLint("ViewConstructor")
class InkSurfaceView(
    context: Context,
    private val document: PageDocument,
    private val position: PagePosition,
    private val insetPx: Float,
    private val onZoomChanged: (percent: Int) -> Unit,
) : FrameLayout(context), TouchRouter.Actions, InProgressStrokesFinishedListener {

    var tools = ToolState()

    private val dry = DryInkView(context, document)
    private val wet = InProgressStrokesView(context)
    private val router = TouchRouter(this)
    private val panZoom = PanZoom(ViewConfiguration.get(context).scaledTouchSlop.toFloat())

    /** Created by the first pen touch; fingers do not need it. */
    private val predictor by lazy(LazyThreadSafetyMode.NONE) { MotionEventPredictor.newInstance(this) }

    private var strokeId: InProgressStrokeId? = null
    private var beforeMoving: Viewport? = null
    private var toolbar: RectF? = null

    /** The event being handled; the router's callbacks read positions from it. */
    private var event: MotionEvent? = null
    private var xs = FloatArray(10)
    private var ys = FloatArray(10)

    init {
        addView(dry, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(wet, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        wet.addFinishedStrokesListener(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        document.onChange = dry::onDocumentChanged
        wet.eagerInit()
    }

    override fun onDetachedFromWindow() {
        document.onChange = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        val limits = ViewportLimits(w.toFloat(), h.toFloat(), insetPx, document.size)
        val old = position.limits
        val shown = position.viewport
        position.limits = limits
        moveTo(if (old == null || shown == null) limits.fit() else limits.carryOver(shown, old), moving = false)
    }

    /** The area of the floating toolbar, in this view's pixels. Wet ink is hidden below it. */
    fun setToolbarArea(area: RectF) {
        if (area == toolbar) return
        toolbar = RectF(area)
        updateMask()
    }

    fun fitPage() {
        position.limits?.let { moveTo(it.fit(), moving = false) }
    }

    private fun moveTo(viewport: Viewport, moving: Boolean) {
        val limits = position.limits ?: return
        position.viewport = viewport
        dry.show(viewport, limits, moving)
        onZoomChanged(Math.round(viewport.scale / limits.fitScale * 100))
        if (!moving) updateMask()
    }

    /**
     * The wet layer is drawn above everything, so without a mask ink would show over the toolbar and
     * beyond the paper, and then vanish when the pen lifts.
     */
    private fun updateMask() {
        val v = position.viewport ?: return
        // Always a new object: the ink library reads it on its render thread.
        val hidden = Path().apply { addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW) }
        val paper = Path().apply {
            addRect(
                v.offsetX, v.offsetY, v.toViewX(document.size.width), v.toViewY(document.size.height),
                Path.Direction.CW,
            )
        }
        hidden.op(paper, Path.Op.DIFFERENCE)
        toolbar?.let {
            val radius = TOOLBAR_CORNER_DP * resources.displayMetrics.density
            hidden.op(Path().apply { addRoundRect(it, radius, radius, Path.Direction.CW) }, Path.Op.UNION)
        }
        wet.maskPath = hidden
    }

    // Input

    override fun onInterceptTouchEvent(ev: MotionEvent) = true
    override fun onInterceptHoverEvent(event: MotionEvent) = true

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val pen = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        if (pen) router.penHover(event.eventTime)
        return pen
    }

    @SuppressLint("ClickableViewAccessibility") // A drawing surface has no click action.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        this.event = event
        val canceled = event.flags and MotionEvent.FLAG_CANCELED != 0
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                router.down(event.getPointerId(index), pointerType(event.getToolType(index)), event.eventTime)
            MotionEvent.ACTION_MOVE -> router.move(event.eventTime)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                router.up(event.getPointerId(index), canceled, event.eventTime)
            MotionEvent.ACTION_CANCEL -> router.cancel(event.eventTime)
        }
        this.event = null
        return true
    }

    private fun pointerType(toolType: Int) = when (toolType) {
        MotionEvent.TOOL_TYPE_STYLUS -> Pointer.PEN
        MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_MOUSE -> Pointer.FINGER
        else -> Pointer.OTHER // The eraser end gets its function in milestone 2.
    }

    // TouchRouter.Actions: drawing

    override fun startStroke(pointerId: Int) {
        val event = event ?: return
        val v = position.viewport ?: return
        dry.onPenDown()
        val index = event.findPointerIndex(pointerId)
        val x = v.toPageX(event.getX(index))
        val y = v.toPageY(event.getY(index))
        if (x !in 0f..document.size.width || y !in 0f..document.size.height) return
        requestUnbufferedDispatch(event)
        val viewToPage = Matrix().apply {
            setTranslate(-v.offsetX, -v.offsetY)
            postScale(1 / v.scale, 1 / v.scale)
        }
        predictor.record(event)
        strokeId = wet.startStroke(event, pointerId, tools.toBrush(), viewToPage)
    }

    override fun extendStroke(pointerId: Int) {
        val event = event ?: return
        val id = strokeId ?: return
        if (event.findPointerIndex(pointerId) < 0) return
        predictor.record(event)
        // The prediction is only displayed. The library replaces it with the real points that follow.
        val prediction = predictor.predict()
        try {
            wet.addToStroke(event, pointerId, id, prediction)
        } finally {
            prediction?.recycle()
        }
    }

    override fun finishStroke(pointerId: Int) {
        val event = event ?: return
        strokeId?.let { wet.finishStroke(event, pointerId, it) }
        strokeId = null
    }

    override fun cancelStroke(pointerId: Int) {
        strokeId?.let { wet.cancelStroke(it, event) }
        strokeId = null
    }

    /** Both layers must change in the same frame, or the stroke would flicker. */
    override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
        document.append(strokes.values)
        wet.removeFinishedStrokes(strokes.keys)
    }

    // TouchRouter.Actions: moving the page

    override fun startMoving() {
        beforeMoving = position.viewport
        panZoom.start()
    }

    override fun fingersChanged() {
        val count = readFingers()
        if (count > 0) panZoom.rebase(xs, ys, count)
    }

    override fun move() {
        val v = position.viewport ?: return
        val limits = position.limits ?: return
        val count = readFingers()
        if (count == 0) return
        val next = panZoom.move(v, limits, xs, ys, count)
        if (next != v) moveTo(next, moving = true)
    }

    override fun stopMoving(undo: Boolean) {
        val target = (if (undo) beforeMoving else null) ?: position.viewport ?: return
        beforeMoving = null
        moveTo(target, moving = false)
    }

    private fun readFingers(): Int {
        val event = event ?: return 0
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (event.getPointerId(i) !in router.fingers || count == xs.size) continue
            xs[count] = event.getX(i)
            ys[count] = event.getY(i)
            count++
        }
        return count
    }

    companion object {
        const val TOOLBAR_CORNER_DP = 20
    }
}
