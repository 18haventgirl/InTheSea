package com.ricebaby.video.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.ricebaby.video.ui.common.stripHtml
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.ricebaby.video.data.db.FavoriteDao
import com.ricebaby.video.data.db.FavoriteEntity
import com.ricebaby.video.data.db.HistoryEntity
import com.ricebaby.video.data.db.SourceDao
import com.ricebaby.video.data.settings.SettingsRepository
import com.ricebaby.video.net.DetailClient
import com.ricebaby.video.net.DetailOutcome
import com.ricebaby.video.net.Episode
import com.ricebaby.video.ui.detail.DetailRegistry
import com.ricebaby.video.ui.detail.PreparedPlayback
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class PlaybackState(
    val loading: Boolean = true,
    val error: String? = null,
    val title: String = "",
    val poster: String? = null,
    val episodes: List<Episode> = emptyList(),
    val selectedEpisode: Int = 0,
    val lines: List<PlaybackLine> = emptyList(),
    val activeLine: Int = 0,
    val year: String = "",
    val area: String = "",
    val typeName: String = "",
    val director: String = "",
    val actor: String = "",
    val blurb: String = "",
    /** 交给播放器的直连流地址；null 表示尚未就绪 */
    val streamUrl: String? = null,
    /** 代理地址后缀不含类型信息，需按原始流地址显式告知 Media3 */
    val streamMimeType: String? = null,
    /** 起播前需要 seek 到的毫秒数（续播） */
    val resumePositionMs: Long = 0,
    val isFavorite: Boolean = false,
    val playbackToken: Long = 0,
)

data class PlaybackLine(val sourceId: String, val name: String, val vodId: String)

@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    detailRegistry: DetailRegistry,
    private val detailClient: DetailClient,
    private val sourceDao: SourceDao,
    private val settingsRepository: SettingsRepository,
    private val history: PlaybackHistory,
    private val favoriteDao: FavoriteDao,
    private val playerFactory: PlayerFactory,
) : ViewModel() {

    private val key: String = savedStateHandle.get<String>("vid").orEmpty()
    private val prepared = detailRegistry.consumePlayback(key)
    private val payload = (prepared?.payload ?: detailRegistry.take(key))?.forPlayer()
    private var lineJob: Job? = null
    private var favoriteJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** ExoPlayer 侧周期性回写，退出/暂停时落库 */
    private var latestPositionMs = 0L
    private var latestDurationMs = 0L

    /** 载入线路时缓存，切集时复用，避免 UI 线程再取 Flow */
    private var activeBaseUrl: String? = null
    init {
        val p = payload
        if (p == null) {
            _state.value = _state.value.copy(loading = false, error = "播放信息已失效，请重新搜索")
        } else {
            _state.value = _state.value.copy(
                title = p.target.name,
                poster = p.target.pic,
                lines = p.candidates.map { PlaybackLine(it.source, it.sourceDisplayName ?: it.source, it.vodId) },
            )
            val index = p.candidates.indexOfFirst { it.source == p.target.source && it.vodId == p.target.vodId }
            loadLine(index.coerceAtLeast(0), savedStateHandle.get<String>("ep")?.toIntOrNull(), prepared)
        }
    }

    private fun loadLine(lineIndex: Int, requested: Int?, cached: PreparedPlayback? = null) {
        val p = payload ?: return
        if (lineIndex !in p.candidates.indices) return
        lineJob?.cancel()
        favoriteJob?.cancel()
        latestPositionMs = 0
        latestDurationMs = 0
        activeBaseUrl = null
        _state.value = _state.value.copy(
            loading = true, error = null, activeLine = lineIndex, episodes = emptyList(),
            streamUrl = null, streamMimeType = null, selectedEpisode = requested ?: 0,
            isFavorite = false, resumePositionMs = 0,
        )
        lineJob = viewModelScope.launch {
            val base = settingsRepository.state.first().activeInstance?.baseUrl
            if (base == null) {
                _state.value = _state.value.copy(loading = false, error = "站点还没准备好，请稍后重试")
                return@launch
            }
            activeBaseUrl = base
            val record = if (requested == null) history.find(p.target.source, p.target.vodId) else null
            val last = minOf(lineIndex + 5, p.candidates.lastIndex)
            for (index in lineIndex..last) {
                val line = p.candidates[index]
                _state.value = _state.value.copy(activeLine = index)
                val source = sourceDao.enabledById(line.source)
                val outcome = when {
                    source == null -> DetailOutcome.Failed("资源已不可用")
                    index == lineIndex && cached?.baseUrl == base -> DetailOutcome.Success(cached.detail)
                    else -> detailClient.fetch(base, line.vodId, source)
                }
                val detail = (outcome as? DetailOutcome.Success)?.detail
                val episode = if (index == lineIndex) requested else requested ?: record?.episodeIndex ?: 0
                val start = detail?.let { playbackStart(it.episodes.size, episode, record) }
                if (detail == null || start == null) {
                    if (index == last) {
                        val reason = when {
                            outcome is DetailOutcome.Failed -> outcome.reason
                            detail?.episodes.isNullOrEmpty() -> "暂无可播剧集"
                            else -> "这条线路没有所选剧集"
                        }
                        _state.value = _state.value.copy(
                            loading = false, error = "「${line.sourceDisplayName ?: line.source}」无法播放：$reason",
                        )
                    }
                    continue
                }
                val raw = detail.episodes[start.episode].url
                _state.value = _state.value.copy(
                    loading = false,
                    episodes = detail.episodes,
                    year = detail.year.orEmpty(),
                    area = detail.area.orEmpty(),
                    typeName = detail.typeName ?: line.typeName.orEmpty(),
                    director = detail.director.orEmpty(),
                    actor = detail.actor.orEmpty(),
                    blurb = stripHtml(detail.content.orEmpty()),
                    selectedEpisode = start.episode,
                    streamUrl = proxyStreamUrl(base, raw),
                    streamMimeType = streamMimeType(raw),
                    resumePositionMs = start.positionMs,
                    playbackToken = _state.value.playbackToken + 1,
                )
                favoriteJob = viewModelScope.launch {
                    favoriteDao.observeFavorite(line.source, line.vodId).collect {
                        _state.value = _state.value.copy(isFavorite = it)
                    }
                }
                return@launch
            }
        }
    }

    fun selectEpisode(index: Int) {
        val ep = _state.value.episodes.getOrNull(index)?.url ?: return
        val base = activeBaseUrl ?: return
        persistProgress()
        latestPositionMs = 0
        latestDurationMs = 0
        _state.value = _state.value.copy(
            selectedEpisode = index,
            streamUrl = proxyStreamUrl(base, ep),
            streamMimeType = streamMimeType(ep),
            resumePositionMs = 0,
            playbackToken = _state.value.playbackToken + 1,
        )
    }

    fun switchLine(index: Int) {
        if (index == _state.value.activeLine || index !in _state.value.lines.indices) return
        persistProgress()
        loadLine(index, _state.value.selectedEpisode)
    }

    fun retry() = loadLine(_state.value.activeLine, _state.value.selectedEpisode)

    internal val decoders = VideoDecoderPolicy()

    fun createPlayer(): ExoPlayer = playerFactory.create(decoders)

    fun updateProgress(token: Long, positionMs: Long, durationMs: Long) {
        val state = _state.value
        if (token != state.playbackToken || state.streamUrl == null || durationMs <= 0) return
        latestPositionMs = positionMs.coerceIn(0, durationMs)
        latestDurationMs = durationMs
    }

    fun toggleFavorite() {
        val p = payload ?: return
        viewModelScope.launch {
            val target = p.candidates.getOrNull(_state.value.activeLine) ?: p.target
            val exists = favoriteDao.observeFavorite(target.source, target.vodId).first()
            if (exists) {
                favoriteDao.remove(target.source, target.vodId)
            } else {
                favoriteDao.upsert(
                    FavoriteEntity(
                        source = target.source,
                        vodId = target.vodId,
                        name = _state.value.title,
                        pic = _state.value.poster,
                        typeName = _state.value.typeName,
                        remarks = target.remarks,
                        year = _state.value.year,
                        sourceName = _state.value.lines.getOrNull(_state.value.activeLine)?.name,
                        addedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun persistProgress() {
        val target = payload?.target ?: return
        val s = _state.value
        if (latestDurationMs <= 0 || s.streamUrl == null) return
        // 换线保留一个历史键，切集前先捕获不可变快照，避免把上一集进度写进新集。
        history.save(
            HistoryEntity(
                source = target.source,
                vodId = target.vodId,
                name = s.title,
                pic = s.poster,
                typeName = s.typeName,
                episodeIndex = s.selectedEpisode,
                episodeName = s.episodes.getOrNull(s.selectedEpisode)?.name,
                positionMs = latestPositionMs,
                durationMs = latestDurationMs,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }
}
