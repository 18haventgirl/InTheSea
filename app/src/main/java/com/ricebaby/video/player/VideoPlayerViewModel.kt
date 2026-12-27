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
import com.ricebaby.video.player.cast.CastMedia
import com.ricebaby.video.player.cast.CastSession
import com.ricebaby.video.player.cast.DlnaClient
import com.ricebaby.video.player.cast.Renderer
import com.ricebaby.video.search.VideoItem
import com.ricebaby.video.ui.detail.DetailRegistry
import com.ricebaby.video.ui.detail.PlayingLine
import com.ricebaby.video.ui.detail.PreparedPlayback
import com.ricebaby.video.ui.detail.lineId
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

private fun VideoItem.playbackLine() = PlaybackLine(source, sourceDisplayName ?: source, vodId)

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
    internal val dlna: DlnaClient,
) : ViewModel() {

    private val key: String = savedStateHandle.get<String>("vid").orEmpty()
    private val prepared = detailRegistry.consumePlayback(key)
    private var payload = (prepared?.payload ?: detailRegistry.take(key))?.forPlayer()
    private var lineJob: Job? = null
    private var favoriteJob: Job? = null
    private data class PendingLine(val episode: Int, val positionMs: Long, val remaining: Int)
    private var pendingLine: PendingLine? = null
    private var loadedLine: PlayingLine? = null
    private var startedToken: Long? = null
    private var previousRecord: HistoryEntity? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** 本机与电视共用进度，切集、退出和暂停时落库。 */
    private var latestPositionMs = 0L
    private var latestDurationMs = 0L
    private var remoteSavedAt = 0L
    private var pausedOnReturn: Long? = null

    internal val cast = CastSession(
        viewModelScope, dlna.transport,
        progress = { media ->
            onPlaybackStarted(media.token)
            updateProgress(media.token, media.positionMs, media.durationMs)
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - remoteSavedAt >= 10_000) {
                persistProgress()
                remoteSavedAt = now
            }
        },
        resumeLocal = { media, autoPlay ->
            if (media.token == state.value.playbackToken) {
                updateProgress(media.token, media.positionMs, media.durationMs)
                persistProgress()
                pausedOnReturn = if (autoPlay) null else media.token
                _state.value = state.value.copy(resumePositionMs = media.positionMs)
            }
        },
    )

    internal fun shouldAutoPlay(token: Long): Boolean {
        val paused = token == pausedOnReturn
        pausedOnReturn = null
        return !paused
    }

    internal fun castTo(device: Renderer, positionMs: Long, durationMs: Long) {
        val current = state.value
        val uri = current.streamUrl ?: return
        val episode = current.episodes.getOrNull(current.selectedEpisode)?.name
        val title = listOfNotNull(current.title, episode).joinToString(" · ")
        cast.start(
            device,
            CastMedia(
                current.playbackToken, title, uri, current.streamMimeType,
                positionMs.coerceAtLeast(0), durationMs.coerceAtLeast(0),
            ),
        )
    }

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
                lines = p.candidates.map { it.playbackLine() },
            )
            val index = p.candidates.indexOfFirst { it.source == p.target.source && it.vodId == p.target.vodId }
            loadLine(index.coerceAtLeast(0), savedStateHandle.get<String>("ep")?.toIntOrNull(), prepared)
            p.updates?.let { updates ->
                viewModelScope.launch { updates.collect(::refreshLines) }
            }
        }
    }

    private fun refreshLines(available: List<VideoItem>) {
        val current = _state.value
        val updated = payload?.withPlayerLines(current.activeLine, available) ?: return
        if (updated.candidates == payload?.candidates) return
        payload = updated
        _state.value = current.copy(lines = updated.candidates.map { it.playbackLine() })
        // 上次取详情失败时搜索可能尚未结束，沿用剩余重试次数。
        val pending = pendingLine ?: return
        if (current.activeLine < updated.candidates.lastIndex) {
            loadLine(current.activeLine + 1, pending.episode, positionMs = pending.positionMs, limit = pending.remaining)
        }
    }

    private fun loadLine(
        lineIndex: Int, requested: Int?, cached: PreparedPlayback? = null, positionMs: Long = 0, limit: Int = 6,
    ) {
        val p = payload ?: return
        if (lineIndex !in p.candidates.indices) return
        lineJob?.cancel()
        favoriteJob?.cancel()
        pendingLine = null
        loadedLine = null
        latestPositionMs = 0
        latestDurationMs = 0
        activeBaseUrl = null
        val previous = _state.value
        _state.value = PlaybackState(
            title = p.target.name, poster = p.target.pic, lines = previous.lines, activeLine = lineIndex,
            selectedEpisode = requested ?: 0, playbackToken = previous.playbackToken, resumePositionMs = positionMs,
        )
        lineJob = viewModelScope.launch {
            val base = settingsRepository.state.first().activeInstance?.baseUrl
            if (base == null) {
                _state.value = _state.value.copy(loading = false, error = "站点还没准备好，请稍后重试")
                return@launch
            }
            activeBaseUrl = base
            val record = if (requested == null) history.find(p.target.source, p.target.vodId) else null
            if (record != null) previousRecord = record
            for (offset in 0 until limit) {
                val index = lineIndex + offset
                val line = payload?.candidates?.getOrNull(index) ?: return@launch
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
                    val remaining = limit - offset - 1
                    if (remaining > 0 && index < _state.value.lines.lastIndex) continue
                    val wanted = requested ?: record?.episodeIndex ?: 0
                    if (remaining > 0) pendingLine = PendingLine(wanted, positionMs, remaining)
                    val reason = when {
                        outcome is DetailOutcome.Failed -> outcome.reason
                        detail?.episodes.isNullOrEmpty() -> "暂无可播剧集"
                        else -> "这条线路没有所选剧集"
                    }
                    _state.value = _state.value.copy(
                        loading = false, selectedEpisode = wanted,
                        error = "「${line.sourceDisplayName ?: line.source}」无法播放：$reason",
                    )
                    return@launch
                }
                val raw = detail.episodes[start.episode].url
                loadedLine = PlayingLine(line.lineId, base, detail)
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
                    resumePositionMs = if (requested == null) start.positionMs else positionMs,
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
        val remote = cast.state.value
        if (remote?.busy == true) return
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
        if (remote != null) castTo(remote.device, 0, 0)
    }

    fun switchToNextLine(token: Long) {
        val current = _state.value
        if (current.playbackToken != token || current.streamUrl == null || current.activeLine >= current.lines.lastIndex) return
        persistProgress()
        loadLine(current.activeLine + 1, current.selectedEpisode, positionMs = restartPosition(current))
    }

    private fun restartPosition(current: PlaybackState): Long =
        if (startedToken == current.playbackToken && latestDurationMs > 0) latestPositionMs else current.resumePositionMs

    fun retry() {
        val current = _state.value
        loadLine(current.activeLine, current.selectedEpisode, positionMs = restartPosition(current))
    }

    // 详情请求成功或获取到时长都不能证明媒体可播。真正开始后才更新详情和历史归属。
    fun onPlaybackStarted(token: Long) {
        val current = _state.value
        if (current.streamUrl == null || token != current.playbackToken || token == startedToken) return
        startedToken = token
        loadedLine?.let { prepared?.started?.tryEmit(it) }
        loadedLine = null
    }

    internal val decoders = VideoDecoderPolicy()

    fun createPlayer(): ExoPlayer = playerFactory.create(decoders)

    fun updateProgress(token: Long, positionMs: Long, durationMs: Long) {
        val state = _state.value
        if (token != state.playbackToken || state.streamUrl == null || durationMs <= 0) return
        latestPositionMs = positionMs.coerceIn(0, durationMs)
        latestDurationMs = durationMs
    }

    fun toggleFavorite() {
        val current = _state.value
        val target = payload?.candidates?.getOrNull(current.activeLine) ?: return
        if (current.streamUrl == null) return
        viewModelScope.launch {
            val exists = favoriteDao.observeFavorite(target.source, target.vodId).first()
            if (exists) {
                favoriteDao.remove(target.source, target.vodId)
            } else {
                favoriteDao.upsert(
                    FavoriteEntity(
                        source = target.source,
                        vodId = target.vodId,
                        name = current.title,
                        pic = current.poster,
                        typeName = current.typeName,
                        remarks = target.remarks,
                        year = current.year,
                        sourceName = current.lines.getOrNull(current.activeLine)?.name,
                        addedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun persistProgress() {
        val s = _state.value
        if (startedToken != s.playbackToken || latestDurationMs <= 0 || s.streamUrl == null) return
        val active = s.lines.getOrNull(s.activeLine) ?: return
        val record = HistoryEntity(
            source = active.sourceId,
            vodId = active.vodId,
            name = s.title,
            pic = s.poster,
            typeName = s.typeName,
            episodeIndex = s.selectedEpisode,
            episodeName = s.episodes.getOrNull(s.selectedEpisode)?.name,
            positionMs = latestPositionMs,
            durationMs = latestDurationMs,
            updatedAt = System.currentTimeMillis(),
        )
        val previous = previousRecord?.takeIf { it.source != record.source || it.vodId != record.vodId }
        history.save(record, previous)
        previousRecord = record
    }
}
