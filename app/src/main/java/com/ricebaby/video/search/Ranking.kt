package com.ricebaby.video.search

/**
 * 同一相关性档内优先播放入口实测值，其次是尚未测速的搜索响应值，超时或不确定的排后。
 * 跨档保留精确片名优先，避免同系列其他作品抢占首位。
 */
data class RankKey(val tier: Int, val latency: Long, val score: Int, val health: Int = 1) : Comparable<RankKey> {
    override fun compareTo(other: RankKey): Int {
        if (tier != other.tier) return tier.compareTo(other.tier)
        if (health != other.health) return health.compareTo(other.health)
        if (latency != other.latency) return latency.compareTo(other.latency)
        return other.score.compareTo(score)
    }
}

object Ranking {
    /** 与 relevanceScore 的分值台阶对齐：精确 / 前缀 / 包含 / 其余 */
    fun tier(score: Int): Int = when {
        score >= 1000 -> 0
        score >= 500 -> 1
        score >= 200 -> 2
        else -> 3
    }

    fun key(score: Int, latency: Long?, check: LineCheck? = null): RankKey {
        val search = latency?.takeIf { it >= 0 } ?: Long.MAX_VALUE
        return when (check) {
            is LineCheck.Ready -> RankKey(tier(score), check.millis, score, 0)
            null -> RankKey(tier(score), search, score)
            else -> RankKey(tier(score), search, score, 2)
        }
    }
}
