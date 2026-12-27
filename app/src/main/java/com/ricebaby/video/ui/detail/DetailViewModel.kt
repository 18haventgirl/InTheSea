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
import com.ricebaby.video.search.VideoItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class LineEntry(val id: LineId, val name: String)

private fun VideoItem.lineEntry(): LineEntry {
    val label = sourceDisplayName ?: source
    return LineEntry(lineId, playbackLatency?.let { "$label · ${it}ms" } ?: label)
}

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
    private var payload = detailRegistry.take(key)
    private var lineJob: Job? = null
    private var loadedBaseUrl: String? = null
    private val attempts = DetailAttempts()
    private val playbackStarted = MutableSharedFlow<PlayingLine>(extraBufferCapacity = 1)
    private var previousPick: EpisodePick? = null

    private data class EpisodePick(val line: LineId, val index: Int, val historyUpdatedAt: Long?)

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
                lines = p.candidates.map { it.lineEntry() },
            )
            // 从哪条线路点进来就先选哪条，别默认跳到第一个源
            val from = p.candidates.indexOfFirst { it.lineId == p.target.lineId }
            loadLine(if (from >= 0) from else 0)
            viewModelScope.launch {
                playbackStarted.collect { line ->
                    val index = _uiState.value.lines.indexOfFirst { it.id == line.id }
                    if (index >= 0 && index != _uiState.value.activeLine) {
                        attempts.reset()
                        loadLine(index, line)
                    }
                }
            }
            p.updates?.let { updates ->
                viewModelScope.launch { updates.collect(::refreshLines) }
            }
        }
    }

    // 点开海报后剩余线路仍可能在测速。重排时按来源和影片 ID 保留用户正在看的线路。
    private fun refreshLines(items: List<VideoItem>) {
        val previous = payload ?: return
        if (previous.candidates == items) return
        val current = _uiState.value
        val selected = previous.candidates.getOrNull(current.activeLine)
        val next = items.indexOfFirst { it.lineId == selected?.lineId }
        payload = previous.copy(candidates = items)
        if (items.isEmpty()) {
            lineJob?.cancel()
            loadedBaseUrl = null
            _uiState.value = DetailUiState(title = current.title, error = "当前没有可用线路，请返回重新搜索")
            return
        }
        val lines = items.map { it.lineEntry() }
        if (next < 0) {
            lineJob?.cancel()
            loadedBaseUrl = null
            _uiState.value = DetailUiState(
                title = current.title, poster = current.poster, lines = lines,
                error = "当前线路已不可用，请选择其他线路或重试",
            )
        } else {
            _uiState.value = current.copy(lines = lines, activeLine = next)
            if (!attempts.hasFailed(items[next])) return
        }
        attempts.next(items)?.let(::loadLine)
    }

    fun selectLine(id: LineId) {
        val current = _uiState.value
        val index = current.lines.indexOfFirst { it.id == id }
        if (index < 0) return
        if (index == current.activeLine && (current.loading || !current.detail?.episodes.isNullOrEmpty())) return
        if (current.episodePicked) {
            previousPick = EpisodePick(current.lines[current.activeLine].id, current.selectedEpisode, current.historyUpdatedAt)
        }
        attempts.reset()
        loadLine(index)
    }

    fun retry() {
        attempts.reset()
        loadLine(_uiState.value.activeLine)
    }

    private fun unavailable(target: VideoItem, reason: String? = null, empty: VideoDetail? = null) {
        attempts.markFailed(target)
        val next = attempts.next(payload?.candidates.orEmpty())
        if (next != null) {
            loadLine(next)
        } else {
            _uiState.value = _uiState.value.copy(loading = false, error = reason, detail = empty)
        }
    }

    private fun loadLine(index: Int, playing: PlayingLine? = null) {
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
                unavailable(target, "该资源已不在已同步列表中")
                return@launch
            }
            // 播放器已确认播通的线路可直接复用详情，返回时不再重复请求。
            val result = if (playing?.id == target.lineId && playing.baseUrl == instance.baseUrl) {
                DetailOutcome.Success(playing.detail)
            } else {
                detailClient.fetch(instance.baseUrl, target.vodId, sourceEntity)
            }
            when (val outcome = result) {
                is DetailOutcome.Success -> {
                    if (outcome.detail.episodes.isEmpty()) {
                        unavailable(target, empty = outcome.detail)
                        return@launch
                    }
                    loadedBaseUrl = instance.baseUrl
                    // 手动换线失败后若回到原线路，保留之前点选的集数。
                    val pick = previousPick?.takeIf { it.line == target.lineId && it.index in outcome.detail.episodes.indices }
                    previousPick = null
                    // 只观察当前线路这条记录。播放中切集即同步，返回首帧不用先显示旧集数。
                    history.observeRecord(target.source, target.vodId).collect { record ->
                        val current = _uiState.value
                        val loaded = if (!current.loading) current else current.copy(
                            loading = false,
                            detail = outcome.detail,
                            selectedEpisode = pick?.index ?: 0,
                            episodePicked = pick != null,
                            historyUpdatedAt = pick?.historyUpdatedAt,
                            poster = outcome.detail.pic?.takeIf { it.isNotBlank() } ?: current.poster,
                            title = outcome.detail.name.ifBlank { target.name },
                        )
                        _uiState.value = loaded.withHistory(record)
                    }
                }

                is DetailOutcome.Failed -> unavailable(target, outcome.reason)
            }
        }
    }

    fun selectEpisode(index: Int) {
        if (index !in _uiState.value.detail?.episodes.orEmpty().indices) return
        _uiState.value = _uiState.value.copy(selectedEpisode = index, episodePicked = true)
    }

    fun preparePlayback(): String? {
        val current = _uiState.value
        val detail = current.detail ?: return null
        if (current.loading || current.error != null || current.selectedEpisode !in detail.episodes.indices) return null
        return detailRegistry.preparePlayback(
            payload ?: return null, current.activeLine, loadedBaseUrl ?: return null, detail, playbackStarted,
        )
    }
}
