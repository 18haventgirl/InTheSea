package com.ricebaby.video.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricebaby.video.data.douban.DoubanItem
import com.ricebaby.video.ui.components.ArtworkPanel
import com.ricebaby.video.ui.components.PosterAspectRatio
import com.ricebaby.video.ui.components.mediaGlass
import com.ricebaby.video.ui.components.shimmer
import com.ricebaby.video.ui.theme.Dimens
import com.ricebaby.video.ui.theme.PosterGold

/** 手机独占第一行，宽屏让封面与普通海报并排。保留接口顺序，首项不重复出现在网格里。 */
internal fun featureSpan(columns: Int) = when {
    columns <= 3 -> columns
    columns == 4 -> 2
    else -> 3
}

@Composable
internal fun FeaturePoster(
    item: DoubanItem?,
    category: String,
    columns: Int,
    progress: State<Float>?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    compactHeight: Dp? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val span = featureSpan(columns)
        val cell = (maxWidth - Dimens.gridGap * (span - 1)) / span
        val height = when {
            compactHeight != null -> compactHeight
            columns < 4 -> 94.dp
            else -> cell / PosterAspectRatio + 22.dp
        }
        val large = LocalDensity.current.fontScale > 1.45f && maxWidth < 390.dp
        val shortAction = large || maxWidth < 210.dp
        val limit = (height - Dimens.featureInset * 2) * PosterAspectRatio
        if (item == null) {
            if (progress != null) {
                Box(Modifier.fillMaxWidth().heightIn(min = height).shimmer(progress, RoundedCornerShape(Dimens.featureCorner)))
            }
            return@BoxWithConstraints
        }
        ArtworkPanel(
            cover = item.cover, artLimit = limit, leading = false,
            onSearch = { onPick(item.title) },
        ) {
            if (compactHeight != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FeatureTitle(item, category, smallTitle = compactHeight < 60.dp)
                    }
                    FindSource(shortAction)
                }
            } else {
                FeatureTitle(item, category, large)
                FindSource(shortAction)
            }
        }
    }
}

@Composable
private fun FeatureTitle(item: DoubanItem, category: String, smallTitle: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.rate.isNotBlank()) {
            Icon(Icons.Rounded.Star, "评分", Modifier.size(14.dp), tint = PosterGold)
            Text(
                item.rate, style = MaterialTheme.typography.labelMedium, color = PosterGold,
                fontWeight = FontWeight.Bold, maxLines = 1,
            )
        }
        Text(
            category, color = Color(0xFFD9ECFF), style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = Dimens.xs),
        )
    }
    Text(
        item.title, color = Color.White, modifier = Modifier.semantics { heading() },
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = if (smallTitle) 17.sp else 19.sp, lineHeight = if (smallTitle) 21.sp else 24.sp,
            lineBreak = LineBreak.Heading,
        ), fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun FindSource(short: Boolean) {
    Row(
        Modifier.mediaGlass().heightIn(min = 26.dp).padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, Modifier.size(15.dp), tint = Color.White)
        Text(
            if (short) "搜索" else "查找片源", style = MaterialTheme.typography.labelMedium,
            maxLines = 1, color = Color.White, fontWeight = FontWeight.Bold,
        )
    }
}
