package com.ricebaby.video.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDecoderPolicyTest {
    private val policy = VideoDecoderPolicy()
    private val candidates = listOf("first", "second", "third")

    private fun select(
        mime: String = "video/avc",
        codecs: List<String> = candidates,
        secure: Boolean = false,
        tunneled: Boolean = false,
    ) = policy.select(mime, secure, tunneled, codecs) { it }

    @Test
    fun keepsTheInitialOrderAndRetriesTheCurrentFormatOnlyOnce() {
        assertSame(candidates, select())
        assertTrue(policy.retryWithout("video/avc", "first", false))
        assertEquals(listOf("second", "third"), select())
        assertFalse(policy.retryWithout("video/avc", "second", false))
        assertFalse(policy.retryWithout("video/avc", "first", false))
        assertSame(candidates, select("video/hevc"))
        assertTrue(policy.retryWithout("video/hevc", "second", false))
        assertEquals(listOf("first", "third"), select("video/hevc"))
    }

    @Test
    fun singleMissingOrDuplicateDecodersDoNotStartARecoveryLoop() {
        assertFalse(policy.retryWithout("video/avc", "absent", false))
        select(codecs = listOf("first"))
        assertFalse(policy.retryWithout("video/avc", "first", false))
        select(codecs = listOf("first", "first"))
        assertFalse(policy.retryWithout("video/avc", "first", false))
        select()
        assertFalse(policy.retryWithout("video/avc", "absent", false))
        select(codecs = listOf("first"))
        assertFalse(policy.retryWithout("video/avc", "first", false))
        select()
        assertTrue(policy.retryWithout("video/avc", "first", false))
        assertEquals(listOf("first"), select(codecs = listOf("first")))
        assertEquals(emptyList<String>(), select(codecs = emptyList()))
    }

    @Test
    fun secureTunneledAndAudioSelectionsAreUntouched() {
        assertSame(candidates, select(secure = true))
        assertSame(candidates, select(tunneled = true))
        assertSame(candidates, select("audio/aac"))
        assertFalse(policy.retryWithout("audio/aac", "first", false))
        assertFalse(policy.retryWithout("video/avc", "first", false))
        select()
        assertFalse(policy.retryWithout("video/avc", "first", true))
        assertTrue(policy.retryWithout("video/avc", "first", false))
        assertSame(candidates, select(secure = true))
        assertSame(candidates, select(tunneled = true))
        assertSame(candidates, VideoDecoderPolicy().select("video/avc", false, false, candidates) { it })
    }
}
