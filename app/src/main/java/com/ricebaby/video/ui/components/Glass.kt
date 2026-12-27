package com.ricebaby.video.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens
import kotlin.math.roundToInt

/** 色晕只在窗口背景绘制一次，滚动与按压不需要采样或模糊海报。 */
@Composable
fun SeaBackground(content: @Composable () -> Unit) {
    val surface = MaterialTheme.colorScheme.background
    val dark = surface.luminance() < .5f
    Box(
        Modifier.fillMaxSize().drawWithCache {
            // 色晕没有细节。把三层渐变预绘成一张短边最多 192px 的底图，
            // 每帧只采样一次。窗口缩放或深浅色变化时才需要重新生成。
            val scale = minOf(1f, 192f / size.minDimension.coerceAtLeast(1f), 480f / size.maxDimension.coerceAtLeast(1f))
            val width = (size.width * scale).roundToInt().coerceAtLeast(1)
            val height = (size.height * scale).roundToInt().coerceAtLeast(1)
            val bitmap = ImageBitmap(width, height)
            val radius = minOf(width * .92f, 480.dp.toPx() * scale).coerceAtLeast(1f)
            val destination = IntSize(size.width.roundToInt(), size.height.roundToInt())
            CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
                fun glow(color: Color, x: Float, y: Float, r: Float) {
                    drawRect(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), Offset(x, y), r))
                }
                drawRect(surface)
                glow(
                    if (dark) Color(0xFF132E61) else Color(0xFFCBDEFF),
                    width * .05f, 0f, radius,
                )
                glow(
                    if (dark) Color(0xC000405B) else Color(0xC1BCEFFF),
                    width * .96f, 28.dp.toPx() * scale, radius * .85f,
                )
                glow(
                    if (dark) Color(0xAB132F63) else Color(0xBBC2DCFF),
                    width * .64f, height + 48.dp.toPx() * scale, radius * .72f,
                )
            }
            onDrawBehind {
                drawImage(bitmap, dstSize = destination, filterQuality = FilterQuality.Low)
            }
        },
    ) { content() }
}

/** 透明底、斜向高光与细边缘。只在主要操作层投影，不给网格逐项增加离屏层。 */
@Composable
fun Modifier.glass(
    shape: Shape = CircleShape,
    raised: Boolean = false,
    tinted: Boolean = false,
): Modifier {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val (fill, edge) = remember(dark, raised, tinted) {
        // 浮栏和弹层增加遮盖度，避免底下的文字透出。多选用浅蓝，不与主操作争夺注意力。
        val fill = when {
            tinted && dark -> listOf(Color(0xFF214D8A), Color(0xFF103763), Color(0xFF104961))
            tinted -> listOf(Color(0xFFEDF6FF), Color(0xFFD4E7FF), Color(0xFFCCF3FF))
            raised && dark -> listOf(Color(0xFF223E65), Color(0xFF0C1D37), Color(0xFF133048))
            raised -> listOf(Color(0xFFFFFFFF), Color(0xFFF0F7FF), Color(0xFFE7F8FF))
            dark -> listOf(Color(0xEA2C4A79), Color(0xD6112444), Color(0xDE15384F))
            else -> listOf(Color(0xFAFFFFFF), Color(0xC5F3F8FF), Color(0xD7DDF5FF))
        }
        val edge = when {
            tinted && dark -> listOf(Color(0xA3C9E6FF), Color(0x5A4182CE), Color(0x7000DCFF))
            tinted -> listOf(Color(0x8779B7FE), Color(0x4D164BC4), Color(0x720EBCDE))
            dark -> listOf(Color(0x75D7F3FF), Color(0x20517BC7), Color(0x5762C5ED))
            else -> listOf(Color.White, Color(0xAAD7E5FF), Color(0x6898D4EE))
        }
        Brush.linearGradient(fill) to Brush.linearGradient(edge)
    }
    val base = if (raised) shadow(
        8.dp, shape, clip = false,
        ambientColor = Color(0x5021345F), spotColor = Color(0x65152D57),
    ) else this
    return base.clip(shape).background(fill).border(1.dp, edge, shape)
}

/** 覆盖在海报、视频上的小型控件始终使用深色衬底。 */
private val mediaFill = Brush.linearGradient(
    listOf(Color(0xDE264574), Color(0xCB0A1C3F), Color(0xCE0D405B)),
)
private val mediaEdge = Brush.linearGradient(
    listOf(Color(0xAADFF4FF), Color(0x3580A6EC), Color(0x8574EEFF)),
)

internal fun Modifier.mediaGlass(shape: Shape = CircleShape): Modifier =
    clip(shape).background(mediaFill).border(.75.dp, mediaEdge, shape)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill = remember(colors) {
        Brush.verticalGradient(listOf(colors.surface, colors.surfaceContainerLow, colors.secondaryContainer))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        scrimColor = Color(0x66051638),
        tonalElevation = 0.dp,
    ) {
        // Sheet 移动的是内部 Surface，背景也必须在其内部随内容平移。
        Column(Modifier.fillMaxWidth().background(fill), content = content)
    }
}

/** 使用控件本身的交互源，滚动取消、键盘激活和无障碍点击保持框架行为。 */
@Composable
fun Modifier.pressFeedback(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) .965f else 1f,
        animationSpec = spring(dampingRatio = .78f, stiffness = 700f),
        label = "press",
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        modifier = modifier.heightIn(min = Dimens.touch).pressFeedback(source)
            .then(if (enabled) Modifier.accentGlass() else Modifier),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White),
        content = content,
    )
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 22.dp,
    surfaceSize: Dp = 40.dp,
) {
    val source = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        interactionSource = source,
        modifier = modifier.size(Dimens.touch).pressFeedback(source),
    ) {
        Box(Modifier.size(surfaceSize).glass(), contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(iconSize), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** 只在列表末端仍有内容时柔化截面。只绘制底部一条窄渐变，不为整个列表创建模糊图层。 */
@Composable
internal fun Modifier.fadeBottom(overflowPx: () -> Float): Modifier {
    val base = MaterialTheme.colorScheme.background
    return drawWithCache {
        val height = minOf(size.height, Dimens.md.toPx())
        val top = size.height - height
        val fade = Brush.verticalGradient(listOf(base.copy(alpha = 0f), base), startY = top, endY = size.height)
        onDrawWithContent {
            drawContent()
            val alpha = if (height > 0f) (overflowPx() / height).coerceIn(0f, 1f) else 0f
            if (alpha > 0f) drawRect(fade, Offset(0f, top), Size(size.width, height), alpha = alpha)
        }
    }
}

/** 只给窄小的横向标签栏做边缘遮罩，实际到头时不淡化首尾文字。 */
fun Modifier.fadeScrollEdges(state: LazyListState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val fade = minOf(22.dp.toPx(), size.width / 4f)
        val strip = Size(fade, size.height)
        val left = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = fade)
        val right = Brush.horizontalGradient(
            listOf(Color.Black, Color.Transparent), startX = size.width - fade, endX = size.width,
        )
        val ltr = layoutDirection == LayoutDirection.Ltr
        onDrawWithContent {
            drawContent()
            if (if (ltr) state.canScrollBackward else state.canScrollForward) {
                drawRect(left, size = strip, blendMode = BlendMode.DstIn)
            }
            if (if (ltr) state.canScrollForward else state.canScrollBackward) {
                drawRect(right, Offset(size.width - fade, 0f), strip, blendMode = BlendMode.DstIn)
            }
        }
    }
