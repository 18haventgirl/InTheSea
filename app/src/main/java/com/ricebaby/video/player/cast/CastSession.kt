package com.ricebaby.video.player.cast

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal enum class CastPhase { Connecting, Playing, Paused, Stopped, Failed }

internal data class RemotePlayback(
    val device: Renderer,
    val media: CastMedia,
    val phase: CastPhase = CastPhase.Connecting,
    val busy: Boolean = true,
    val notice: String? = null,
    val stopFailed: Boolean = false,
    val seekable: Boolean = true,
)

/**
 * 单个播放器拥有一个投屏会话。命令与状态查询互斥，切集和结束时取消上一轮请求。
 * 电视自行拉流。手机退到后台时停止轮询，不创建后台服务。
 */
internal class CastSession(
    private val scope: CoroutineScope,
    private val transport: Transport,
    private val progress: (CastMedia) -> Unit,
    private val resumeLocal: (CastMedia, Boolean) -> Unit,
) {
    private val mutable = MutableStateFlow<RemotePlayback?>(null)
    val state = mutable.asStateFlow()
    private var task: Job? = null
    private var polling: Job? = null
    private var foreground = false
    private var loaded = false

    fun visible(value: Boolean) {
        foreground = value
        poll()
    }

    fun start(device: Renderer, media: CastMedia) {
        val old = state.value
        if (old != null && old.device != device) return
        task?.cancel()
        polling?.cancel()
        mutable.value = RemotePlayback(device, media)
        task = scope.launch {
            try {
                load(device, media)
                loaded = true
                request(device, play)
                var next = RemotePlayback(device, media, CastPhase.Playing, busy = false)
                if (media.positionMs >= 1000) {
                    try {
                        request(device, seek(media.positionMs))
                    } catch (_: DlnaFault) {
                        next = next.copy(
                            media = media.copy(positionMs = 0), notice = "电视未接受续播位置，已从头播放",
                            seekable = false,
                        )
                    }
                }
                mutable.value = next
                progress(next.media)
                poll()
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    private suspend fun load(device: Renderer, media: CastMedia) {
        var metadata = true
        while (true) {
            try {
                request(device, setMedia(media, metadata))
                return
            } catch (fault: DlnaFault) {
                when {
                    // 只停止我们在当前会话中已加载的视频，不干扰首次连接前的其他节目。
                    fault.code == 701 && loaded -> {
                        request(device, Command(Action.Stop))
                        loaded = false
                    }
                    metadata && fault.code in setOf(402, 714, 716) -> metadata = false
                    else -> throw fault
                }
            }
        }
    }

    fun toggle() {
        val current = state.value ?: return
        if (current.busy) return
        when (current.phase) {
            CastPhase.Stopped, CastPhase.Failed -> start(
                current.device,
                if (current.phase == CastPhase.Stopped) current.media.copy(positionMs = 0) else current.media,
            )
            CastPhase.Playing -> control(Command(Action.Pause)) { it.copy(phase = CastPhase.Paused) }
            CastPhase.Paused -> control(play) { it.copy(phase = CastPhase.Playing) }
            CastPhase.Connecting -> Unit
        }
    }

    fun seekTo(ms: Long) {
        val current = state.value ?: return
        if (!current.seekable || current.media.durationMs <= 0) return
        val target = ms.coerceIn(0, current.media.durationMs)
        control(seek(target)) { it.copy(media = it.media.copy(positionMs = target)) }
    }

    private fun control(command: Command, update: (RemotePlayback) -> RemotePlayback) {
        val current = state.value ?: return
        if (current.busy || current.phase !in setOf(CastPhase.Playing, CastPhase.Paused)) return
        polling?.cancel()
        val idle = current.copy(notice = null)
        mutable.value = idle.copy(busy = true)
        task = scope.launch {
            try {
                request(current.device, command)
                val next = update(if (command.action == Action.Pause) lastPosition(idle) else idle)
                mutable.value = next
                progress(next.media)
            } catch (_: DlnaFault) {
                val seeking = command.action == Action.Seek
                mutable.value = idle.copy(
                    notice = if (seeking) "这台电视暂不支持调整进度" else "电视未接受本次操作",
                    seekable = !seeking && idle.seekable,
                )
            } catch (e: Exception) {
                failed(e)
            }
            poll()
        }
    }

    fun stop() {
        val current = state.value ?: return
        task?.cancel()
        polling?.cancel()
        mutable.value = current.copy(busy = true, notice = "正在结束投屏…")
        task = scope.launch {
            val last = if (current.phase == CastPhase.Playing) lastPosition(current) else current
            if (loaded && current.phase != CastPhase.Stopped) {
                try {
                    request(current.device, Command(Action.Stop))
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    mutable.value = last.copy(
                        busy = false, stopFailed = true, phase = CastPhase.Failed,
                        notice = "未确认电视已停止。仅断开后请在电视上手动停止播放。",
                    )
                    return@launch
                }
            }
            finish(last, last.phase == CastPhase.Playing)
        }
    }

    fun disconnect() {
        val current = state.value ?: return
        if (current.stopFailed && !current.busy) finish(current, false)
    }

    private fun finish(current: RemotePlayback, autoPlay: Boolean) {
        loaded = false
        resumeLocal(current.media, autoPlay)
        mutable.value = null
    }

    // 暂停或切回手机时补读最后一次进度。电视不支持查询时沿用已有位置，不阻塞停止指令。
    private suspend fun lastPosition(current: RemotePlayback): RemotePlayback {
        val info = try {
            withTimeoutOrNull(700) { request(current.device, Command(Action.GetPositionInfo)) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
        return if (info == null) current else current.copy(media = current.media.withPosition(info))
    }

    private fun CastMedia.withPosition(info: Map<String, String>): CastMedia {
        val duration = parseTime(info["TrackDuration"])?.takeIf { it > 0 } ?: durationMs
        val time = parseTime(info["RelTime"]) ?: positionMs
        return copy(durationMs = duration, positionMs = if (duration > 0) time.coerceAtMost(duration) else time)
    }

    private fun poll() {
        polling?.cancel()
        val initial = state.value ?: return
        if (!foreground || initial.busy || initial.phase !in setOf(CastPhase.Playing, CastPhase.Paused)) return
        polling = scope.launch {
            var failures = 0
            var usePosition = true
            var useTransport = true
            while (usePosition || useTransport) {
                delay(if (state.value?.phase == CastPhase.Paused) 4000 else 2000)
                val current = state.value ?: break
                try {
                    val status = if (useTransport) {
                        try {
                            request(current.device, Command(Action.GetTransportInfo))["CurrentTransportState"]
                        } catch (_: DlnaFault) {
                            useTransport = false
                            null
                        }
                    } else null
                    val phase = when (status) {
                        "PLAYING" -> CastPhase.Playing
                        "PAUSED_PLAYBACK" -> CastPhase.Paused
                        "STOPPED", "NO_MEDIA_PRESENT" -> CastPhase.Stopped
                        else -> current.phase
                    }
                    val position = if (usePosition && phase != CastPhase.Stopped) {
                        try {
                            request(current.device, Command(Action.GetPositionInfo))
                        } catch (_: DlnaFault) {
                            usePosition = false
                            emptyMap()
                        }
                    } else emptyMap()
                    val media = current.media.withPosition(position)
                    failures = 0
                    mutable.value = current.copy(phase = phase, media = media)
                    progress(media)
                    if (phase == CastPhase.Stopped) break
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (++failures >= 2 || e is NoLan || e is SecurityException) {
                        failed(e)
                        break
                    }
                }
            }
        }
    }

    private suspend fun request(device: Renderer, command: Command): Map<String, String> {
        val reply = transport.send(device, command)
        currentCoroutineContext().ensureActive()
        return reply
    }

    private suspend fun failed(error: Exception) {
        if (error is CancellationException) throw error
        currentCoroutineContext().ensureActive()
        val message = when (error) {
            is NoLan -> "网络已切换，请重新连接电视所在的网络"
            is SecurityException -> "请允许访问本地网络后重试"
            is DlnaFault -> "电视未能播放此视频，可尝试其他线路"
            is IOException -> "无法连接电视，请检查设备和网络"
            else -> "投屏失败，请重试"
        }
        mutable.value = state.value?.copy(busy = false, phase = CastPhase.Failed, notice = message)
    }
}
