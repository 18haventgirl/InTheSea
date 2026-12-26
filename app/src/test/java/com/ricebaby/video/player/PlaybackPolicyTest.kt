package com.ricebaby.video.player

import com.ricebaby.video.data.db.HistoryEntity
import com.ricebaby.video.net.Episode
import com.ricebaby.video.net.VideoDetail
import com.ricebaby.video.search.VideoItem
import com.ricebaby.video.ui.detail.DetailPayload
import com.ricebaby.video.ui.detail.DetailRegistry
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {
    private val history = HistoryEntity(
        source = "a", vodId = "10", name = "海", episodeIndex = 4,
        positionMs = 15_000, durationMs = 60_000, updatedAt = 100,
    )

    @Test
    fun `默认续播历史但明确选择第一集从头开始`() {
        assertEquals(PlaybackStart(4, 15_000), playbackStart(5, null, history))
        assertEquals(PlaybackStart(0, 0), playbackStart(5, 0, history))
        assertEquals(PlaybackStart(0, 0), playbackStart(5, null, null))
    }

    @Test
    fun `自动换线不重复应用当前集的历史秒数`() {
        assertEquals(PlaybackStart(4, 0), playbackStart(8, 4, history))
        val first = history.copy(episodeIndex = 0)
        assertEquals(PlaybackStart(0, 0), playbackStart(8, 0, first))
    }

    @Test
    fun `空集不播放且历史集超界时不继承位置`() {
        assertNull(playbackStart(0, 1, history))
        assertEquals(PlaybackStart(0, 0), playbackStart(2, null, history))
        assertEquals(PlaybackStart(4, 0), playbackStart(5, null, history.copy(positionMs = 60_000)))
    }

    @Test
    fun `备用线路缺少指定集时跳过而不是播放别的集`() {
        assertNull(playbackStart(3, 6, history))
        assertNull(playbackStart(3, -1, null))
        assertEquals(PlaybackStart(6, 0), playbackStart(7, 6, history))
    }

    @Test
    fun `播放暂停或结束期间不触发线路切换`() {
        val tracker = StallTracker()
        assertFalse(tracker.stalled(0, 500, true))
        assertFalse(tracker.stalled(24_999, 500, true))
        assertFalse(tracker.stalled(28_000, 500, false))
        assertFalse(tracker.stalled(60_000, 500, false))
        assertFalse(tracker.stalled(90_000, 500, true))
        assertTrue(tracker.stalled(115_000, 500, true))
        assertFalse(tracker.stalled(115_500, 800, true))
    }

    @Test
    fun `详情交接使用已选线路且只复用一次已加载的剧集`() {
        val registry = DetailRegistry()
        val original = VideoItem(JsonPrimitive(10), "海", source = "a")
        val selected = original.copy(source = "b", vodIdElement = JsonPrimitive(20))
        val payload = DetailPayload(original, listOf(original, selected))
        val detail = VideoDetail(
            id = "20", name = "海", pic = null, typeName = null, year = null, area = null,
            actor = null, director = null, content = null, remarks = null, source = "b",
            episodes = listOf(Episode("正片", "https://example.org/test.mp4")),
        )
        val key = registry.preparePlayback(payload, 1, "https://example.org", detail)
        assertEquals("b:20", key)
        assertNull(registry.consumePlayback("a:10"))
        val start = requireNotNull(registry.consumePlayback(key))
        assertSame(selected, start.payload.target)
        assertEquals(payload.candidates, start.payload.candidates)
        assertSame(detail, start.detail)
        assertNull(registry.consumePlayback(key))
    }
}
