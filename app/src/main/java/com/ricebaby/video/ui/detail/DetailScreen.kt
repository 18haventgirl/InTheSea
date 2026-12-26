package com.ricebaby.video.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.ricebaby.video.net.VideoDetail
import com.ricebaby.video.ui.acceptsInputFrom
import com.ricebaby.video.ui.common.stripHtml
import com.ricebaby.video.ui.components.AppCard
import com.ricebaby.video.ui.components.ArtworkPanel
import com.ricebaby.video.ui.components.EpisodeChipRow
import com.ricebaby.video.ui.components.ExpandableText
import com.ricebaby.video.ui.components.GlassButton
import com.ricebaby.video.ui.components.GlassIconButton
import com.ricebaby.video.ui.components.LineChipRow
import com.ricebaby.video.ui.components.SectionTitle
import com.ricebaby.video.ui.components.StatePanel
import com.ricebaby.video.ui.components.fadeBottom
import com.ricebaby.video.ui.components.mediaGlass
import com.ricebaby.video.ui.components.rememberShimmerProgress
import com.ricebaby.video.ui.components.shimmer
import com.ricebaby.video.ui.theme.Dimens

@Composable
fun DetailScreen(
    navController: NavHostController,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshHistory() }
    val owner = LocalLifecycleOwner.current
    val back: () -> Unit = {
        if (navController.acceptsInputFrom(owner)) navController.popBackStack()
    }
    val play: () -> Unit = play@{
        if (!navController.acceptsInputFrom(owner)) return@play
        viewModel.preparePlayback()?.let { key ->
            val ep = if (state.episodePicked) state.selectedEpisode.toString() else "auto"
            navController.navigate("video?vid=${android.net.Uri.encode(key)}&ep=$ep") {
                launchSingleTop = true
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // 矮屏优先给线路和选集留空间，海报仍按 2:3 展示，长标题可以撑高卡片。
        val usableHeight = maxHeight
        val artLimit = (usableHeight * .13f).coerceIn(70.dp, 122.dp)
        Column(Modifier.widthIn(max = Dimens.textMax).fillMaxSize()) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.md, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回", back, Modifier.align(Alignment.CenterStart))
                Text("影片详情", style = MaterialTheme.typography.titleMedium)
            }
            if (state.lines.isEmpty() && state.error != null) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    StatePanel(
                        Icons.Outlined.Movie, "暂时无法打开影片", state.error,
                        action = "返回", onAction = back,
                    )
                }
                return@Column
            }
            val lines = remember(state.lines) { state.lines.map { it.name } }
            val episodes = state.detail?.episodes.orEmpty()
            val episodeNames = remember(episodes) { episodes.map { it.name } }
            val scroll = rememberScrollState()
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .fadeBottom { (scroll.maxValue - scroll.value).toFloat() }.verticalScroll(scroll)
                    .padding(horizontal = Dimens.screen).padding(top = Dimens.xs, bottom = Dimens.lg),
                verticalArrangement = Arrangement.spacedBy(if (usableHeight < 620.dp) 6.dp else 10.dp),
            ) {
                DetailHero(state, artLimit)
                if (lines.size > 1) {
                    LineChipRow(
                        lines, state.activeLine,
                        onSelect = { if (state.activeLine != it || state.error != null) viewModel.loadLine(it) },
                    )
                }
                when {
                    state.loading -> {
                        val progress = rememberShimmerProgress()
                        Box(Modifier.fillMaxWidth().height(48.dp).shimmer(progress))
                    }
                    state.error != null -> {
                        StatePanel(
                            Icons.Outlined.CloudOff, "线路加载失败", state.error,
                            action = "重试", onAction = { viewModel.loadLine(state.activeLine) },
                        )
                    }
                    episodes.isEmpty() -> {
                        StatePanel(
                            Icons.Outlined.Movie, "该线路暂无可选剧集",
                            if (lines.size > 1) "试试其他播放线路。" else null,
                            action = "重新加载", onAction = { viewModel.loadLine(state.activeLine) },
                        )
                    }
                    else -> {
                        Column {
                            SectionTitle("选集", note = if (episodes.size > 1) "共 ${episodes.size} 集" else null)
                            EpisodeChipRow(
                                episodeNames, state.selectedEpisode, onSelect = viewModel::selectEpisode,
                                modifier = Modifier.padding(top = Dimens.xs),
                            )
                        }
                    }
                }
                state.detail?.let { detail ->
                    key(state.activeLine) { Synopsis(detail) }
                }
            }
            if (state.loading || episodes.isNotEmpty()) {
                PlayButton(state, onPlay = play)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHero(state: DetailUiState, artLimit: Dp) {
    ArtworkPanel(cover = state.poster, artLimit = artLimit) {
        Text(
            state.title, style = MaterialTheme.typography.titleLarge, color = Color.White,
            modifier = Modifier.semantics { heading() },
        )
        if (state.loading) {
            val progress = rememberShimmerProgress()
            Box(Modifier.fillMaxWidth(.84f).height(16.dp).shimmer(progress))
            Box(Modifier.fillMaxWidth(.58f).height(16.dp).shimmer(progress))
        } else {
            state.detail?.let { detail ->
                val meta = listOfNotNull(detail.year, detail.area, detail.typeName).filter { it.isNotBlank() }
                if (meta.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        meta.forEach { field ->
                            Text(
                                field, modifier = Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD6E1F1),
                            )
                        }
                    }
                }
                detail.remarks?.trim()?.takeIf { it.isNotEmpty() && it != detail.typeName?.trim() }?.let {
                    Text(
                        it, style = MaterialTheme.typography.labelMedium, color = Color.White,
                        modifier = Modifier.mediaGlass()
                            .padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                    )
                }
            }
            if (state.lines.size == 1) {
                Text(
                    state.lines.first().name, style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD6E1F1),
                )
            }
        }
    }
}

@Composable
private fun PlayButton(state: DetailUiState, onPlay: () -> Unit) {
    val episode = state.detail?.episodes?.getOrNull(state.selectedEpisode)
    val label = when {
        state.loading -> "正在加载线路"
        state.hasHistory && !state.episodePicked -> "继续播放"
        else -> "播放"
    }
    val canPlay = !state.loading && state.error == null && episode != null
    GlassButton(
        onClick = onPlay,
        enabled = canPlay,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screen, vertical = Dimens.xs),
    ) {
        if (state.loading) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(24.dp))
        }
        Text(
            listOfNotNull(label, episode?.name?.takeIf { it.isNotBlank() }).joinToString(" · "),
            Modifier.padding(start = Dimens.xs), style = MaterialTheme.typography.titleMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Synopsis(detail: VideoDetail) {
    val plain = remember(detail.content) { detail.content?.let(::stripHtml).orEmpty().trim() }
    val credits = listOfNotNull(
        detail.director?.takeIf { it.isNotBlank() }?.let { "导演  $it" },
        detail.actor?.takeIf { it.isNotBlank() }?.let { "主演  $it" },
    )
    if (plain.isEmpty() && credits.isEmpty()) return
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionTitle(if (plain.isEmpty()) "演职人员" else "剧情简介")
            if (plain.isNotEmpty()) ExpandableText(plain, 4)
            if (credits.isNotEmpty()) ExpandableText(credits.joinToString("\n"), 3, secondary = true)
        }
    }
}
