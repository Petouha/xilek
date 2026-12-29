package com.petouha.xilek.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    /** What GitHub really answered for 0.2, shortened. */
    private val answer = """{"url":"https://api.github.com/repos/Petouha/xilek/releases/496743086","tag_name":"v0.2","name":"Xilek 0.2","draft":false,"assets":[{"id":937464868,"name":"xilek-0.2.apk","label":"","size":2822180,"digest":"sha256:3e03380143a61cc0107c0d71ffceef5a500315f2921e7abb9971b073d04a5c34","browser_download_url":"https://github.com/Petouha/xilek/releases/download/v0.2/xilek-0.2.apk"}],"body":"Xilek now speaks English and French."}"""

    @Test fun `a later version is offered, with its file`() {
        val expected = Release(
            "0.2",
            "https://github.com/Petouha/xilek/releases/download/v0.2/xilek-0.2.apk",
            2_822_180,
            "3e03380143a61cc0107c0d71ffceef5a500315f2921e7abb9971b073d04a5c34",
        )
        assertEquals(expected, newerRelease(answer, "0.1"))
    }

    @Test fun `the same version, or an older one, is not offered`() {
        assertNull(newerRelease(answer, "0.2"))
        assertNull(newerRelease(answer, "0.3"))
    }

    @Test fun `versions compare as numbers`() {
        assertTrue(isNewer("0.10", than = "0.9"))
        assertTrue(isNewer("1.0", than = "0.9"))
        assertTrue(isNewer("0.2.1", than = "0.2"))
        assertFalse(isNewer("0.2.0", than = "0.2"))
        assertFalse(isNewer("0.9", than = "0.10"))
    }

    @Test fun `an answer that is not a release is refused`() {
        for (broken in listOf("", "<html>", """{"message":"Not Found"}""", answer.replace("v0.2", "latest"), answer.replace(".apk\"", ".zip\""))) {
            assertThrows(Exception::class.java) { newerRelease(broken, "0.1") }
        }
    }
}
