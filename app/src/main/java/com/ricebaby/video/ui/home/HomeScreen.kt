package com.ricebaby.video.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.ricebaby.video.ui.components.GlassButton
import com.ricebaby.video.ui.components.GlassIconButton
import com.ricebaby.video.ui.components.GlassSheet
import com.ricebaby.video.ui.components.PosterGrid
import com.ricebaby.video.ui.components.PosterItem
import com.ricebaby.video.ui.components.PosterSkeleton
import com.ricebaby.video.ui.components.SectionTitle
import com.ricebaby.video.ui.components.SegmentedToggle
import com.ricebaby.video.ui.components.SelectChip
import com.ricebaby.video.ui.components.StatePanel
import com.ricebaby.video.ui.components.TagChipRow
import com.ricebaby.video.ui.components.glass
import com.ricebaby.video.ui.components.posterColumns
import com.ricebaby.video.ui.components.pressFeedback
import com.ricebaby.video.ui.components.rememberShimmerProgress
import com.ricebaby.video.ui.components.shimmer
import com.ricebaby.video.ui.guardNavigationTouches
import com.ricebaby.video.ui.search.SearchPanel
import com.ricebaby.video.ui.search.SearchViewModel
import com.ricebaby.video.ui.theme.Dimens
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavHostController,
    searching: Boolean,
    onSearchChange: (Boolean) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
    searchViewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 搜索与详情返回时保留位置，切换片单时同时重置滚动、顶栏和旧网格的退场动画。
    val (gridState, headerState) = key(uiState.isTv, uiState.activeTag) {
        rememberLazyGridState() to rememberTopAppBarState()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val searchState = rememberSaveableStateHolder()

    val nearEnd by remember(gridState) {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            uiState.items.isNotEmpty() && last >= 0 && last >= gridState.layoutInfo.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, uiState.canLoadMore, searching) {
        if (!searching && nearEnd && uiState.canLoadMore) viewModel.loadMore()
    }
    LaunchedEffect(uiState.notice) {
        uiState.notice?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeNotice()
        }
    }

    LaunchedEffect(searching) {
        if (!searching) searchViewModel.cancel()
    }
    val closeSearch = { onSearchChange(false) }
    BackHandler(enabled = searching, onBack = closeSearch)

    // 外层 AppRoot 的 Scaffold 已避让状态栏与底部导航；内层再算一次会顶出双倍留白
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        // 首页搜索入口与提交键在小屏上位置重叠，连点不能在转场中再次提交。
        val transition = updateTransition(searching, label = "homeSearch")
        val guard = if (transition.currentState != transition.targetState || transition.isRunning) {
            Modifier.guardNavigationTouches { true }
        } else Modifier
        transition.AnimatedContent(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize().padding(innerPadding).then(guard),
            transitionSpec = {
                val direction = if (targetState) 1 else -1
                (fadeIn(tween(180)) + slideInVertically(tween(220)) { direction * it / 24 })
                    .togetherWith(fadeOut(tween(110)) + slideOutVertically(tween(150)) { -direction * it / 32 })
            },
        ) { showSearch ->
            if (showSearch) {
                searchState.SaveableStateProvider("search") {
                    SearchPanel(
                        navController = navController,
                        snackbarHostState = snackbarHostState,
                        onBack = closeSearch,
                        viewModel = searchViewModel,
                    )
                }
            } else {
                BrowseFeed(
                    uiState = uiState,
                    viewModel = viewModel,
                    gridState = gridState,
                    headerState = headerState,
                    onSearchEntryClick = { onSearchChange(true) },
                    onPickTitle = { title ->
                        searchViewModel.submit(title)
                        onSearchChange(true)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseFeed(
    uiState: HomeUiState,
    viewModel: HomeViewModel,
    gridState: LazyGridState,
    headerState: TopAppBarState,
    onSearchEntryClick: () -> Unit,
    onPickTitle: (String) -> Unit,
) {
    var tagManagerOpen by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.widthIn(max = Dimens.pageMax).fillMaxSize()) {
        val columns = with(LocalDensity.current) { posterColumns(constraints.maxWidth) }
        // 以整页的可用高度为准，避免滚动中随顶栏尺寸反复切换首图布局。
        val compactHeight = when {
            columns != 3 || LocalDensity.current.fontScale > 1.1f -> null
            maxHeight < 560.dp -> 56.dp
            maxHeight < 640.dp -> 76.dp
            else -> null
        }
        val scrollableFeed = uiState.items.isNotEmpty() && !uiState.refreshing
        val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior(
            state = headerState,
            canScroll = {
                scrollableFeed && (gridState.canScrollForward || gridState.canScrollBackward || headerState.heightOffset < 0f)
            },
            snapAnimationSpec = tween(160),
        )
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().collapseHeader(headerState)) {
                BrowseHeader(uiState.isTv, viewModel::setType, onSearchEntryClick)
            }
            val tagModifier = Modifier.fillMaxWidth().padding(start = Dimens.sm, end = Dimens.md)
            if (uiState.tags.isEmpty() && uiState.serverTags.isEmpty() && uiState.loading) {
                TagRowSkeleton(tagModifier)
            } else {
                TagChipRow(
                    tags = uiState.tags,
                    selected = uiState.activeTag,
                    onSelect = viewModel::setTag,
                    onManage = { tagManagerOpen = true },
                    modifier = tagModifier,
                )
            }
            if (tagManagerOpen) {
                TagManagerSheet(uiState, onDismiss = { tagManagerOpen = false }, viewModel)
            }
            val skeleton = if (uiState.items.isEmpty() && uiState.loading) rememberShimmerProgress() else null
            PullToRefreshBox(
                isRefreshing = uiState.refreshing,
                onRefresh = viewModel::refresh,
                // 只有海报网格参与纵向联动，横向选择分类和标签管理不驱动顶栏。
                modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
            ) {
                PosterGrid(state = gridState, cells = GridCells.Fixed(columns), loading = skeleton != null) {
                    val first = uiState.items.firstOrNull()
                    if (first != null || skeleton != null) {
                        item(
                            key = first?.let { "feature-${it.id}" } ?: "loading-feature",
                            span = { GridItemSpan(featureSpan(maxLineSpan)) }, contentType = "feature",
                        ) {
                            FeaturePoster(
                                first, uiState.activeTag, columns, skeleton, onPickTitle,
                                compactHeight = compactHeight,
                                modifier = Modifier.animateItem(placementSpec = null, fadeOutSpec = null),
                            )
                        }
                    }
                    if (skeleton != null) {
                        items(columns * 5 - featureSpan(columns), key = { "sk-$it" }, contentType = { "skeleton" }) {
                            PosterSkeleton(skeleton, modifier = Modifier.animateItem(placementSpec = null, fadeOutSpec = null))
                        }
                    }
                    items(
                        count = (uiState.items.size - 1).coerceAtLeast(0),
                        key = { "poster-${uiState.items[it + 1].id}" }, contentType = { "poster" },
                    ) { index ->
                        val item = uiState.items[index + 1]
                        PosterItem(
                            title = item.title,
                            imageUrl = item.cover,
                            modifier = Modifier.animateItem(placementSpec = null, fadeOutSpec = null),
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
                    if (!uiState.loading && uiState.items.isEmpty() && uiState.activeTag.isNotBlank() && uiState.error == null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            StatePanel(
                                Icons.Outlined.Movie, "这个标签下暂时没有内容",
                                "可以切换标签，或直接搜索影片。", action = "搜索影片", onAction = onSearchEntryClick,
                            )
                        }
                    }
                    if (uiState.error != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            val manage = uiState.tags.isEmpty() && uiState.serverTags.isNotEmpty()
                            if (uiState.items.isEmpty()) {
                                StatePanel(
                                    if (manage) Icons.Outlined.Tune else Icons.Outlined.CloudOff,
                                    title = uiState.error,
                                    description = if (manage) "在管理中添加或恢复标签。" else null,
                                    action = if (manage) "管理标签" else "重试",
                                    onAction = { if (manage) tagManagerOpen = true else viewModel.retry() },
                                )
                            } else {
                                Row(
                                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(uiState.error, style = MaterialTheme.typography.bodyMedium)
                                    TextButton(onClick = viewModel::retry) { Text("重试") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// 只在布局阶段读位移。按原高度测量再裁去收起的部分，分类栏和网格同步占用腾出的空间。
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.collapseHeader(state: TopAppBarState): Modifier =
    clipToBounds().layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val dy = state.heightOffset.roundToInt().coerceIn(-child.height, 0)
        val visible = child.height + dy
        layout(child.width, visible) {
            // 完全收起时不放置子项，避免无障碍焦点仍能命中状态栏背后的搜索按钮。
            if (visible > 0) {
                child.placeRelativeWithLayer(0, dy) {
                    alpha = (visible * 1.6f / child.height).coerceAtMost(1f)
                }
            }
        }
    }.onSizeChanged { size ->
        val fraction = state.collapsedFraction.coerceIn(0f, 1f)
        state.heightOffsetLimit = -size.height.toFloat()
        state.heightOffset = state.heightOffsetLimit * fraction
    }

@Composable
private fun BrowseHeader(isTv: Boolean, onType: (Boolean) -> Unit, onSearch: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Dimens.screen).padding(top = 2.dp)) {
        val available = maxWidth
        val wide = available >= 600.dp
        val fontScale = LocalDensity.current.fontScale
        val largeType = fontScale > 1.3f
        val compact = !wide && fontScale <= 1.25f && available >= 282.dp
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HomeWordmark(
                    Modifier.weight(1f).wrapContentWidth(Alignment.Start)
                        .size(if (wide) 144.dp else 132.dp, if (wide) 48.dp else 44.dp),
                )
                if (wide) SearchEntry(onSearch, Modifier.weight(1.5f))
                SegmentedToggle(
                    options = listOf("电影", "剧集"),
                    selectedIndex = if (isTv) 1 else 0,
                    onSelect = { onType(it == 1) },
                    modifier = Modifier.width(when {
                        largeType -> 152.dp
                        compact -> 116.dp
                        else -> 136.dp
                    }),
                )
                if (compact) {
                    GlassIconButton(Icons.Outlined.Search, "搜索影片、演员或导演", onSearch, iconSize = 23.dp)
                }
            }
            if (!wide && !compact) SearchEntry(onSearch, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TagRowSkeleton(modifier: Modifier = Modifier) {
    val progress = rememberShimmerProgress()
    Row(
        modifier.height(Dimens.touch).padding(horizontal = Dimens.sm),
        horizontalArrangement = Arrangement.spacedBy(Dimens.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(5) {
            Box(Modifier.weight(1f).height(20.dp).shimmer(progress))
        }
    }
}

@Composable
private fun SearchEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.pressFeedback(source).glass()
            .clickable(source, ripple(), role = Role.Button, onClickLabel = "搜索", onClick = onClick)
            .heightIn(min = Dimens.touch).padding(horizontal = Dimens.lg, vertical = Dimens.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Search, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (LocalDensity.current.fontScale > 1.55f) "搜索影片" else "搜索影片、演员或导演",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 标签的显隐与自定义列表仍由原 ViewModel 按电影、剧集分别保存。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagManagerSheet(
    uiState: HomeUiState,
    onDismiss: () -> Unit,
    viewModel: HomeViewModel,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    GlassSheet(onDismiss) {
        // 弹层有独立的窗口和输入焦点，必须在这里取得控制器。
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val addTag = {
            if (draft.isNotBlank()) {
                viewModel.addCustomTag(draft)
                draft = ""
                focus.clearFocus()
                keyboard?.hide()
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.screen)
                .verticalScroll(rememberScrollState()).padding(bottom = Dimens.xl),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (uiState.isTv) "剧集标签" else "电影标签",
                    Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = onDismiss) { Text("完成", style = MaterialTheme.typography.titleMedium) }
            }
            Text(
                "勾选要在首页显示的标签，修改会自动保存。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = Dimens.xl),
            )
            SectionTitle("站点标签")
            if (uiState.serverTags.isEmpty()) {
                Text(
                    "站点没有返回标签", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Dimens.sm),
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    modifier = Modifier.padding(top = Dimens.xs),
                ) {
                    uiState.serverTags.forEach { tag ->
                        val visible = tag !in uiState.hiddenTags
                        SelectChip(tag, visible, showCheck = true) { viewModel.setTagHidden(tag, visible) }
                    }
                }
            }
            SectionTitle("自定义标签", Modifier.padding(top = Dimens.lg))
            Text(
                "按标签名称从站点获取影片。", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Dimens.xs),
            )
            if (uiState.customTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                    modifier = Modifier.padding(top = Dimens.md),
                ) {
                    uiState.customTags.forEach { tag ->
                        val active = tag == uiState.activeTag
                        Row(
                            Modifier.glass(tinted = active),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.weight(1f, fill = false).heightIn(min = Dimens.touch)
                                    .clickable { viewModel.setTag(tag) }.padding(start = Dimens.lg, end = Dimens.sm),
                                contentAlignment = Alignment.Center,
                            ) { Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            IconButton(onClick = { viewModel.removeCustomTag(tag) }) {
                                Icon(Icons.Outlined.Close, "删除 $tag", Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                modifier = Modifier.padding(top = Dimens.md),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("标签名") },
                    singleLine = true,
                    shape = RoundedCornerShape(Dimens.lg),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addTag() }),
                    modifier = Modifier.weight(1f),
                )
                GlassButton(onClick = addTag, enabled = draft.isNotBlank()) { Text("添加") }
            }
            TextButton(onClick = viewModel::resetTags, modifier = Modifier.padding(top = Dimens.sm)) {
                Text("恢复默认")
            }
        }
    }
}
