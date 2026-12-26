package com.ricebaby.video.search

import com.ricebaby.video.data.db.VideoSourceEntity
import com.ricebaby.video.net.DetailClient
import com.ricebaby.video.net.DetailOutcome
import com.ricebaby.video.net.readResponse
import com.ricebaby.video.player.proxyStreamUrl
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer

private const val PREFIX_BYTES = 4096L

internal interface LineProbe {
    fun cached(base: String, video: VideoItem): LineCheck?
    suspend fun check(base: String, video: VideoItem, source: VideoSourceEntity): LineCheck
}

internal class ProbeCache(private val now: () -> Long = System::nanoTime) {
    private data class Key(val base: String, val source: String, val id: String, val sample: StreamSample?)
    private data class Result(val check: LineCheck, val saved: Long, val ttl: Long)
    private val entries = LinkedHashMap<Key, Result>(128, 0.75f, true)
    private fun key(base: String, item: VideoItem) = Key(base, item.source, item.vodId, item.sample)

    @Synchronized
    fun get(base: String, item: VideoItem): LineCheck? {
        val value = entries[key(base, item)] ?: return null
        return value.check.takeIf { now() - value.saved < value.ttl }
    }

    @Synchronized
    fun retryUnavailable(base: String) {
        entries.entries.removeAll { it.key.base == base && it.value.check == LineCheck.Unavailable }
    }

    @Synchronized
    fun put(base: String, item: VideoItem, check: LineCheck) {
        val seconds = when (check) {
            is LineCheck.Ready -> 120L
            LineCheck.Unavailable -> 45L
            LineCheck.Uncertain -> 10L
        }
        entries[key(base, item)] = Result(check, now(), TimeUnit.SECONDS.toNanos(seconds))
        if (entries.size > 192) entries.remove(entries.keys.first())
    }
}

/** 走和播放器相同的代理。限量读取入口，绝不遍历或下载 HLS 分片。 */
@Singleton
class PlaybackProbe @Inject constructor(http: OkHttpClient, private val details: DetailClient) : LineProbe {
    private val client = http.newBuilder()
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .callTimeout(3500, TimeUnit.MILLISECONDS)
        .build()
    private val cache = ProbeCache()

    override fun cached(base: String, video: VideoItem) = cache.get(base, video)

    internal fun retryUnavailable(base: String) = cache.retryUnavailable(base)

    override suspend fun check(base: String, video: VideoItem, source: VideoSourceEntity): LineCheck {
        cached(base, video)?.let { return it }
        val result = withContext(Dispatchers.IO) {
            withTimeoutOrNull(4_500) {
                val sample = video.sample ?: when (val detail = details.fetch(base, video.vodId, source)) {
                    is DetailOutcome.Failed -> return@withTimeoutOrNull LineCheck.Uncertain
                    is DetailOutcome.Success -> detail.detail.episodes.asSequence().map { it.url }.streamSample()
                        ?: return@withTimeoutOrNull LineCheck.Unavailable
                }
                val first = inspect(base, sample.first)
                if (first != LineCheck.Unavailable || sample.second == null) return@withTimeoutOrNull first
                // 不能因为一集失效就隐藏整部剧。没有检查过的后续集数也不能判死。
                if (sample.more || inspect(base, sample.second) != LineCheck.Unavailable) LineCheck.Uncertain
                else LineCheck.Unavailable
            } ?: LineCheck.Uncertain
        }
        cache.put(base, video, result)
        return result
    }

    private suspend fun inspect(base: String, raw: String): LineCheck {
        val address = raw.toHttpUrlOrNull() ?: return LineCheck.Unavailable
        if (address.username.isNotEmpty() || address.password.isNotEmpty()) return LineCheck.Uncertain
        val host = address.host.trimEnd('.')
        val sameSite = base.toHttpUrlOrNull()?.host == host
        if (!sameSite && (host == "localhost" || host.endsWith(".local") ||
                host.contains(':') || host.firstOrNull()?.isDigit() == true && host.all { it.isDigit() || it == '.' })
        ) return LineCheck.Uncertain
        val request = Request.Builder().url(proxyStreamUrl(base, raw)).apply {
            if (!raw.contains(".m3u8", true) && !raw.contains(".mpd", true)) {
                header("Range", "bytes=0-${PREFIX_BYTES - 1}")
            }
        }.build()
        val start = System.nanoTime()
        return try {
            client.newCall(request).readResponse { response ->
                if (!response.isSuccessful) {
                    return@readResponse when (response.code) {
                        401, 403, 404, 410, 451 -> LineCheck.Unavailable
                        else -> LineCheck.Uncertain
                    }
                }
                val input = response.body?.source() ?: return@readResponse LineCheck.Unavailable
                val prefix = Buffer()
                while (prefix.size < PREFIX_BYTES && input.read(prefix, PREFIX_BYTES - prefix.size) != -1L) {
                    // 小清单会提前读完，普通视频只读文件头。
                }
                val millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start).coerceAtLeast(1)
                classifyPrefix(prefix.readByteArray(), millis)
            }
        } catch (_: IOException) {
            LineCheck.Uncertain
        } catch (_: SecurityException) {
            LineCheck.Uncertain
        }
    }
}

internal fun classifyPrefix(bytes: ByteArray, millis: Long): LineCheck {
    if (bytes.isEmpty()) return LineCheck.Unavailable
    val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trimStart()
    val ready = LineCheck.Ready(millis)
    return when {
        text.startsWith("#EXTM3U") -> when {
            (text.contains("#EXT-X-STREAM-INF") || text.contains("#EXTINF:")) &&
                text.lineSequence().any { it.isNotBlank() && !it.trimStart().startsWith('#') } -> ready
            bytes.size < PREFIX_BYTES -> LineCheck.Unavailable
            else -> LineCheck.Uncertain
        }
        text.startsWith("<MPD") || (text.startsWith("<?xml") && text.contains("<MPD")) -> ready
        text.startsWith("<!doctype html", true) || text.startsWith("<html", true) ||
            text.startsWith('{') || text.startsWith('[') -> LineCheck.Unavailable
        bytes.size >= 12 && (text.startsWith("ftyp", 4) || text.startsWith("moov", 4) ||
            text.startsWith("mdat", 4) || text.startsWith("FLV") || text.startsWith("RIFF")) -> ready
        bytes.size >= 4 && bytes[0] == 0x1a.toByte() && bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xdf.toByte() && bytes[3] == 0xa3.toByte() -> ready
        bytes.size > 376 && bytes[0] == 0x47.toByte() && bytes[188] == bytes[0] && bytes[376] == bytes[0] -> ready
        else -> LineCheck.Uncertain
    }
}
