package com.tvtap.remote

import com.tvtap.remote.Guide.Action
import com.tvtap.remote.TvLink.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideTest {
    private fun guide(
        state: State, hasCurrent: Boolean = true, hasOthers: Boolean = false, isOverdue: Boolean = false,
        isUnreachable: Boolean = false,
    ) = Guide.of(state, hasCurrent, hasOthers, isOverdue, isUnreachable)

    @Test fun `the remote stays while the app is busy`() {
        listOf(State.Searching, State.Connecting, State.Reconnecting, State.AwaitingApproval)
            .forEach { assertNull(guide(it)) }
        assertNull(guide(State.Searching, hasCurrent = false))
    }

    @Test fun `a first TV is offered as soon as it is found`() {
        val found = guide(State.Searching, hasCurrent = false, hasOthers = true)
        assertEquals(R.string.guide_found, found?.title)
        assertEquals(Action.CHOOSE, found?.primary)
    }

    @Test fun `a long search offers an address or another TV`() {
        val none = guide(State.Searching, hasCurrent = false, isOverdue = true)
        assertEquals(R.string.guide_none, none?.title)
        assertEquals(Action.ENTER_ADDRESS, none?.primary)
        val missing = guide(State.Searching, hasOthers = true, isOverdue = true)
        assertEquals(R.string.guide_missing, missing?.title)
        assertEquals(Action.CHOOSE, missing?.primary)
    }

    @Test fun `a TV that stays unreachable gets help while the app keeps trying`() {
        listOf(State.Reconnecting, State.Connecting, State.AwaitingApproval).forEach {
            assertEquals(R.string.guide_unreachable, guide(it, isUnreachable = true)?.title)
        }
        assertEquals(Action.ENTER_ADDRESS, guide(State.Reconnecting, isUnreachable = true)?.primary)
        assertEquals(Action.CHOOSE, guide(State.Reconnecting, hasOthers = true, isUnreachable = true)?.primary)
    }

    @Test fun `a TV that is known but not connected can be asked again`() {
        assertEquals(Action.CONNECT, guide(State.Disconnected)?.primary)
        assertEquals(Action.ASK_AGAIN, guide(State.NotApproved)?.primary)
    }
}
