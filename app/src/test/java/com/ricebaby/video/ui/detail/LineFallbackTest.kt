package com.ricebaby.video.ui.detail

import com.ricebaby.video.search.VideoItem
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LineFallbackTest {
    private val fast = VideoItem(JsonPrimitive(1), "海", source = "a", playbackLatency = 45)
    private val slow = fast.copy(source = "b", playbackLatency = 900)
    private val failed = fast.copy(source = "c", playbackLatency = 20)
    private val unknown = fast.copy(source = "d", playbackLatency = null)
    private val attempts = DetailAttempts()

    @Test
    fun failedLastChoiceCanFallBackToAnEarlierFasterLine() {
        attempts.markFailed(failed)
        assertEquals(2, attempts.next(listOf(unknown, slow, fast, failed)))
        assertEquals(1, attempts.next(listOf(failed.copy(playbackLatency = 1), fast, slow)))
    }

    @Test
    fun lateAlternativesCanRecoverWithoutTryingTheSameIdTwice() {
        attempts.markFailed(failed)
        assertNull(attempts.next(listOf(failed)))
        assertNull(attempts.next(emptyList()))
        assertEquals(0, attempts.next(listOf(fast, failed)))
        assertEquals(0, attempts.next(listOf(failed.copy(vodIdElement = JsonPrimitive(2)))))
    }

    @Test
    fun refreshesDoNotResetTheLimitButExplicitRetryDoes() {
        listOf(fast, slow, failed, failed).forEach(attempts::markFailed)
        assertNull(attempts.next(listOf(unknown)))
        attempts.reset()
        assertEquals(0, attempts.next(listOf(unknown)))
    }
}
