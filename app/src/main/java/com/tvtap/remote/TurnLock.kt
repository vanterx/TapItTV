package com.tvtap.remote

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.provider.Settings.System
import android.view.OrientationEventListener

/**
 * Turns the screen when a button asks for it, then lets go once the phone itself has been turned to
 * match, so turning the phone keeps working. If the phone's auto-rotate is off, the lock stays.
 */
class TurnLock(private val activity: Activity) {
    private val main = Handler(Looper.getMainLooper())
    private var wanted: Pose? = null
    private var isSettling = false
    private val release = Runnable {
        wanted = null
        stopSensor()
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    private var sensor: OrientationEventListener? = null

    fun turn(to: Pose) {
        activity.requestedOrientation = when (to) {
            Pose.SIDEWAYS -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            Pose.UPRIGHT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        wanted = to
        stopSettling()
        resume()
    }

    fun resume() {
        stopSensor()
        if (wanted != null) sensor = newSensor().also { it.enable() }
    }

    /** A new one each time, because it only reports changes and remembers the last position. */
    private fun newSensor() = object : OrientationEventListener(activity) {
        override fun onOrientationChanged(degrees: Int) = onTurned(degrees)
    }

    private fun stopSensor() {
        sensor?.disable()
        sensor = null
    }

    fun pause() {
        stopSensor()
        stopSettling()
    }

    private fun onTurned(degrees: Int) {
        val matches = wanted != null && Pose.of(degrees) == wanted && isAutoRotateOn()
        if (!matches) return stopSettling()
        if (isSettling) return
        isSettling = true
        main.postDelayed(release, SETTLE_MS)
    }

    private fun stopSettling() {
        isSettling = false
        main.removeCallbacks(release)
    }

    private fun isAutoRotateOn() =
        System.getInt(activity.contentResolver, System.ACCELEROMETER_ROTATION, 0) == 1

    /** How the phone is being held. */
    enum class Pose {
        UPRIGHT, SIDEWAYS;

        companion object {
            private const val TOLERANCE = 20

            /** [degrees] is clockwise from upright, or -1 when lying flat. Null when in between. */
            fun of(degrees: Int): Pose? = when {
                degrees < 0 -> null
                degrees <= TOLERANCE || degrees >= 360 - TOLERANCE -> UPRIGHT
                degrees in 90 - TOLERANCE..90 + TOLERANCE -> SIDEWAYS
                degrees in 270 - TOLERANCE..270 + TOLERANCE -> SIDEWAYS
                else -> null
            }
        }
    }

    private companion object {
        /** Long enough for Android to notice the turn too, so the screen doesn't flip back. */
        const val SETTLE_MS = 700L
    }
}
