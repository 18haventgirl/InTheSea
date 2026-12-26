package com.ricebaby.video.data.feed

import com.ricebaby.video.data.douban.DoubanItem
import com.ricebaby.video.data.douban.FEED_PAGE_SIZE

data class ReplaceDecision(
    val items: List<DoubanItem>,
    val keptOld: Boolean,
    val failed: Boolean,
    val hasMore: Boolean = false,
)

data class FeedPage(
    val items: List<DoubanItem> = emptyList(),
    val start: Int = 0,
    val hasMore: Boolean = false,
    val requestTag: String? = null,
) {
    fun replace(decision: ReplaceDecision, tag: String? = null): FeedPage =
        if (decision.keptOld) this else FeedPage(decision.items, hasMore = decision.hasMore, requestTag = tag)

    /** 失败停在原页供重试。短页或整页重复时结束分页，不再反复请求同一批内容。 */
    fun append(fetched: List<DoubanItem>?): FeedPage {
        if (fetched == null) return this
        val ids = items.mapTo(hashSetOf()) { it.id }
        val added = fetched.filter { it.id.isNotBlank() && ids.add(it.id) }
        if (added.isEmpty()) return copy(hasMore = false)
        return copy(items = items + added, start = start + FEED_PAGE_SIZE, hasMore = fetched.size >= FEED_PAGE_SIZE)
    }
}

/** 第一页替换时的残缺判定：站点代理会在约 15KB 处截断 JSON，一次坏响应不该清空整屏 */
object FeedMergePolicy {
    fun decideReplace(old: List<DoubanItem>, fetched: List<DoubanItem>?): ReplaceDecision {
        if (fetched == null) return ReplaceDecision(old, keptOld = old.isNotEmpty(), failed = true)
        val unique = fetched.filter { it.id.isNotBlank() }.distinctBy { it.id }
        // 下拉刷新只请求第一页，不能把它与已翻过的多页总数比较。
        return if (unique.size * 3 < minOf(old.size, FEED_PAGE_SIZE)) {
            ReplaceDecision(old, keptOld = true, failed = false)
        } else {
            // 服务端按原始条数翻页。去重后少一两条，并不表示没有下一页。
            ReplaceDecision(
                unique, keptOld = false, failed = false,
                hasMore = fetched.size >= FEED_PAGE_SIZE && unique.isNotEmpty(),
            )
        }
    }
}
