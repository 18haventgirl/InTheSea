package com.ricebaby.video.ui

import android.net.Uri
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.navigation.NavHostController

internal enum class TabAction { Stay, Browse, Switch }

internal fun activeTab(route: String?, parent: String?): String? =
    if (route?.substringBefore('?') == "detail") parent else route

/** 详情沿用来源标签的选中态。重按该标签不应扮演返回键。 */
internal fun tabAction(route: String?, parent: String?, target: String, searching: Boolean): TabAction {
    if (route == null || route.substringBefore('?') == "video") return TabAction.Stay
    if (route == "home" && target == "home" && searching) return TabAction.Browse
    if (activeTab(route, parent) == target) return TabAction.Stay
    return if (target == "home") TabAction.Browse else TabAction.Switch
}

/** 动画期间离场页面仍保留在组合里，旧回调不能再操作新页面的返回栈。 */
internal fun NavHostController.acceptsInputFrom(owner: LifecycleOwner?): Boolean =
    owner != null && owner === currentBackStackEntry && owner.lifecycle.currentState == Lifecycle.State.RESUMED

/** 在新页可交互前开始的连点不能落到相同位置的选集、收藏或返回按钮上。 */
internal fun Modifier.guardNavigationTouches(transitioning: () -> Boolean) = pointerInput(transitioning) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (transitioning()) {
            down.consume()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

internal fun NavHostController.openDetail(owner: LifecycleOwner, handOff: () -> String?) {
    if (!acceptsInputFrom(owner)) return
    val key = handOff() ?: return
    navigate("detail?vid=${Uri.encode(key)}") { launchSingleTop = true }
}
