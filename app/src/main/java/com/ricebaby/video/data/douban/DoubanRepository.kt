package com.ricebaby.video.data.douban

import com.ricebaby.video.net.readResponse
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

const val FEED_PAGE_SIZE = 20

data class DoubanItem(
    val id: String,
    val title: String,
    val cover: String,
    val rate: String,
    val playable: Boolean,
)

@Serializable
private data class TagsResponse(val tags: List<String> = emptyList())

@Serializable
private data class DoubanSubjectDto(
    val id: String = "",
    val title: String = "",
    val cover: String = "",
    val rate: String = "",
    val playable: Boolean = false,
    @SerialName("episodes_info") val episodesInfo: String? = null,
)

@Serializable
private data class RecommendResponse(val subjects: List<DoubanSubjectDto> = emptyList())

class DoubanRepository @Inject constructor(
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** 返回 null 表示请求失败（非 2xx 或异常），空列表才是「这个标签确实没有内容」 */
    suspend fun tags(baseUrl: String, type: String): List<String>? =
        get("$baseUrl/api/douban/tags?type=$type") { json.decodeFromString<TagsResponse>(it).tags }

    /** 仅推荐位的首屏允许换标签。返回实际请求的标签，供后续翻页复用。 */
    internal suspend fun recommendedFirstPage(
        baseUrl: String,
        type: String,
        preferred: String?,
        serverTags: List<String>,
    ): Pair<String, List<DoubanItem>?> {
        val fallback = if (serverTags.isEmpty() || "热门" in serverTags) "热门" else serverTags.first()
        val tag = preferred?.takeIf { serverTags.isEmpty() || it in serverTags } ?: fallback
        val items = recommend(baseUrl, tag, type, 0)
        // 网络失败交给原有的重试和保留旧内容逻辑。只对确实没有可展示条目的成功响应兜底。
        if (tag != fallback && items != null && items.none { it.id.isNotBlank() }) {
            return fallback to recommend(baseUrl, fallback, type, 0)
        }
        return tag to items
    }

    suspend fun recommend(baseUrl: String, tag: String, type: String, pageStart: Int): List<DoubanItem>? =
        get(
            "$baseUrl/api/douban/recommend?tag=${java.net.URLEncoder.encode(tag, "UTF-8")}&type=$type&page_limit=$FEED_PAGE_SIZE&page_start=$pageStart",
        ) { raw ->
            json.decodeFromString<RecommendResponse>(raw).subjects.map {
                DoubanItem(
                    id = it.id,
                    title = it.title,
                    cover = if (it.cover.startsWith("/")) baseUrl + it.cover else it.cover,
                    rate = it.rate,
                    playable = it.playable,
                )
            }
        }

    private suspend fun <T> get(url: String, parse: (String) -> T): T? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        // 国内到 Pages 函数的路由会间歇性挂死或截断，单次请求等于把抖动直接甩给用户
        repeat(2) { attempt ->
            val result = try {
                http.newCall(request).readResponse { response ->
                    if (!response.isSuccessful) return@readResponse null
                    parse(response.body?.string().orEmpty())
                }
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            if (result != null) return@withContext result
            if (attempt == 0) delay(RETRY_DELAY_MS)
        }
        null
    }

    private companion object {
        const val RETRY_DELAY_MS = 800L
    }
}
