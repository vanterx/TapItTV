package com.tvtap.remote

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.annotation.TargetApi
import android.app.Activity
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.window.SplashScreenView

/** The opening: gold signal rings spread from the logo, then it fades. The app connects underneath. */
object Splash {
    private const val RINGS = 3
    private const val RING_DP = 190
    private const val RING_GAP_MS = 160L
    private const val RING_MS = 620L
    private const val FADE_MS = 220L

    fun play(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        activity.splashScreen.setOnExitAnimationListener(::animate)
    }

    @TargetApi(Build.VERSION_CODES.S)
    private fun animate(splash: SplashScreenView) {
        repeat(RINGS) { addRing(splash, it * RING_GAP_MS) }
        splash.iconView?.animate()?.scaleX(1.06f)?.scaleY(1.06f)?.setDuration(RING_MS)
        splash.animate().alpha(0f).setStartDelay((RINGS - 1) * RING_GAP_MS + RING_MS / 2)
            .setDuration(FADE_MS).withEndAction(splash::remove)
    }

    private fun addRing(splash: FrameLayout, delay: Long) {
        val size = (RING_DP * splash.resources.displayMetrics.density).toInt()
        val ring = View(splash.context).apply {
            setBackgroundResource(R.drawable.signal_ring)
            alpha = 0f
        }
        splash.addView(ring, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        ObjectAnimator.ofPropertyValuesHolder(
            ring,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 2f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 2f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.9f, 0f),
        ).apply {
            startDelay = delay
            duration = RING_MS
            interpolator = DecelerateInterpolator()
        }.start()
    }
}
