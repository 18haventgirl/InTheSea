package com.ricebaby.video.search

import java.time.Year
import java.util.TreeSet

data class ScoredVideo(val item: VideoItem, val key: String, val score: Int) {
    val type: String = item.typeName?.takeIf { it.isNotBlank() } ?: "未分类"
    val rank: RankKey = Ranking.key(score, item.latency)
}

data class SearchResults(
    val videos: List<ScoredVideo> = emptyList(),
    val typeCounts: List<Pair<String, Int>> = emptyList(),
) {
    fun filter(types: Set<String>) = if (types.isEmpty()) videos else videos.filter { it.type in types }

    /** 同一源可能返回多条同名影片，优先保留用户实际点击的那一条。 */
    fun candidatesFor(selected: VideoItem): List<VideoItem> =
        (sequenceOf(selected) + videos.asSequence().map { it.item }.filter { it.name == selected.name })
            .distinctBy { it.source }
            .sortedBy { it.sourceDisplayName ?: it.source }
            .toList()
}

/** 每次提交单独持有一个索引。只给新增或更新的影片打分，完全同序时保持首次到达顺序。 */
internal class SearchIndex(query: String, private val year: Int = Year.now().value) {
    private data class Entry(val video: ScoredVideo, val order: Int)

    private val matcher = SearchQuery(query)
    private val byKey = mutableMapOf<String, Entry>()
    private val ranked = TreeSet(compareBy<Entry> { it.video.rank }.thenBy { it.order })
    private val counts = linkedMapOf<String, Int>()

    fun append(items: List<VideoItem>): SearchResults? {
        var changed = false
        for (item in items) {
            if (item.source.isBlank() || item.vodId.isBlank()) continue
            val key = "${item.source}:${item.vodId}"
            val old = byKey[key]
            if (old?.video?.item == item) continue
            val score = matcher.scoreIfMatched(item, year) ?: continue
            val video = ScoredVideo(item, key, score)
            val entry = Entry(video, old?.order ?: byKey.size)
            if (old != null) {
                ranked.remove(old)
                val type = old.video.type
                val remaining = counts.getValue(type) - 1
                if (remaining == 0) counts.remove(type) else counts[type] = remaining
            }
            counts[video.type] = counts.getOrDefault(video.type, 0) + 1
            byKey[key] = entry
            ranked.add(entry)
            changed = true
        }
        if (!changed) return null
        return SearchResults(ranked.map { it.video }, counts.toList().sortedByDescending { it.second })
    }
}
