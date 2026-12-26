package com.ricebaby.video.player

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.GestureCancellationException
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.graphics.drawable.toDrawable
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavHostController
import com.ricebaby.video.ui.components.EpisodeChipRow
import com.ricebaby.video.ui.theme.Dimens
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class PlaybackFailure(val label: String) {
    Stream("播放失败"), Stall("线路卡顿"),
}

private val SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    navController: NavHostController,
    onFullscreenChange: (Boolean) -> Unit = {},
    viewModel: VideoPlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findActivity()

    var fullscreen by remember { mutableStateOf(false) }
    var inPip by remember(activity) { mutableStateOf(activity?.isInPictureInPictureMode == true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<PlaybackFailure?>(null) }
    var seeking by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }

    // 滑动手势：0 未识别 / 1 横向调进度 / 2 纵向调亮度音量
    var dragAxis by remember { mutableIntStateOf(0) }
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragStartY by remember { mutableFloatStateOf(0f) }
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }
    var seekBaseMs by remember { mutableLongStateOf(0L) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var hudKind by remember { mutableIntStateOf(0) } // 1 亮度 2 音量 3 进度 4 快进 5 快退
    var hudValue by remember { mutableFloatStateOf(0f) }
    // 手势/长按进行期间浮层常驻；音量与亮度各自在手势内浮点累加，保证跟手且两侧同曲线
    var gestureActive by remember { mutableStateOf(false) }
    var gestureVolume by remember { mutableFloatStateOf(0f) }
    var gestureBrightness by remember { mutableFloatStateOf(0.5f) }
    val pressScope = rememberCoroutineScope()

    val player = remember { viewModel.createPlayer() }

    fun captureProgress() {
        val token = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        viewModel.updateProgress(token, player.currentPosition, player.duration)
        viewModel.persistProgress()
    }

    fun togglePlayback() {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
        if (player.isPlaying) player.pause() else player.play()
    }

    DisposableEffect(player) {
        val originalBrightness = activity?.window?.attributes?.screenBrightness
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    controlsVisible = true
                    captureProgress()
                }
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) captureProgress()
            }
            override fun onPlayerError(error: PlaybackException) {
                playbackError = PlaybackFailure.Stream
                controlsVisible = true
            }
        }
        player.addListener(listener)
        onDispose {
            captureProgress()
            player.removeListener(listener)
            activity?.window?.let { window ->
                window.attributes = window.attributes.apply {
                    screenBrightness = originalBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
            player.release()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isInPictureInPictureMode != true) player.pause()
    }

    // 订阅小窗状态，避免每 400ms 跨进程轮询一次。
    DisposableEffect(activity) {
        val host = activity as? ComponentActivity
        val listener = Consumer<PictureInPictureModeChangedInfo> { inPip = it.isInPictureInPictureMode }
        host?.addOnPictureInPictureModeChangedListener(listener)
        onDispose { host?.removeOnPictureInPictureModeChangedListener(listener) }
    }

    LaunchedEffect(hudKind, gestureActive) {
        if (hudKind != 0 && !gestureActive) {
            delay(700)
            hudKind = 0
        }
    }

    // 用媒体编号隔离进度、看门狗和延迟换线，避免上一集的回调污染下一集。
    LaunchedEffect(state.streamUrl, state.playbackToken) {
        val token = state.playbackToken
        val url = state.streamUrl
        playbackError = null
        toast = null
        seeking = false
        positionMs = 0L
        durationMs = 0L
        if (url == null) {
            player.stop()
            player.clearMediaItems()
            return@LaunchedEffect
        }
        val item = MediaItem.Builder()
            .setMediaId(token.toString())
            .setUri(url)
            .apply { state.streamMimeType?.let { setMimeType(it) } }
            .build()
        player.setMediaItem(item, state.resumePositionMs)
        player.prepare()
        if (state.resumePositionMs > 1000) toast = "已从上次位置继续播放"
        player.playWhenReady = true

        val tracker = StallTracker()
        var lastPersistAt = SystemClock.elapsedRealtime()
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val position = player.currentPosition
            val duration = player.duration.coerceAtLeast(0L)
            positionMs = position
            durationMs = duration
            viewModel.updateProgress(token, position, duration)
            if (duration > 0 && player.isPlaying && now - lastPersistAt >= 10_000) {
                lastPersistAt = now
                viewModel.persistProgress()
            }
            val advancing = player.playWhenReady && (player.isPlaying || buffering) && !gestureActive
            if (tracker.stalled(now, position, advancing) && playbackError == null) {
                playbackError = PlaybackFailure.Stall
                controlsVisible = true
            }
            delay(if (controlsVisible) 500 else 1_000)
        }
    }

    val hasNextLine = state.activeLine < state.lines.lastIndex
    LaunchedEffect(playbackError, state.playbackToken, state.loading) {
        if (playbackError == null || state.loading) return@LaunchedEffect
        val position = player.currentPosition
        delay(1200)
        if (playbackError == PlaybackFailure.Stall && (player.currentPosition != position || !player.playWhenReady ||
                player.playbackState == Player.STATE_ENDED)) {
            playbackError = null
        } else if (hasNextLine) {
            viewModel.switchLine(state.activeLine + 1)
        } else {
            player.pause()
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, speedMenuOpen, seeking, gestureActive) {
        if (controlsVisible && isPlaying && !speedMenuOpen && !seeking && !gestureActive) {
            delay(3500)
            controlsVisible = false
        }
    }
    LaunchedEffect(toast) {
        if (toast != null) { delay(2200); toast = null }
    }

    // 全屏方向、刘海与系统栏：必须在退出全屏**和**离开播放页时还原，否则从全屏直接返回
    // 会把 Activity 永久留在横屏，上层页面全部跟着横过来
    LaunchedEffect(fullscreen) { onFullscreenChange(fullscreen) }
    DisposableEffect(fullscreen) {
        val window = activity?.window
        val previousWindowBg = window?.decorView?.background
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousBehavior = controller?.systemBarsBehavior
        if (fullscreen) {
            // 用 LANDSCAPE 而非 SENSOR_*/USER_*：关闭自动旋转时后两者会被系统降级为竖屏，
            // 点全屏没反应；LANDSCAPE 是硬性请求，任何旋转设置下都生效
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            window?.setCutoutMode(extend = true)
            // 状态栏/摄像头一侧露出的是**窗口背景**（浅色主题下就是一条白边），decor 视图盖不住它
            window?.decorView?.setBackgroundColor(android.graphics.Color.BLACK)
            window?.setBackgroundDrawable(android.graphics.Color.BLACK.toDrawable())
            // 旧版三键导航下，普通轻触会唤回系统栏并遮住右上角小窗和右下角退出按钮。
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            // 还原成 PORTRAIT 而不是 UNSPECIFIED：关闭自动旋转时后者会保持当前（横屏）不转回来
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            window?.setCutoutMode(extend = false)
            window?.decorView?.background = previousWindowBg
            if (previousWindowBg != null) window.setBackgroundDrawable(previousWindowBg)
            if (previousBehavior != null) controller.systemBarsBehavior = previousBehavior
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // 全屏时系统返回先回到竖屏继续播放，不直接退出播放页
    BackHandler(enabled = fullscreen) { fullscreen = false }

    // 系统用画面在窗口中的位置做小窗过渡，避免把下方详情和选集一起缩进去。
    val videoBounds = remember { Rect() }
    fun enterPip() {
        if (activity == null || !activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            toast = "当前设备不支持小窗播放"
            return
        }
        val params = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .apply { if (!videoBounds.isEmpty) setSourceRectHint(videoBounds) }
            .build()
        val entered = try {
            activity.enterPictureInPictureMode(params)
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (entered) fullscreen = false else toast = "暂时无法开启小窗，请检查系统设置"
    }

    val fullscreenModifier = if (fullscreen || inPip) {
        Modifier.fillMaxSize()
    } else {
        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
    }.background(Color.Black)

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Box(modifier = fullscreenModifier.pointerInput(Unit) {
            val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
            detectTapGestures(
                onTap = {
                    if (inPip) {
                        togglePlayback()
                    } else {
                        controlsVisible = !controlsVisible
                    }
                },
                onDoubleTap = {
                    togglePlayback()
                    controlsVisible = true
                },
                onPress = { offset ->
                    // PressGestureScope 只暴露 awaitRelease，长按判定与按住循环自己搭
                    val left = offset.x < size.width / 2
                    val previousSpeed = player.playbackParameters.speed
                    val resumeOnRelease = player.playWhenReady
                    var holding = false
                    val hold = pressScope.launch {
                        delay(longPressTimeoutMs)
                        holding = true
                        gestureActive = true
                        controlsVisible = false
                        if (left) {
                            // Media3 的 PlaybackParameters 要求 speed>0，倒放做不到：
                            // 按住期间暂停并按 2x 速率持续回退进度，松手从该位置恢复播放
                            hudKind = 5
                            player.pause()
                            val baseMs = player.currentPosition
                            val startMs = android.os.SystemClock.elapsedRealtime()
                            seekPreviewMs = baseMs
                            while (true) {
                                val back = (android.os.SystemClock.elapsedRealtime() - startMs) * 2
                                seekPreviewMs = (baseMs - back).coerceAtLeast(0L)
                                player.seekTo(seekPreviewMs)
                                hudValue = if (durationMs > 0) seekPreviewMs.toFloat() / durationMs else 0f
                                delay(120)
                            }
                        } else {
                            hudKind = 4
                            player.setPlaybackSpeed(2f)
                        }
                    }
                    try {
                        awaitRelease()
                    } catch (_: GestureCancellationException) {
                        // 横向/纵向拖拽接管了这次按压
                    } finally {
                        hold.cancel()
                        if (holding) {
                            if (left) player.playWhenReady = resumeOnRelease
                            else player.setPlaybackSpeed(previousSpeed)
                            gestureActive = false
                            hudKind = 0
                        }
                    }
                },
            )
        }.pointerInput(Unit) {
            val audio = context.getSystemService(AudioManager::class.java)
            detectDragGestures(
                onDragStart = { offset ->
                    dragAxis = 0
                    dragAccumX = 0f
                    dragAccumY = 0f
                    dragStartX = offset.x
                    dragStartY = offset.y
                    seekBaseMs = player.currentPosition
                    seekPreviewMs = seekBaseMs
                    gestureActive = true
                    val max = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                    gestureVolume = if (max > 0) {
                        (audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / max
                    } else 0f
                    gestureBrightness = activity?.window?.attributes?.screenBrightness
                        ?.takeIf { it >= 0f } ?: 0.5f
                },
                onDragEnd = {
                    if (dragAxis == 1 && durationMs > 0) player.seekTo(seekPreviewMs)
                    dragAxis = 0
                    gestureActive = false
                },
                onDragCancel = {
                    dragAxis = 0
                    gestureActive = false
                },
            ) { change, drag ->
                dragAccumX += drag.x
                dragAccumY += drag.y
                if (dragAxis == 0) {
                    // 起手方向决定手势：横向拖=调进度，纵向拖=左半屏亮度 / 右半屏音量
                    if (max(kotlin.math.abs(dragAccumX), kotlin.math.abs(dragAccumY)) <
                        viewConfiguration.touchSlop * 2
                    ) return@detectDragGestures
                    dragAxis = if (kotlin.math.abs(dragAccumX) > kotlin.math.abs(dragAccumY)) 1 else 2
                }
                when (dragAxis) {
                    1 -> {
                        if (durationMs <= 0) return@detectDragGestures
                        seekPreviewMs = (seekBaseMs + dragAccumX / size.width * durationMs)
                            .toLong().coerceIn(0L, durationMs)
                        hudKind = 3
                    }
                    2 -> {
                        val step = (dragStartY - change.position.y) / size.height
                        dragStartY = change.position.y
                        if (dragStartX < size.width / 2) {
                            val lp = activity?.window?.attributes ?: return@detectDragGestures
                            gestureBrightness = (gestureBrightness + step).coerceIn(0.01f, 1f)
                            lp.screenBrightness = gestureBrightness
                            activity.window.attributes = lp
                            hudKind = 1
                            hudValue = gestureBrightness
                        } else {
                            val max = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                            gestureVolume = (gestureVolume + step).coerceIn(0f, 1f)
                            if (max > 0) {
                                // 增量在小数里累加，落到系统音量时才取整格：小幅滑动也会动
                                audio?.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    (gestureVolume * max).roundToInt(),
                                    0,
                                )
                            }
                            hudKind = 2
                            hudValue = gestureVolume
                        }
                    }
                }
            }
        }) {
            // 切集只替换 MediaItem，复用同一张视频 Surface。
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setEnableComposeSurfaceSyncWorkaround(true)
                    }
                },
                update = {
                    it.player = player
                    it.keepScreenOn = isPlaying || (buffering && player.playWhenReady)
                },
                onRelease = {
                    it.keepScreenOn = false
                    it.player = null
                },
                modifier = Modifier.fillMaxSize().onGloballyPositioned {
                    val bounds = it.boundsInWindow()
                    videoBounds.set(
                        bounds.left.roundToInt(), bounds.top.roundToInt(),
                        bounds.right.roundToInt(), bounds.bottom.roundToInt(),
                    )
                },
            )

            // 中央播放/暂停大按钮
            androidx.compose.animation.AnimatedVisibility(
                visible = !isPlaying && !buffering && !state.loading && controlsVisible && !inPip &&
                    state.streamUrl != null && playbackError == null && hudKind == 0,
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.86f),
                exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.94f),
            ) {
                IconButton(
                    onClick = ::togglePlayback,
                    modifier = Modifier.size(56.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }

            // 手势反馈浮层：进行中常驻，抬手后短暂停留再消失
            AnimatedContent(
                targetState = if (inPip) 0 else hudKind,
                modifier = Modifier.align(Alignment.Center),
                transitionSpec = {
                    ((fadeIn(tween(100)) + scaleIn(tween(130), initialScale = 0.94f))
                        .togetherWith(fadeOut(tween(100)))).using(null)
                },
                contentAlignment = Alignment.Center,
                label = "gestureHud",
            ) { kind ->
                if (kind == 0) return@AnimatedContent
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.md))
                        .background(Color.Black.copy(alpha = 0.66f))
                        .padding(horizontal = Dimens.xl, vertical = Dimens.md),
                ) {
                    val (icon, label, ratio) = when (kind) {
                        1 -> Triple(
                            Icons.Outlined.BrightnessHigh,
                            "亮度 ${(hudValue * 100).toInt()}%",
                            hudValue,
                        )
                        2 -> Triple(
                            Icons.AutoMirrored.Outlined.VolumeUp,
                            "音量 ${(hudValue * 100).toInt()}%",
                            hudValue,
                        )
                        4 -> Triple(
                            Icons.Filled.FastForward,
                            "快进 2x",
                            0f,
                        )
                        5 -> Triple(
                            Icons.Filled.FastRewind,
                            "快退 ${fmt(seekPreviewMs)}",
                            if (durationMs > 0) seekPreviewMs.toFloat() / durationMs else 0f,
                        )
                        else -> Triple(
                            if (seekPreviewMs < seekBaseMs) Icons.Filled.Replay10 else Icons.Filled.Forward10,
                            "${fmt(seekPreviewMs)} / ${fmt(durationMs)}",
                            if (durationMs > 0) seekPreviewMs.toFloat() / durationMs else 0f,
                        )
                    }
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(top = Dimens.xs),
                    )
                    // 长按快进/快退只需要读出方向与时间，条没意义；亮度音量保留条但去掉末端小白点
                    if (kind != 4 && kind != 5) {
                        LinearProgressIndicator(
                            progress = { ratio.coerceIn(0f, 1f) },
                            modifier = Modifier.padding(top = Dimens.sm).width(112.dp),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.28f),
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    }
                }
            }

            // 顶部栏：外层 Scaffold 已避让状态栏，这里再加 systemBarsPadding 会把整行压到画面中间
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !inPip,
                modifier = Modifier.align(Alignment.TopStart),
                enter = fadeIn(tween(160)) + slideInVertically(tween(190)) { -it / 4 },
                exit = fadeOut(tween(120)) + slideOutVertically(tween(150)) { -it / 4 },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                        .then(if (fullscreen) Modifier.cutoutSafePadding() else Modifier)
                        .padding(start = Dimens.sm, end = Dimens.sm, top = Dimens.xs, bottom = Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlButton(
                        onClick = {
                            if (fullscreen) {
                                // 全屏时左上角与返回键都表示"回到竖屏继续播放"，再按一次才离开播放页
                                fullscreen = false
                            } else {
                                navController.popBackStack()
                            }
                        },
                        contentDescription = if (fullscreen) "退出全屏" else "返回",
                        icon = if (fullscreen) Icons.Outlined.FullscreenExit
                        else Icons.AutoMirrored.Outlined.ArrowBack,
                    )
                    Text(
                        buildString {
                            append(state.title)
                            if (!fullscreen && state.episodes.isNotEmpty()) {
                                append(" · ").append(state.episodes.getOrNull(state.selectedEpisode)?.name.orEmpty())
                            }
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    ControlButton(
                        onClick = viewModel::toggleFavorite,
                        contentDescription = if (state.isFavorite) "取消收藏" else "收藏",
                        icon = if (state.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        tint = if (state.isFavorite) MaterialTheme.colorScheme.tertiary else Color.White,
                    )
                    ControlButton(
                        onClick = { enterPip() },
                        contentDescription = "小窗",
                        icon = Icons.Outlined.PictureInPictureAlt,
                    )
                }
            }

            // 底部控制条：同样不再叠加 systemBarsPadding，控制层贴着画面底边
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !inPip,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(160)) + slideInVertically(tween(190)) { it / 5 },
                exit = fadeOut(tween(120)) + slideOutVertically(tween(150)) { it / 5 },
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
                        .then(if (fullscreen) Modifier.cutoutSafePadding() else Modifier)
                        .padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                ) {
                    var seekFraction by remember { mutableFloatStateOf(0f) }
                    val shownFraction = (
                        if (seeking) seekFraction else if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
                    ).coerceIn(0f, 1f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            fmt((shownFraction * durationMs).toLong()),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                        SeekBar(
                            fraction = shownFraction,
                            expanded = seeking,
                            modifier = Modifier.weight(1f).padding(horizontal = Dimens.md),
                            onDrag = { fraction ->
                                if (!seeking) seekBaseMs = player.currentPosition
                                seeking = true
                                gestureActive = true
                                seekFraction = fraction
                                seekPreviewMs = (fraction * durationMs).toLong()
                                hudKind = 3
                            },
                            onCommit = { fraction ->
                                if (durationMs > 0) {
                                    positionMs = (fraction * durationMs).toLong()
                                    player.seekTo(positionMs)
                                }
                                seeking = false
                                gestureActive = false
                            },
                            onCancel = {
                                seeking = false
                                gestureActive = false
                                hudKind = 0
                            },
                        )
                        Text(
                            if (durationMs > 0) fmt(durationMs) else "--:--",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ControlButton(
                            onClick = ::togglePlayback,
                            contentDescription = if (isPlaying) "暂停" else "播放",
                            icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        )
                        ControlButton(
                            onClick = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) },
                            contentDescription = "快退 10 秒",
                            icon = Icons.Filled.Replay10,
                        )
                        ControlButton(
                            onClick = { player.seekTo(player.currentPosition + 10_000) },
                            contentDescription = "快进 10 秒",
                            icon = Icons.Filled.Forward10,
                        )
                        Spacer(Modifier.weight(1f))
                        Box {
                            ControlButton(
                                onClick = { speedMenuOpen = true },
                                contentDescription = "倍速",
                                icon = Icons.Outlined.Speed,
                            )
                            if (speed != 1f) {
                                Text(
                                    "${speed}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = speedMenuOpen,
                                onDismissRequest = { speedMenuOpen = false },
                                containerColor = MaterialTheme.colorScheme.inverseSurface,
                            ) {
                                SPEEDS.forEach { s ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${s}x",
                                                color = if (s == speed) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.inverseOnSurface,
                                            )
                                        },
                                        onClick = {
                                            speed = s
                                            player.setPlaybackSpeed(s)
                                            speedMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                        ControlButton(
                            onClick = { fullscreen = !fullscreen },
                            contentDescription = if (fullscreen) "退出全屏" else "全屏",
                            icon = if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        )
                    }
                }
            }

            if (state.loading || (buffering && playbackError == null)) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(30.dp),
                    strokeWidth = 2.5.dp,
                )
            }
            val failure = state.error ?: playbackError?.let {
                if (hasNextLine) "${it.label}，正在尝试下一条线路…" else "${it.label}，已无后续线路"
            }
            if (failure != null && !inPip) {
                Column(
                    modifier = Modifier.align(Alignment.Center)
                        .clip(RoundedCornerShape(Dimens.md))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = Dimens.lg, vertical = Dimens.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(failure, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    if (state.lines.isNotEmpty() && (state.error != null || !hasNextLine)) {
                        TextButton(onClick = viewModel::retry) { Text("重试", color = Color.White) }
                    }
                }
            }
            toast?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = Dimens.xl)
                        .clip(RoundedCornerShape(Dimens.pillCorner))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = Dimens.lg, vertical = Dimens.sm),
                )
            }
        }

        // 竖屏信息区：播放中不给用户切线路的机会（失败时自动顺延），只给详情与选集
        if (!fullscreen && !inPip) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .padding(top = Dimens.md, bottom = Dimens.xl),
                verticalArrangement = Arrangement.spacedBy(Dimens.md),
            ) {
                val meta = listOf(state.year, state.area, state.typeName).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank() || state.director.isNotBlank() || state.blurb.isNotBlank()) {
                    Text(
                        "影片详情",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = Dimens.screen),
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = Dimens.screen),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (state.director.isNotBlank()) {
                            Text(
                                "导演：${state.director}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.actor.isNotBlank()) {
                            Text(
                                "主演：${state.actor}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (state.blurb.isNotBlank()) {
                            var blurbExpanded by remember { mutableStateOf(false) }
                            Text(
                                state.blurb,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.animateContentSize(tween(200)),
                                maxLines = if (blurbExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (state.blurb.length > 90) {
                                Text(
                                    if (blurbExpanded) "收起" else "展开全部",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(Dimens.sm))
                                        .clickable { blurbExpanded = !blurbExpanded }
                                        .padding(horizontal = Dimens.sm, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                if (state.episodes.isNotEmpty()) {
                    Text(
                        "选集",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = Dimens.screen),
                    )
                    EpisodeChipRow(
                        episodes = remember(state.episodes) { state.episodes.map { it.name } },
                        selected = state.selectedEpisode,
                        onSelect = { viewModel.selectEpisode(it) },
                        modifier = Modifier.padding(horizontal = Dimens.screen),
                    )
                }
            }
        }
    }
}

/** 控制层统一规格：40dp 触摸区 + 20dp 图标，避免每个按钮各写一遍尺寸 */
@Composable
private fun ControlButton(
    onClick: () -> Unit,
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = Color.White,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/**
 * 横屏挖孔只落在某一侧：整条控制栏单侧避让会把所有控件推偏（实测左留白比右多一个挖孔宽）。
 * 横向改成对称留白，控件 cluster 才在画面正中；竖向仍按挖孔避让以兼容角孔机型。
 */
@Composable
private fun Modifier.cutoutSafePadding(): Modifier {
    val insets = WindowInsets.displayCutout.asPaddingValues()
    val dir = LocalLayoutDirection.current
    val horizontal = maxOf(insets.calculateLeftPadding(dir), insets.calculateRightPadding(dir))
    return padding(
        start = horizontal,
        end = horizontal,
        top = insets.calculateTopPadding(),
        bottom = insets.calculateBottomPadding(),
    )
}

/** 全屏时允许画面延伸到刘海/挖孔区，退出后回到默认 */
private fun android.view.Window.setCutoutMode(extend: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        attributes = attributes.apply {
            layoutInDisplayCutoutMode = if (extend) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        }
    }
}

/**
 * 自绘进度条：M3 Slider 的轨道只有 4dp、滑块 10dp，横屏下几乎按不准，
 * 拖动时还会边拖边 seek 导致画面反复 seek。这里加高触摸区、放大滑块，
 * 拖动过程中只回调预览位置，松手才真正 seek。
 */
@Composable
private fun SeekBar(
    fraction: Float,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onDrag: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    onCancel: () -> Unit,
) {
    val drag by rememberUpdatedState(onDrag)
    val commit by rememberUpdatedState(onCommit)
    val cancel by rememberUpdatedState(onCancel)
    val trackHeight by animateDpAsState(if (expanded) 8.dp else 5.dp, tween(130), label = "trackHeight")
    val thumbRadius by animateDpAsState(if (expanded) 11.dp else 8.dp, tween(130), label = "thumbRadius")
    // 始终预留展开后的半径。仅在绘制阶段改变大小，拖动中轨道和触摸坐标不跳动。
    val inset = 11.dp
    Canvas(
        modifier = modifier.height(36.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { commit(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                var last: Float? = null
                detectHorizontalDragGestures(
                    onDragStart = { last = null },
                    onDragEnd = { last?.let { commit(it) } },
                    onDragCancel = { cancel() },
                ) { change, _ ->
                    val target = SeekBarMath.fractionAt(change.position.x, size.width.toFloat(), inset.toPx())
                    last = target
                    drag(target)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val target = SeekBarMath.fractionAt(offset.x, size.width.toFloat(), inset.toPx())
                    drag(target)
                    commit(target)
                }
            },
    ) {
        val margin = inset.toPx().coerceAtMost(size.width / 2)
        val x = SeekBarMath.fillEndPx(fraction, size.width, margin)
        val start = Offset(margin, center.y)
        val end = Offset(size.width - margin, center.y)
        val thumb = Offset(x, center.y)
        drawLine(Color.White.copy(alpha = 0.30f), start, end, trackHeight.toPx(), StrokeCap.Round)
        drawLine(Color.White, start, thumb, trackHeight.toPx(), StrokeCap.Round)
        drawCircle(Color.Black.copy(alpha = 0.16f), thumbRadius.toPx() + 1.dp.toPx(), thumb)
        drawCircle(Color.White, thumbRadius.toPx(), thumb)
    }
}

private fun fmt(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun android.content.Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
