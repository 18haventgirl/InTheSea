package com.ricebaby.video.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricebaby.video.data.db.FavoriteDao
import com.ricebaby.video.data.db.FavoriteEntity
import com.ricebaby.video.data.db.SearchHistoryDao
import com.ricebaby.video.data.db.SearchHistoryEntity
import com.ricebaby.video.data.db.SourceDao
import com.ricebaby.video.data.db.VideoSourceEntity
import com.ricebaby.video.data.settings.SettingsRepository
import com.ricebaby.video.data.sources.BootstrapState
import com.ricebaby.video.data.sources.SourceBootstrap
import com.ricebaby.video.search.PlaybackProbe
import com.ricebaby.video.search.ScoredVideo
import com.ricebaby.video.search.SearchSession
import com.ricebaby.video.search.SearchResults
import com.ricebaby.video.search.SearchEvent
import com.ricebaby.video.search.SearchRetryPolicy
import com.ricebaby.video.search.SearchStreamClient
import com.ricebaby.video.search.VideoItem
import com.ricebaby.video.ui.detail.DetailPayload
import com.ricebaby.video.ui.detail.DetailRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SearchPhase { Idle, Preparing, Streaming, Done, Failed }

data class SearchUiState(
    val query: String = "",
    val phase: SearchPhase = SearchPhase.Idle,
    val results: List<ScoredVideo> = emptyList(),
    val typeCounts: List<Pair<String, Int>> = emptyList(),
    val selectedTypes: Set<String> = emptySet(),
    val history: List<String> = emptyList(),
    val historyReady: Boolean = true,
    val favoriteKeys: Set<String> = emptySet(),
    val progress: Pair<Int, Int>? = null,
    val message: String? = null,
    val checking: Set<String> = emptySet(),
    val hidden: Int = 0,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: androidx.lifecycle.SavedStateHandle,
    private val settingsRepository: SettingsRepository,
    private val sourceDao: SourceDao,
    private val sourceBootstrap: SourceBootstrap,
    private val favoriteDao: FavoriteDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val streamClient: SearchStreamClient,
    private val probe: PlaybackProbe,
    private val detailRegistry: DetailRegistry,
) : ViewModel() {

    private data class Transient(
        val query: String = "",
        val phase: SearchPhase = SearchPhase.Idle,
        val matches: SearchResults = SearchResults(),
        val selectedTypes: Set<String> = emptySet(),
        val progress: Pair<Int, Int>? = null,
        val message: String? = null,
        val checking: Set<String> = emptySet(),
    )

    private val transient = MutableStateFlow(Transient())
    private var searchJob: Job? = null
    private var session: SearchSession? = null
    private var opened: Pair<VideoItem, MutableStateFlow<List<VideoItem>>>? = null
    val isEditing: Boolean get() = transient.value.phase == SearchPhase.Idle

    init {
        val prefill = savedStateHandle.get<String>("q")
        if (!prefill.isNullOrBlank()) {
            onQueryChange(prefill)
            submit(prefill)
        }
    }

    private data class LocalData(val history: List<String>, val favoriteKeys: Set<String>)

    // 只缓存本地历史和收藏。离开搜索页后仍可停止 Room 订阅，无需保留旧关键词对应的整页结果。
    private val localData: StateFlow<LocalData?> = combine(
        searchHistoryDao.observeRecent().map { entries -> entries.map { it.query } },
        favoriteDao.observeKeys().map { it.toSet() },
    ) { history, keys -> LocalData(history, keys) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000), null)

    private fun Transient.present(local: LocalData?) = SearchUiState(
        query = query,
        phase = phase,
        results = matches.filter(selectedTypes),
        typeCounts = matches.typeCounts,
        selectedTypes = selectedTypes,
        history = local?.history.orEmpty(),
        historyReady = local != null,
        favoriteKeys = local?.favoriteKeys.orEmpty(),
        progress = progress,
        message = message,
        checking = checking,
        hidden = matches.hidden,
    )

    val uiState = combine(transient, localData) { search, local -> search.present(local) }

    // 首帧直接使用本次检索的快照，包括详情页后台完成的测速和最新筛选条件。
    fun currentUiState() = transient.value.present(localData.value)

    fun onQueryChange(value: String) {
        if (value == transient.value.query) return
        stopWork()
        transient.value = Transient(query = value)
    }

    fun submit(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        val retryUnavailable = transient.value.let {
            it.query == query && it.matches.hidden > 0 && it.matches.videos.isEmpty()
        }
        stopWork()
        searchJob = viewModelScope.launch {
            transient.value = Transient(query = query, phase = SearchPhase.Preparing)
            searchHistoryDao.upsert(SearchHistoryEntity(query, System.currentTimeMillis()))
            val instance = settingsRepository.state.first().activeInstance
            if (instance == null) {
                transient.value = transient.value.copy(phase = SearchPhase.Failed, message = "站点还没准备好，请稍后重试")
                return@launch
            }
            val sources = prepareSources()
            if (sources.isEmpty()) return@launch
            if (retryUnavailable) probe.retryUnavailable(instance.baseUrl)
            val index = SearchSession(query, instance.baseUrl, sources, viewModelScope, probe) { matches, checking ->
                val ui = transient.value
                val selected = ui.selectedTypes.filterTo(mutableSetOf()) { type ->
                    matches.typeCounts.any { it.first == type }
                }
                transient.value = ui.copy(matches = matches, selectedTypes = selected, checking = checking)
                opened?.let { (item, lines) -> lines.value = matches.candidatesFor(item) }
            }
            session = index
            var attempts = 0
            do {
                var retry = false
                streamClient.events(instance.baseUrl, query, sources).collect { event ->
                    val current = transient.value
                    when (event) {
                        is SearchEvent.Start -> transient.value = current.copy(
                            phase = SearchPhase.Streaming,
                            progress = 0 to event.totalSources,
                        )
                        is SearchEvent.Videos -> {
                            transient.value = current.copy(phase = SearchPhase.Streaming)
                            index.append(event.videos)
                        }
                        is SearchEvent.Progress -> transient.value = current.copy(
                            phase = SearchPhase.Streaming,
                            progress = event.completed to event.total,
                        )
                        is SearchEvent.Complete -> transient.value = current.copy(
                            phase = SearchPhase.Done,
                            progress = null,
                            message = if (current.matches.videos.isEmpty()) "没有找到相关影片" else null,
                        )
                        is SearchEvent.Error -> {
                            val hasResults = current.matches.videos.isNotEmpty() || current.matches.hidden > 0
                            retry = SearchRetryPolicy.shouldRetry(hasResults, attempts)
                            if (retry) {
                                attempts++
                                transient.value = current.copy(phase = SearchPhase.Preparing, progress = null)
                            } else {
                                transient.value = current.copy(
                                    phase = if (hasResults) SearchPhase.Done else SearchPhase.Failed,
                                    progress = null,
                                    message = if (hasResults) "搜索连接中断，已保留现有结果" else event.message,
                                )
                            }
                        }
                    }
                }
            } while (retry)
        }
    }

    /**
     * 资源为空时当场同步一次，成功就继续搜。
     * 返回空列表表示已经把失败文案写进状态了。
     */
    private suspend fun prepareSources(): List<VideoSourceEntity> {
        val existing = sourceDao.enabledOnce()
        if (existing.isNotEmpty()) return existing
        val boot = sourceBootstrap.ensureReady()
        if (boot.state == BootstrapState.Ready) {
            val sources = sourceDao.enabledOnce()
            if (sources.isNotEmpty()) return sources
        }
        transient.value = transient.value.copy(
            phase = SearchPhase.Failed,
            message = when (boot.state) {
                BootstrapState.NoSubscription -> "这个站点没有配置资源订阅"
                BootstrapState.Unreachable -> boot.detail ?: "站点连不上，请检查网络后重试"
                else -> "资源还没准备好，请检查网络后重试"
            },
        )
        return emptyList()
    }

    fun visibleResults(keys: Set<String>, browsing: Boolean) {
        session?.visible(keys, browsing)
    }

    private fun stopWork() {
        session?.close()
        session = null
        opened = null
        searchJob?.cancel()
        searchJob = null
    }

    fun cancel() {
        if (session == null && searchJob?.isActive != true) return
        stopWork()
        val current = transient.value
        transient.value = current.copy(
            phase = if (current.matches.videos.isEmpty()) SearchPhase.Idle else SearchPhase.Done,
            progress = null,
            checking = emptySet(),
        )
    }

    fun toggleTypeFilter(type: String) {
        val current = transient.value.selectedTypes
        transient.value = transient.value.copy(
            selectedTypes = if (type in current) current - type else current + type,
        )
    }

    fun clearFilters() {
        transient.value = transient.value.copy(selectedTypes = emptySet())
    }

    fun toggleFavorite(video: VideoItem) {
        viewModelScope.launch {
            val key = "${video.source}:${video.vodId}"
            if (key in localData.value?.favoriteKeys.orEmpty()) {
                favoriteDao.remove(video.source, video.vodId)
            } else {
                favoriteDao.upsert(
                    FavoriteEntity(
                        source = video.source,
                        vodId = video.vodId,
                        name = video.name,
                        pic = video.pic,
                        typeName = video.typeName,
                        remarks = video.remarks,
                        year = video.year,
                        sourceName = video.sourceDisplayName ?: video.source,
                        addedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun removeHistory(query: String) = viewModelScope.launch { searchHistoryDao.remove(query) }

    fun clearHistory() = viewModelScope.launch { searchHistoryDao.clear() }

    /** 把同名结果打包交给详情页，返回导航用的 key */
    fun handOffToDetail(scored: ScoredVideo): String? {
        val candidates = transient.value.matches.candidatesFor(scored.item)
        val target = candidates.firstOrNull() ?: return null
        val key = "${target.source}:${target.vodId}"
        val lines = MutableStateFlow(candidates)
        opened = target to lines
        detailRegistry.put(key, DetailPayload(target, candidates, lines))
        return key
    }
}
