package com.tvtap.remote

/**
 * Notices when the TV keeps sending a black picture, as it does while an app such as Netflix hides
 * its screen. Short dark moments don't count.
 */
class BlackPicture {
    private var blackChecks = 0

    /** Takes the picture's colours, checked about once a second. Returns whether it has stayed black. */
    fun check(pixels: IntArray): Boolean {
        blackChecks = if (pixels.all(::isBlack)) blackChecks + 1 else 0
        return blackChecks >= ENOUGH_CHECKS
    }

    fun reset() {
        blackChecks = 0
    }

    private fun isBlack(color: Int) =
        (color shr 16 and 0xFF) <= DARKEST && (color shr 8 and 0xFF) <= DARKEST && (color and 0xFF) <= DARKEST

    private companion object {
        const val ENOUGH_CHECKS = 3

        /** Video compression can turn black into a very dark grey. */
        const val DARKEST = 18
    }
}
