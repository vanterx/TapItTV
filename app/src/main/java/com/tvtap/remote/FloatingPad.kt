package com.tvtap.remote

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.hypot

/**
 * A small see-through remote that floats over the picture, or just a dot while it is minimized.
 * Dragging any part of it moves it out of the way. Its place is kept as a share of the free space, so it suits any screen.
 */
class FloatingPad(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val prefs = context.getSharedPreferences("tv", Context.MODE_PRIVATE)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop * SLOP_FACTOR
    private var room = Room(0, 0, 0, 0)
    private var lastX = 0f
    private var lastY = 0f
    private var isMoving = false

    var isMinimized = prefs.getBoolean(IS_MINIMIZED, true)
        private set

    /** The dot and the open pad each have their own place, so moving one leaves the other alone. */
    private var dotSpot = load(DOT)
    private var padSpot = load(PAD)

    /** A place as a share of the free space. */
    private data class Spot(val x: Float, val y: Float)

    /** The edges it must stay within. */
    data class Room(val left: Int, val top: Int, val right: Int, val bottom: Int)

    override fun onFinishInflate() {
        super.onFinishInflate()
        showSize()
    }

    /** [isChoice] is false when the app does it, so the user's own choice is what comes back next time. */
    fun setMinimized(next: Boolean, isChoice: Boolean) {
        isMinimized = next
        if (isChoice) prefs.edit().putBoolean(IS_MINIMIZED, next).apply()
        showSize()
    }

    private fun showSize() {
        findViewById<View>(R.id.pad_dot).visibility = if (isMinimized) VISIBLE else GONE
        findViewById<View>(R.id.pad_body).visibility = if (isMinimized) GONE else VISIBLE
    }

    fun setRoom(next: Room) {
        room = next
        settle()
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) = settle()

    private fun settle() {
        val spot = (if (isMinimized) dotSpot else padSpot) ?: firstSpot()
        translationX = room.left + spot.x * freeX()
        translationY = room.top + spot.y * freeY()
    }

    /** The dot starts just above the button that leaves full screen, which is halfway down the edge. */
    private fun firstSpot() = Spot(
        x = 1f,
        y = if (isMinimized) shared(freeY() / 2f - ABOVE_EXIT_DP * resources.displayMetrics.density, freeY()) else 1f,
    )

    private fun load(name: String) =
        if (prefs.contains(name + X)) Spot(prefs.getFloat(name + X, 1f), prefs.getFloat(name + Y, 1f)) else null

    private fun save(name: String, spot: Spot?) {
        if (spot != null) prefs.edit().putFloat(name + X, spot.x).putFloat(name + Y, spot.y).apply()
    }

    private fun freeX() = maxOf(room.right - room.left - width, 0)

    private fun freeY() = maxOf(room.bottom - room.top - height, 0)

    /** Takes over from the buttons once the finger clearly moves. */
    override fun onInterceptTouchEvent(event: MotionEvent) = follow(event)

    @SuppressLint("ClickableViewAccessibility") // Only moves the pad; its buttons handle their own clicks.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        follow(event)
        return true // A miss between the buttons must not tap the TV.
    }

    private fun follow(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isMoving = false
                keepPoint(event)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isMoving) isMoving = startsMove(event)
                if (isMoving) moveBy(event)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isMoving) finishMove(event)
                isMoving = false
            }
        }
        return isMoving
    }

    /** A held arrow repeats, so a finger that drifts after a long press must not move the pad. */
    private fun startsMove(event: MotionEvent) =
        (isMinimized || event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()) &&
            hypot(event.rawX - lastX, event.rawY - lastY) > slop

    private fun moveBy(event: MotionEvent) {
        val spot = Spot(
            shared(translationX - room.left + event.rawX - lastX, freeX()),
            shared(translationY - room.top + event.rawY - lastY, freeY()),
        )
        if (isMinimized) dotSpot = spot else padSpot = spot
        keepPoint(event)
        settle()
    }

    private fun finishMove(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_UP) moveBy(event)
        if (isMinimized) save(DOT, dotSpot) else save(PAD, padSpot)
    }

    private fun shared(distance: Float, free: Int) = if (free == 0) 0f else (distance / free).coerceIn(0f, 1f)

    private fun keepPoint(event: MotionEvent) {
        lastX = event.rawX
        lastY = event.rawY
    }

    private companion object {
        const val DOT = "dot"
        const val PAD = "pad"
        const val X = "_x"
        const val Y = "_y"

        /** The dot's height plus the gap between the buttons. */
        const val ABOVE_EXIT_DP = 64
        const val IS_MINIMIZED = "pad_minimized"

        /** A sloppy tap on an arrow should still count as a tap. */
        const val SLOP_FACTOR = 2
    }
}
