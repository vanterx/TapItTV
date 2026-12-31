package com.tvtap.remote

/** Works through the TVs that may connect by themselves, best first, until one answers. */
class AutoConnect<T : Any>(private val candidates: List<T>) {
    private val tried = mutableSetOf<T>()
    val best get() = candidates.first()

    /** The TV to try after [failed], or null to keep trying the same one. */
    fun next(failed: T?, isReachable: (T) -> Boolean): T? {
        failed?.let(tried::add)
        val next = candidates.firstOrNull { it !in tried && isReachable(it) }
        if (next == null) tried.clear()
        return next
    }
}
