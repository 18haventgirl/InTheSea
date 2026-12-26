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
import com.ricebaby.video.search.ScoredVideo
import com.ricebaby.video.search.SearchIndex
import com.ricebaby.video.search.SearchResults
import com.ricebaby.video.search.SearchEvent
import com.ricebaby.video.search.SearchRetryPolicy
import com.ricebaby.video.search.SearchStreamClient
import com.ricebaby.video.search.VideoItem
import com.ricebaby.video.ui.detail.DetailPayload
import com.ricebaby.video.ui.detail.DetailRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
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
    val favoriteKeys: Set<String> = emptySet(),
    val progress: Pair<Int, Int>? = null,
    val message: String? = null,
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
    private val detailRegistry: DetailRegistry,
) : ViewModel() {

    private data class Transient(
        val query: String = "",
        val phase: SearchPhase = SearchPhase.Idle,
        val matches: SearchResults = SearchResults(),
        val selectedTypes: Set<String> = emptySet(),
        val progress: Pair<Int, Int>? = null,
        val message: String? = null,
    )

    private val transient = MutableStateFlow(Transient())
    private var searchJob: Job? = null
    val isEditing: Boolean get() = transient.value.phase == SearchPhase.Idle

    init {
        val prefill = savedStateHandle.get<String>("q")
        if (!prefill.isNullOrBlank()) {
            onQueryChange(prefill)
            submit(prefill)
        }
    }

    val uiState: StateFlow<SearchUiState> = combine(
        searchHistoryDao.observeRecent().map { entries -> entries.map { it.query } },
        favoriteDao.observeKeys().map { it.toSet() },
        transient,
    ) { history, favorites, t ->
        SearchUiState(
            query = t.query,
            phase = t.phase,
            results = t.matches.filter(t.selectedTypes),
            typeCounts = t.matches.typeCounts,
            selectedTypes = t.selectedTypes,
            history = history,
            favoriteKeys = favorites,
            progress = t.progress,
            message = t.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(value: String) {
        if (value == transient.value.query) return
        searchJob?.cancel()
        transient.value = Transient(query = value)
    }

    fun submit(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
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
            val index = SearchIndex(query)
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
                            val matches = withContext(Dispatchers.Default) { index.append(event.videos) }
                            if (matches != null) {
                                transient.value = transient.value.copy(matches = matches, phase = SearchPhase.Streaming)
                            }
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
                            val hasResults = current.matches.videos.isNotEmpty()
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

    fun cancel() {
        if (searchJob?.isActive != true) return
        searchJob?.cancel()
        searchJob = null
        val current = transient.value
        transient.value = current.copy(
            phase = if (current.matches.videos.isEmpty()) SearchPhase.Idle else SearchPhase.Done,
            progress = null,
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
            if (key in uiState.value.favoriteKeys) {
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
    fun handOffToDetail(scored: ScoredVideo): String {
        val candidates = transient.value.matches.candidatesFor(scored.item)
        detailRegistry.put(scored.key, DetailPayload(scored.item, candidates))
        return scored.key
    }
}
