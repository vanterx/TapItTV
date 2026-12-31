package com.tvtap.remote

import android.content.SharedPreferences
import android.view.View

/** Explains how to hit small things. Shown a few times, or until the user has zoomed, aimed or tapped it. */
class PictureHint(private val view: View, private val prefs: SharedPreferences) {
    private val hide = Runnable { view.visibility = View.GONE }

    init {
        view.setOnClickListener { finish() }
    }

    fun showIfNew() {
        val shown = prefs.getInt(TIMES_SHOWN, 0)
        if (shown >= MAX_TIMES || view.visibility == View.VISIBLE) return
        prefs.edit().putInt(TIMES_SHOWN, shown + 1).apply()
        view.visibility = View.VISIBLE
        view.postDelayed(hide, SHOW_MS)
    }

    fun hide() {
        view.removeCallbacks(hide)
        hide.run()
    }

    /** The user knows now, so it never comes back. */
    fun finish() {
        hide()
        if (prefs.getInt(TIMES_SHOWN, 0) < MAX_TIMES) prefs.edit().putInt(TIMES_SHOWN, MAX_TIMES).apply()
    }

    private companion object {
        const val TIMES_SHOWN = "picture_hint_shown"
        const val MAX_TIMES = 3
        const val SHOW_MS = 10_000L
    }
}
