package com.ricebaby.video.ui.search

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.ricebaby.video.search.LineCheck
import com.ricebaby.video.ui.common.VideoCard
import com.ricebaby.video.ui.components.CenteredPanel
import com.ricebaby.video.ui.components.GlassButton
import com.ricebaby.video.ui.components.GlassIconButton
import com.ricebaby.video.ui.components.GlassSheet
import com.ricebaby.video.ui.components.PosterGrid
import com.ricebaby.video.ui.components.PosterSkeleton
import com.ricebaby.video.ui.components.SectionTitle
import com.ricebaby.video.ui.components.SelectChip
import com.ricebaby.video.ui.components.StatePanel
import com.ricebaby.video.ui.components.accentGlass
import com.ricebaby.video.ui.components.fadeScrollEdges
import com.ricebaby.video.ui.components.glass
import com.ricebaby.video.ui.components.rememberShimmerProgress
import com.ricebaby.video.ui.openDetail
import com.ricebaby.video.ui.theme.Dimens

@Composable
fun SearchPanel(
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val owner = LocalLifecycleOwner.current
    val initial = remember(viewModel) { viewModel.currentUiState() }
    val state by viewModel.uiState.collectAsStateWithLifecycle(initialValue = initial)
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val busy = state.phase == SearchPhase.Preparing || state.phase == SearchPhase.Streaming
    val submit: (String) -> Unit = { value ->
        if (value.isNotBlank()) {
            focus.clearFocus()
            keyboard?.hide()
            viewModel.submit(value)
        }
    }

    LaunchedEffect(state.message) {
        if (state.results.isNotEmpty()) state.message?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        if (viewModel.isEditing) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    Column(Modifier.widthIn(max = Dimens.pageMax).fillMaxSize().imePadding()) {
        SearchInput(
            query = state.query,
            focusRequester = focusRequester,
            onChange = viewModel::onQueryChange,
            onBack = { focus.clearFocus(); onBack() },
            onSubmit = { submit(state.query) },
        )
        if (state.phase == SearchPhase.Idle) {
            if (state.historyReady) {
                SearchHistory(state, onSubmit = submit, onClear = { viewModel.clearHistory() })
            }
            return@Column
        }
        when {
            busy -> SearchProgress(state.progress, viewModel::cancel)
            state.typeCounts.isNotEmpty() -> TypeFilters(state, viewModel::toggleTypeFilter, viewModel::clearFilters)
        }
        if (state.results.isEmpty() && !busy) {
            val failed = state.phase == SearchPhase.Failed
            CenteredPanel {
                StatePanel(
                    icon = if (failed) Icons.Outlined.CloudOff else Icons.Outlined.SearchOff,
                    title = when {
                        failed -> "搜索未完成"
                        state.hidden > 0 -> "暂时没有可用线路"
                        else -> "没有找到相关影片"
                    },
                    description = when {
                        failed -> state.message
                        state.hidden > 0 -> "已隐藏无法打开的播放入口，请稍后重试。"
                        else -> "试试更短的片名，或搜索演员和导演。"
                    },
                    action = if (failed || state.hidden > 0) "重新搜索" else "修改关键词",
                    onAction = {
                        if (failed || state.hidden > 0) submit(state.query) else {
                            focusRequester.requestFocus()
                            keyboard?.show()
                        }
                    },
                )
            }
            return@Column
        }
        val skeleton = if (busy && state.results.isEmpty()) rememberShimmerProgress() else null
        // 仅在更换关键词或筛选时重置滚动位置。流式排序和从详情返回都保留当前位置。
        key(state.query, state.selectedTypes) {
            val grid = rememberLazyGridState()
            LaunchedEffect(grid) {
                var newFilter = state.selectedTypes.isNotEmpty()
                snapshotFlow {
                    grid.layoutInfo.visibleItemsInfo.mapNotNull { (it.key as? String)?.takeIf { key -> ':' in key } }.toSet()
                }.collect { keys ->
                    viewModel.visibleResults(keys, grid.isScrollInProgress || newFilter)
                    if (keys.isNotEmpty()) newFilter = false
                }
            }
            // 已在顶部时展示新的第一项。滑动、筛选和从详情回到列表时保留用户的位置。
            DisposableEffect(grid, state.results.firstOrNull()?.key) {
                if (!grid.isScrollInProgress && grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0) {
                    grid.requestScrollToItem(0)
                }
                onDispose { }
            }
            PosterGrid(state = grid, loading = skeleton != null) {
                if (skeleton != null) {
                    items(36, key = { "sk-$it" }, contentType = { "skeleton" }) {
                        PosterSkeleton(skeleton, Modifier.animateItem(placementSpec = null))
                    }
                }
                items(state.results, key = { it.key }, contentType = { "result" }) { scored ->
                    VideoCard(
                        video = scored.item,
                        lineBadge = when (val check = scored.check) {
                            is LineCheck.Ready -> latencyText(check.millis)
                            LineCheck.Uncertain -> "待确认"
                            else -> if (scored.key in state.checking) "测速中" else null
                        },
                        // 搜索结束后测速仍可能连续换位或剔除线路，只让新增卡片淡入。
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(150), placementSpec = null, fadeOutSpec = null,
                        ),
                        isFavorite = scored.key in state.favoriteKeys,
                        onClick = {
                            focus.clearFocus()
                            navController.openDetail(owner) { viewModel.handOffToDetail(scored) }
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(scored.item) },
                    )
                }
            }
        }
    }
}

private fun latencyText(ms: Long): String =
    if (ms < 1000) "${ms}ms" else "${ms / 1000}.${ms % 1000 / 100}s"

@Composable
private fun SearchInput(
    query: String,
    focusRequester: FocusRequester,
    onChange: (String) -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        Modifier.padding(start = Dimens.sm, end = Dimens.screen, top = Dimens.xs, bottom = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回", onBack)
        Row(
            Modifier.weight(1f).glass().heightIn(min = Dimens.touch).padding(start = Dimens.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = query,
                onValueChange = onChange,
                modifier = Modifier.weight(1f).focusRequester(focusRequester)
                    .semantics { contentDescription = "搜索关键词" },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                singleLine = true,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                decorationBox = { field ->
                    Box(
                        Modifier.heightIn(min = Dimens.touch).padding(vertical = Dimens.sm),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                if (LocalDensity.current.fontScale > 1.55f) "搜索影片" else "搜索影片、演员或导演",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    }
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = {
                    onChange("")
                    focusRequester.requestFocus()
                    keyboard?.show()
                }) {
                    Icon(
                        Icons.Rounded.Cancel, "清空关键词", Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledIconButton(
                    onClick = onSubmit, enabled = query.isNotBlank(),
                    modifier = Modifier.padding(end = Dimens.xs),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color.Transparent, contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        Icons.Outlined.Search, "搜索", Modifier.size(40.dp)
                            .then(if (query.isNotBlank()) Modifier.accentGlass() else Modifier)
                            .padding(9.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchHistory(state: SearchUiState, onSubmit: (String) -> Unit, onClear: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Dimens.screen, end = Dimens.screen, bottom = Dimens.lg),
    ) {
        if (state.history.isEmpty()) {
            if (state.query.isBlank()) {
                StatePanel(Icons.Outlined.Search, "搜索影片", "输入关键词后，按键盘上的搜索键。")
            } else {
                TextButton(onClick = { onSubmit(state.query) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                    Text(
                        "搜索「${state.query.trim()}」", Modifier.padding(start = Dimens.sm),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("搜索历史", Modifier.weight(1f))
                TextButton(onClick = onClear) { Text("清空") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                state.history.forEach { item ->
                    SelectChip(item, selected = null) { onSubmit(item) }
                }
            }
        }
    }
}

@Composable
private fun TypeFilters(state: SearchUiState, onToggle: (String) -> Unit, onClear: () -> Unit) {
    val scroll = rememberLazyListState()
    var showAll by rememberSaveable(state.query) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = Dimens.screen, end = Dimens.screen),
        horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.selectedTypes.isEmpty()) {
            SelectChip("全部 ${state.results.size}", selected = true, onClick = onClear)
        } else {
            // 即便已勾选的类型滑出视口，也能看见筛选结果数并一键恢复全部。
            SelectChip(
                "${state.results.size} 项", selected = null, showClear = true, onClick = onClear,
                modifier = Modifier.semantics { contentDescription = "清除筛选，显示全部" },
            )
        }
        LazyRow(
            Modifier.weight(1f).fadeScrollEdges(scroll), state = scroll,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            items(state.typeCounts, key = { it.first }) { (name, count) ->
                SelectChip("$name $count", name in state.selectedTypes, showCheck = true) { onToggle(name) }
            }
        }
        if (state.typeCounts.size > 1) {
            GlassIconButton(Icons.Outlined.Tune, "展开全部筛选", onClick = { showAll = true })
        }
    }
    if (showAll) {
        TypeFilterSheet(state, onToggle, onClear, onDismiss = { showAll = false })
    }
}

@Composable
private fun TypeFilterSheet(
    state: SearchUiState,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.screen)
                .verticalScroll(rememberScrollState()).padding(bottom = Dimens.lg),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("类型筛选", Modifier.weight(1f))
                TextButton(onClick = onClear, enabled = state.selectedTypes.isNotEmpty()) { Text("清除筛选") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                state.typeCounts.forEach { (name, count) ->
                    SelectChip("$name $count", name in state.selectedTypes, showCheck = true) { onToggle(name) }
                }
            }
            GlassButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(top = Dimens.lg),
            ) { Text("查看 ${state.results.size} 项结果") }
        }
    }
}

@Composable
private fun SearchProgress(scanned: Pair<Int, Int>?, onCancel: () -> Unit) {
    val fraction = scanned?.let { (done, total) -> if (total > 0) done.toFloat() / total else null }
    Row(
        Modifier.fillMaxWidth().padding(start = Dimens.screen, end = Dimens.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(
                if (scanned == null) "正在准备资源…" else "正在检索  ${scanned.first} / ${scanned.second}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val track = Modifier.fillMaxWidth().height(3.dp)
            if (fraction == null) {
                LinearProgressIndicator(modifier = track, gapSize = 0.dp)
            } else {
                val progress = animateFloatAsState(fraction.coerceIn(0f, 1f), tween(200), label = "searchProgress")
                LinearProgressIndicator(
                    progress = { progress.value }, modifier = track, gapSize = 0.dp, drawStopIndicator = {},
                )
            }
        }
        TextButton(onClick = onCancel) { Text("取消") }
    }
}
