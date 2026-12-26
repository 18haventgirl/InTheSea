package com.ricebaby.video.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ricebaby.video.R
import com.ricebaby.video.ui.theme.Dimens

@Composable
fun BrandSymbol(modifier: Modifier = Modifier) {
    Image(painterResource(R.mipmap.ic_launcher_foreground), null, modifier)
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, note: String? = null) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
        )
        if (!note.isNullOrBlank()) {
            Text(
                note, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 以叠放的两张底片衬托状态图标，不使用占位海报或虚构片名。 */
@Composable
private fun LibrarySymbol(icon: ImageVector) {
    val shape = RoundedCornerShape(20.dp)
    val palette = MaterialTheme.colorScheme
    val tones = listOf(palette.primary, palette.secondary)
    Box(Modifier.size(132.dp, 100.dp), contentAlignment = Alignment.Center) {
        tones.forEachIndexed { index, color ->
            val side = if (index == 0) -1 else 1
            Box(
                Modifier.offset(x = (side * 21).dp, y = (-3).dp).rotate(side * 17f)
                    .size(55.dp, 74.dp)
                    .background(
                        Brush.linearGradient(listOf(color.copy(alpha = .78f), color.copy(alpha = .24f))),
                        shape,
                    )
                    .border(1.dp, Color.White.copy(alpha = .32f), shape),
            )
        }
        Box(
            Modifier.offset(y = 6.dp).size(68.dp, 76.dp).glass(shape, raised = true),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(35.dp), tint = palette.primary)
        }
    }
}

@Composable
fun StatePanel(
    icon: ImageVector,
    title: String,
    description: String?,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    library: Boolean = false,
) {
    Box(modifier.fillMaxWidth().padding(vertical = Dimens.xl), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 360.dp).padding(horizontal = Dimens.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            if (library) {
                LibrarySymbol(icon)
            } else {
                Box(Modifier.size(72.dp).glass(raised = true), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                title, Modifier.padding(top = Dimens.sm),
                style = if (library) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    description, style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
            if (action != null && onAction != null) {
                GlassButton(
                    onClick = onAction,
                    modifier = Modifier.padding(top = Dimens.lg),
                ) { Text(action, Modifier.padding(horizontal = Dimens.sm)) }
            }
        }
    }
}

@Composable
fun LibraryPage(
    title: String,
    count: Int?,
    emptyIcon: ImageVector,
    emptyTitle: String,
    emptyHint: String,
    onBrowse: () -> Unit,
    maxWidth: Dp = Dimens.pageMax,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxWidth).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.screen, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.md),
            ) {
                Text(
                    title, Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface,
                )
                if (count != null && count > 0) {
                    Text(
                        "$count 部", Modifier.glass().padding(horizontal = Dimens.md, vertical = Dimens.xs),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                count == null -> CenteredPanel { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp) }
                count > 0 -> content()
                else -> CenteredPanel {
                    StatePanel(emptyIcon, emptyTitle, emptyHint, action = "去首页看看", onAction = onBrowse, library = true)
                }
            }
        }
    }
}

/** 短页面居中，横屏、键盘打开或大字体导致空间不足时可完整滚动。 */
@Composable
fun CenteredPanel(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

@Composable
fun ExpandableText(text: String, lines: Int, secondary: Boolean = false) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var clipped by remember(text) { mutableStateOf(false) }
    Column {
        Text(
            text, Modifier.fillMaxWidth().animateContentSize(tween(200)),
            style = if (secondary) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = if (secondary) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = if (expanded) Int.MAX_VALUE else lines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow },
        )
        if (expanded || clipped) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.End)) {
                Text(if (expanded) "收起" else if (secondary) "全部演职人员" else "展开全部")
            }
        }
    }
}
