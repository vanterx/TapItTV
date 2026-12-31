package com.tvtap.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlackPictureTest {
    private val black = IntArray(8) { 0xFF000000.toInt() }
    private val nearlyBlack = IntArray(8) { 0xFF101010.toInt() }
    private val clock = black.copyOf().also { it[3] = 0xFFFFFFFF.toInt() }

    @Test fun `only a picture that stays black counts`() {
        val picture = BlackPicture()
        assertEquals(listOf(false, false, true, true), List(4) { picture.check(if (it == 1) nearlyBlack else black) })
        assertFalse(picture.check(clock))
        assertFalse(picture.check(black))
    }

    @Test fun `anything visible means it is not hidden`() {
        val picture = BlackPicture()
        repeat(5) { assertFalse(picture.check(clock)) }
    }

    @Test fun `a new picture starts the count again`() {
        val picture = BlackPicture()
        repeat(3) { picture.check(black) }
        picture.reset()
        assertFalse(picture.check(black))
        picture.check(black)
        assertTrue(picture.check(black))
    }
}
