package com.ricebaby.video.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.ricebaby.video.ui.components.PosterItem
import com.ricebaby.video.ui.components.PosterSkeleton
import com.ricebaby.video.ui.components.SegmentedToggle
import com.ricebaby.video.ui.components.rememberShimmerProgress
import com.ricebaby.video.ui.components.shimmer
import com.ricebaby.video.ui.components.SelectChip
import com.ricebaby.video.ui.components.TagChipRow
import com.ricebaby.video.ui.search.SearchPanel
import com.ricebaby.video.ui.search.SearchViewModel
import com.ricebaby.video.ui.theme.Dimens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    navController: NavHostController,
    viewModel: HomeViewModel = hiltViewModel(),
    searchViewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val snackbarHostState = remember { SnackbarHostState() }
    var searching by rememberSaveable { mutableStateOf(false) }

    val nearEnd by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            uiState.items.isNotEmpty() && last >= gridState.layoutInfo.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, uiState.canLoadMore, searching) {
        if (!searching && nearEnd && uiState.canLoadMore) viewModel.loadMore()
    }
    LaunchedEffect(uiState.isTv, uiState.activeTag) {
        if (uiState.items.isEmpty()) gridState.scrollToItem(0)
    }
    LaunchedEffect(uiState.notice) {
        uiState.notice?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeNotice()
        }
    }

    val closeSearch = {
        searchViewModel.cancel()
        searching = false
    }
    BackHandler(enabled = searching, onBack = closeSearch)

    // 外层 AppRoot 的 Scaffold 已避让状态栏与底部导航；内层再算一次会顶出双倍留白
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        AnimatedContent(
            targetState = searching,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            transitionSpec = {
                val direction = if (targetState) 1 else -1
                (fadeIn(tween(180)) + slideInVertically(tween(220)) { direction * it / 24 })
                    .togetherWith(fadeOut(tween(110)) + slideOutVertically(tween(150)) { -direction * it / 32 })
            },
            label = "homeSearch",
        ) { showSearch ->
            if (showSearch) {
                SearchPanel(
                    navController = navController,
                    snackbarHostState = snackbarHostState,
                    onBack = closeSearch,
                    viewModel = searchViewModel,
                )
            } else {
                BrowseFeed(
                    uiState = uiState,
                    viewModel = viewModel,
                    gridState = gridState,
                    onSearchEntryClick = { searching = true },
                    onPickTitle = { title ->
                        searchViewModel.submit(title)
                        searching = true
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowseFeed(
    uiState: HomeUiState,
    viewModel: HomeViewModel,
    gridState: LazyGridState,
    onSearchEntryClick: () -> Unit,
    onPickTitle: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        var tagManagerOpen by rememberSaveable { mutableStateOf(false) }
        // 页名交给系统栏与启动器图标承担，首屏直接从搜索框开始
        SearchEntry(
            onClick = onSearchEntryClick,
            modifier = Modifier.padding(start = Dimens.screen, end = Dimens.screen, top = Dimens.md, bottom = Dimens.sm),
        )

        // 电影 / 剧集
        SegmentedToggle(
            options = listOf("电影", "剧集"),
            selectedIndex = if (uiState.isTv) 1 else 0,
            onSelect = { viewModel.setType(it == 1) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.screen),
        )

        if (uiState.tags.isNotEmpty() || uiState.serverTags.isNotEmpty() || !uiState.loading) {
            TagChipRow(
                tags = uiState.tags,
                selected = uiState.activeTag,
                onSelect = { viewModel.setTag(it) },
                onManage = { tagManagerOpen = true },
                modifier = Modifier.padding(
                    start = Dimens.screen, end = Dimens.screen, top = Dimens.sm, bottom = Dimens.md,
                ),
            )
        } else {
            // 首次安装连标签缓存都没有时，先把这块位置占住，数据回来不会整体下移
            TagRowSkeleton(
                modifier = Modifier.padding(
                    start = Dimens.screen, end = Dimens.screen, top = Dimens.sm, bottom = Dimens.md,
                ),
            )
        }

        if (tagManagerOpen) {
            TagManagerSheet(
                uiState = uiState,
                onDismiss = { tagManagerOpen = false },
                viewModel = viewModel,
            )
        }

        val skeleton = if (uiState.items.isEmpty() && uiState.loading) rememberShimmerProgress() else null
        PullToRefreshBox(
            isRefreshing = uiState.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(Dimens.gridMin),
                horizontalArrangement = Arrangement.spacedBy(Dimens.md),
                verticalArrangement = Arrangement.spacedBy(Dimens.md),
                contentPadding = PaddingValues(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.scrollEnd),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (skeleton != null) {
                    items(8, key = { "sk-$it" }, contentType = { "skeleton" }) {
                        PosterSkeleton(skeleton, modifier = Modifier.animateItem(placementSpec = null))
                    }
                }
                items(uiState.items, key = { "poster-${it.id}" }) { item ->
                    PosterItem(
                        title = item.title,
                        imageUrl = item.cover,
                        modifier = Modifier.animateItem(),
                        cornerBadge = item.rate.takeIf { it.isNotBlank() },
                        onClick = { onPickTitle(item.title) },
                    )
                }
                if (uiState.items.isNotEmpty() && uiState.loading && !uiState.refreshing) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                if (uiState.error != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(top = Dimens.xxl),
                        ) {
                            Text(
                                uiState.error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = viewModel::retry,
                                modifier = Modifier.padding(top = Dimens.sm),
                            ) { Text("重试") }
                        }
                    }
                }
            }
        }
    }
}

/** 标签还没落地时先占两行高度，避免首屏内容整体下移 */
@Composable
private fun TagRowSkeleton(modifier: Modifier = Modifier) {
    val progress = rememberShimmerProgress()
    val widths = listOf(48.dp, 60.dp, 72.dp, 60.dp)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                widths.forEach { width ->
                    Box(
                        modifier = Modifier
                            .size(width = width, height = 32.dp)
                            .shimmer(progress, RoundedCornerShape(Dimens.pillCorner)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.lg))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.lg, vertical = Dimens.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.md),
    ) {
        Icon(
            Icons.Outlined.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "影片名 / 演员 / 导演",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 标签管理：隐藏站点标签、增删自定义标签，按电影 / 剧集分别保存 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagManagerSheet(
    uiState: HomeUiState,
    onDismiss: () -> Unit,
    viewModel: HomeViewModel,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.lg)
                .padding(bottom = Dimens.xxl),
        ) {
            Text("标签管理", style = MaterialTheme.typography.titleMedium)
            Text(
                "隐藏的标签不再出现在首页；自定义标签按同名标签向站点取内容。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Dimens.xs, bottom = Dimens.lg),
            )

            Text("站点标签", style = MaterialTheme.typography.titleSmall)
            if (uiState.serverTags.isEmpty()) {
                Text(
                    "站点没有返回标签",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Dimens.sm),
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    modifier = Modifier.padding(top = Dimens.sm),
                ) {
                    uiState.serverTags.forEach { tag ->
                        val hidden = tag in uiState.hiddenTags
                        SelectChip(
                            label = tag,
                            selected = !hidden,
                            onClick = { viewModel.setTagHidden(tag, hidden) },
                        )
                    }
                }
            }

            Text("自定义标签", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Dimens.lg))
            if (uiState.customTags.isEmpty()) {
                Text(
                    "还没有添加",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Dimens.sm),
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    modifier = Modifier.padding(top = Dimens.sm),
                ) {
                    uiState.customTags.forEach { tag ->
                        InputChip(
                            selected = tag == uiState.activeTag,
                            onClick = { viewModel.setTag(tag) },
                            shape = RoundedCornerShape(Dimens.pillCorner),
                            colors = InputChipDefaults.inputChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            elevation = null,
                            border = null,
                            label = { Text(tag, style = MaterialTheme.typography.labelMedium) },
                            trailingIcon = {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "删除 $tag",
                                    modifier = Modifier.size(16.dp).clickable { viewModel.removeCustomTag(tag) },
                                )
                            },
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                modifier = Modifier.padding(top = Dimens.lg),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("标签名，如：悬疑") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { viewModel.addCustomTag(draft); draft = "" },
                    enabled = draft.isNotBlank(),
                ) { Text("添加") }
            }

            TextButton(onClick = viewModel::resetTags, modifier = Modifier.padding(top = Dimens.sm)) {
                Text("恢复默认")
            }
        }
    }
}
