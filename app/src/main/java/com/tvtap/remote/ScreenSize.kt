package com.tvtap.remote

data class ScreenSize(val width: Int, val height: Int) {

    /** Shrinks to [longSide] for streaming. Encoders need sides that are multiples of 8. */
    fun forVideo(longSide: Int): ScreenSize {
        val scale = minOf(1f, longSide.toFloat() / maxOf(width, height))
        return ScreenSize(align(width * scale), align(height * scale))
    }

    private fun align(side: Float) = maxOf(ALIGN, (side / ALIGN).toInt() * ALIGN)

    companion object {
        private const val ALIGN = 8
        private val SIZE = Regex("""(\d{2,5})x(\d{2,5})""")

        /** `wm size` prints the physical size, then any override, which is what taps use. */
        fun parse(output: String): ScreenSize? = SIZE.findAll(output).lastOrNull()
            ?.destructured?.let { (w, h) -> ScreenSize(w.toInt(), h.toInt()) }
    }
}
