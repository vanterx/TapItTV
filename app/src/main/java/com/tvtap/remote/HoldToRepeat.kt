package com.tvtap.remote

import android.view.View

private const val REPEAT_GAP_MS = 100L

/** Runs [action] on a tap, and again and again while the view is held down. */
fun View.onTapOrHold(action: (isRepeat: Boolean) -> Unit) {
    val repeat = object : Runnable {
        override fun run() {
            if (!isPressed || !isAttachedToWindow) return
            action(true)
            postDelayed(this, REPEAT_GAP_MS)
        }
    }
    setOnClickListener { action(false) }
    setOnLongClickListener {
        repeat.run()
        true
    }
}
