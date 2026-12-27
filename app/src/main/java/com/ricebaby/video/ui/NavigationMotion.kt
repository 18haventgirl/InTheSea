package com.ricebaby.video.ui

import androidx.activity.BackEventCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset

private val detailSlide = tween<IntOffset>(260)
// 第一帧只显示旧页，动画开始时同步交换两层可见性。退出层在新页位移期间仍可能留在组合中。
private val arrive = fadeIn(snap())
private val hideOnExit = fadeOut(snap())

internal enum class NavigationMotion(val enter: EnterTransition, val exit: ExitTransition) {
    Instant(EnterTransition.None, ExitTransition.None),
    FromRight(1),
    FromLeft(-1),
    // 搜索和底栏切换只让新页面短距离入场，避免透明背景上同时读到两套文字。
    Search(arrive + slideInVertically(tween(190)) { it / 50 }, hideOnExit),
    SearchBack(arrive + slideInVertically(tween(190)) { -it / 50 }, hideOnExit),
    Tab(arrive + slideInHorizontally(tween(200)) { it / 24 }, hideOnExit),
    TabBack(arrive + slideInHorizontally(tween(200)) { -it / 24 }, hideOnExit),
    TabGesture(-1);

    // 详情和列表共用透明底。用同一进度、相反的整页偏移让两页边界始终相接，避免内容透叠。
    constructor(side: Int) : this(
        slideInHorizontally(detailSlide) { side * it },
        slideOutHorizontally(detailSlide) { -side * it },
    )
}

internal fun navigationMotion(
    from: String?,
    to: String?,
    back: Boolean = false,
    edge: Int? = null,
): NavigationMotion {
    val source = from?.substringBefore('?')
    val target = to?.substringBefore('?')
    return when {
        // 播放器 SurfaceView 是独立图层，任何进出方式都要同步换页。
        source == "video" || target == "video" -> NavigationMotion.Instant
        target == "detail" -> NavigationMotion.FromRight
        source == "detail" -> if (edge == BackEventCompat.EDGE_RIGHT) {
            NavigationMotion.FromRight
        } else {
            NavigationMotion.FromLeft
        }
        edge == BackEventCompat.EDGE_RIGHT -> NavigationMotion.FromRight
        edge != null -> NavigationMotion.TabGesture
        back -> NavigationMotion.TabBack
        else -> NavigationMotion.Tab
    }
}
