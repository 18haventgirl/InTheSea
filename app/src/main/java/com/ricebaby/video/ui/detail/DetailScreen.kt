package com.ricebaby.video.ui.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.ricebaby.video.ui.common.stripHtml
import com.ricebaby.video.ui.components.EpisodeChipRow
import com.ricebaby.video.ui.components.LineChipRow
import com.ricebaby.video.ui.theme.Dimens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    navController: NavHostController,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var expanded by remember(uiState.activeLine) { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshHistory() }

    Scaffold(
        // 外层 AppRoot 的 Scaffold 已避让系统栏，内层不能重复计算
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                // TopAppBar 默认自带状态栏内衬，与外层 Scaffold 叠加会把标题行推到 126dp
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(uiState.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.screen),
            verticalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.lg)) {
                AsyncImage(
                    model = uiState.poster,
                    contentDescription = uiState.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(120.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(Dimens.posterCorner))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text(uiState.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    uiState.detail?.let { d ->
                        Text(
                            listOfNotNull(
                                d.year?.takeIf { it.isNotBlank() },
                                d.area?.takeIf { it.isNotBlank() },
                                d.typeName?.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        d.remarks?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        d.director?.takeIf { it.isNotBlank() }?.let {
                            Text("导演：$it", style = MaterialTheme.typography.bodySmall)
                        }
                        d.actor?.takeIf { it.isNotBlank() }?.let {
                            Text("主演：$it", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            uiState.detail?.content?.takeIf { it.isNotBlank() }?.let { raw ->
                val plain = remember(raw) { stripHtml(raw) }
                if (plain.isNotBlank()) {
                    Text(
                        plain,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.animateContentSize(tween(200)),
                    )
                    Text(
                        if (expanded) "收起" else "展开全部",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(Dimens.sm))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = Dimens.sm, vertical = 2.dp),
                    )
                }
            }

            if (uiState.lines.size > 1) {
                Text("线路", style = MaterialTheme.typography.titleMedium)
                LineChipRow(
                    lines = uiState.lines.map { it.name },
                    selected = uiState.activeLine,
                    onSelect = { viewModel.loadLine(it) },
                )
            }

            when {
                uiState.loading -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.xl),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                uiState.error != null -> {
                    Text(
                        uiState.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (uiState.lines.isNotEmpty()) {
                        TextButton(onClick = { viewModel.loadLine(uiState.activeLine) }) { Text("重试") }
                    }
                }

                else -> {
                    val episodes = uiState.detail?.episodes.orEmpty()
                    if (episodes.isEmpty()) {
                        Text("该线路暂无可选剧集，试试切换线路", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text("选集", style = MaterialTheme.typography.titleMedium)
                        EpisodeChipRow(
                            episodes = remember(episodes) { episodes.map { it.name } },
                            selected = uiState.selectedEpisode,
                            onSelect = { viewModel.selectEpisode(it) },
                        )
                        Button(
                            onClick = {
                                viewModel.preparePlayback()?.let { key ->
                                    val ep = if (uiState.episodePicked) uiState.selectedEpisode.toString() else "auto"
                                    navController.navigate("video?vid=${android.net.Uri.encode(key)}&ep=$ep") {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            shape = RoundedCornerShape(Dimens.pillCorner),
                            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.md).height(52.dp),
                        ) {
                            val ep = episodes.getOrNull(uiState.selectedEpisode)
                            val label = when {
                                ep == null -> "播放"
                                uiState.hasHistory && !uiState.episodePicked -> "继续播放 · ${ep.name}"
                                else -> "播放 · ${ep.name}"
                            }
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
