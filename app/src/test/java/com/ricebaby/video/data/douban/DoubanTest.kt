package com.ricebaby.video.data.douban

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class DoubanTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun repo() = DoubanRepository(
        OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS).build(),
    )

    @Test
    fun `tags 解析标签数组`() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"tags":["热门","最新","华语"]}"""))
        val tags = repo().tags(server.url("/").toString().removeSuffix("/"), "movie")
        assertEquals(listOf("热门", "最新", "华语"), tags)
        assertEquals("/api/douban/tags?type=movie", server.takeRequest().path)
    }

    @Test
    fun `recommend 解析并补全相对封面`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"subjects":[{"id":"37516455","title":"杯雪","cover":"/api/douban/image?url=abc","rate":"7.5","playable":true},
                |{"id":"1","title":"直链","cover":"https://cdn/x.jpg","rate":"9.0","playable":false}]}""".trimMargin(),
            ),
        )
        val base = server.url("/").toString().removeSuffix("/")
        val items = requireNotNull(repo().recommend(base, "热门", "movie", 0))
        assertEquals(2, items.size)
        assertEquals("$base/api/douban/image?url=abc", items[0].cover)
        assertEquals("https://cdn/x.jpg", items[1].cover)
        assertEquals("杯雪", items[0].title)
        assertEquals("7.5", items[0].rate)
        val path = server.takeRequest().path!!
        assert(path.startsWith("/api/douban/recommend"))
        assert(path.contains("page_start=0"))
    }

    @Test
    fun `请求失败返回 null 以便与空结果区分`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(500))
        assertNull(repo().recommend(server.url("/").toString().removeSuffix("/"), "热门", "movie", 0))
    }

    @Test
    fun `首次失败自动重试一次并成功`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody("""{"tags":["热门"]}"""))
        val tags = repo().tags(server.url("/").toString().removeSuffix("/"), "movie")
        assertEquals(listOf("热门"), tags)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `两次都失败才返回 null`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(500))
        assertNull(repo().tags(server.url("/").toString().removeSuffix("/"), "movie"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `成功时不重试`() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"tags":["热门"]}"""))
        assertEquals(listOf("热门"), repo().tags(server.url("/").toString().removeSuffix("/"), "movie"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `成功但没有内容时返回空集合`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"subjects":[]}"""))
        assertEquals(
            emptyList<DoubanItem>(),
            repo().recommend(server.url("/").toString().removeSuffix("/"), "热门", "movie", 0),
        )
    }

    @Test
    fun `推荐标签映射`() {
        assertNull(RecommendTagMapper.bestTag(emptyMap()))
        assertNull(RecommendTagMapper.bestTag(mapOf("动漫" to 1))) // 不足 2 部
        assertEquals("日本", RecommendTagMapper.bestTag(mapOf("动漫" to 2)))
        assertEquals("华语", RecommendTagMapper.bestTag(mapOf("国产剧" to 3, "动漫" to 1)))
        assertEquals("欧美", RecommendTagMapper.bestTag(mapOf("美剧" to 2)))
        assertEquals("热门", RecommendTagMapper.bestTag(mapOf("剧情片" to 2)))
    }

    @Test
    fun `同一份观看记录按电影和剧集各自的标签请求`() {
        val tags = listOf(
            Triple("国产剧", "华语", "国产剧"),
            Triple("欧美剧", "欧美", "美剧"),
            Triple("韩国剧", "韩国", "韩剧"),
            Triple("日本剧", "日本", "日剧"),
            Triple("日韩动漫", "日本", "日本动画"),
            Triple("大陆综艺", "华语", "综艺"),
            Triple("纪录片", "热门", "纪录片"),
            Triple("剧情片", "热门", "热门"),
        )
        for ((type, movie, tv) in tags) {
            val counts = mapOf(type to 2)
            assertEquals(type, movie, RecommendTagMapper.bestTag(counts, isTv = false))
            assertEquals(type, tv, RecommendTagMapper.bestTag(counts, isTv = true))
        }
        assertNull(RecommendTagMapper.bestTag(mapOf("韩剧" to 1), isTv = true))
    }

    @Test
    fun `站点没有偏好标签时直接使用可用标签`() = runBlocking {
        val api = repo()
        val base = server.url("/").toString().removeSuffix("/")
        for (tags in listOf(listOf("综艺", "热门"), listOf("综艺", "日剧"))) {
            server.enqueue(MockResponse().setBody("""{"subjects":[{"id":"1","title":"片名"}]}"""))
            val (tag, items) = api.recommendedFirstPage(base, "tv", "韩剧", tags)
            val expected = if ("热门" in tags) "热门" else "综艺"
            assertEquals(expected, tag)
            assertEquals("1", items?.single()?.id)
            val url = requireNotNull(server.takeRequest().requestUrl)
            assertEquals(expected, url.queryParameter("tag"))
            assertEquals("tv", url.queryParameter("type"))
        }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `推荐首屏无有效影片时回退一次且翻页沿用实际标签`() = runBlocking {
        val api = repo()
        val base = server.url("/").toString().removeSuffix("/")
        for (subjects in listOf("[]", """[{"id":" ","title":"无效编号"}]""")) {
            server.enqueue(MockResponse().setBody("""{"subjects":$subjects}"""))
            server.enqueue(MockResponse().setBody("""{"subjects":[{"id":"2","title":"片名"}]}"""))
            val (tag, items) = api.recommendedFirstPage(base, "tv", "国产剧", listOf("热门", "国产剧"))
            assertEquals("热门", tag)
            assertEquals("2", items?.single()?.id)
            for (expected in listOf("国产剧", "热门")) {
                val url = requireNotNull(server.takeRequest().requestUrl)
                assertEquals(expected, url.queryParameter("tag"))
                assertEquals("tv", url.queryParameter("type"))
                assertEquals("0", url.queryParameter("page_start"))
            }
            server.enqueue(MockResponse().setBody("""{"subjects":[]}"""))
            assertEquals(emptyList<DoubanItem>(), api.recommend(base, tag, "tv", FEED_PAGE_SIZE))
            val next = requireNotNull(server.takeRequest().requestUrl)
            assertEquals("热门", next.queryParameter("tag"))
            assertEquals(FEED_PAGE_SIZE.toString(), next.queryParameter("page_start"))
        }
        assertEquals(6, server.requestCount)
    }

    @Test
    fun `推荐首屏成功或已经请求热门时不追加请求`() = runBlocking {
        val api = repo()
        val base = server.url("/").toString().removeSuffix("/")
        server.enqueue(MockResponse().setBody("""{"subjects":[{"id":"7","title":"片名"}]}"""))
        val (tag, items) = api.recommendedFirstPage(base, "movie", "华语", emptyList())
        assertEquals("华语", tag)
        assertEquals("7", items?.single()?.id)
        server.enqueue(MockResponse().setBody("""{"subjects":[]}"""))
        val (fallback, empty) = api.recommendedFirstPage(base, "movie", null, listOf("热门", "华语"))
        assertEquals("热门", fallback)
        assertEquals(emptyList<DoubanItem>(), empty)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `推荐网络失败保留错误语义且不请求其他标签`() = runBlocking {
        repeat(2) { server.enqueue(MockResponse().setResponseCode(503)) }
        val (tag, items) = repo().recommendedFirstPage(
            server.url("/").toString().removeSuffix("/"), "tv", "美剧", listOf("热门", "美剧"),
        )
        assertEquals("美剧", tag)
        assertNull(items)
        assertEquals(2, server.requestCount)
    }
}
