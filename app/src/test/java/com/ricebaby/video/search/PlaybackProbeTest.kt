package com.ricebaby.video.search

import com.ricebaby.video.data.db.VideoSourceEntity
import com.ricebaby.video.net.DetailClient
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackProbeTest {
    private val source = VideoSourceEntity("one", "测试", "https://source.example/api")
    private val video = VideoItem(
        vodIdElement = JsonPrimitive("a"), name = "样本", source = source.id,
        sample = StreamSample("https://media.example/index.m3u8?a=1&b=2"),
    )

    private fun testServer(run: suspend (MockWebServer, PlaybackProbe, String) -> Unit) {
        MockWebServer().use { server ->
            server.start()
            val client = OkHttpClient()
            val probe = PlaybackProbe(client, DetailClient(client))
            val site = server.url("/").toString().trimEnd('/')
            runBlocking { run(server, probe, site) }
        }
    }

    @Test
    fun selectedGroupMatchesSiteAndLongSeriesIsBounded() {
        val raw = """{"vod_play_from":"web${'$'}${'$'}${'$'}m3u8","vod_play_url":"链接${'$'}https://video.example/page${'$'}${'$'}${'$'}01${'$'}https://video.example/1#02${'$'}https://video.example/2#03${'$'}https://video.example/3"}"""
        val record = Json.parseToJsonElement(raw).jsonObject
        assertEquals(StreamSample("https://video.example/1", "https://video.example/2", true), record.streamSample())
        assertNull(Json.parseToJsonElement("""{"episodes":null}""").jsonObject.streamSample())
    }

    @Test
    fun rejectsHtmlEmptyManifestAndErrorJsonButDoesNotDiscardUnknownBinary() {
        for (text in listOf("", "\uFEFF<!DOCTYPE html>", " <HTML>login", """{"error":1}""", "#EXTM3U\n#EXT-X-ENDLIST")) {
            assertEquals(LineCheck.Unavailable, classifyPrefix(text.toByteArray(), 12))
        }
        assertEquals(LineCheck.Uncertain, classifyPrefix(byteArrayOf(1, 2, 3, 4), 12))
        for (text in listOf(
            "\uFEFF#EXTM3U\n#EXTINF:10,\ngood.ts\n", "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=55\nlist.m3u8",
            "<MPD type=\"static\"/>", "\u0000\u0000\u0000\u0018ftypisom",
        )) assertEquals(LineCheck.Ready(12), classifyPrefix(text.toByteArray(), 12))
    }

    @Test
    fun usesOnlyProxyAndDoesNotFetchAnySegment() = testServer { server, probe, site ->
        server.enqueue(MockResponse().setBody("#EXTM3U\n#EXTINF:12,\npart.ts"))
        val first = probe.check(site, video, source)
        assertTrue(first is LineCheck.Ready)
        val request = server.takeRequest()
        assertEquals("/api/proxy", request.requestUrl?.encodedPath)
        assertEquals(video.sample?.first, request.requestUrl?.queryParameter("url"))
        assertNull(request.getHeader("Range"))
        assertEquals(first, probe.check(site, video, source))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun clipsVideoFilesAndUsesDetailOnlyWhenSearchProvidesNoAddress() = testServer { server, probe, site ->
        server.enqueue(MockResponse().setBody("""{"success":true,"data":{"episodes":[{"url":"https://media.example/v.mp4"}]}}"""))
        server.enqueue(MockResponse().setResponseCode(206).setBody("\u0000\u0000\u0000\u0018ftypisom" + "x".repeat(64000)))
        assertTrue(probe.check(site, video.copy(sample = null), source) is LineCheck.Ready)
        assertEquals("/api/detail", server.takeRequest().path)
        assertEquals("bytes=0-4095", server.takeRequest().getHeader("Range"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun oneMissingEpisodeDoesNotHideARemainingSeries() = testServer { server, probe, site ->
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("#EXTM3U\n#EXTINF:12,\npart.ts"))
        val series = video.copy(sample = StreamSample("https://media.example/a.m3u8", "https://media.example/b.m3u8"))
        assertEquals(LineCheck.Uncertain, probe.check(site, series, source))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun hardAndTransientFailuresRemainDistinct() = testServer { server, probe, site ->
        for (status in listOf(403, 404, 410, 429, 500, 503)) {
            val target = video.copy(vodIdElement = JsonPrimitive(status))
            server.enqueue(MockResponse().setResponseCode(status))
            val expected = if (status in setOf(403, 404, 410)) LineCheck.Unavailable else LineCheck.Uncertain
            assertEquals(expected, probe.check(site, target, source))
        }
        val remote = video.copy(sample = StreamSample("http://127.0.0.1/admin"))
        assertEquals(LineCheck.Uncertain, probe.check(site, remote, source))
        assertEquals(6, server.requestCount)
    }

    @Test
    fun cacheSeparatesSitesAndRotatedLinksAndExpires() {
        var now = 0L
        val cache = ProbeCache { now }
        cache.put("first", video, LineCheck.Unavailable)
        assertEquals(LineCheck.Unavailable, cache.get("first", video))
        assertNull(cache.get("second", video))
        assertNull(cache.get("first", video.copy(sample = StreamSample("https://media.example/renewed"))))
        now += TimeUnit.SECONDS.toNanos(46)
        assertNull(cache.get("first", video))
        cache.put("first", video, LineCheck.Ready(120))
        now += TimeUnit.SECONDS.toNanos(121)
        assertNull(cache.get("first", video))
    }
}
