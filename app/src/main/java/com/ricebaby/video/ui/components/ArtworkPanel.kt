package com.ricebaby.video.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import com.ricebaby.video.ui.theme.Dimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 先缩小再做分区平均。背景只保留四角颜色，放大时双线性插值。
// 使用同一次封面解码的结果，避免在滚动中对整张卡片实时模糊。
private fun coverColors(cover: ImageBitmap): ImageBitmap {
    val sample = cover.asAndroidBitmap().scale(32, 48, filter = true)
    val pixels = IntArray(32 * 48)
    sample.getPixels(pixels, 0, 32, 0, 0, 32, 48)
    val blocks = IntArray(4) { index ->
        val start = index / 2 * 24 * 32 + index % 2 * 16
        var red = 0
        var green = 0
        var blue = 0
        var weight = 0
        for (y in 0 until 24) {
            for (x in 0 until 16) {
                val rgb = pixels[start + y * 32 + x]
                val r = rgb shr 16 and 0xff
                val g = rgb shr 8 and 0xff
                val b = rgb and 0xff
                // 减小黑边和白色字幕对背景色调的影响。
                val chroma = 24 + maxOf(r, g, b) - minOf(r, g, b)
                red += r * chroma
                green += g * chroma
                blue += b * chroma
                weight += chroma
            }
        }
        android.graphics.Color.rgb(red / weight, green / weight, blue / weight)
    }
    return Bitmap.createBitmap(blocks, 2, 2, Bitmap.Config.ARGB_8888).asImageBitmap()
}

@Composable
internal fun ArtworkPanel(
    cover: String?,
    artLimit: Dp,
    modifier: Modifier = Modifier,
    leading: Boolean = true,
    onSearch: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (leading) Dimens.cardCorner else Dimens.featureCorner)
    val posterShape = RoundedCornerShape(if (leading) 12.dp else minOf(10.dp, artLimit / 5))
    val source = remember { MutableInteractionSource() }
    val input = if (onSearch == null) Modifier.clip(shape) else Modifier.pressFeedback(source)
        .clip(shape).clickable(
            source, ripple(color = Color.White), role = Role.Button, onClickLabel = "查找片源", onClick = onSearch,
        )
    val edge = remember {
        Brush.linearGradient(listOf(Color(0xA8EAFBFF), Color(0x296E99E3), Color(0x8280EDFF)))
    }
    val glaze = remember(leading) {
        val shade = Color(0xD6091B46)
        val middle = Color(0xC4091835)
        val light = Color(0x1C124A86)
        if (leading) Brush.horizontalGradient(0f to light, .38f to middle, 1f to shade)
        else Brush.horizontalGradient(0f to shade, .62f to middle, 1f to light)
    }

    BoxWithConstraints(
        modifier.fillMaxWidth().then(input).background(Color(0xFF193E69)).border(1.dp, edge, shape),
    ) {
        var art by remember(cover) { mutableStateOf<ImageBitmap?>(null) }
        val image = art
        val colors by produceState<ImageBitmap?>(null, image) {
            value = image?.let { withContext(Dispatchers.Default) { coverColors(it) } }
        }
        // 色晕单独绘制，缩放与轻微旋转只作用在背景，海报和正文保持清晰。
        colors?.let { backdrop ->
            Image(
                backdrop, null, Modifier.matchParentSize().graphicsLayer {
                    // 旋转 10° 后仍要覆盖四角。横幅越宽，纵向需要的放大倍数越大。
                    val aspect = size.width.coerceAtLeast(1f) / size.height.coerceAtLeast(1f)
                    val tilt = .174f // sin(10°)，用 1 代替 cos(10°) 给采样留少量余量
                    scaleX = maxOf(1.18f, 1f + tilt / aspect)
                    scaleY = maxOf(1.55f, 1f + tilt * aspect)
                    rotationZ = if (leading) 10f else -10f
                }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Low,
            )
        }
        val inset = if (leading) 10.dp else Dimens.featureInset
        val proportion = if (leading) .34f else .38f
        val width = ((maxWidth - inset * 2) * proportion).coerceAtMost(artLimit)
        Row(
            Modifier.fillMaxWidth().background(glaze)
                .heightIn(min = if (leading) 0.dp else artLimit / PosterAspectRatio + inset * 2)
                .padding(inset),
            horizontalArrangement = Arrangement.spacedBy(Dimens.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val poster: @Composable () -> Unit = {
                PosterArt(
                    cover, Modifier.width(width).aspectRatio(PosterAspectRatio)
                        .shadow(8.dp, posterShape, clip = false)
                        .border(.75.dp, Color.White.copy(alpha = .32f), posterShape),
                    shape = posterShape,
                    onLoaded = { if (art == null) art = it },
                )
            }
            if (leading) poster()
            Column(
                Modifier.weight(1f).padding(vertical = if (leading) 2.dp else 0.dp).padding(
                    start = if (leading) 0.dp else Dimens.sm,
                    end = if (leading) Dimens.xs else 0.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(if (leading) 5.dp else 2.dp),
                content = content,
            )
            if (!leading) poster()
        }
    }
}
