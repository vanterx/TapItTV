package com.tvtap.remote

import android.content.SharedPreferences

/**
 * Which apps the user turned on or off, and their order. Apps they never touched, such as new ones,
 * use the default and come after the ones they arranged.
 */
data class AppChoices(
    val on: Set<String> = emptySet(),
    val off: Set<String> = emptySet(),
    val order: List<String> = emptyList(),
) {
    fun isShown(app: TvApp) = when (app.packageName) {
        in on -> true
        in off -> false
        else -> app.isSuggested
    }

    fun with(app: TvApp, isShown: Boolean) =
        if (isShown) copy(on = on + app.packageName, off = off - app.packageName)
        else copy(on = on - app.packageName, off = off + app.packageName)

    fun arrange(apps: List<TvApp>) =
        apps.sortedBy { app -> order.indexOf(app.packageName).let { if (it < 0) order.size else it } }

    /** The apps that get a button, in order. */
    fun shown(apps: List<TvApp>) = arrange(apps).filter(::isShown)

    /** Swaps an app with the next shown one ([step] 1) or the one before it (-1), if there is one. */
    fun move(apps: List<TvApp>, app: TvApp, step: Int): AppChoices {
        val arranged = arrange(apps)
        val shown = arranged.filter(::isShown)
        val other = shown.getOrNull(shown.indexOf(app) + step) ?: return this
        return copy(order = arranged.map {
            when (it) {
                app -> other.packageName
                other -> app.packageName
                else -> it.packageName
            }
        })
    }

    fun save(prefs: SharedPreferences) = prefs.edit()
        .putStringSet(ON, on)
        .putStringSet(OFF, off)
        .putString(ORDER, order.joinToString(SEPARATOR))
        .apply()

    companion object {
        val KEYS get() = setOf(ON, OFF, ORDER)
        private const val ON = "apps_on"
        private const val OFF = "apps_off"
        private const val ORDER = "apps_order"
        private const val SEPARATOR = ","

        fun load(prefs: SharedPreferences) = AppChoices(
            prefs.getStringSet(ON, null).orEmpty().toSet(),
            prefs.getStringSet(OFF, null).orEmpty().toSet(),
            prefs.getString(ORDER, null).orEmpty().split(SEPARATOR).filter(String::isNotEmpty),
        )
    }
}
