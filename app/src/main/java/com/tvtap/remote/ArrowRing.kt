package com.tvtap.remote

import android.view.View
import android.view.ViewGroup

/**
 * The arrows and OK. Shrinks when the remote has little height, such as in full screen. If that is not
 * enough, the other rows shrink too.
 */
class ArrowRing(private val ring: ViewGroup) {
    private val slot = ring.parent as View
    private val fullSize = ring.layoutParams.width
    private val buttons = (0 until ring.childCount).map(ring::getChildAt)
    private val buttonSizes = buttons.map { it.layoutParams.width }

    private val rows = slot.parent as ViewGroup
    private val touchSize = (TOUCH_DP * ring.resources.displayMetrics.density).toInt()
    private val tallViews = otherRows().flatMap(::withChildren)
        .filter { it.layoutParams.height > touchSize }
        .map { Tall(it, it.layoutParams.width, it.layoutParams.height) }
    private val rowGaps = otherRows().map { it to (it.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin }

    private class Tall(val view: View, val width: Int, val height: Int)

    private fun otherRows() = (0 until rows.childCount).map(rows::getChildAt).filter { it != slot }

    private fun withChildren(view: View): List<View> =
        listOf(view) + if (view is ViewGroup) (0 until view.childCount).flatMap { withChildren(view.getChildAt(it)) } else emptyList()

    /** Fits the ring into what [height] leaves after the other rows; the remote scrolls if that is too little. */
    fun fit(height: Int, width: Int) {
        val smallest = (fullSize * MIN_SCALE).toInt()
        setCompact(false)
        var free = freeHeight(height, width)
        if (free < smallest) {
            setCompact(true)
            free = freeHeight(height, width)
        }
        resize(free.coerceIn(smallest, fullSize))
    }

    private fun setCompact(isCompact: Boolean) {
        tallViews.forEach { tall ->
            tall.view.layoutParams = tall.view.layoutParams.apply {
                height = if (isCompact) touchSize else tall.height
                if (tall.width == tall.height) width = height // A round button.
            }
        }
        rowGaps.forEach { (row, gap) ->
            row.layoutParams = (row.layoutParams as ViewGroup.MarginLayoutParams).apply {
                bottomMargin = if (isCompact) minOf(gap, touchSize / GAP_SHARE) else gap
            }
        }
    }

    private fun freeHeight(height: Int, width: Int): Int {
        val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val anyHeight = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val others = otherRows().filter { it.visibility != View.GONE }
            .sumOf { row ->
                val margins = row.layoutParams as ViewGroup.MarginLayoutParams
                row.measure(ViewGroup.getChildMeasureSpec(widthSpec, 0, margins.width),
                    ViewGroup.getChildMeasureSpec(anyHeight, 0, margins.height))
                row.measuredHeight + margins.topMargin + margins.bottomMargin
            }
        return height - others - rows.paddingTop - rows.paddingBottom
    }

    private fun resize(size: Int) {
        if (ring.layoutParams.width == size) return
        slot.minimumHeight = size
        setSize(ring, size)
        buttons.zip(buttonSizes) { button, full -> setSize(button, full * size / fullSize) }
    }

    private fun setSize(view: View, size: Int) {
        view.layoutParams = view.layoutParams.apply { width = size; height = size }
    }

    private companion object {
        /** Keeps the arrows above the 48dp Android recommends. */
        const val MIN_SCALE = 0.66f
        const val TOUCH_DP = 48

        /** Rows sit this fraction of a button apart when there is little room. */
        const val GAP_SHARE = 6
    }
}
