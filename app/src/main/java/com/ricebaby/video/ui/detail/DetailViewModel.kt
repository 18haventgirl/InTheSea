package com.ricebaby.video.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricebaby.video.data.db.HistoryEntity
import com.ricebaby.video.data.db.SourceDao
import com.ricebaby.video.data.settings.SettingsRepository
import com.ricebaby.video.net.DetailClient
import com.ricebaby.video.net.DetailOutcome
import com.ricebaby.video.net.VideoDetail
import com.ricebaby.video.player.PlaybackHistory
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class LineEntry(val sourceId: String, val name: String)

data class DetailUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val detail: VideoDetail? = null,
    val lines: List<LineEntry> = emptyList(),
    val activeLine: Int = 0,
    val selectedEpisode: Int = 0,
    val episodePicked: Boolean = false,
    val historyUpdatedAt: Long? = null,
    val title: String = "",
    val poster: String? = null,
) {
    val hasHistory: Boolean get() = historyUpdatedAt != null

    // 播放失败或立即退出时，数据库可能仍是上次的进度，不能覆盖刚刚手选的集数。
    internal fun withHistory(record: HistoryEntity?): DetailUiState {
        val episodes = detail?.episodes ?: return this
        if (record == null || record.updatedAt == historyUpdatedAt || record.episodeIndex !in episodes.indices) return this
        return copy(selectedEpisode = record.episodeIndex, episodePicked = false, historyUpdatedAt = record.updatedAt)
    }
}

@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val detailRegistry: DetailRegistry,
    private val detailClient: DetailClient,
    private val history: PlaybackHistory,
    private val sourceDao: SourceDao,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val key: String = savedStateHandle.get<String>("vid").orEmpty()
    private val payload = detailRegistry.take(key)
    private var lineJob: Job? = null
    private var loadedBaseUrl: String? = null
    private var returningFromPlayer = false

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    init {
        val p = payload
        if (p == null) {
            _uiState.value = _uiState.value.copy(error = "内容信息已失效，请重新搜索")
        } else {
            _uiState.value = _uiState.value.copy(
                title = p.target.name,
                poster = p.target.pic,
                lines = p.candidates.map { LineEntry(it.source, it.sourceDisplayName ?: it.source) },
            )
            // 从哪条线路点进来就先选哪条，别默认跳到第一个源
            val from = p.candidates.indexOfFirst { it.source == p.target.source }
            loadLine(if (from >= 0) from else 0)
        }
    }

    fun loadLine(index: Int, attemptsLeft: Int = 3) {
        val p = payload ?: return
        val target = p.candidates.getOrNull(index) ?: return
        lineJob?.cancel()
        loadedBaseUrl = null
        _uiState.value = _uiState.value.copy(
            activeLine = index,
            // 换线期间不能继续展示前一条线路的集数、简介或画质。
            detail = null,
            title = target.name,
            poster = target.pic?.takeIf { it.isNotBlank() } ?: p.target.pic,
            loading = true,
            error = null,
            selectedEpisode = 0,
            episodePicked = false,
            historyUpdatedAt = null,
        )
        lineJob = viewModelScope.launch {
            val instance = settingsRepository.state.first().activeInstance
            if (instance == null) {
                _uiState.value = _uiState.value.copy(loading = false, error = "站点还没准备好，请稍后重试")
                return@launch
            }
            val sourceEntity = sourceDao.enabledById(target.source)
            if (sourceEntity == null) {
                _uiState.value = _uiState.value.copy(loading = false, error = "该资源已不在已同步列表中")
                return@launch
            }
            when (val outcome = detailClient.fetch(instance.baseUrl, target.vodId, sourceEntity)) {
                is DetailOutcome.Success -> {
                    val record = history.find(target.source, target.vodId)
                    loadedBaseUrl = instance.baseUrl
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        detail = outcome.detail,
                        poster = outcome.detail.pic?.takeIf { it.isNotBlank() } ?: _uiState.value.poster,
                        title = outcome.detail.name.ifBlank { target.name },
                    ).withHistory(record)
                }

                is DetailOutcome.Failed -> {
                    val next = index + 1
                    if (attemptsLeft > 1 && next < p.candidates.size) {
                        // 采集站时常整条线路抽风，自动顺延比停在错误页更有用
                        loadLine(next, attemptsLeft - 1)
                    } else {
                        _uiState.value = _uiState.value.copy(loading = false, error = outcome.reason)
                    }
                }
            }
        }
    }

    fun selectEpisode(index: Int) {
        _uiState.value = _uiState.value.copy(selectedEpisode = index, episodePicked = true)
    }

    /** 从播放页返回时同步最新集数，不重新拉取详情。 */
    fun refreshHistory() {
        if (!returningFromPlayer) return
        returningFromPlayer = false
        val current = _uiState.value
        val target = payload?.candidates?.getOrNull(current.activeLine) ?: return
        if (current.detail == null || current.loading || current.error != null) return
        viewModelScope.launch {
            val record = history.find(target.source, target.vodId)
            if (current === _uiState.value) _uiState.value = current.withHistory(record)
        }
    }

    fun preparePlayback(): String? {
        val current = _uiState.value
        val detail = current.detail ?: return null
        if (current.loading || current.error != null || current.selectedEpisode !in detail.episodes.indices) return null
        return detailRegistry.preparePlayback(
            payload ?: return null, current.activeLine, loadedBaseUrl ?: return null, detail,
        ).also { returningFromPlayer = true }
    }
}
