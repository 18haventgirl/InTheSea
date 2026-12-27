package com.ricebaby.video.data.douban

/** 同一份观看历史在电影和剧集下使用不同的站点标签；不足 2 部不推荐。 */
object RecommendTagMapper {
    fun bestTag(typeCounts: Map<String, Int>, isTv: Boolean = false): String? {
        if (typeCounts.values.sum() < 2) return null
        val top = typeCounts.maxByOrNull { it.value }?.key.orEmpty()
        return when {
            isTv && "综艺" in top -> "综艺"
            isTv && "纪录" in top -> "纪录片"
            "动漫" in top || "动画" in top || "日漫" in top -> if (isTv) "日本动画" else "日本"
            "日剧" in top || "日本" in top -> if (isTv) "日剧" else "日本"
            "韩剧" in top || "韩国" in top -> if (isTv) "韩剧" else "韩国"
            "美剧" in top || "英剧" in top || "欧美" in top -> if (isTv) "美剧" else "欧美"
            "国产" in top || "大陆" in top || "华语" in top || "综艺" in top || "港剧" in top ||
                "内地" in top -> if (isTv) "国产剧" else "华语"
            else -> "热门"
        }
    }
}
