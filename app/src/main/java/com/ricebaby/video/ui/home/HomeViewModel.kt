package com.ricebaby.video.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricebaby.video.data.db.HistoryDao
import com.ricebaby.video.data.db.SourceDao
import com.ricebaby.video.data.douban.DoubanItem
import com.ricebaby.video.data.douban.DoubanRepository
import com.ricebaby.video.data.douban.FEED_PAGE_SIZE
import com.ricebaby.video.data.douban.RecommendTagMapper
import com.ricebaby.video.data.feed.FeedMergePolicy
import com.ricebaby.video.data.feed.FeedPage
import com.ricebaby.video.data.feed.FeedTagRules
import com.ricebaby.video.data.feed.FeedTagStore
import com.ricebaby.video.data.feed.RefreshNotice
import com.ricebaby.video.data.settings.SettingsRepository
import com.ricebaby.video.data.sources.BootstrapState
import com.ricebaby.video.data.sources.SourceBootstrap
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val RECOMMEND_LABEL = "为你推荐"

data class HomeUiState(
    val items: List<DoubanItem> = emptyList(),
    val tags: List<String> = emptyList(),
    val serverTags: List<String> = emptyList(),
    val hiddenTags: List<String> = emptyList(),
    val customTags: List<String> = emptyList(),
    val activeTag: String = "",
    val isTv: Boolean = false,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val canLoadMore: Boolean = false,
    val notice: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val douban: DoubanRepository,
    private val settingsRepository: SettingsRepository,
    private val historyDao: HistoryDao,
    private val tagStore: FeedTagStore,
    private val sourceBootstrap: SourceBootstrap,
    private val sourceDao: SourceDao,
) : ViewModel() {

    private data class Internal(
        val page: FeedPage = FeedPage(),
        val serverTags: List<String> = emptyList(),
        val activeTag: String = "",
        val isTv: Boolean = false,
        val refreshing: Boolean = false,
        val loading: Boolean = false,
        val error: String? = null,
        val notice: String? = null,
    )

    private val internal = MutableStateFlow(Internal())
    private var baseUrl: String? = null

    // 连点标签/类型时只认最后一次请求的结果，否则慢响应会盖掉新数据、翻页也会串到别的标签上
    private var fetchJob: Job? = null
    private val tagsCache = mutableMapOf<String, List<String>>()

    private val recommendation = historyDao.observeTypes()
        .map { types -> RecommendTagMapper.bestTag(types.groupingBy { it }.eachCount()) }
        .distinctUntilChanged()

    val uiState: StateFlow<HomeUiState> = combine(
        recommendation,
        internal,
        tagStore.hiddenTags,
        tagStore.customTags,
    ) { recommend, t, hidden, custom ->
        val type = if (t.isTv) "tv" else "movie"
        val hiddenForType = hidden[type].orEmpty()
        val visible = mergeTags(
            serverTags = t.serverTags,
            recommend = recommend,
            hidden = hiddenForType,
            custom = custom[type].orEmpty(),
        )
        HomeUiState(
            items = t.page.items,
            tags = visible,
            serverTags = t.serverTags,
            hiddenTags = hiddenForType,
            customTags = custom[type].orEmpty(),
            activeTag = t.activeTag,
            isTv = t.isTv,
            loading = t.loading,
            error = t.error,
            refreshing = t.refreshing,
            canLoadMore = t.page.hasMore && !t.loading && t.error == null,
            notice = t.notice,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        // 站点可能在解锁后才写入：只读一次 activeInstance 会让
        // 新用户配置完回到首页仍停在空态，所以跟随站点选择变化自动重试。
        viewModelScope.launch {
            settingsRepository.state
                .map { it.activeInstance?.baseUrl }
                .distinctUntilChanged()
                .collect { base ->
                    if (base != baseUrl) {
                        baseUrl = base
                        tagsCache.clear()
                    }
                    bootstrap(base)
                }
        }
    }

    // 将准备标签、同步清单和加载内容放在同一个 Job 中，快速切换时一起取消。
    private fun launchLoad(state: Internal, block: suspend () -> Unit) {
        fetchJob?.cancel()
        internal.value = state.copy(loading = true, error = null, notice = null)
        fetchJob = viewModelScope.launch { block() }
    }

    private fun bootstrap(base: String?, tv: Boolean = internal.value.isTv, preferred: String? = null) {
        val type = if (tv) "tv" else "movie"
        val scope = "$base|$type"
        launchLoad(Internal(isTv = tv, serverTags = tagsCache[scope].orEmpty())) {
            if (base == null) {
                internal.value = internal.value.copy(loading = false, error = "站点还没准备好，请稍后重试")
                return@launchLoad
            }
            val cached = tagsCache[scope] ?: tagStore.serverTags(scope).first()
            if (cached.isNotEmpty()) internal.value = internal.value.copy(serverTags = cached)
            val serverTags = loadTags(base, type) ?: cached
            internal.value = internal.value.copy(serverTags = serverTags)
            val visible = currentVisibleTags()
            if (visible.isEmpty()) {
                internal.value = internal.value.copy(loading = false, error = tagError(serverTags))
                return@launchLoad
            }
            internal.value = internal.value.copy(activeTag = preferred?.takeIf { it in visible } ?: visible.first())
            fetch(base, replace = true)
        }
    }

    fun setTag(tag: String) {
        val base = baseUrl ?: return
        val snapshot = internal.value
        if (tag == snapshot.activeTag) return
        launchLoad(snapshot.copy(activeTag = tag, page = FeedPage(), refreshing = false)) {
            fetch(base, replace = true)
        }
    }

    fun setType(tv: Boolean) {
        val current = internal.value
        if (tv != current.isTv) bootstrap(baseUrl, tv, current.activeTag)
    }

    /** 刷新时保留旧内容与分页位置，只有成功得到新第一页才重置。 */
    fun refresh() {
        val base = baseUrl ?: return
        val snapshot = internal.value
        if (snapshot.refreshing) return
        val type = if (snapshot.isTv) "tv" else "movie"
        tagsCache.remove("$base|$type")
        launchLoad(snapshot.copy(refreshing = true)) {
            val boot = sourceBootstrap.ensureReady(force = true)
            val reason = boot.detail ?: if (boot.state == BootstrapState.Ready) null else "资源清单更新失败"
            val sourceCount = sourceDao.enabledCount()
            val serverTags = loadTags(base, type)
            if (serverTags == null) {
                internal.value = internal.value.copy(
                    loading = false,
                    refreshing = false,
                    error = if (snapshot.page.items.isEmpty()) tagError(emptyList()) else null,
                    notice = RefreshNotice.compose(
                        reason ?: "站点标签加载失败",
                        sourceCount,
                        FeedMergePolicy.decideReplace(snapshot.page.items, null),
                        0,
                    ),
                )
                return@launchLoad
            }
            internal.value = internal.value.copy(serverTags = serverTags)
            val visible = currentVisibleTags()
            val active = snapshot.activeTag.takeIf { it in visible } ?: visible.firstOrNull().orEmpty()
            if (active.isEmpty()) {
                clearSelection()
                return@launchLoad
            }
            if (active != snapshot.activeTag) {
                internal.value = internal.value.copy(activeTag = active, page = FeedPage())
            }
            fetch(base, replace = true, refresh = RefreshContext(sourceCount, reason))
        }
    }

    fun consumeNotice() {
        internal.value = internal.value.copy(notice = null)
    }

    private data class RefreshContext(val sourceCount: Int, val reason: String?)

    fun retry() {
        val base = baseUrl ?: return
        val snapshot = internal.value
        if (snapshot.loading) return
        if (snapshot.activeTag.isEmpty()) {
            bootstrap(base)
        } else {
            launchLoad(snapshot) { fetch(base, replace = snapshot.page.items.isEmpty()) }
        }
    }

    fun loadMore() {
        val base = baseUrl ?: return
        val t = internal.value
        if (t.loading || t.error != null || t.activeTag.isEmpty() || !t.page.hasMore) return
        launchLoad(t) { fetch(base, replace = false) }
    }

    /** 标签管理：隐藏站点标签、增删自定义标签，改完把当前标签校正回可见集合 */
    fun setTagHidden(tag: String, hidden: Boolean) {
        val type = if (internal.value.isTv) "tv" else "movie"
        viewModelScope.launch {
            tagStore.setHidden(type, tag, hidden)
            alignActiveTag()
        }
    }

    fun addCustomTag(tag: String) {
        val type = if (internal.value.isTv) "tv" else "movie"
        viewModelScope.launch {
            if (tagStore.addCustom(type, tag)) alignActiveTag()
        }
    }

    fun removeCustomTag(tag: String) {
        val type = if (internal.value.isTv) "tv" else "movie"
        viewModelScope.launch {
            tagStore.removeCustom(type, tag)
            alignActiveTag()
        }
    }

    fun resetTags() {
        val type = if (internal.value.isTv) "tv" else "movie"
        viewModelScope.launch {
            tagStore.reset(type)
            alignActiveTag()
        }
    }

    private suspend fun alignActiveTag() {
        val visible = currentVisibleTags()
        if (visible.isEmpty()) clearSelection()
        else if (internal.value.activeTag !in visible) setTag(visible.first())
    }

    private fun clearSelection() {
        fetchJob?.cancel()
        internal.value = internal.value.copy(
            activeTag = "", page = FeedPage(), loading = false, refreshing = false,
            error = "暂无可见标签，请在管理中添加或恢复标签",
        )
    }

    private suspend fun currentVisibleTags(): List<String> {
        val type = if (internal.value.isTv) "tv" else "movie"
        val (hidden, custom) = combine(tagStore.hiddenTags, tagStore.customTags) { h, c -> h to c }.first()
        return mergeTags(
            serverTags = internal.value.serverTags,
            recommend = recommendation.first(),
            hidden = hidden[type].orEmpty(),
            custom = custom[type].orEmpty(),
        )
    }

    private fun mergeTags(
        serverTags: List<String>,
        recommend: String?,
        hidden: List<String>,
        custom: List<String>,
    ): List<String> = FeedTagRules.merge(serverTags, recommend, hidden, custom, RECOMMEND_LABEL)

    private fun tagError(serverTags: List<String>): String =
        if (serverTags.isEmpty()) "站点标签加载失败，点击重试" else "暂无可见标签，请在管理中添加或恢复标签"

    private suspend fun loadTags(base: String, type: String): List<String>? {
        val scope = "$base|$type"
        tagsCache[scope]?.let { return it }
        val fetched = douban.tags(base, type)
        // 失败与空结果都不落缓存，下次进来仍会重试
        if (!fetched.isNullOrEmpty()) {
            tagsCache[scope] = fetched
            tagStore.saveServerTags(scope, fetched)
        }
        return fetched?.takeIf { it.isNotEmpty() }
    }

    private suspend fun fetch(base: String, replace: Boolean, refresh: RefreshContext? = null) {
        val snapshot = internal.value
        val tag = snapshot.activeTag
        // 观看历史更新后「为你推荐」可能变成另一个标签。翻页沿用首屏的实际标签，刷新再重新计算。
        val target = when {
            !replace && snapshot.page.requestTag != null -> snapshot.page.requestTag
            tag == RECOMMEND_LABEL -> recommendation.first() ?: "热门"
            else -> tag
        }
        val type = if (snapshot.isTv) "tv" else "movie"
        val pageStart = if (replace) 0 else snapshot.page.start + FEED_PAGE_SIZE
        val fetched = douban.recommend(base, target, type, pageStart)
        if (!replace) {
            internal.value = internal.value.copy(
                page = snapshot.page.append(fetched),
                loading = false,
                error = if (fetched == null) "下一页加载失败" else null,
            )
            return
        }
        val old = snapshot.page.items
        val decision = FeedMergePolicy.decideReplace(old, fetched)
        val notice = when {
            refresh != null -> {
                val ids = old.mapTo(hashSetOf()) { it.id }
                val added = if (decision.keptOld) 0 else decision.items.count { it.id !in ids }
                RefreshNotice.compose(refresh.reason, refresh.sourceCount, decision, added)
            }
            decision.keptOld -> "网络返回不完整，已保留上次内容"
            else -> null
        }
        internal.value = internal.value.copy(
            page = snapshot.page.replace(decision, target),
            loading = false,
            refreshing = false,
            error = when {
                decision.items.isNotEmpty() -> null
                decision.failed -> "加载失败，点击重试"
                else -> "这个标签下暂时没有内容"
            },
            notice = notice,
        )
    }
}
