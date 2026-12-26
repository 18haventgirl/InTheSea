package com.ricebaby.video.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens

/** 「管理」入口与选中胶囊等高。 */
private val ChipHeight = 32.dp

/** 行间距与列间距统一 4dp：胶囊本身已无触控死带，再留空白就散了 */
private val ChipVerticalGap = 4.dp

/** 按实际测量宽度换行。第三行确实存在时才放置展开按钮，折叠时不测量后续行。 */
@Composable
internal fun CollapsibleChipRow(
    expandLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable(expandLabel) { mutableStateOf(false) }
    Layout(
        modifier = modifier.animateContentSize(tween(200)),
        content = {
            content()
            Text(
                if (expanded) "收起" else expandLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(Dimens.sm))
                    .clickable { expanded = !expanded }
                    .padding(Dimens.xs),
            )
        },
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = Dimens.xs.roundToPx()
        val rows = mutableListOf<MutableList<Placeable>>()
        var used = 0
        var overflow = false
        for (i in 0 until children.lastIndex) {
            val chip = children[i].measure(loose)
            if (rows.isEmpty() || used + chip.width > constraints.maxWidth) {
                if (rows.size == 2) overflow = true
                if (overflow && !expanded) break
                rows.add(mutableListOf())
                used = 0
            }
            rows.last().add(chip)
            used += chip.width + gap
        }
        if (overflow) rows.add(mutableListOf(children.last().measure(loose)))
        val heights = rows.map { row -> row.maxOf { it.height } }
        val height = heights.sum() + gap * (rows.size - 1).coerceAtLeast(0)
        layout(constraints.maxWidth, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var y = 0
            rows.forEachIndexed { index, row ->
                var x = 0
                row.forEach { chip ->
                    chip.placeRelative(x, y + (heights[index] - chip.height) / 2)
                    x += chip.width + gap
                }
                y += heights[index] + gap
            }
        }
    }
}

@Composable
fun LineChipRow(
    lines: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    CollapsibleChipRow("展开全部 ${lines.size} 条线路", modifier) {
        lines.forEachIndexed { index, name ->
            SelectChip(label = name, selected = index == selected, onClick = { onSelect(index) })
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
        verticalArrangement = Arrangement.spacedBy(ChipVerticalGap),
        modifier = modifier,
    ) {
        for (index in range) {
            SelectChip(label = episodes[index], selected = index == selected, onClick = { onSelect(index) })
        }
    }
}

/**
 * 首页标签行：标签与「管理」排在同一条 FlowRow 里，
 * 否则管理按钮会被并排的 Column 顶到行首，跟标签不在同一水平线上。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChipRow(
    tags: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalArrangement = Arrangement.spacedBy(ChipVerticalGap),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        tags.forEach { tag ->
            SelectChip(label = tag, selected = tag == selected, onClick = { onSelect(tag) })
        }
        Box(
            modifier = Modifier
                .height(ChipHeight)
                .clip(RoundedCornerShape(Dimens.pillCorner))
                .clickable(onClick = onManage)
                .padding(horizontal = Dimens.sm),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    "管理",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
