package com.ricebaby.video.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.ricebaby.video.ui.theme.Dimens

/** 长文与列表使用稳定的浅层底色，只有可操作的卡片才响应按压。 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Dimens.cardCorner)
    val source = remember { MutableInteractionSource() }
    val base = if (onClick == null) modifier else modifier.pressFeedback(source)
    val surface = base.glass(shape)
    Column(
        if (onClick == null) surface else surface.clickable(source, ripple(), role = Role.Button, onClick = onClick),
        content = content,
    )
}
