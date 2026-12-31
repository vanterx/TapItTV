package com.tvtap.remote

import android.os.Handler
import java.io.IOException
import kotlin.concurrent.thread

/** While there is nothing to see, keeps asking the TV whether it is asleep. Use from the main thread. */
class BlankPicture(private val main: Handler, private val onChecked: (isAsleep: Boolean) -> Unit) {
    /** Goes up to make older checks give up. */
    private var watch = 0

    fun start(session: TvSession, delayMs: Long = 0) {
        val id = ++watch
        main.postDelayed({ check(session, id) }, delayMs)
    }

    fun stop() {
        watch++
    }

    private fun check(session: TvSession, id: Int) {
        if (id != watch) return
        thread(name = "asleep") {
            val isAsleep = try {
                session.isAsleep()
            } catch (_: IOException) {
                false // The link's own check notices a lost connection.
            }
            main.post {
                if (id != watch) return@post
                onChecked(isAsleep)
                main.postDelayed({ check(session, id) }, EVERY_MS)
            }
        }
    }

    private companion object {
        const val EVERY_MS = 3_000L
    }
}
