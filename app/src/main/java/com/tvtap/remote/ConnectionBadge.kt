package com.tvtap.remote

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageButton
import com.tvtap.remote.TvLink.State

/** The dot and the link button beside the TV's name: green connected, red not, amber on its way. */
class ConnectionBadge(private val activity: Activity) {
    private val dot = activity.findViewById<View>(R.id.status_dot)
    private val button = activity.findViewById<ImageButton>(R.id.connection)
    private val pulse = ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, 0.25f).apply {
        duration = PULSE_MS
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
    }

    fun show(state: State) {
        val color = when (state) {
            is State.Online -> R.color.connected
            State.Disconnected, State.NotApproved -> R.color.disconnected
            else -> R.color.accent
        }
        dot.backgroundTintList = ColorStateList.valueOf(activity.getColor(color))
        rest()
        if (color == R.color.accent) pulse.start()
        showButton(state)
    }

    /** Stops the animation, for when nobody can see it. */
    fun rest() {
        pulse.cancel()
        dot.alpha = 1f
    }

    private fun showButton(state: State) {
        val isDisconnected = state is State.Disconnected
        val hasNothingToEnd = state is State.Searching || state is State.NotApproved
        button.visibility = if (hasNothingToEnd) View.GONE else View.VISIBLE
        button.setImageResource(if (isDisconnected) R.drawable.ic_connect else R.drawable.ic_disconnect)
        button.contentDescription = activity.getString(if (isDisconnected) R.string.connect else R.string.disconnect)
    }

    private companion object {
        const val PULSE_MS = 700L
    }
}
