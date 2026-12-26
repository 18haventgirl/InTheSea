package com.ricebaby.video.ui.home

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ricebaby.video.R

@Composable
internal fun HomeWordmark(modifier: Modifier) {
    val resources = LocalResources.current
    val ink = remember(resources) { WordmarkCache.load(resources) }
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    Image(
        bitmap = ink,
        contentDescription = stringResource(R.string.home_wordmark),
        modifier = modifier.semantics { heading() },
        alignment = Alignment.CenterStart,
        colorFilter = if (dark) nightInk else null,
        filterQuality = FilterQuality.Medium,
    )
}

// 只提亮深色背景上的笔画，不改变透明度或加外发光。
private val nightInk = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(
        .69f, 0f, 0f, 0f, 79f,
        0f, .54f, 0f, 0f, 117f,
        0f, 0f, .54f, 0f, 117f,
        0f, 0f, 0f, 1f, 0f,
    )),
)

// 两张原图都在 drawable-nodpi。只保留合成后的像素，不持有 Activity 或 Resources。
private object WordmarkCache {
    private var ink: ImageBitmap? = null

    @Synchronized
    fun load(resources: Resources): ImageBitmap =
        ink ?: glassWordmark(resources).also { ink = it }
}

private fun glassWordmark(resources: Resources): ImageBitmap {
    // 轮廓只来自原手写稿。先给细笔画铺底色，再将玻璃反光裁进相同的透明蒙版。
    val options = BitmapFactory.Options().apply { inSampleSize = 4; inMutable = true }
    val ink = BitmapFactory.decodeResource(resources, R.drawable.inthesea_wordmark, options)
    val material = BitmapFactory.decodeResource(resources, R.drawable.inthesea_glass, options)
    val canvas = Canvas(ink)
    val paint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        shader = LinearGradient(
            0f, 0f, ink.width.toFloat(), 0f,
            intArrayOf(0xFF0C249B.toInt(), 0xFF004AC5.toInt(), 0xFF008CB9.toInt()), null,
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawPaint(paint)
    paint.shader = null
    canvas.drawBitmap(material, 0f, 0f, paint)
    ink.setHasMipMap(true)
    return ink.asImageBitmap()
}
