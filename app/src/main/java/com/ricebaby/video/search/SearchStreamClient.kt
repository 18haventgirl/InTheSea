package com.ricebaby.video.search

import com.ricebaby.video.data.db.VideoSourceEntity
import com.ricebaby.video.net.readResponse
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

sealed interface SearchEvent {
    data class Start(val totalSources: Int) : SearchEvent
    data class Videos(val source: String, val videos: List<VideoItem>) : SearchEvent
    data class Progress(val completed: Int, val total: Int, val found: Int) : SearchEvent
    data class Complete(val found: Int, val total: Int) : SearchEvent
    data class Error(val message: String) : SearchEvent
}

@Serializable
private data class SearchSourcePayload(
    val id: String,
    val name: String,
    val baseUrl: String,
    val searchPath: String = "",
    val detailPath: String = "",
    val enabled: Boolean = true,
    val priority: Int = 1,
    val group: String = "normal",
)

@Serializable
private data class SearchRequestPayload(val query: String, val sources: List<SearchSourcePayload>)

@Serializable
private data class SearchEventDto(
    val type: String = "",
    val totalSources: Int = 0,
    val source: String = "",
    val videos: List<JsonElement> = emptyList(),
    val completedSources: Int = 0,
    val totalVideosFound: Int = 0,
    val message: String = "",
)

@Singleton
class SearchStreamClient @Inject constructor(
    private val http: OkHttpClient,
) {
    // encodeDefaults：searchPath/detailPath 等空默认值字段也必须发给服务端
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun events(
        baseUrl: String,
        query: String,
        sources: List<VideoSourceEntity>,
    ): Flow<SearchEvent> = channelFlow {
        val payload = SearchRequestPayload(
            query = query,
            sources = sources.map {
                SearchSourcePayload(
                    id = it.id,
                    name = it.name,
                    baseUrl = it.baseUrl,
                    group = it.group,
                    enabled = it.enabled,
                    priority = it.priority,
                )
            },
        )
        val request = Request.Builder()
            .url("$baseUrl/api/search-parallel")
            .header("Accept", "text/event-stream")
            .post(json.encodeToString(SearchRequestPayload.serializer(), payload).toRequestBody(jsonMedia))
            .build()
        // 只有服务端的 complete/error 才是正常终点。代理也可能在半途干净地关闭连接。
        val terminal = try {
            http.newCall(request).readResponse { response ->
                if (!response.isSuccessful) {
                    return@readResponse SearchEvent.Error("服务返回 HTTP ${response.code}")
                }
                val source = response.body?.source()
                while (source != null) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val dto = try {
                        json.decodeFromString<SearchEventDto>(line.substring(5).trimStart())
                    } catch (_: IllegalArgumentException) {
                        continue // 跳过坏行，保留后续有效事件
                    }
                    val event = mapEvent(dto) ?: continue
                    if (event is SearchEvent.Complete || event is SearchEvent.Error) return@readResponse event
                    if (trySendBlocking(event).isFailure) break
                }
                SearchEvent.Error("搜索连接中断")
            }
        } catch (_: IOException) {
            SearchEvent.Error("搜索连接中断")
        }
        send(terminal)
    }.flowOn(Dispatchers.Default)

    private fun mapEvent(dto: SearchEventDto): SearchEvent? = when (dto.type) {
        "start" -> SearchEvent.Start(dto.totalSources)
        "videos" -> SearchEvent.Videos(
            source = dto.source,
            videos = dto.videos.mapNotNull { element ->
                val record = element as? JsonObject ?: return@mapNotNull null
                val item = try {
                    json.decodeFromJsonElement<VideoItem>(record)
                } catch (_: IllegalArgumentException) {
                    return@mapNotNull null
                }
                item.copy(source = item.source.ifBlank { dto.source }, sample = record.streamSample())
            },
        )
        "progress" -> SearchEvent.Progress(dto.completedSources, dto.totalSources, dto.totalVideosFound)
        "complete" -> SearchEvent.Complete(dto.totalVideosFound, dto.totalSources)
        "error" -> SearchEvent.Error(dto.message.ifBlank { "搜索出错" })
        else -> null
    }
}
