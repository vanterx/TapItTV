package com.tvtap.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    private fun version(text: String) = AppVersion.parse(text)!!

    @Test fun `versions compare by number, not by letter`() {
        assertTrue(version("2.10") > version("2.9"))
        assertTrue(version("2.3.1") > version("2.3"))
        assertTrue(version("3.0") > version("2.9.9"))
        assertEquals(0, version("2.4").compareTo(version("2.4.0")))
    }

    @Test fun `the version comes from GitHub's answer`() {
        val latest = AppVersion.fromReleaseAddress("https://github.com/vanterx/TapItTV/releases/tag/v2.4")
        assertEquals(version("2.4"), latest)
        assertEquals("https://github.com/vanterx/TapItTV/releases/download/v2.4/TapItTV-v2.4.apk", latest!!.download)
    }

    @Test fun `any other answer is refused`() {
        val releases = AppVersion.RELEASES
        listOf(
            null, "", releases, "$releases/tag/v", "$releases/tag/v2.4/../../evil", "$releases/tag/v2.4?x=1",
            "$releases/tag/v2.4\n", "https://example.com/vanterx/TapItTV/releases/tag/v2.4", "$releases/tag/v99999.1",
        ).forEach { assertNull(it, AppVersion.fromReleaseAddress(it)) }
    }
}
