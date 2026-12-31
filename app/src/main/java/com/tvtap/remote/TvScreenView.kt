package com.tvtap.remote

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.hypot

/**
 * Shows the TV's screen as video or stills. One finger controls the TV; two fingers zoom. Holding
 * still starts aiming: the finger then moves a magnified pointer, and lifting it taps there.
 */
class TvScreenView(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    var onCommand: ((String) -> Unit)? = null

    /** Returns where to send a new drag, or null if there is no TV to send it to. */
    var onDragStart: (() -> LiveDrag?)? = null
    var onSurface: ((Surface?) -> Unit)? = null
    var onZoom: ((Boolean) -> Unit)? = null
    var onAim: (() -> Unit)? = null

    /** Called when the video turns black for a while, and when it returns. */
    var onBlack: ((Boolean) -> Unit)? = null

    private val video = TextureView(context)
    private val still = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val markFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.accent_glow) }
    private val markRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.accent)
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
    }

    private var tv = ScreenSize(1920, 1080)
    private var viewport = Viewport(1, 1, tv.width, tv.height)
    private var mark: Pair<Float, Float>? = null
    private var downX = 0f
    private var downY = 0f
    private var isTracking = false
    private var hasMoved = false
    private var drag: LiveDrag? = null
    private var lastPoint = 0 to 0

    /** Where the finger is aiming, or null when it is not. */
    private var aim: Pair<Float, Float>? = null
    private val loupe = Loupe(this)
    private val startAim = Runnable { beginAim() }
    private val clearMark = Runnable { mark = null; invalidate() }
    private val longPress = Runnable { sendLongPress() }
    private val watch = PictureWatch(video) { onBlack?.invoke(it) }
    private val pinch = ScaleGestureDetector(context, PinchListener())

    init {
        clipToOutline = true
        addView(video)
        addView(still)
        video.surfaceTextureListener = SurfaceWatcher()
        showNothing()
    }

    val isBlack get() = watch.isBlack

    fun setTvSize(size: ScreenSize) {
        tv = size
        requestLayout()
        resetZoom()
    }

    fun showVideo() {
        video.alpha = 1f
        still.visibility = GONE
        watch.start()
    }

    fun showPicture(bitmap: Bitmap) {
        watch.stop()
        still.setImageBitmap(bitmap)
        still.visibility = VISIBLE
        video.alpha = 0f
    }

    /** The video view stays attached while hidden, because its surface must survive. */
    fun showNothing() {
        watch.stop()
        video.alpha = 0f
        still.setImageDrawable(null)
        still.visibility = GONE
    }

    fun resetZoom() = apply(Viewport(maxOf(width, 1), maxOf(height, 1), tv.width, tv.height))

    private fun apply(next: Viewport) {
        viewport = next
        place(video, next, next.fitW * next.zoom / tv.width)
        place(still, next, next.zoom)
        onZoom?.invoke(next.zoom > ZOOMED_FROM)
    }

    private fun place(child: View, at: Viewport, scale: Float) {
        child.pivotX = 0f
        child.pivotY = 0f
        child.scaleX = scale
        child.scaleY = scale
        child.translationX = at.left
        child.translationY = at.top
    }

    /**
     * The video always has the TV's own size and is scaled to fit. Resizing it would leave the last
     * frame at the old size, cropped, until the TV's screen changes, which may take minutes.
     */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val h = MeasureSpec.getSize(heightSpec)
        setMeasuredDimension(w, h)
        val fit = Viewport(maxOf(w, 1), maxOf(h, 1), tv.width, tv.height)
        val childW = MeasureSpec.makeMeasureSpec(fit.fitW.toInt(), MeasureSpec.EXACTLY)
        val childH = MeasureSpec.makeMeasureSpec(fit.fitH.toInt(), MeasureSpec.EXACTLY)
        video.measure(
            MeasureSpec.makeMeasureSpec(tv.width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(tv.height, MeasureSpec.EXACTLY),
        )
        still.measure(childW, childH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        video.layout(0, 0, video.measuredWidth, video.measuredHeight)
        still.layout(0, 0, still.measuredWidth, still.measuredHeight)
        if (viewport.viewW != width || viewport.viewH != height) resetZoom()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        aim?.let { (x, y) -> return canvas.drawCircle(x, y, AIM_DP * density, markRing) }
        val (x, y) = mark ?: return
        canvas.drawCircle(x, y, MARK_DP * density, markFill)
        canvas.drawCircle(x, y, MARK_DP * density, markRing)
    }

    override fun onInterceptTouchEvent(event: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility") // The buttons below are the accessible alternative.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        pinch.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> begin(event)
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                endDrag()
                stopTracking()
                clearMark.run()
            }
            MotionEvent.ACTION_MOVE -> if (isTracking) track(event)
            MotionEvent.ACTION_UP -> if (isTracking) finish(event)
        }
        return true
    }

    private fun begin(event: MotionEvent) {
        isTracking = viewport.contains(event.x, event.y)
        hasMoved = false
        downX = event.x
        downY = event.y
        if (!isTracking) return
        moveMark(event.x, event.y)
        postDelayed(startAim, AIM_AFTER_MS)
    }

    private fun beginAim() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        clearMark.run()
        moveAim(downX, downY)
        postDelayed(longPress, LONG_PRESS_AFTER_MS)
        onAim?.invoke()
    }

    private fun moveAim(x: Float, y: Float) {
        aim = x to y
        // Aiming means a tap, so only a finger that stays put makes a long press.
        if (hypot(x - downX, y - downY) > slop) removeCallbacks(longPress)
        if (isOnPicture(x, y)) loupe.show(x, y) else loupe.hide()
        invalidate()
    }

    private fun isOnPicture(x: Float, y: Float) =
        x >= 0 && y >= 0 && x < width && y < height && viewport.contains(x, y)

    private fun track(event: MotionEvent) {
        if (aim != null) return moveAim(event.x, event.y)
        moveMark(event.x, event.y)
        if (!hasMoved) {
            if (hypot(event.x - downX, event.y - downY) <= slop) return
            startDrag()
        }
        val point = viewport.toTv(event.x, event.y)
        if (point == lastPoint) return
        lastPoint = point
        drag?.move(point.first, point.second)
    }

    private fun startDrag() {
        hasMoved = true
        removeCallbacks(startAim)
        lastPoint = viewport.toTv(downX, downY)
        drag = onDragStart?.invoke()?.also { it.start(lastPoint.first, lastPoint.second) }
    }

    /** Every drag must end, or the TV would think a finger is still down. */
    private fun endDrag() {
        drag?.end(lastPoint.first, lastPoint.second)
        drag = null
    }

    private fun finish(up: MotionEvent) {
        val wasAiming = aim != null
        if (hasMoved) track(up)
        stopTracking()
        if (hasMoved) return endDrag()
        if (!wasAiming) return tap(downX, downY)
        if (isOnPicture(up.x, up.y)) tap(up.x, up.y) // Sliding off the picture cancels.
    }

    private fun tap(atX: Float, atY: Float) {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val (x, y) = viewport.toTv(atX, atY)
        onCommand?.invoke(TvCommands.tap(x, y))
    }

    private fun sendLongPress() {
        stopTracking()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val (x, y) = viewport.toTv(downX, downY)
        onCommand?.invoke(TvCommands.longPress(x, y))
    }

    private fun stopTracking() {
        isTracking = false
        removeCallbacks(startAim)
        removeCallbacks(longPress)
        aim = null
        loupe.hide()
        invalidate()
    }

    private fun moveMark(x: Float, y: Float) {
        mark = x to y
        removeCallbacks(clearMark)
        postDelayed(clearMark, MARK_MS)
        invalidate()
    }

    private inner class PinchListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        private var lastX = 0f
        private var lastY = 0f

        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            lastX = detector.focusX
            lastY = detector.focusY
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val moved = viewport.movedBy(detector.focusX - lastX, detector.focusY - lastY)
            lastX = detector.focusX
            lastY = detector.focusY
            apply(moved.zoomedBy(detector.scaleFactor, detector.focusX, detector.focusY))
            return true
        }
    }

    private inner class SurfaceWatcher : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
            onSurface?.invoke(Surface(texture))
        }

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            onSurface?.invoke(null)
            return true
        }

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = Unit
        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    }

    private companion object {
        const val MARK_DP = 18f
        const val MARK_MS = 450L
        const val AIM_DP = 4f
        const val AIM_AFTER_MS = 300L

        /** Counted from when aiming starts. */
        const val LONG_PRESS_AFTER_MS = 700L
        const val ZOOMED_FROM = 1.02f
    }
}
