package com.tvtap.remote

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Asks GitHub for the newest version. The app never installs anything itself: it opens the download
 * in the browser, and Android only accepts an update signed with the same key.
 */
class Updates(context: Context, private val prefs: SharedPreferences) {
    private val main = Handler(Looper.getMainLooper())
    val installed = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** A newer version seen in an earlier check, or null. */
    val available: AppVersion?
        get() {
            val mine = AppVersion.parse(installed) ?: return null
            return prefs.getString(LATEST, null)?.let(AppVersion::parse)?.takeIf { it > mine }
        }

    /** At most once a day. A failure is ignored, because the user did not ask for this check. */
    fun checkIfDue(onDone: () -> Unit) {
        val age = System.currentTimeMillis() - prefs.getLong(CHECKED_AT, 0)
        if (age in 0 until DAY_MS) return
        check { if (it) onDone() }
    }

    fun check(onDone: (isOk: Boolean) -> Unit) {
        thread(name = "updates") {
            val latest = try {
                fetchLatest()
            } catch (_: IOException) {
                null // Reported below as a failed check.
            }
            main.post {
                if (latest != null) {
                    prefs.edit().putString(LATEST, latest.toString())
                        .putLong(CHECKED_AT, System.currentTimeMillis()).apply()
                }
                onDone(latest != null)
            }
        }
    }

    private fun fetchLatest(): AppVersion? {
        val connection = URL("${AppVersion.RELEASES}/latest").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "HEAD"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "TapItTV") // The default names the phone's model.
            return AppVersion.fromReleaseAddress(connection.getHeaderField("Location"))
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val LATEST = "latest_release"
        const val CHECKED_AT = "release_checked_at"
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val TIMEOUT_MS = 10_000
    }
}
