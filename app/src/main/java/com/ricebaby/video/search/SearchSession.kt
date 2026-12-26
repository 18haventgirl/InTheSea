package com.ricebaby.video.search

import com.ricebaby.video.data.db.VideoSourceEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 一次搜索持有一个索引。主线程只安排任务和发布快照，计算与探测都在后台。
 * SSE 不等待网络测速。把 OkHttp 的同站并发留给搜索、详情和播放器。
 */
internal class SearchSession(
    query: String,
    private val base: String,
    enabled: List<VideoSourceEntity>,
    private val scope: CoroutineScope,
    private val probe: LineProbe,
    private val publish: (SearchResults, Set<String>) -> Unit,
) {
    private val sources = enabled.associateBy { it.id }
    private val index = SearchIndex(query) { probe.cached(base, it) }
    private val mutation = Mutex()
    private val active = mutableMapOf<String, Job>()
    private var visible = emptySet<String>()
    private var remaining = 18
    private var results = SearchResults()
    private var closed = false

    suspend fun append(items: List<VideoItem>) {
        update { append(items.filter { it.source in sources }) }
    }

    fun visible(keys: Set<String>, browsing: Boolean = false) {
        if (closed || visible == keys) return
        // 自动换位不能触发无止境的检测。只有用户翻屏或筛选才为新可见项补充额度。
        if (browsing) remaining = (remaining + (keys - visible).size).coerceAtMost(18)
        visible = keys
        schedule()
    }

    fun close() {
        closed = true
        active.values.toList().forEach { it.cancel() }
        active.clear()
    }

    // 搜索批次与测速回调可能同时到达。索引变更和快照发布必须按同一顺序完成。
    private suspend fun update(done: String? = null, action: SearchIndex.() -> SearchResults?) = mutation.withLock {
        val next = withContext(Dispatchers.Default) { index.action() }
        if (closed) return@withLock
        if (done != null) active.remove(done)
        if (next != null) results = next
        schedule()
    }

    private fun schedule() {
        if (closed) return
        val viewport = results.videos.asSequence().filter { it.key in visible }
        val leading = results.videos.asSequence().take(9).filterNot { it.key in visible }
        val candidates = (viewport + leading).filter { it.check == null && it.key !in active }
        val jobs = mutableListOf<Job>()
        for (item in candidates.take(minOf(remaining, 3 - active.size))) {
            val source = sources[item.item.source] ?: continue
            remaining--
            val job = scope.launch(start = CoroutineStart.LAZY) {
                val check = probe.check(base, item.item, source)
                update(item.key) { update(item, check) }
            }
            active[item.key] = job
            jobs += job
        }
        publish(results, active.keys.toSet())
        jobs.forEach { it.start() }
    }
}
