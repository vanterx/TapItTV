package com.tvtap.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.tvtap.remote.TvLink.State

/** Decides which TV to connect to, and when. Use from the main thread. */
class TvConnector(context: Context, private val onState: (State) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val list = TvList(context)
    private val link = TvLink(context.filesDir, ::onLinkState)
    private val finder = TvFinder(context, ::onFound)
    private val found = linkedMapOf<String, TvAddress>()

    /** Set while the app is choosing a TV by itself. */
    private var auto: AutoConnect<SavedTv>? = null
    private val moveOn = Runnable { tryAnother() }
    private val giveHint = Runnable { isOverdue = true; onState(state) }

    private var isFailing = false
    private val giveUpHint = Runnable { isUnreachable = true; onState(state) }
    private val answered = Runnable { onAnswered() }

    /** The TV in use, or the one to connect to next. */
    var current: SavedTv? = null
        private set

    /** The search has gone on long enough that the user may need help. */
    var isOverdue = false
        private set

    /** Connecting has failed for long enough that the user may need help. It is still being tried. */
    var isUnreachable = false
        private set

    val state get() = link.state
    val session get() = link.session
    val saved get() = list.all()

    /** Found on the Wi-Fi but never chosen, by network name. */
    val unsaved get() = found - saved.mapNotNull(SavedTv::networkName).toSet()

    fun addressOf(tv: SavedTv) = tv.address ?: found[tv.networkName]

    fun start() {
        val last = current
        when {
            state is State.Disconnected -> onState(state)
            auto == null && last != null -> connect(last)
            else -> connectAutomatically()
        }
        finder.start()
    }

    /** A TV the user disconnected stays that way when they come back. */
    fun stop() {
        main.removeCallbacksAndMessages(null)
        clearFailure()
        finder.stop()
        found.clear()
        if (state !is State.Disconnected) link.search()
    }

    fun connect(tv: SavedTv) {
        stopChoosing()
        reach(tv)
    }

    /** If the TV is also saved by address, [joinTwins] joins the two once it has said who it is. */
    fun connectToFound(networkName: String) = connect(list.addFound(networkName))

    fun connectTo(address: TvAddress) {
        // Prefer the advertised name, because it survives a change of address.
        val name = found.entries.firstOrNull { it.value == address }?.key
        connect(if (name != null) list.addFound(name) else list.addAddress(address))
    }

    fun toggle() {
        if (state !is State.Disconnected) return disconnect()
        current?.let(::connect)
    }

    fun forget(tv: SavedTv) {
        list.forget(tv)
        if (tv != current) return
        current = saved.firstOrNull()
        if (current != null) return disconnect()
        stopChoosing()
        search()
    }

    private fun disconnect() {
        stopChoosing()
        link.disconnect()
    }

    private fun stopChoosing() {
        auto = null
        main.removeCallbacksAndMessages(null)
        clearFailure()
    }

    private fun clearFailure() {
        isFailing = false
        isUnreachable = false
        main.removeCallbacks(giveUpHint)
        main.removeCallbacks(answered)
    }

    private fun noteFailure(state: State) {
        main.removeCallbacks(answered)
        when (state) {
            State.Reconnecting -> if (!isFailing) {
                isFailing = true
                main.postDelayed(giveUpHint, UNREACHABLE_MS)
            }
            // Also the state while an unapproved TV is being contacted, so wait to see if it answers.
            State.AwaitingApproval -> if (isFailing) main.postDelayed(answered, ANSWER_MS)
            State.Connecting -> Unit
            else -> clearFailure()
        }
    }

    /** The TV is there after all, and showing its approval prompt. */
    private fun onAnswered() {
        clearFailure()
        onState(state)
    }

    private fun connectAutomatically() {
        val willing = saved.filter(SavedTv::connectsAutomatically)
        if (willing.isEmpty()) {
            current = saved.firstOrNull()
            return if (current == null) search() else link.disconnect()
        }
        auto = AutoConnect(willing)
        reach(willing.first())
        main.postDelayed(moveOn, PATIENCE_MS)
    }

    private fun reach(tv: SavedTv) {
        current = tv
        val address = addressOf(tv) ?: return search()
        main.removeCallbacks(giveHint)
        link.connect(tv, address)
    }

    private fun search() {
        isOverdue = false
        main.removeCallbacks(giveHint)
        main.postDelayed(giveHint, HINT_MS)
        link.search()
    }

    private fun tryAnother() {
        val choosing = auto ?: return
        val isAskingUser = state is State.AwaitingApproval || state is State.NotApproved
        if (!isAskingUser) choosing.next(current) { addressOf(it) != null }?.let(::reach)
        main.postDelayed(moveOn, PATIENCE_MS)
    }

    private fun onFound(name: String, address: TvAddress) {
        found[name] = address
        if (joinTwins()) onState(state) // It may have gained a name and app buttons.
        val isWaiting = state is State.Searching || state is State.Reconnecting
        val best = auto?.best
        when {
            isWaiting && current?.networkName == name -> current?.let(::reach)
            isWaiting && best?.networkName == name -> reach(best)
            state is State.Searching -> onState(state) // There is now something to choose.
        }
    }

    /** One TV can be saved twice, by name and by address, and each would have its own app buttons. */
    private fun joinTwins(): Boolean {
        val tv = current ?: return false
        val address = (state as? State.Online)?.address ?: return false
        val twin = saved.firstOrNull { it != tv && addressOf(it) == address } ?: return false
        if (tv.deviceId != null && twin.deviceId != null && tv.deviceId != twin.deviceId) return false
        list.merge(tv, twin)
        return true
    }

    private fun onLinkState(state: State) {
        noteFailure(state)
        if (state is State.Online) {
            stopChoosing()
            current?.let { list.identify(it, state.session.deviceId) }?.let {
                current = it
                link.follow(it)
                it.model = state.session.model
                list.markUsed(it)
            }
            joinTwins()
        }
        onState(state)
    }

    private companion object {
        /** How long a TV gets to answer before another one is tried. */
        const val PATIENCE_MS = 5_000L
        const val HINT_MS = 8_000L
        const val UNREACHABLE_MS = 10_000L

        /** Longer than a connection attempt can take to fail. */
        const val ANSWER_MS = 6_000L
    }
}
