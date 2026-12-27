package com.ricebaby.video.search

import java.time.Year
import java.util.TreeSet

data class ScoredVideo(val item: VideoItem, val key: String, val score: Int, val check: LineCheck? = null) {
    val type: String = item.typeName?.takeIf { it.isNotBlank() } ?: "未分类"
    val rank: RankKey = Ranking.key(score, item.latency, check)
}

data class SearchResults(
    val videos: List<ScoredVideo> = emptyList(),
    val typeCounts: List<Pair<String, Int>> = emptyList(),
    val hidden: Int = 0,
) {
    fun filter(types: Set<String>) = if (types.isEmpty()) videos else videos.filter { it.type in types }

    /** 同一源可能返回多条同名影片，优先保留用户实际点击的那一条。 */
    fun candidatesFor(selected: VideoItem): List<VideoItem> {
        val year = selected.releaseYear()
        val matches = videos.asSequence().filter { (item) ->
            // 同名翻拍仍展示在搜索结果里，但不要在换线时切到另一部作品。
            if (item.name != selected.name) return@filter false
            val otherYear = item.releaseYear()
            year == null || otherYear == null || year == otherYear
        }.map {
            it.item.copy(sample = null, playbackLatency = (it.check as? LineCheck.Ready)?.millis)
        }
        val chosen = matches.firstOrNull { it.source == selected.source && it.vodId == selected.vodId }
        return (listOfNotNull(chosen).asSequence() + matches).distinctBy { it.source }.toList()
    }
}

private fun VideoItem.releaseYear() = year?.trim()?.toIntOrNull()?.takeIf { it in 1000..9999 }

/** 每次提交单独持有一个索引。只给新增或更新的影片打分，完全同序时保持首次到达顺序。 */
internal class SearchIndex(
    query: String,
    private val year: Int = Year.now().value,
    private val cached: (VideoItem) -> LineCheck? = { null },
) {
    private data class Entry(val video: ScoredVideo, val order: Int)

    private val matcher = SearchQuery(query)
    private val byKey = mutableMapOf<String, Entry>()
    private val ranked = TreeSet(compareBy<Entry> { it.video.rank }.thenBy { it.order })
    private val counts = linkedMapOf<String, Int>()

    fun append(items: List<VideoItem>): SearchResults? {
        var changed = false
        for (item in items) {
            if (item.source.isBlank() || item.vodId.isBlank() || item.name.isBlank()) continue
            val key = "${item.source}:${item.vodId}"
            val old = byKey[key]
            if (old?.video?.item == item) continue
            val score = matcher.scoreIfMatched(item, year) ?: continue
            val check = old?.video?.takeIf { it.item.sample == item.sample }?.check ?: cached(item)
            replace(old, ScoredVideo(item, key, score, check))
            changed = true
        }
        return if (changed) snapshot() else null
    }

    fun update(video: ScoredVideo, result: LineCheck): SearchResults? {
        val entry = byKey[video.key] ?: return null
        if (entry.video.item.sample != video.item.sample || entry.video.check == result) return null
        replace(entry, entry.video.copy(check = result))
        return snapshot()
    }

    private fun replace(old: Entry?, video: ScoredVideo) {
        if (old != null && ranked.remove(old)) {
            val type = old.video.type
            val remaining = counts.getValue(type) - 1
            if (remaining == 0) counts.remove(type) else counts[type] = remaining
        }
        val entry = Entry(video, old?.order ?: byKey.size)
        byKey[video.key] = entry
        if (video.check == LineCheck.Unavailable) return
        counts[video.type] = counts.getOrDefault(video.type, 0) + 1
        ranked.add(entry)
    }

    private fun snapshot() = SearchResults(
        ranked.map { it.video }, counts.toList().sortedByDescending { it.second }, byKey.size - ranked.size,
    )
}
