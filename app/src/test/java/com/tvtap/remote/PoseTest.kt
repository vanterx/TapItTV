package com.tvtap.remote

import com.tvtap.remote.TurnLock.Pose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PoseTest {
    @Test fun `upright and sideways are recognised either way round`() {
        listOf(0, 15, 350).forEach { assertEquals(Pose.UPRIGHT, Pose.of(it)) }
        listOf(80, 90, 265, 285).forEach { assertEquals(Pose.SIDEWAYS, Pose.of(it)) }
    }

    @Test fun `in between, upside down and flat are not a match`() {
        listOf(-1, 45, 180, 315).forEach { assertNull(Pose.of(it)) }
    }
}
