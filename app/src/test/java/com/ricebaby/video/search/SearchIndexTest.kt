package com.ricebaby.video.search

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SearchIndexTest {
    private fun video(id: Int, latency: Long, type: String? = null, source: String = "a") =
        VideoItem(JsonPrimitive(id), "海", source = source, latency = latency, typeName = type)

    @Test
    fun `单字搜索支持片名和人名但不放进无关结果`() {
        val index = SearchIndex(" 海 ")
        val videos = listOf(
            video(1, 50),
            video(2, 20).copy(name = "海上"),
            video(3, 30).copy(name = "日出", actor = "海明"),
            video(4, 40).copy(name = "日落", director = "山海"),
            video(5, 10).copy(name = "落日"),
        )
        assertEquals(listOf("1", "2", "3", "4"), index.append(videos)!!.videos.map { it.item.vodId })
        assertNull(SearchIndex("  ").append(videos))
    }

    @Test
    fun `增量排序保持同分先到顺序并更新去重结果和分类`() {
        val index = SearchIndex("海")
        val first = video(1, 30, "电影")
        val second = video(2, 30, "电影")
        val old = index.append(listOf(first, second))!!
        assertNull(index.append(listOf(first)))
        val result = index.append(listOf(second.copy(latency = 1, typeName = ""), video(3, 30, "电影")))!!
        assertEquals(listOf("a:2", "a:1", "a:3"), result.videos.map { it.key })
        assertEquals(listOf("电影" to 2, "未分类" to 1), result.typeCounts)
        assertEquals("a:2", result.filter(setOf("未分类")).single().key)
        assertSame(result.videos, result.filter(emptySet()))
        assertEquals(listOf("a:1", "a:2"), old.videos.map { it.key })
        assertSame(old.videos.first(), result.videos[1])
    }

    @Test
    fun `多批检索的增量顺序和分类与全量计算一致`() {
        val index = SearchIndex("海上", 2026)
        val accumulated = linkedMapOf<String, VideoItem>()
        repeat(73) { batch ->
            val items = List(16) { i ->
                val id = batch * 100 + i
                video(id, batch * 139L % 970, listOf("电影", "剧集", "综艺")[i % 3], "src$batch")
                    .copy(name = listOf("海上", "海上记", "夜晚的海上", "海上日出")[i % 4], year = "2026")
            }
            val result = requireNotNull(index.append(items))
            items.forEach { accumulated["${it.source}:${it.vodId}"] = it }
            val expected = accumulated.mapValues { (_, item) ->
                Ranking.key(relevanceScore(item, "海上", 2026), item.latency)
            }.entries.sortedBy { it.value }.map { it.key }
            assertEquals(expected, result.videos.map { it.key })
            val counts = accumulated.values.groupingBy { it.typeName }.eachCount()
            assertEquals(counts, result.typeCounts.toMap())
        }
    }

    @Test
    fun `同源同名的另一条结果不能替换点选影片`() {
        val selected = video(2, 20)
        val other = video(3, 10, source = "b")
        val result = SearchIndex("海").append(listOf(video(1, 10), selected, other))!!
        assertEquals(listOf(selected, other), result.candidatesFor(selected))
    }

    @Test
    fun differentReleaseYearsStaySearchableButNeverBecomeAutomaticAlternatives() {
        val selected = video(1, 20).copy(year = "2026")
        val remake = video(2, 1, source = "b").copy(year = " 1999 ")
        val sameYear = video(3, 30, source = "c").copy(year = "2026")
        val unknown = video(4, 55, source = "d").copy(year = "未知")
        val result = SearchIndex("海").append(listOf(selected, remake, sameYear, unknown))!!
        assertEquals(4, result.videos.size)
        assertEquals(listOf(selected, sameYear, unknown), result.candidatesFor(selected))
        assertEquals(listOf(remake, unknown), result.candidatesFor(remake))
    }

    @Test
    fun invalidIdsAndNamelessResultsDoNotProduceCardsOrCounts() {
        val item = video(1, 10, "电影")
        val invalid = listOf("{}", "[]", "null", "false", "1.25", "\" \"").map {
            item.copy(vodIdElement = Json.parseToJsonElement(it))
        } + item.copy(name = "  ", actor = "海")
        val index = SearchIndex("海")
        assertNull(index.append(invalid))
        val result = index.append(listOf(item, item.copy(vodIdElement = JsonPrimitive("1"))))!!
        assertEquals(listOf("a:1"), result.videos.map { it.key })
        assertEquals(listOf("电影" to 1), result.typeCounts)
    }

    @Test
    fun escapedStringIdKeepsItsOriginalValue() {
        val item = video(1, 20).copy(vodIdElement = Json.parseToJsonElement(""""a\"b\\c""""))
        assertEquals("a\"b\\c", item.vodId)
        assertEquals("a:a\"b\\c", SearchIndex("海").append(listOf(item))!!.videos.single().key)
    }
}
