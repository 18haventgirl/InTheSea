package com.ricebaby.video.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ricebaby.video.ui.components.GlassTabs
import com.ricebaby.video.ui.components.SeaBackground
import com.ricebaby.video.ui.detail.DetailScreen
import com.ricebaby.video.ui.history.HistoryScreen
import com.ricebaby.video.ui.home.HomeScreen
import com.ricebaby.video.ui.theme.Dimens
import com.ricebaby.video.ui.unlock.BrandSplash
import com.ricebaby.video.ui.unlock.UnlockScreen
import com.ricebaby.video.ui.unlock.UnlockViewModel
import com.ricebaby.video.ui.watchlist.WatchlistScreen

private data class TopTab(val route: String, val label: String, val icon: ImageVector, val active: ImageVector)

private fun NavBackStackEntry.isPlayer() = destination.route?.substringBefore('?') == "video"

private fun AnimatedContentTransitionScope<NavBackStackEntry>.motion(
    back: Boolean = false,
    edge: Int? = null,
) = navigationMotion(initialState.destination.route, targetState.destination.route, back, edge)

private val topTabs = listOf(
    TopTab("home", "首页", Icons.Outlined.Home, Icons.Rounded.Home),
    TopTab("watchlist", "待看", Icons.Outlined.Bookmarks, Icons.Rounded.Bookmarks),
    TopTab("history", "历史", Icons.Outlined.History, Icons.Rounded.History),
)

@Composable
fun AppRoot(navController: NavHostController = rememberNavController()) {
    val unlockViewModel: UnlockViewModel = hiltViewModel()
    val unlockState by unlockViewModel.uiState.collectAsStateWithLifecycle()
    SeaBackground {
        when {
            !unlockState.resolved -> BrandSplash()
            !unlockState.unlocked -> UnlockScreen(unlockViewModel)
            else -> AppShell(navController)
        }
    }
}

@Composable
private fun NavigationDock(active: String?, onNavigate: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.lg, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassTabs(
            count = topTabs.size,
            selectedIndex = topTabs.indexOfFirst { it.route == active },
            onSelect = { onNavigate(topTabs[it].route) },
            modifier = Modifier.widthIn(max = Dimens.dockMax).fillMaxWidth(),
            dock = true,
        ) { index, selected ->
            val tab = topTabs[index]
            val label: @Composable () -> Unit = {
                Icon(if (selected) tab.active else tab.icon, null, Modifier.size(21.dp))
                Text(
                    tab.label, style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (LocalDensity.current.fontScale > 1.5f) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { label() }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) { label() }
            }
        }
    }
}

@Composable
private fun AppShell(navController: NavHostController) {
    val entry = navController.currentBackStackEntryAsState().value
    val visibleEntries by navController.visibleEntries.collectAsStateWithLifecycle()
    val currentRoute = entry?.destination?.route
    val parent = navController.previousBackStackEntry?.destination?.route
    var searching by rememberSaveable { mutableStateOf(false) }
    val onTab: (NavBackStackEntry?, String) -> Unit = select@{ from, target ->
        if (!navController.acceptsInputFrom(from)) return@select
        val source = from?.destination?.route
        val previous = navController.previousBackStackEntry?.destination?.route
        when (tabAction(source, previous, target, searching)) {
            TabAction.Stay -> return@select
            TabAction.Browse -> searching = false
            TabAction.Switch -> Unit
        }
        if (source == target) return@select
        // 只有真正切换标签时才丢弃详情，避免保存失效的详情页。系统返回仍然回到来源。
        if (source?.substringBefore('?') == "detail") navController.popBackStack()
        navController.navigate(target) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    // 播放器全屏时要连 Scaffold 的内衬一起去掉，否则状态栏那一侧会露出浅色容器背景
    var playerFullscreen by rememberSaveable { mutableStateOf(false) }
    val playing = entry?.isPlayer() == true
    val immersive = playerFullscreen && playing
    // 系统栏和刘海由外层避让。键盘只压缩搜索内容，不改变导航和转场容器的高度。
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    Scaffold(
        modifier = (if (immersive) Modifier else Modifier.systemBarsPadding().displayCutoutPadding()).guardNavigationTouches {
            navController.currentBackStackEntry?.lifecycle?.currentState != Lifecycle.State.RESUMED
        },
        containerColor = if (immersive) Color.Black else Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!playing) {
                // 键盘出现时保留底栏实测占位，但不放置按钮，避免动画期间跳高或误触。
                Box(Modifier.layout { measurable, constraints ->
                    val dock = measurable.measure(constraints)
                    layout(dock.width, dock.height) {
                        if (ime.getBottom(density) == 0) dock.placeRelative(0, 0)
                    }
                }.drawWithContent {
                    // 播放器仍在退场时，详情只预留底栏高度。
                    if (visibleEntries.none { it.isPlayer() }) drawContent()
                }) {
                    NavigationDock(activeTab(currentRoute, parent)) { onTab(entry, it) }
                }
            }
        },
    ) { innerPadding ->
        // 所有页面共用浮栏的实际高度，底部的透明边缘也不会点到背后的海报。
        NavHost(
            navController = navController,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).clipToBounds(),
            startDestination = "home",
            enterTransition = { motion().enter },
            exitTransition = { motion().exit },
            popEnterTransition = { motion(back = true).enter },
            popExitTransition = { motion(back = true).exit },
            predictivePopEnterTransition = { edge -> motion(back = true, edge = edge).enter },
            predictivePopExitTransition = { edge -> motion(back = true, edge = edge).exit },
        ) {
            composable("home") {
                HomeScreen(navController, searching = searching, onSearchChange = { searching = it })
            }
            composable("watchlist") { from ->
                WatchlistScreen(navController, onBrowse = { onTab(from, "home") })
            }
            composable("history") { from ->
                HistoryScreen(navController, onBrowse = { onTab(from, "home") })
            }
            composable(
                route = "detail?vid={vid}",
                arguments = listOf(
                    androidx.navigation.navArgument("vid") {
                        defaultValue = ""
                        type = androidx.navigation.NavType.StringType
                    },
                ),
            ) { DetailScreen(navController = navController) }
            composable(
                route = "video?vid={vid}&ep={ep}",
                arguments = listOf(
                    androidx.navigation.navArgument("vid") {
                        defaultValue = ""
                        type = androidx.navigation.NavType.StringType
                    },
                    androidx.navigation.navArgument("ep") {
                        defaultValue = "auto"
                        type = androidx.navigation.NavType.StringType
                    },
                ),
            ) {
                // 即便没有动画，NavHost 仍会短暂保留离场条目。详情出现的那一帧就移除整页，
                // 避免只隐藏视频后，黑色占位和下方文字还盖在透明的详情页上。
                if (transition.targetState == EnterExitState.Visible) {
                    com.ricebaby.video.player.VideoPlayerScreen(
                        navController = navController,
                        onFullscreenChange = { playerFullscreen = it },
                    )
                }
            }
        }
    }
}
