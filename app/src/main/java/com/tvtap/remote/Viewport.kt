package com.tvtap.remote

/** Where the TV picture sits inside a view, including pinch zoom. Immutable. */
data class Viewport(
    val viewW: Int,
    val viewH: Int,
    val tvW: Int,
    val tvH: Int,
    val zoom: Float = 1f,
    private val wantedLeft: Float = 0f,
    private val wantedTop: Float = 0f,
) {
    private val fit = minOf(viewW.toFloat() / tvW, viewH.toFloat() / tvH)
    val fitW = tvW * fit
    val fitH = tvH * fit
    val left = settle(wantedLeft, viewW.toFloat(), fitW * zoom)
    val top = settle(wantedTop, viewH.toFloat(), fitH * zoom)

    fun contains(x: Float, y: Float) =
        x >= left && y >= top && x < left + fitW * zoom && y < top + fitH * zoom

    fun toTv(x: Float, y: Float): Pair<Int, Int> = Pair(
        ((x - left) / (fit * zoom)).toInt().coerceIn(0, tvW - 1),
        ((y - top) / (fit * zoom)).toInt().coerceIn(0, tvH - 1),
    )

    /** Zooms while keeping the point under the fingers where it is. */
    fun zoomedBy(factor: Float, focusX: Float, focusY: Float): Viewport {
        val next = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val ratio = next / zoom
        return copy(
            zoom = next,
            wantedLeft = focusX - (focusX - left) * ratio,
            wantedTop = focusY - (focusY - top) * ratio,
        )
    }

    fun movedBy(dx: Float, dy: Float) = copy(wantedLeft = left + dx, wantedTop = top + dy)

    private fun settle(wanted: Float, view: Float, content: Float) =
        if (content <= view) (view - content) / 2 else wanted.coerceIn(view - content, 0f)

    companion object { const val MAX_ZOOM = 5f }
}
