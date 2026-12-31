package com.tvtap.remote

import android.graphics.Bitmap
import android.view.TextureView

/** Looks at the video now and then, and reports when it turns black for a while and when it returns. */
class PictureWatch(private val video: TextureView, private val onChange: (isBlack: Boolean) -> Unit) {
    private val sample = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    private val picture = BlackPicture()
    private val look = Runnable { look() }
    private var isRunning = false

    var isBlack = false
        private set

    fun start() {
        if (isRunning) return
        isRunning = true
        video.postDelayed(look, EVERY_MS)
    }

    fun stop() {
        isRunning = false
        isBlack = false
        video.removeCallbacks(look)
        picture.reset()
    }

    private fun look() {
        if (video.isAvailable) {
            video.getBitmap(sample)
            val isBlackNow = picture.check(sample.pixels())
            if (isBlackNow != isBlack) {
                isBlack = isBlackNow
                onChange(isBlackNow)
            }
        }
        if (isRunning) video.postDelayed(look, EVERY_MS)
    }

    companion object {
        private const val WIDTH = 64
        private const val HEIGHT = 36
        private const val EVERY_MS = 1_000L

        /** A small copy of a still picture's colours, for [BlackPicture]. */
        fun sample(still: Bitmap) = Bitmap.createScaledBitmap(still, WIDTH, HEIGHT, true).pixels()

        private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    }
}
