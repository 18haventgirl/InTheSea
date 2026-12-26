package com.ricebaby.video.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens

/** 一组占位共用动画，内容就绪离开组合后即停止。 */
@Composable
fun rememberShimmerProgress(): State<Float> =
    rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1350, easing = LinearEasing), RepeatMode.Restart),
        label = "shift",
    )

/** 在绘制阶段读取进度，尺寸或主题变化时才重建渐变。 */
@Composable
fun Modifier.shimmer(
    progress: State<Float> = rememberShimmerProgress(),
    shape: Shape = RoundedCornerShape(Dimens.posterCorner),
): Modifier {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)
    return clip(shape).drawWithCache {
        val band = size.width.coerceAtLeast(1f)
        val brush = Brush.linearGradient(
            colors = listOf(highlight.copy(alpha = 0f), highlight, highlight.copy(alpha = 0f)),
            start = Offset(band * 0.2f, 0f),
            end = Offset(band * 0.8f, size.height * 0.2f),
        )
        onDrawBehind {
            drawRect(base)
            translate(left = (size.width + band) * progress.value - band) {
                drawRect(brush, size = Size(band, size.height))
            }
        }
    }
}

@Composable
fun PosterSkeleton(progress: State<Float>, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(modifier = modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .shimmer(progress),
        )
        Box(
            Modifier
                .padding(top = Dimens.sm)
                .fillMaxWidth(0.82f)
                .height(14.dp)
                .shimmer(progress, RoundedCornerShape(6.dp)),
        )
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(Dimens.xxl),
        )
    }
}
