package com.ricebaby.video.ui.watchlist

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.ricebaby.video.data.db.FavoriteEntity
import com.ricebaby.video.search.VideoItem
import com.ricebaby.video.ui.common.VideoCard
import com.ricebaby.video.ui.components.LibraryPage
import com.ricebaby.video.ui.components.PosterGrid
import com.ricebaby.video.ui.openDetail

@Composable
fun WatchlistScreen(
    navController: NavHostController,
    onBrowse: () -> Unit,
    viewModel: WatchlistViewModel = hiltViewModel(),
) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    LibraryPage(
        title = "待看", count = favorites?.size, emptyIcon = Icons.Outlined.Bookmarks,
        emptyTitle = "还没有收藏影片", emptyHint = "在搜索结果中点亮星标，影片就会出现在这里。",
        onBrowse = onBrowse,
    ) {
        FavoritesTab(favorites.orEmpty(), viewModel, navController)
    }
}

@Composable
private fun FavoritesTab(
    favorites: List<FavoriteEntity>,
    viewModel: WatchlistViewModel,
    navController: NavHostController,
) {
    val owner = LocalLifecycleOwner.current
    PosterGrid {
        items(favorites, key = { "${it.source}:${it.vodId}" }) { fav ->
            VideoCard(
                video = fav.toVideoItem(),
                isFavorite = true,
                onClick = {
                    navController.openDetail(owner) { viewModel.handOffFavorite(fav) }
                },
                onToggleFavorite = { viewModel.removeFavorite(fav.source, fav.vodId) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

private fun FavoriteEntity.toVideoItem() = VideoItem(
    vodIdElement = kotlinx.serialization.json.JsonPrimitive(vodId),
    name = name,
    pic = pic,
    typeName = typeName,
    remarks = remarks,
    year = year,
    source = source,
    sourceDisplayName = sourceName,
)
