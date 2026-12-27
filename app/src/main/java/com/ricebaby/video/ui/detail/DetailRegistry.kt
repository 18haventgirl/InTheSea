package com.ricebaby.video.ui.detail

import com.ricebaby.video.net.VideoDetail
import com.ricebaby.video.search.VideoItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow

data class DetailPayload(
    val target: VideoItem,
    val candidates: List<VideoItem>,
    val updates: StateFlow<List<VideoItem>>? = null,
) {
    // 详情的线路顺序保持不变。播放器从手选线路开始，故障后按测速结果回退。
    internal fun forPlayer(): DetailPayload {
        val selected = candidates.firstOrNull { it.lineId == target.lineId } ?: return this
        return copy(candidates = listOf(selected)).withPlayerLines(0, candidates)
    }

    // 保留已尝试的前缀和当前媒体，只更新后续可切换的线路，避免测速重排触发重复播放。
    internal fun withPlayerLines(active: Int, available: List<VideoItem>): DetailPayload {
        val fixed = candidates.take(active + 1)
        val seen = fixed.mapTo(mutableSetOf()) { it.source }
        val remaining = available.filter { seen.add(it.source) }.sortedBy { it.playbackLatency ?: Long.MAX_VALUE }
        return copy(candidates = fixed + remaining)
    }
}

data class PlayingLine(val id: LineId, val baseUrl: String, val detail: VideoDetail)

data class PreparedPlayback(
    val payload: DetailPayload,
    val baseUrl: String,
    val detail: VideoDetail,
    val started: MutableSharedFlow<PlayingLine>? = null,
)

/** 详情页跳转的数据交接：完整候选集放内存，导航参数只带 key，避免超长 URL */
@Singleton
class DetailRegistry @Inject constructor() {
    private val payloads = java.util.concurrent.ConcurrentHashMap<String, DetailPayload>()
    private var prepared: Pair<String, PreparedPlayback>? = null

    /** 只交接当前一次播放，避免长期缓存每条线路的剧集地址。 */
    fun preparePlayback(
        payload: DetailPayload, line: Int, baseUrl: String, detail: VideoDetail,
        started: MutableSharedFlow<PlayingLine>? = null,
    ): String {
        val target = payload.candidates[line]
        val key = "${target.source}:${target.vodId}"
        val selected = payload.copy(target = target)
        put(key, selected)
        prepared = key to PreparedPlayback(selected, baseUrl, detail, started)
        return key
    }

    fun consumePlayback(key: String): PreparedPlayback? {
        val entry = prepared?.takeIf { it.first == key } ?: return null
        prepared = null
        return entry.second
    }

    fun put(key: String, payload: DetailPayload) {
        payloads[key] = payload
        while (payloads.size > 40) {
            payloads.keys.firstOrNull { it != key }?.let(payloads::remove)
        }
    }

    fun take(key: String): DetailPayload? = payloads[key]
}
