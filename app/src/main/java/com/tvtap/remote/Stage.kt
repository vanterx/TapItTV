package com.tvtap.remote

import android.app.Activity
import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Positions the picture and the remote. Upright: picture on top, remote below. Sideways: the picture
 * fills the phone, with a small floating pad or the full remote on request. Views are moved, never re-created,
 * because re-attaching the video view would interrupt playback.
 */
class Stage(private val activity: Activity) {
    private val root = activity.findViewById<View>(R.id.root)
    private val bar = activity.findViewById<View>(R.id.top_bar)
    private val screen = activity.findViewById<View>(R.id.screen)
    private val controls = activity.findViewById<ViewGroup>(R.id.controls)
    private val pad = activity.findViewById<FloatingPad>(R.id.pad)
    private val overlay = activity.findViewById<View>(R.id.fullscreen_buttons)
    private val zoomReset = activity.findViewById<View>(R.id.zoom_reset)
    private val guide = activity.findViewById<View>(R.id.guide)
    private val controlsButton = activity.findViewById<View>(R.id.toggle_controls)
    private val hint = activity.findViewById<View>(R.id.picture_hint)
    private val ring = ArrowRing(activity.findViewById(R.id.ring))
    private val wake = activity.findViewById<View>(R.id.wake_tv)
    private val fading = listOf(overlay, activity.findViewById(R.id.pad_dot))
    private val dim = Runnable { fade(DIMMED, DIM_MS) }
    private val message = activity.findViewById<TextView>(R.id.message)
    private val density = activity.resources.displayMetrics.density
    private var bars = Bars(0, 0, 0, 0)

    /** Off turns the app into a plain remote: the picture's space closes up unless there is a message. */
    private var hasPicture = true

    private var hasGuide = false

    /** The app opened the pad itself, so it closes it too. */
    private var hasLentPad = false
    private var isPadNeeded = false

    var isFullscreen = false
        private set

    private data class Bars(val left: Int, val top: Int, val right: Int, val bottom: Int)

    init {
        root.setOnApplyWindowInsetsListener { _, insets ->
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            bars = Bars(i.left, i.top, i.right, i.bottom)
            place()
            insets
        }
        root.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) root.post(::place)
        }
    }

    fun setPicture(isOn: Boolean) {
        if (hasPicture == isOn) return
        hasPicture = isOn
        arrange(activity.resources.configuration)
    }

    /** The guide takes the place of both the picture and the remote. */
    fun setGuide(isShown: Boolean) {
        if (hasGuide == isShown) return
        hasGuide = isShown
        arrange(activity.resources.configuration)
    }

    fun arrange(config: Configuration) {
        isFullscreen = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        activity.window.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) hide(WindowInsets.Type.systemBars()) else show(WindowInsets.Type.systemBars())
        }
        show(bar, !isFullscreen)
        show(guide, hasGuide)
        show(controls, !hasGuide && (!isFullscreen || !hasPicture))
        showPad()
        // Invisible, not gone, so the video surface survives.
        screen.visibility = if (hasPicture && !hasGuide) View.VISIBLE else View.INVISIBLE
        show(overlay, isFullscreen)
        controls.setBackgroundResource(if (isFullscreen) R.drawable.panel else 0)
        screen.setBackgroundResource(if (isFullscreen) R.color.black else R.drawable.screen)
        place()
    }

    /** Faded buttons show that there is no TV to control. */
    fun setRemoteReady(isReady: Boolean) {
        val alpha = if (isReady) 1f else FADED
        controls.getChildAt(0).alpha = alpha
        pad.alpha = alpha
    }

    fun toggleControls() = showControls(controls.visibility != View.VISIBLE)

    fun showFullRemote() = showControls(true)

    /** Returns whether the full remote was open over the picture. */
    fun closeFullRemote(): Boolean {
        val isOpen = isFullscreen && hasPicture && controls.visibility == View.VISIBLE
        if (isOpen) showControls(false)
        return isOpen
    }

    /** The buttons over the picture dim when the phone is left alone. */
    fun brighten() {
        root.removeCallbacks(dim)
        fade(1f, BRIGHTEN_MS)
        if (pad.visibility == View.VISIBLE) root.postDelayed(dim, DIM_AFTER_MS)
    }

    private fun fade(alpha: Float, duration: Long) =
        fading.forEach { it.animate().alpha(alpha).setDuration(duration).start() }

    private fun showControls(isShown: Boolean) {
        show(controls, isShown)
        showPad()
        place()
    }

    fun setPadMinimized(isMinimized: Boolean) {
        hasLentPad = false
        pad.setMinimized(isMinimized, isChoice = true)
        place()
    }

    /** Opens the pad while the picture is hidden, when tapping it is no use. */
    fun lendPad(isNeeded: Boolean) {
        if (isNeeded == isPadNeeded) return // Only once, in case the user closes it.
        isPadNeeded = isNeeded
        val hasNothingToDo = if (isNeeded) !pad.isMinimized else !hasLentPad
        if (hasNothingToDo) return
        hasLentPad = isNeeded
        pad.setMinimized(!isNeeded, isChoice = false)
        place()
    }

    /** The pad floats over the picture; the full remote and its button take over when it is open. */
    private fun showPad() {
        val hasPad = isFullscreen && hasPicture && !hasGuide && controls.visibility != View.VISIBLE
        show(pad, hasPad)
        show(controlsButton, !hasPad && !hasGuide)
        brighten()
    }

    fun showZoomReset(isZoomed: Boolean) = show(zoomReset, isZoomed)

    fun showMessage(text: String?, canWake: Boolean = false) {
        if (message.text.toString() != text.orEmpty()) message.text = text // Announced once.
        show(message, text != null)
        show(wake, canWake)
        if (!hasPicture) place()
    }

    private fun show(view: View, isShown: Boolean) {
        view.visibility = if (isShown) View.VISIBLE else View.GONE
    }

    fun place() {
        if (root.width == 0) return
        if (isFullscreen) placeFullscreen() else placeUpright()
    }

    private fun placeUpright() {
        val gap = dp(16)
        val width = root.width - bars.left - bars.right - gap * 2
        val height = when {
            hasPicture -> width * 9 / 16
            message.visibility == View.VISIBLE -> dp(MESSAGE_DP)
            else -> 0
        }
        val left = bars.left + gap
        val top = bars.top + dp(BAR_DP)
        move(bar, MATCH, dp(BAR_DP), Gravity.TOP, bars.left, bars.top, bars.right, 0)
        move(screen, width, height, TOP_START, left, top, 0, 0)
        move(message, width, height, TOP_START, left, top, 0, 0)
        move(zoomReset, WRAP, dp(48), Gravity.TOP or Gravity.END, 0, top + dp(4), bars.right + gap + dp(10), 0)
        move(guide, guideWidth(), MATCH, Gravity.CENTER_HORIZONTAL, 0, top, 0, bars.bottom)
        move(hint, WRAP, dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, top + height - dp(52), 0, 0)
        move(wake, WRAP, dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, top + height - dp(60), 0, 0)
        ring.fit(Int.MAX_VALUE / 2, root.width)
        move(controls, MATCH, MATCH, Gravity.TOP, bars.left, top + height + dp(8), bars.right, bars.bottom)
    }

    private fun placeFullscreen() {
        // The picture makes room for the remote, so nothing being controlled is hidden.
        val isShared = hasPicture && controls.visibility == View.VISIBLE
        val taken = if (isShared) bars.right + dp(OVERLAY_DP + PANEL_DP + 12) else 0
        val left = if (isShared) bars.left else 0
        move(screen, MATCH, MATCH, Gravity.TOP, left, 0, taken, 0)
        val isPadOpen = pad.visibility == View.VISIBLE && !pad.isMinimized
        val clear = if (isPadOpen) root.height / 2 else 0 // Words go above the pad.
        move(message, MATCH, MATCH, Gravity.TOP, left, 0, taken, clear)
        val middle = root.width / 2 - (left + root.width - taken) / 2
        move(hint, WRAP, dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, 0, middle, dp(12))
        move(wake, WRAP, dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, 0, middle, dp(60))
        ring.fit(root.height - dp(24), dp(PANEL_DP))
        move(zoomReset, WRAP, dp(48), TOP_START, bars.left + dp(16), bars.top + dp(10), 0, 0)
        move(guide, guideWidth(), MATCH, Gravity.CENTER, 0, bars.top, 0, bars.bottom)
        move(controls, dp(PANEL_DP), MATCH, Gravity.END, 0, dp(12), bars.right + dp(OVERLAY_DP), dp(12))
        val edge = dp(12)
        // The dot may go anywhere, but the open pad would cover the button that leaves full screen.
        val right = root.width - bars.right - if (pad.isMinimized) edge else dp(OVERLAY_DP)
        pad.setRoom(FloatingPad.Room(bars.left + edge, edge, right, root.height - edge))
        move(overlay, WRAP, WRAP, Gravity.END or Gravity.CENTER_VERTICAL, 0, 0, bars.right + dp(12), 0)
    }

    /** Keeps lines and buttons a comfortable length on wide screens, clear of the full screen button. */
    private fun guideWidth(): Int {
        val side = maxOf(bars.left, bars.right) + if (isFullscreen) dp(OVERLAY_DP) else 0
        return minOf(root.width - side * 2, dp(GUIDE_DP))
    }

    private fun move(view: View, w: Int, h: Int, gravity: Int, l: Int, t: Int, r: Int, b: Int) {
        view.layoutParams = FrameLayout.LayoutParams(w, h, gravity).apply { setMargins(l, t, r, b) }
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT
        const val TOP_START = Gravity.TOP or Gravity.START
        const val FADED = 0.4f
        const val DIMMED = 0.4f
        const val DIM_AFTER_MS = 4_000L
        const val DIM_MS = 600L
        const val BRIGHTEN_MS = 100L
        const val BAR_DP = 68
        const val MESSAGE_DP = 88
        const val PANEL_DP = 320
        const val GUIDE_DP = 440

        /** Space for the buttons at the edge in full screen. */
        const val OVERLAY_DP = 76
    }
}
