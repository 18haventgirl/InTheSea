package com.ricebaby.video.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.ricebaby.video.search.VideoItem
import com.ricebaby.video.ui.components.PosterItem

/** 同名结果经常共用海报，突出片源名称，方便比较不同线路。 */
@Composable
fun VideoCard(
    video: VideoItem,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    lineBadge: String? = null,
) {
    val sourceColor = MaterialTheme.colorScheme.primary
    val separateFields = LocalDensity.current.fontScale > 1.5f
    PosterItem(
        title = video.name,
        imageUrl = video.pic,
        modifier = modifier,
        lineBadge = lineBadge,
        bottomBadge = video.remarks?.trim()?.takeIf { it.isNotEmpty() && it != video.typeName?.trim() },
        isFavorite = isFavorite,
        onToggleFavorite = onToggleFavorite,
        subtitle = remember(video, sourceColor, separateFields) {
            val source = video.sourceDisplayName?.takeIf { it.isNotBlank() } ?: video.source
            buildAnnotatedString {
                if (source.isNotBlank()) {
                    withStyle(SpanStyle(color = sourceColor, fontWeight = FontWeight.SemiBold)) { append(source) }
                }
                val details = listOfNotNull(video.year, video.typeName).filter { it.isNotBlank() }
                if (details.isNotEmpty()) {
                    if (length > 0) append('\n')
                    append(details.joinToString(if (separateFields) "\n" else " · "))
                }
            }
        },
        onClick = onClick,
    )
}
