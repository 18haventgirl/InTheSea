package com.ricebaby.video.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens
import kotlinx.coroutines.flow.collectLatest

@Composable
fun LineChipRow(
    lines: List<String>,
    selected: Int,
    lineKey: (Int) -> Any,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 测速会持续更新标签和排序，展开状态只跟随当前详情页。
    var expanded by rememberSaveable { mutableStateOf(false) }
    Layout(
        modifier = modifier.animateContentSize(tween(200)),
        content = {
            lines.forEachIndexed { index, name ->
                key(lineKey(index)) {
                    SelectChip(label = name, selected = index == selected, onClick = { onSelect(index) })
                }
            }
            Text("播放线路", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "收起" else "全部 ${lines.size} 条")
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
            }
        },
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = Dimens.xs.roundToPx()
        val chips = arrayOfNulls<Placeable>(lines.size)
        fun measure(index: Int) = chips[index] ?: children[index].measure(loose).also { chips[index] = it }
        val plan = lineRows(lines.size, selected, expanded, constraints.maxWidth, gap) { measure(it).width }
        val title = children[lines.size].measure(loose)
        val action = if (plan.hasMore) {
            children.last().measure(loose.copy(maxWidth = (loose.maxWidth - title.width).coerceAtLeast(0)))
        } else null
        val header = maxOf(title.height + gap, action?.height ?: 0)
        val heights = plan.rows.map { row -> row.maxOf { measure(it).height } }
        val height = (header + heights.sum()).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(constraints.maxWidth, height) {
            title.placeRelative(0, (header - title.height) / 2)
            action?.placeRelative(constraints.maxWidth - action.width, (header - action.height) / 2)
            var y = header
            plan.rows.forEachIndexed { index, row ->
                var x = 0
                row.forEach { id ->
                    val chip = checkNotNull(chips[id])
                    chip.placeRelative(x, y + (heights[index] - chip.height) / 2)
                    x += chip.width + gap
                }
                y += heights[index]
            }
        }
    }
}

/** 短剧保持单页，长剧只构建当前区间的按钮。区间始终使用原始下标。 */
internal fun episodeGroups(count: Int): List<IntRange> = when {
    count <= 0 -> emptyList()
    count <= 36 -> listOf(0 until count)
    else -> (0 until count step 24).map { it until minOf(it + 24, count) }
}

@Composable
fun EpisodeChipRow(
    episodes: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups = remember(episodes.size) { episodeGroups(episodes.size) }
    if (groups.size <= 1) {
        EpisodeButtons(episodes, episodes.indices, selected, onSelect, modifier)
        return
    }
    key(episodes.size) {
        var page by remember(selected) {
            mutableIntStateOf(groups.indexOfFirst { selected in it }.coerceAtLeast(0))
        }
        Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            PrimaryScrollableTabRow(
                selectedTabIndex = page,
                edgePadding = 0.dp,
                minTabWidth = 72.dp,
                containerColor = Color.Transparent,
            ) {
                groups.forEachIndexed { index, range ->
                    Tab(
                        selected = index == page,
                        onClick = { page = index },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = { Text("${range.first + 1}–${range.last + 1}", maxLines = 1) },
                    )
                }
            }
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(160)) + slideInHorizontally(tween(180)) { direction * it / 10 })
                        .togetherWith(fadeOut(tween(100)) + slideOutHorizontally(tween(120)) { -direction * it / 10 })
                },
                label = "episodeGroup",
            ) { index ->
                EpisodeButtons(episodes, groups[index], selected, onSelect)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeButtons(
    episodes: List<String>,
    range: IntRange,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        modifier = modifier,
    ) {
        for (index in range) {
            SelectChip(label = episodes[index], selected = index == selected, onClick = { onSelect(index) })
        }
    }
}

/** 固定管理入口，当前标签在切换电影、剧集与恢复页面时仍然可见。 */
@Composable
fun TagChipRow(
    tags: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
    buttonSize: Dp,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberLazyListState()
    val density = LocalDensity.current
    LaunchedEffect(tags, selected, density) {
        val index = tags.indexOf(selected)
        if (index < 0) return@LaunchedEffect
        val edge = with(density) { 22.dp.roundToPx() }
        // 只在视口宽度或选中项变化时定位，不跟随手指的横向浏览反复拉回。
        snapshotFlow { scroll.layoutInfo.viewportSize.width }.collectLatest { width ->
            if (width == 0) return@collectLatest
            val current = scroll.layoutInfo.visibleItemsInfo.firstOrNull { it.key == selected }
            val left = if (scroll.canScrollBackward) edge else 0
            val right = if (scroll.canScrollForward) width - edge else width
            if (current == null || current.offset < left || current.offset + current.size > right) {
                scroll.animateScrollToItem(index, -edge)
            }
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f).selectableGroup().fadeScrollEdges(scroll), state = scroll) {
            items(tags, key = { it }) { tag ->
                val active = tag == selected
                val indicator = animateFloatAsState(if (active) 1f else 0f, tween(180), label = "category")
                val accent = MaterialTheme.colorScheme.primary
                Box(
                    Modifier.widthIn(min = Dimens.touch).heightIn(min = Dimens.touch)
                        .clip(RoundedCornerShape(Dimens.md))
                        .selectable(active, role = Role.Tab) { onSelect(tag) }
                        .drawWithCache {
                            val span = 20.dp.toPx()
                            val start = (size.width - span) / 2
                            val stroke = Brush.horizontalGradient(
                                listOf(accent, Color(0xFF00BDE2)), startX = start, endX = start + span,
                            )
                            onDrawBehind {
                                val length = span * indicator.value
                                if (length > 0f) drawRoundRect(
                                    stroke, Offset((size.width - length) / 2, size.height - 6.dp.toPx()),
                                    Size(length, 3.dp.toPx()), CornerRadius(2.dp.toPx()),
                                )
                            }
                        }.padding(horizontal = Dimens.sm, vertical = Dimens.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tag, style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        GlassIconButton(Icons.Outlined.Tune, "标签管理", onManage, iconSize = 20.dp, surfaceSize = buttonSize)
    }
}
