package com.ricebaby.video.ui.detail

import com.ricebaby.video.search.VideoItem

data class LineId(val source: String, val vodId: String)

internal val VideoItem.lineId get() = LineId(source, vodId)

/** 一次点选最多尝试三条不同线路。测速刷新或新一批结果到达时沿用同一份失败记录。 */
internal class DetailAttempts {
    private val failed = mutableSetOf<LineId>()

    fun reset() = failed.clear()

    fun markFailed(item: VideoItem) {
        failed += item.lineId
    }

    fun hasFailed(item: VideoItem) = item.lineId in failed

    fun next(lines: List<VideoItem>): Int? {
        if (failed.size >= 3) return null
        return lines.indices.asSequence()
            .filterNot { hasFailed(lines[it]) }
            .minByOrNull { lines[it].playbackLatency ?: Long.MAX_VALUE }
    }
}
