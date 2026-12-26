package com.ricebaby.video.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ricebaby.video.ui.theme.Dimens

/** 可见胶囊留白小于点击范围，图标位在多选时预留，勾选不会引起换行。 */
@Composable
fun SelectChip(
    label: String,
    selected: Boolean?,
    modifier: Modifier = Modifier,
    showCheck: Boolean = false,
    showClear: Boolean = false,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val palette = MaterialTheme.colorScheme
    val primary = showClear || (selected == true && !showCheck)
    val ink = when {
        primary -> Color.White
        selected == true -> palette.onPrimaryContainer
        else -> palette.onSurface
    }
    val input = when {
        selected == null -> Modifier.clickable(source, ripple(), role = Role.Button, onClick = onClick)
        showCheck -> Modifier.toggleable(selected, source, ripple(), role = Role.Checkbox) { onClick() }
        else -> Modifier.selectable(selected, source, ripple(), role = Role.RadioButton, onClick = onClick)
    }
    Box(
        modifier.sizeIn(minWidth = Dimens.touch, minHeight = Dimens.touch)
            .pressFeedback(source).clip(CircleShape)
            .then(input).padding(vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            (if (primary) Modifier.accentGlass() else Modifier.glass(tinted = selected == true))
                .sizeIn(minWidth = Dimens.touch, minHeight = 32.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs, Alignment.CenterHorizontally),
        ) {
            if (showCheck) {
                Box(Modifier.size(16.dp)) {
                    if (selected == true) {
                        Icon(Icons.Rounded.Check, null, tint = ink)
                    } else {
                        Box(Modifier.size(14.dp).align(Alignment.Center).border(1.dp, palette.outline, CircleShape))
                    }
                }
            }
            Text(
                label, style = MaterialTheme.typography.labelLarge, color = ink,
                fontWeight = if (selected == true || showClear) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (showClear) Icon(Icons.Rounded.Close, null, Modifier.size(16.dp), tint = ink)
        }
    }
}
