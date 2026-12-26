package com.ricebaby.video.search

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 只保留测速所需的前两个入口，长剧的整份播放列表留到真正打开详情时获取。 */
data class StreamSample(val first: String, val second: String? = null, val more: Boolean = false)

internal fun Sequence<String>.streamSample(): StreamSample? {
    val urls = map { it.trim() }.filter { it.isNotBlank() }.distinct().take(3).toList()
    return StreamSample(urls.firstOrNull() ?: return null, urls.getOrNull(1), urls.size > 2)
}

private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.streamSample(): StreamSample? {
    val raw = string("vod_play_url")
    if (raw.isNullOrBlank()) {
        return (get("episodes") as? JsonArray)?.asSequence()
            ?.mapNotNull { (it as? JsonObject)?.string("url") }?.streamSample()
    }
    // 与站点详情接口按 vod_play_from 选取 m3u8 组的规则保持一致。
    val groups = raw.split("$$$")
    val index = string("vod_play_from")?.split("$$$")?.indexOfFirst { it.contains("m3u8", true) } ?: -1
    return (groups.getOrNull(index) ?: groups.first()).splitToSequence('#')
        .map { entry -> entry.substringAfter('$').substringBefore('$') }
        .streamSample()
}

sealed interface LineCheck {
    /** 从应用经站点代理到播放入口的响应时间，不表示每一集均已实际解码。 */
    data class Ready(val millis: Long) : LineCheck
    data object Uncertain : LineCheck
    data object Unavailable : LineCheck
}
