package com.ricebaby.video.player

import com.ricebaby.video.data.db.HistoryEntity
import java.util.concurrent.ConcurrentHashMap

/**
 * 在当前播放页为每种视频编码最多重试一次。选择器在播放线程运行，错误回调在主线程。
 * 仅在明确有备选时排除出错的解码器，保留系统对其他解码器的优先级。
 */
internal class VideoDecoderPolicy {
    private val available = ConcurrentHashMap<String, Set<String>>()
    private val failed = ConcurrentHashMap<String, String>()

    fun <T> select(
        mime: String, secure: Boolean, tunneled: Boolean, codecs: List<T>, name: (T) -> String,
    ): List<T> {
        if (secure || tunneled || !mime.startsWith("video/")) return codecs
        if (codecs.size < 2) {
            available.remove(mime)
            return codecs
        }
        val skip = failed[mime]
        if (skip == null) {
            available[mime] = codecs.mapTo(mutableSetOf(), name)
            return codecs
        }
        return codecs.filterNot { name(it) == skip }.ifEmpty { codecs }
    }

    fun retryWithout(mime: String, name: String, secure: Boolean): Boolean {
        if (secure) return false
        val choices = available[mime] ?: return false
        return choices.size > 1 && name in choices && failed.putIfAbsent(mime, name) == null
    }
}

internal data class PlaybackStart(val episode: Int, val positionMs: Long)

/** null 表示沿用历史。显式选第 1 集和换线传入的 0 均从头播放。 */
internal fun playbackStart(count: Int, requested: Int?, history: HistoryEntity?): PlaybackStart? {
    if (count <= 0) return null
    // 备用线路可能少几集，不能把用户指定的集数截到这条线路的最后一集。
    if (requested != null && requested !in 0 until count) return null
    val episode = requested ?: history?.episodeIndex?.takeIf { it in 0 until count } ?: 0
    val position = if (requested == null && history != null && episode == history.episodeIndex) {
        if (history.durationMs > 0 && history.positionMs >= history.durationMs) 0L
        else history.positionMs.coerceAtLeast(0)
    } else 0L
    return PlaybackStart(episode, position)
}

/** 只在播放意图有效、位置不再推进时计时。暂停、播完或更换媒体时重置。 */
internal class StallTracker {
    private var lastPosition: Long? = null
    private var lastAdvanceAt = 0L

    fun stalled(nowMs: Long, positionMs: Long, shouldAdvance: Boolean): Boolean {
        if (!shouldAdvance || positionMs != lastPosition) {
            lastPosition = if (shouldAdvance) positionMs else null
            lastAdvanceAt = nowMs
            return false
        }
        return nowMs - lastAdvanceAt >= 25_000
    }
}
