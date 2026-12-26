package com.ricebaby.video.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** 渐变仅在尺寸变化时合成。滑动时移动同一张小位图，避免在每个动画帧叠画多层着色器。 */
internal fun CacheDrawScope.glassLens(bounds: Size = size): ImageBitmap {
    val bitmap = ImageBitmap(bounds.width.roundToInt().coerceAtLeast(1), bounds.height.roundToInt().coerceAtLeast(1))
    val rimWidth = 1.dp.toPx()
    val radius = CornerRadius(bounds.minDimension / 2f)
    val body = Brush.horizontalGradient(
        0f to Color(0xFF172E9D), .42f to Color(0xFF0647C6),
        .8f to Color(0xFF0063BE), 1f to Color(0xFF00739D),
        endX = bounds.width.coerceAtLeast(1f),
    )
    val gloss = Brush.verticalGradient(
        0f to Color(0x8AE4FAFF), .1f to Color(0x28B6E2FF), .34f to Color(0x00234896),
        .65f to Color(0x22051773), .88f to Color(0x150079FF), 1f to Color(0x8000CFFF),
        endY = bounds.height.coerceAtLeast(1f),
    )
    val glint = Brush.radialGradient(
        listOf(Color(0xAA46FCFF), Color(0x0000EAFF)),
        center = Offset(bounds.width * .79f, bounds.height * 1.18f),
        radius = (bounds.height * .47f).coerceAtLeast(1f),
    )
    val rim = Brush.linearGradient(
        0f to Color(0xDBF8FFFF), .4f to Color(0x5877BCFF),
        .65f to Color(0x253E8AFB), 1f to Color(0xAB91FBFF),
        end = Offset(bounds.width, bounds.height),
    )
    val stroke = Stroke(rimWidth)
    val inset = Offset(rimWidth / 2f, rimWidth / 2f)
    val inner = Size(bounds.width - rimWidth, bounds.height - rimWidth)

    if (inner.isEmpty()) return bitmap
    CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), bounds) {
        drawRoundRect(body, size = bounds, cornerRadius = radius)
        drawRoundRect(gloss, size = bounds, cornerRadius = radius)
        drawRoundRect(glint, size = bounds, cornerRadius = radius)
        drawRoundRect(rim, inset, inner, radius, style = stroke)
    }
    return bitmap
}

internal fun Modifier.accentGlass(): Modifier = drawWithCache {
    val lens = glassLens()
    onDrawBehind { drawImage(lens) }
}
