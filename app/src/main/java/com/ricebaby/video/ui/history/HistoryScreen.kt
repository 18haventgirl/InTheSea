package com.ricebaby.video.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.ricebaby.video.data.db.HistoryEntity
import com.ricebaby.video.ui.components.AppCard
import com.ricebaby.video.ui.components.LibraryPage
import com.ricebaby.video.ui.components.PosterArt
import com.ricebaby.video.ui.openDetail
import com.ricebaby.video.ui.theme.Dimens
import com.ricebaby.video.ui.watchlist.WatchlistViewModel

@Composable
fun HistoryScreen(
    navController: NavHostController,
    onBrowse: () -> Unit,
    viewModel: WatchlistViewModel = hiltViewModel(),
) {
    val owner = LocalLifecycleOwner.current
    val history by viewModel.history.collectAsStateWithLifecycle()
    LibraryPage(
        title = "历史", count = history?.size, emptyIcon = Icons.Outlined.History,
        emptyTitle = "还没有观看记录", emptyHint = "开始播放后，可以在这里继续观看。",
        onBrowse = onBrowse, maxWidth = Dimens.textMax,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.lg),
        ) {
            items(history.orEmpty(), key = { "${it.source}:${it.vodId}" }) { entry ->
                HistoryRow(
                    entry = entry,
                    modifier = Modifier.animateItem(),
                    onClick = {
                        navController.openDetail(owner) { viewModel.handOffHistory(entry) }
                    },
                    onDelete = { viewModel.removeHistory(entry.source, entry.vodId) },
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier.fillMaxWidth(), onClick) {
        Row(
            Modifier.padding(start = 10.dp, top = Dimens.sm, bottom = Dimens.sm, end = Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterArt(entry.pic, Modifier.size(52.dp, 78.dp), RoundedCornerShape(Dimens.md))
            Column(
                Modifier.weight(1f).padding(start = Dimens.md, end = Dimens.sm),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val progress = entry.durationMs.takeIf { it > 0 }?.let { (entry.positionMs.toFloat() / it).coerceIn(0f, 1f) }
                val label = listOfNotNull(
                    entry.episodeName?.takeIf { it.isNotBlank() && it != entry.name }
                        ?: if (entry.episodeIndex > 0) "第${entry.episodeIndex + 1}集" else null,
                    progress?.let { "已看 ${(it * 100).toInt()}%" },
                ).joinToString(" · ")
                if (label.isNotBlank()) {
                    Text(
                        label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress }, modifier = Modifier.fillMaxWidth().height(4.dp),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant, gapSize = 0.dp, drawStopIndicator = {},
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline, "删除${entry.name}的观看记录", Modifier.size(21.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
