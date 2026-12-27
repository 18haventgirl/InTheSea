package com.ricebaby.video.ui.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens

/** 使用安全区内的实际宽度和缩放后的字号，玻璃外形与手指点击范围分别计算。 */
internal class HomeHeaderLayout(width: Dp, labelSize: Dp) {
    private val available = width - Dimens.screen - Dimens.md
    private val dockWidth = minOf(Dimens.dockMax, width - Dimens.lg * 2).coerceAtLeast(0.dp)
    private val tab = maxOf(50.dp, labelSize * 2 + 18.dp)
    val controlsWidth = minOf(tab * 2 + Dimens.xs + Dimens.touch, dockWidth)
    val surfaceSize = (labelSize + 22.dp).coerceIn(36.dp, 40.dp)
    val wordmarkWidth = if (width >= 600.dp) 144.dp else 132.dp
    val stacked = available - controlsWidth < 96.dp + Dimens.md
}
