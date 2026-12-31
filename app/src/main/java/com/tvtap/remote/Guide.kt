package com.tvtap.remote

import com.tvtap.remote.TvLink.State

/** What to show instead of the remote when nothing will happen until the user does something. */
data class Guide(val title: Int, val help: Int?, val primary: Action, val secondary: Action) {
    enum class Action(val label: Int) {
        CONNECT(R.string.connect),
        ASK_AGAIN(R.string.action_ask_again),
        CHOOSE(R.string.action_choose),
        ENTER_ADDRESS(R.string.enter_ip),
        SET_UP(R.string.action_set_up),
    }

    companion object {
        /**
         * Null while the app is busy or connected. [hasOthers] means there is a TV to choose besides
         * the current one, [isOverdue] that the search has gone on for a while, and [isUnreachable]
         * that connecting has failed for a while.
         */
        fun of(
            state: State, hasCurrent: Boolean, hasOthers: Boolean, isOverdue: Boolean, isUnreachable: Boolean,
        ): Guide? {
            val alternative = if (hasOthers) Action.CHOOSE else Action.ENTER_ADDRESS
            return when (state) {
                State.Disconnected ->
                    Guide(R.string.guide_disconnected, null, Action.CONNECT, alternative)
                State.NotApproved -> Guide(
                    R.string.guide_not_approved, R.string.guide_not_approved_help, Action.ASK_AGAIN, alternative,
                )
                State.Searching -> when {
                    !hasCurrent && hasOthers ->
                        Guide(R.string.guide_found, R.string.guide_found_help, Action.CHOOSE, Action.SET_UP)
                    !isOverdue -> null
                    hasCurrent ->
                        Guide(R.string.guide_missing, R.string.guide_missing_help, alternative, Action.SET_UP)
                    else -> Guide(R.string.guide_none, R.string.guide_none_help, alternative, Action.SET_UP)
                }
                State.Connecting, State.Reconnecting, State.AwaitingApproval ->
                    if (!isUnreachable) null
                    else Guide(R.string.guide_unreachable, R.string.guide_unreachable_help, alternative, Action.SET_UP)
                is State.Online -> null
            }
        }
    }
}
