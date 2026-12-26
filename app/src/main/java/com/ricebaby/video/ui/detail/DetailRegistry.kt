package com.ricebaby.video.ui.detail

import com.ricebaby.video.net.VideoDetail
import com.ricebaby.video.search.VideoItem
import javax.inject.Inject
import javax.inject.Singleton

data class DetailPayload(val target: VideoItem, val candidates: List<VideoItem>)

data class PreparedPlayback(val payload: DetailPayload, val baseUrl: String, val detail: VideoDetail)

/** 详情页跳转的数据交接：完整候选集放内存，导航参数只带 key，避免超长 URL */
@Singleton
class DetailRegistry @Inject constructor() {
    private val payloads = java.util.concurrent.ConcurrentHashMap<String, DetailPayload>()
    private var prepared: Pair<String, PreparedPlayback>? = null

    /** 只交接当前一次播放，避免长期缓存每条线路的剧集地址。 */
    fun preparePlayback(payload: DetailPayload, line: Int, baseUrl: String, detail: VideoDetail): String {
        val target = payload.candidates[line]
        val key = "${target.source}:${target.vodId}"
        val selected = payload.copy(target = target)
        put(key, selected)
        prepared = key to PreparedPlayback(selected, baseUrl, detail)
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
