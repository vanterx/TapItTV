package com.tvtap.remote

import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

/** Keeps one connection to the TV alive and reconnects when it drops. Use from the main thread. */
class TvLink(
    private val keyDir: File,
    private val onState: (State) -> Unit,
) {
    sealed interface State {
        data object Searching : State

        /** The user asked to disconnect, so nothing reconnects until they say so. */
        data object Disconnected : State
        data object AwaitingApproval : State
        data object NotApproved : State
        data object Connecting : State
        data object Reconnecting : State
        data class Online(val session: TvSession, val address: TvAddress) : State
    }

    private val main = Handler(Looper.getMainLooper())

    /** Separate from [main], so clearing timers can never discard an opened session unclosed. */
    private val handOver = Handler(Looper.getMainLooper())
    private var generation = 0
    private var unanswered = 0
    private var retries = 0
    private lateinit var tv: SavedTv

    var state: State = State.Searching
        private set(value) {
            field = value
            onState(value)
        }

    val session get() = (state as? State.Online)?.session

    fun connect(to: SavedTv, address: TvAddress) {
        unanswered = 0
        retries = 0
        drop()
        tv = to
        open(address, isRetry = false)
    }

    /** The connected TV turned out to be a different entry from the one that was asked for. */
    fun follow(actual: SavedTv) {
        tv = actual
    }

    fun search() {
        drop()
        state = State.Searching
    }

    fun disconnect() {
        drop()
        state = State.Disconnected
    }

    private fun drop() {
        generation++
        main.removeCallbacksAndMessages(null)
        session?.let(::closeLater)
    }

    private fun closeLater(old: TvSession) {
        thread(name = "close") { old.close() }
    }

    private fun open(address: TvAddress, isRetry: Boolean) {
        val id = generation
        val isPaired = tv.isApproved
        state = when {
            !isPaired -> State.AwaitingApproval
            isRetry -> State.Reconnecting
            else -> State.Connecting
        }
        thread(name = "connect") {
            try {
                // The long approval wait is only for the prompt, so reopen with the normal timeout.
                if (!isPaired) TvSession.open(address, keyDir, APPROVAL_MS).close()
                val opened = TvSession.open(address, keyDir, REPLY_MS)
                handOver.post { if (id == generation) onOpened(opened, address) else closeLater(opened) }
            } catch (e: Exception) {
                main.post { if (id == generation) onOpenFailed(address, e, isPaired) }
            }
        }
    }

    private fun onOpened(opened: TvSession, address: TvAddress) {
        unanswered = 0
        retries = 0
        tv.isApproved = true
        state = State.Online(opened, address)
        watch(opened, address, generation)
    }

    private fun onOpenFailed(address: TvAddress, error: Exception, wasPaired: Boolean) {
        // Reached the TV but got no answer: it is showing, or has dismissed, the approval prompt.
        val gotNoAnswer = error.message?.startsWith("Failed to connect") != true &&
            (error is SocketTimeoutException || error.cause is SocketTimeoutException)
        if (gotNoAnswer) unanswered++
        if (gotNoAnswer && (!wasPaired || unanswered >= MAX_UNANSWERED)) {
            tv.isApproved = false
            state = State.NotApproved
            return
        }
        retry(address)
    }

    private fun retry(address: TvAddress) {
        state = State.Reconnecting
        val delay = RETRY_MS[minOf(retries++, RETRY_MS.lastIndex)]
        main.postDelayed({ open(address, isRetry = true) }, delay)
    }

    /** Wi-Fi can vanish without closing the connection, so ask the TV regularly. */
    private fun watch(active: TvSession, address: TvAddress, id: Int) {
        main.postDelayed({
            thread(name = "ping") {
                val isAlive = try {
                    active.ping()
                    true
                } catch (_: Exception) {
                    false
                }
                main.post { if (id == generation) afterPing(isAlive, active, address, id) }
            }
        }, PING_MS)
    }

    private fun afterPing(isAlive: Boolean, active: TvSession, address: TvAddress, id: Int) {
        if (isAlive) return watch(active, address, id)
        drop()
        retry(address)
    }

    private companion object {
        const val REPLY_MS = 8_000
        const val APPROVAL_MS = 60_000 // Time to walk over and accept the prompt on the TV.
        const val PING_MS = 4_000L
        const val MAX_UNANSWERED = 2
        val RETRY_MS = longArrayOf(500, 1_500, 3_000, 5_000)
    }
}
