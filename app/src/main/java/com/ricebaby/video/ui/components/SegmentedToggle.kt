package com.ricebaby.video.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens
import kotlin.math.roundToInt

@Composable
fun SegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    surfaceHeight: Dp,
    modifier: Modifier = Modifier,
) {
    GlassTabs(options.size, selectedIndex, onSelect, modifier, surfaceHeight = surfaceHeight) { index, selected ->
        Text(
            options[index],
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 高度跟随内容。滑动只改变绘制坐标，不重排文字或列表。 */
@Composable
fun GlassTabs(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dock: Boolean = false,
    surfaceHeight: Dp = Dimens.touch,
    content: @Composable (index: Int, selected: Boolean) -> Unit,
) {
    if (count == 0) return
    val slide = animateFloatAsState(
        selectedIndex.toFloat(), spring(dampingRatio = .83f, stiffness = 480f), label = "glassTab",
    )
    // 文字颜色跟随胶囊中心。图标、字重和无障碍状态始终对应实际选项。
    val highlighted = remember(slide) { derivedStateOf { slide.value.roundToInt() } }
    // 胶囊单独绘制，收薄顶部玻璃时仍给每个选项保留完整的触控区。
    Box(modifier.selectableGroup()) {
        val skin = Modifier.matchParentSize()
            .padding(vertical = (Dimens.touch - surfaceHeight).coerceAtLeast(0.dp) / 2)
            .glass(raised = dock)
        Box(skin.drawWithCache {
            val inset = (if (dock) 5.dp else 3.dp).toPx()
            val slot = size.width / count
            val lens = Size((slot - inset * 2).coerceAtLeast(0f), (size.height - inset * 2).coerceAtLeast(0f))
            val selectedLens = glassLens(lens)
            onDrawBehind {
                if (selectedIndex in 0 until count) {
                    val position = if (layoutDirection == LayoutDirection.Ltr) slide.value else count - 1 - slide.value
                    drawImage(selectedLens, Offset(position * slot + inset, inset))
                }
            }
        })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            repeat(count) { index ->
                val source = remember { MutableInteractionSource() }
                val selected = selectedIndex == index
                val ink = if (selectedIndex in 0 until count && highlighted.value == index) {
                    Color.White
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    Modifier.weight(1f).defaultMinSize(minHeight = Dimens.touch)
                        .pressFeedback(source).clip(CircleShape)
                        .selectable(selected, source, if (dock) ripple() else null, role = Role.Tab) { onSelect(index) }
                        .padding(vertical = if (dock) Dimens.sm else Dimens.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalContentColor provides ink) { content(index, selected) }
                }
            }
        }
    }
}
