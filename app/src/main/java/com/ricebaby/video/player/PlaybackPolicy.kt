package com.ricebaby.video.player

import com.ricebaby.video.data.db.HistoryEntity

internal data class PlaybackStart(val episode: Int, val positionMs: Long)

/** null 表示沿用历史。显式选第 1 集和换线传入的 0 均从头播放。 */
internal fun playbackStart(count: Int, requested: Int?, history: HistoryEntity?): PlaybackStart? {
    if (count <= 0) return null
    val episode = requested?.coerceIn(0, count - 1) ?: history?.episodeIndex?.takeIf { it in 0 until count } ?: 0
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
