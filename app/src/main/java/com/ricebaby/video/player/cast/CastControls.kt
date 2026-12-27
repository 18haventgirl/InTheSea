package com.ricebaby.video.player.cast

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ricebaby.video.player.PlaybackState
import com.ricebaby.video.player.SeekBar
import com.ricebaby.video.ui.components.AppCard
import com.ricebaby.video.ui.components.EpisodeChipRow
import com.ricebaby.video.ui.components.GlassButton
import com.ricebaby.video.ui.components.GlassIconButton
import com.ricebaby.video.ui.components.SectionTitle
import com.ricebaby.video.ui.theme.Dimens

@Composable
internal fun CastControls(
    remote: RemotePlayback,
    playback: PlaybackState,
    session: CastSession,
    onEpisode: (Int) -> Unit,
    onFavorite: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    BackHandler { confirm = true }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("结束投屏？") },
            text = { Text("将停止电视播放，回到手机播放器。") },
            confirmButton = { TextButton(onClick = { confirm = false; session.stop() }) { Text("结束投屏") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("继续投屏") } },
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = Dimens.textMax).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screen, vertical = Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回本机", { confirm = true })
                Text("投屏遥控", Modifier.weight(1f).padding(horizontal = Dimens.md), style = MaterialTheme.typography.titleLarge)
                GlassIconButton(
                    if (playback.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    if (playback.isFavorite) "取消收藏" else "收藏", onFavorite,
                )
            }
            AppCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(Dimens.lg),
                    verticalArrangement = Arrangement.spacedBy(Dimens.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Outlined.CastConnected, null, Modifier.size(40.dp), MaterialTheme.colorScheme.primary)
                    Text(remote.device.name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Text(
                        when (remote.phase) {
                            CastPhase.Connecting -> "正在连接…"
                            CastPhase.Playing -> "正在投屏"
                            CastPhase.Paused -> "已暂停"
                            CastPhase.Stopped -> "电视已停止播放"
                            CastPhase.Failed -> "投屏未完成"
                        },
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                    )
                    Text(remote.media.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    if (remote.phase == CastPhase.Connecting) LinearProgressIndicator(Modifier.fillMaxWidth())
                    remote.notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    RemoteButtons(remote, session)
                    TextButton(
                        onClick = session::stop,
                        enabled = !remote.busy || remote.phase == CastPhase.Connecting,
                    ) {
                        Text(when {
                            remote.stopFailed -> "重试停止"
                            remote.phase == CastPhase.Connecting -> "取消连接"
                            else -> "结束投屏，返回手机"
                        })
                    }
                    if (remote.stopFailed) TextButton(onClick = session::disconnect) { Text("仅断开，手机保持暂停") }
                }
            }
            if (playback.episodes.size > 1) {
                SectionTitle("选集")
                EpisodeChipRow(
                    episodes = remember(playback.episodes) { playback.episodes.map { it.name } },
                    selected = playback.selectedEpisode,
                    onSelect = onEpisode,
                )
            }
        }
    }
}

@Composable
private fun RemoteButtons(remote: RemotePlayback, session: CastSession) {
    val playing = remote.phase == CastPhase.Playing
    if (!playing && remote.phase != CastPhase.Paused) {
        if (remote.phase != CastPhase.Connecting && !remote.stopFailed) {
            GlassButton(session::toggle, enabled = !remote.busy) {
                Icon(Icons.Outlined.Refresh, null)
                Text(if (remote.phase == CastPhase.Stopped) "重新播放" else "重试投屏", Modifier.padding(start = Dimens.sm))
            }
        }
        return
    }
    val duration = remote.media.durationMs
    val position = remote.media.positionMs
    val canSeek = !remote.busy && remote.seekable && duration > 0
    var dragging by remember(remote.media.token) { mutableStateOf<Float?>(null) }
    if (duration > 0) {
        Column {
            SeekBar(
                fraction = dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f),
                expanded = dragging != null,
                onDrag = { dragging = it },
                onCommit = {
                    session.seekTo((it * duration).toLong())
                    dragging = null
                },
                onCancel = { dragging = null },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "电视播放进度" },
                enabled = canSeek,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .14f),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(dlnaTime(dragging?.let { (it * duration).toLong() } ?: position), style = MaterialTheme.typography.labelMedium)
                Text(dlnaTime(duration), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { session.seekTo(position - 10_000) }, enabled = canSeek) {
            Icon(Icons.Outlined.Replay10, "电视快退 10 秒")
        }
        GlassButton(session::toggle, enabled = !remote.busy) {
            Icon(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (playing) "暂停电视" else "继续播放",
            )
        }
        IconButton(onClick = { session.seekTo(position + 10_000) }, enabled = canSeek) {
            Icon(Icons.Outlined.Forward10, "电视快进 10 秒")
        }
    }
}
