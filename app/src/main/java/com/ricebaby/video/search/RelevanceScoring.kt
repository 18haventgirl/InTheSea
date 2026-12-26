package com.ricebaby.video.search

private val wordSeparator = Regex("\\s+")

/** 查询只拆词一次，跨来源复用。单字片名没有二元子串，直接按包含判断。 */
internal class SearchQuery(raw: String) {
    private val normalizedQuery = raw.lowercase().trim()
    private val queryWords = normalizedQuery.split(wordSeparator).filter { it.isNotEmpty() }
    private val pairs = normalizedQuery.windowed(2).distinct()

    fun matchesTitle(title: String): Boolean = when (normalizedQuery.length) {
        0 -> false
        1 -> title.contains(normalizedQuery)
        else -> pairs.any { it in title }
    }

    fun scoreIfMatched(item: VideoItem, currentYear: Int): Int? {
        val title = item.name.lowercase()
        if (normalizedQuery.isEmpty()) return null
        if (!matchesTitle(title) &&
            item.actor?.contains(normalizedQuery, ignoreCase = true) != true &&
            item.director?.contains(normalizedQuery, ignoreCase = true) != true
        ) return null
        return score(item, currentYear, title)
    }

    fun score(item: VideoItem, currentYear: Int, normalizedTitle: String = item.name.lowercase()): Int {
        var score = 0
        if (normalizedTitle == normalizedQuery) return 1000
        if (normalizedTitle.startsWith(normalizedQuery)) score += 500
        if (normalizedTitle.contains(normalizedQuery)) {
            score += 200
            score += maxOf(0, 50 - normalizedTitle.indexOf(normalizedQuery) * 2)
        }
        if (queryWords.size > 1 && queryWords.all { normalizedTitle.contains(it) }) score += 100
        queryWords.forEach { word ->
            if (word.length < 2) return@forEach
            if (normalizedTitle.contains(word)) {
                score += 30
                if (normalizedTitle.startsWith(word)) score += 20
            }
        }
        item.actor?.let { actor ->
            val a = actor.lowercase()
            if (a.contains(normalizedQuery)) score += 80
            queryWords.forEach { word -> if (word.length >= 2 && a.contains(word)) score += 15 }
        }
        item.director?.let { d ->
            val dir = d.lowercase()
            if (dir.contains(normalizedQuery)) score += 60
            queryWords.forEach { word -> if (word.length >= 2 && dir.contains(word)) score += 10 }
        }
        item.content?.let { if (it.lowercase().contains(normalizedQuery)) score += 20 }
        val itemYear = item.year?.toIntOrNull() ?: 0
        if (itemYear > 0) {
            when (currentYear - itemYear) {
                0 -> score += 15
                1 -> score += 10
                2, 3 -> score += 5
            }
        }
        if (item.name.length > 50) score -= 5
        item.remarks?.let { r ->
            val remarks = r.lowercase()
            if ("hd" in remarks || "1080" in remarks || "4k" in remarks) score += 5
            if ("完结" in remarks || "全集" in remarks) score += 3
        }
        return score.coerceIn(0, 999) // 1000 分留给完全同名
    }
}

fun hasMinimumMatch(title: String, query: String): Boolean =
    SearchQuery(query).matchesTitle(title.lowercase())

fun relevanceScore(item: VideoItem, query: String, currentYear: Int): Int =
    SearchQuery(query).score(item, currentYear)
