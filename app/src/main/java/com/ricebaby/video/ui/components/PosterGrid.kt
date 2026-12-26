package com.ricebaby.video.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens

internal const val PosterAspectRatio = 2f / 3f

// 下边缘穿过海报时逐渐淡出；落在片名、来源或行间距时，保留文字的原始对比度。
private fun LazyGridState.posterOverflow(): Float {
    if (!canScrollForward) return 0f
    val layout = layoutInfo
    val last = layout.visibleItemsInfo.lastOrNull() ?: return 0f
    val posterHeight = minOf(last.size.width / PosterAspectRatio, last.size.height.toFloat())
    return last.offset.y + posterHeight - layout.viewportEndOffset
}

// 默认 320 dp 可排三列。大字号优先给文字留宽度，也避免将窄屏放大成一张全宽海报。
private fun Density.posterCells() =
    GridCells.Adaptive((87.dp * fontScale.coerceAtLeast(1f)).coerceAtMost(136.dp))

// 首页首图需要提前知道跨列数。用网格本身的像素舍入规则，包含实际安全区和页边距。
internal fun Density.posterColumns(widthPx: Int): Int {
    val inner = (widthPx - Dimens.screen.roundToPx() * 2).coerceAtLeast(0)
    return with(posterCells()) { calculateCrossAxisCellSizes(inner, Dimens.gridGap.roundToPx()).size }
}

@Composable
internal fun PosterGrid(
    state: LazyGridState = rememberLazyGridState(),
    cells: GridCells = LocalDensity.current.posterCells(),
    loading: Boolean = false,
    content: LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        columns = cells,
        state = state,
        userScrollEnabled = !loading,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gridGap),
        verticalArrangement = Arrangement.spacedBy(Dimens.gridRowGap),
        contentPadding = PaddingValues(
            start = Dimens.screen, end = Dimens.screen, top = Dimens.xs, bottom = Dimens.lg,
        ),
        // 切换分类或删除收藏时，退场的海报也不能越过内容区遮住上方操作栏。
        modifier = Modifier.fillMaxSize().clipToBounds().fadeBottom { state.posterOverflow() },
        content = content,
    )
}
