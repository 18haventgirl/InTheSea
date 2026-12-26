package com.ricebaby.video.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import com.ricebaby.video.ui.theme.Dimens
import com.ricebaby.video.ui.theme.PosterGold
import com.ricebaby.video.ui.theme.PosterShade

/** 网格、详情和历史统一裁切，标题由相邻文本朗读。图片失败不影响打开影片。 */
@Composable
fun PosterArt(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Dimens.posterCorner),
    onLoaded: ((ImageBitmap) -> Unit)? = null,
) {
    val context = LocalPlatformContext.current
    val needsColorSample = onLoaded != null
    val request = remember(context, url, needsColorSample) {
        url?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context).data(it).crossfade(160).apply {
                if (needsColorSample) allowHardware(false)
            }.build()
        }
    }
    var failed by remember(request) { mutableStateOf(request == null) }
    val base = MaterialTheme.colorScheme.surfaceVariant
    val placeholder = remember(base) { ColorPainter(base) }
    // 占位底色只在加载及失败时绘制，已加载的海报不再叠一整层背景和描边。
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (request != null) {
            AsyncImage(
                model = request, contentDescription = null, contentScale = ContentScale.Crop,
                placeholder = placeholder,
                onSuccess = { state ->
                    failed = false
                    if (onLoaded != null) {
                        (state.result.image as? BitmapImage)?.bitmap?.asImageBitmap()?.let(onLoaded)
                    }
                },
                onError = { failed = true },
                modifier = Modifier.matchParentSize(),
            )
        }
        if (failed) {
            Box(Modifier.matchParentSize().background(base))
            Icon(
                Icons.Outlined.ImageNotSupported, "暂无海报", Modifier.size(25.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PosterItem(
    title: String,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    cornerBadge: String? = null,
    lineBadge: String? = null,
    bottomBadge: String? = null,
    subtitle: AnnotatedString? = null,
    isFavorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Dimens.posterCorner)
    Column(
        modifier.fillMaxWidth().pressFeedback(source)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(PosterAspectRatio)) {
            PosterArt(imageUrl, Modifier.matchParentSize(), shape)
            if (!bottomBadge.isNullOrBlank()) {
                Text(
                    bottomBadge, color = Color.White,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.5.sp, letterSpacing = 0.sp, lineBreak = LineBreak.Heading,
                    ),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = Dimens.posterCorner, bottomEnd = Dimens.posterCorner))
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent, .4f to Color(0xBE051023), 1f to Color(0xE6051023),
                            ),
                        )
                        .padding(start = 6.dp, top = 20.dp, end = 6.dp, bottom = 6.dp),
                )
            }
            if (lineBadge != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(start = 41.dp, end = 5.dp, top = 6.dp),
                ) {
                    Text(
                        lineBadge, color = Color.White, style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.background(PosterShade, CircleShape)
                            .border(.5.dp, Color(0x75B7E8FF), CircleShape)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            } else if (!cornerBadge.isNullOrBlank()) {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(PosterShade, CircleShape)
                        .border(.5.dp, Color(0x75B7E8FF), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Star, "评分", Modifier.size(12.dp), tint = PosterGold)
                    Text(
                        cornerBadge, color = Color.White, style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onToggleFavorite != null && isFavorite != null) {
                val star = remember { MutableInteractionSource() }
                IconToggleButton(
                    checked = isFavorite, onCheckedChange = { onToggleFavorite() },
                    modifier = Modifier.align(Alignment.TopStart).size(Dimens.touch).pressFeedback(star),
                    interactionSource = star,
                ) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                        if (isFavorite) "取消收藏$title" else "收藏$title",
                        Modifier.size(30.dp).background(PosterShade, CircleShape)
                            .border(
                                if (isFavorite) 1.dp else .5.dp,
                                if (isFavorite) PosterGold.copy(alpha = .72f) else Color(0x80B7E8FF),
                                CircleShape,
                            ).padding(6.dp),
                        tint = if (isFavorite) PosterGold else Color.White,
                    )
                }
            }
        }
        Text(
            title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(start = 1.dp, top = Dimens.xs, end = 1.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (LocalDensity.current.fontScale > 1.3f) 3 else 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(start = 1.dp, top = 2.dp, end = 1.dp),
            )
        }
    }
}
