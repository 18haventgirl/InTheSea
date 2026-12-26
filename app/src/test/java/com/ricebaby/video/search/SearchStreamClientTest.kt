package com.ricebaby.video.search

import com.ricebaby.video.data.db.VideoSourceEntity
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SearchStreamClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: SearchStreamClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = SearchStreamClient(OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build())
    }

    @After
    fun tearDown() = server.shutdown()

    private fun events(query: String = "x", sources: List<VideoSourceEntity> = emptyList()) = runBlocking {
        withTimeout(5_000) {
            client.events(server.url("/").toString().removeSuffix("/"), query, sources).toList()
        }
    }

    @Test
    fun `解析 start videos progress complete 事件序列`() {
        val sse = """
            |data: {"type":"start","totalSources":2}
            |
            |data: {"type":"videos","source":"feifan","videos":[{"vod_id":12,"vod_name":"凡人修仙传","source":"feifan","sourceDisplayName":"非凡资源","latency":88}],"completedSources":1,"totalSources":2,"latency":88}
            |
            |data: {"type":"progress","completedSources":1,"totalSources":2,"totalVideosFound":1}
            |
            |data: {"type":"complete","totalVideosFound":1,"totalSources":2,"maxPageCount":3}
            |
            |""".trimMargin()
        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
        val events = events(
            "凡人",
            listOf(VideoSourceEntity(id = "feifan", name = "非凡资源", baseUrl = "https://ffzy5.tv/api.php/provide/vod")),
        )
        assertEquals(listOf("Start", "Videos", "Progress", "Complete"), events.map { it::class.simpleName })
        val videos = events.filterIsInstance<SearchEvent.Videos>().first()
        assertEquals("凡人修仙传", videos.videos[0].name)
        assertEquals("12", videos.videos[0].vodId)
        val recorded = server.takeRequest()
        assertEquals("/api/search-parallel", recorded.path)
        val sentBody = recorded.body.readUtf8()
        assertEquals("凡人", kotlinx.serialization.json.Json.parseToJsonElement(sentBody)
            .let { it as kotlinx.serialization.json.JsonObject }["query"]?.toString()?.trim('"'))
        assertTrue(sentBody.contains("ffzy5.tv"))
    }

    @Test
    fun `HTTP 失败产出 Error 事件`() {
        server.enqueue(MockResponse().setResponseCode(500))
        assertTrue(events().single() is SearchEvent.Error)
    }

    @Test
    fun `坏行跳过不中断流`() {
        val sse = "data: {not json}\n\ndata: {\"type\":\"start\",\"totalSources\":1}\n\ndata: {\"type\":\"complete\",\"totalVideosFound\":0,\"totalSources\":1}\n\n"
        server.enqueue(MockResponse().setBody(sse))
        assertEquals(listOf("Start", "Complete"), events().map { it::class.simpleName })
    }

    @Test
    fun `没有终止事件的正常 EOF 也通知中断`() {
        server.enqueue(MockResponse().setBody("data:{\"type\":\"start\"}\n\n"))
        assertEquals(listOf(SearchEvent.Start(0), SearchEvent.Error("搜索连接中断")), events())
        server.enqueue(MockResponse().setResponseCode(204))
        assertEquals(SearchEvent.Error("搜索连接中断"), events().single())
    }

    @Test
    fun `终止事件只发一次并忽略后续数据`() {
        server.enqueue(MockResponse().setBody("data:{\"type\":\"complete\"}\n\ndata: {\"type\":\"error\"}\n\n"))
        assertEquals(SearchEvent.Complete(0, 0), events().single())
        server.enqueue(MockResponse().setBody("data: {\"type\":\"error\",\"message\":\"失败\"}\n\ndata: {\"type\":\"complete\"}\n\n"))
        assertEquals(SearchEvent.Error("失败"), events().single())
    }

    @Test
    fun `停止收集可立即中断等待下一行的请求`() = runBlocking {
        val started = CompletableDeferred<Call>()
        val http = OkHttpClient.Builder().eventListener(object : EventListener() {
            override fun responseHeadersEnd(call: Call, response: okhttp3.Response) {
                started.complete(call)
            }
        }).build()
        server.enqueue(MockResponse().setBody("data: {}\n").setBodyDelay(2, TimeUnit.SECONDS))
        val job = launch {
            SearchStreamClient(http).events(server.url("/").toString().removeSuffix("/"), "x", emptyList())
                .collect { error("取消不应显示中断提示") }
        }
        val call = withTimeout(5_000) { started.await() }
        job.cancelAndJoin()
        assertTrue(call.isCanceled())
    }
}
