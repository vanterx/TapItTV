package com.tvtap.remote

import android.graphics.drawable.Drawable
import android.view.View
import android.widget.Magnifier

/** An enlarged view of what is under the finger, shown beside it so the finger doesn't hide it. */
class Loupe(private val view: View) {
    private val density = view.resources.displayMetrics.density
    private val width = WIDTH_DP * density
    private val height = HEIGHT_DP * density
    private val gap = GAP_DP * density
    private var magnifier: Magnifier? = null

    /** The picture is live, so keep copying it even while the finger is still. */
    private val refresh = object : Runnable {
        override fun run() {
            magnifier?.update() ?: return
            view.postDelayed(this, REFRESH_MS)
        }
    }

    fun show(x: Float, y: Float) {
        val active = magnifier ?: create().also { magnifier = it }
        val place = IntArray(2).also(view::getLocationInWindow)
        val above = y - gap - height / 2
        val hasRoomAbove = place[1] + above - height / 2 >= 0
        if (hasRoomAbove) {
            active.show(x, y, x, above)
        } else {
            val side = if (x < view.width / 2) 1 else -1
            active.show(x, y, x + side * (gap + width / 2), y)
        }
        view.removeCallbacks(refresh)
        view.postDelayed(refresh, REFRESH_MS)
    }

    fun hide() {
        view.removeCallbacks(refresh)
        magnifier?.dismiss()
        magnifier = null
    }

    private fun create() = Magnifier.Builder(view)
        .setSize(width.toInt(), height.toInt())
        .setInitialZoom(ZOOM)
        .setCornerRadius(CORNER_DP * density)
        .setElevation(0f)
        .setOverlay(outline())
        .build()

    private fun outline(): Drawable? = view.context.getDrawable(R.drawable.loupe)

    private companion object {
        const val WIDTH_DP = 168
        const val HEIGHT_DP = 104
        const val GAP_DP = 44
        const val CORNER_DP = 18
        const val ZOOM = 2.5f
        const val REFRESH_MS = 40L
    }
}
