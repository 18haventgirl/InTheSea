package com.ricebaby.video.search

import com.ricebaby.video.data.db.VideoSourceEntity
import com.ricebaby.video.ui.detail.DetailPayload
import com.ricebaby.video.ui.detail.DetailRegistry
import com.ricebaby.video.net.VideoDetail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSessionTest {
    private fun item(id: Int, searchLatency: Long = id.toLong()) = VideoItem(
        JsonPrimitive(id), "Speed", source = id.toString(), sourceDisplayName = "source${30 - id}",
        typeName = if (id == 1) "失效" else "电影", latency = searchLatency,
        sample = StreamSample("https://media.example/${id}.m3u8"),
    )

    private val sources = (1..30).map { VideoSourceEntity(it.toString(), "source$it", "https://test.example") }

    @Test
    fun firstBatchDoesNotWaitForProbesAndFailureDisappearsFromCountsAndAlternatives() = runBlocking {
        withTimeout(4000) {
            val updates = Channel<SearchResults>(Channel.UNLIMITED)
            val gates = (1..3).map { CompletableDeferred<LineCheck>() }
            val probe = object : LineProbe {
                override fun cached(base: String, video: VideoItem) = null
                override suspend fun check(base: String, video: VideoItem, source: VideoSourceEntity) =
                    gates[video.vodId.toInt() - 1].await()
            }
            val session = SearchSession("Speed", "site", sources, this, probe) { results, _ -> updates.trySend(results) }
            try {
                session.append(listOf(item(1), item(2), item(3)))
                val early = updates.receive()
                assertEquals(listOf("1", "2", "3"), early.videos.map { it.item.source })
                assertFalse(gates.any { it.isCompleted })
                gates[2].complete(LineCheck.Ready(88))
                assertEquals("3", updates.receive().videos.first().item.source)
                gates[1].complete(LineCheck.Ready(780))
                assertEquals(listOf("3", "2", "1"), updates.receive().videos.map { it.item.source })
                gates[0].complete(LineCheck.Unavailable)
                val final = updates.receive()
                assertEquals(1, final.hidden)
                assertEquals(listOf("电影" to 2), final.typeCounts)
                assertEquals(listOf("3", "2"), final.candidatesFor(item(1)).map { it.source })
                assertEquals(listOf("2", "3"), final.candidatesFor(item(2)).map { it.source })
                assertEquals(88L, final.candidatesFor(item(3)).first().playbackLatency)
                assertEquals(3, early.videos.size)
            } finally {
                session.close()
            }
        }
    }

    @Test
    fun boundedConcurrencyAndCancellationDoNotPublishOldResults() = runBlocking {
        withTimeout(3000) {
            var started = 0
            var finished = 0
            var count = 0
            val probe = object : LineProbe {
                override fun cached(base: String, video: VideoItem) = null
                override suspend fun check(base: String, video: VideoItem, source: VideoSourceEntity): LineCheck {
                    started++
                    try {
                        awaitCancellation()
                    } finally {
                        finished++
                    }
                }
            }
            val session = SearchSession("Speed", "site", sources, this, probe) { _, active ->
                count++
                assertTrue(active.size <= 3)
            }
            session.append((1..27).map { item(it) })
            kotlinx.coroutines.yield()
            assertEquals(3, started)
            session.close()
            kotlinx.coroutines.yield()
            session.visible(setOf("22:22"))
            assertEquals(3, finished)
            assertEquals(1, count)
        }
    }

    @Test
    fun cacheAndLateRepliesStayBoundToTheSameAddress() {
        val index = SearchIndex("Speed") { if (it.source == "2") LineCheck.Unavailable else null }
        val early = requireNotNull(index.append(listOf(item(1), item(2), item(3))))
        assertEquals(1, early.hidden)
        val old = early.videos.first()
        val fresh = item(1).copy(sample = StreamSample("https://new.example/1.mp4"))
        val changed = requireNotNull(index.append(listOf(fresh)))
        assertNull(index.update(old, LineCheck.Unavailable))
        val result = requireNotNull(index.update(changed.videos.first(), LineCheck.Uncertain))
        assertEquals(listOf("3", "1"), result.videos.map { it.item.source })
        assertEquals(1, result.hidden)
        val exact = item(1, 600).copy(name = "Speed")
        val fuzzy = item(2, 1).copy(name = "Speed 2")
        val other = SearchIndex("Speed") { if (it.source == "2") LineCheck.Ready(2) else null }
        assertEquals("Speed", other.append(listOf(fuzzy, exact))!!.videos.first().item.name)
    }

    @Test
    fun manualSelectionIsFirstAndFallbackStillIncludesTheBestPreviousLine() {
        val registry = DetailRegistry()
        val lines = listOf(item(3), item(1), item(2))
        val detail = VideoDetail("2", "Speed", null, null, null, null, null, null, null, null, "2", emptyList())
        val updates = MutableStateFlow(lines)
        val key = registry.preparePlayback(DetailPayload(lines[0], lines, updates), 2, "site", detail)
        val prepared = checkNotNull(registry.consumePlayback(key))
        assertSame(updates, prepared.payload.updates)
        assertEquals("2", prepared.payload.target.source)
        assertEquals(lines, prepared.payload.candidates)
        assertEquals(listOf("2", "3", "1"), prepared.payload.forPlayer().candidates.map { it.source })
        assertEquals(listOf("3", "1", "2"), lines.map { it.source })
    }

    @Test
    fun lateResultsOnlyReplaceUntouchedAlternativesInSpeedOrder() {
        val initial = item(1).copy(playbackLatency = 5)
        val playing = item(3).copy(playbackLatency = 600)
        val old = DetailPayload(playing, listOf(initial, playing, item(4)))
        val incoming = listOf(
            item(5), item(6).copy(playbackLatency = 400), initial, item(2).copy(playbackLatency = 80),
            playing.copy(playbackLatency = 90), item(5),
        )
        val fresh = old.withPlayerLines(1, incoming)
        assertEquals(listOf("1", "3", "2", "6", "5"), fresh.candidates.map { it.source })
        assertSame(playing, fresh.candidates[1])
        assertEquals(listOf(initial, playing), fresh.withPlayerLines(1, emptyList()).candidates)
    }

    @Test
    fun manualSelectionStaysFirstEvenWhenItIsTheSlowest() {
        val lines = listOf(item(3), item(1).copy(playbackLatency = 80), item(2).copy(playbackLatency = 500))
        val player = DetailPayload(lines.last(), lines).forPlayer()
        assertEquals(listOf("2", "1", "3"), player.candidates.map { it.source })
        assertEquals(listOf("3", "1", "2"), lines.map { it.source })
    }
}
