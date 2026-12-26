package com.ricebaby.video.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// 颜色按用途成对提供，海报上的控件独立于系统明暗模式。
internal val LightColors = lightColorScheme(
    primary = Color(0xFF124AB9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF),
    onPrimaryContainer = Color(0xFF0C378A),
    secondary = Color(0xFF006587),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F4FD),
    onSecondaryContainer = Color(0xFF084860),
    tertiary = Color(0xFF905600),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE5BD),
    onTertiaryContainer = Color(0xFF613A00),
    background = Color(0xFFF2F8FF),
    onBackground = Color(0xFF0D1C39),
    surface = Color(0xFFFAFDFF),
    onSurface = Color(0xFF0D1C39),
    surfaceVariant = Color(0xFFE0EBF9),
    onSurfaceVariant = Color(0xFF435676),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEEF6FF),
    surfaceContainer = Color(0xFFEAF3FF),
    surfaceContainerHigh = Color(0xFFE3EFFC),
    surfaceContainerHighest = Color(0xFFD7E7FC),
    outline = Color(0xFF58708F),
    outlineVariant = Color(0xFFB6CCE7),
    inverseSurface = Color(0xFF1B2539),
    inverseOnSurface = Color(0xFFF2F8FF),
    inversePrimary = Color(0xFFA5D4FF),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF99CEFF),
    onPrimary = Color(0xFF082858),
    primaryContainer = Color(0xFF143F74),
    onPrimaryContainer = Color(0xFFDEF1FF),
    secondary = Color(0xFF80E4FA),
    onSecondary = Color(0xFF003640),
    secondaryContainer = Color(0xFF153F4C),
    onSecondaryContainer = Color(0xFFA8E8FA),
    tertiary = Color(0xFFFFCD7D),
    onTertiary = Color(0xFF452D00),
    tertiaryContainer = Color(0xFF613A00),
    onTertiaryContainer = Color(0xFFFFE5BD),
    background = Color(0xFF060F21),
    onBackground = Color(0xFFF1F6FF),
    surface = Color(0xFF0F1F36),
    onSurface = Color(0xFFF1F6FF),
    surfaceVariant = Color(0xFF1B3250),
    onSurfaceVariant = Color(0xFFC0D4EC),
    surfaceContainerLowest = Color(0xFF070B13),
    surfaceContainerLow = Color(0xFF102039),
    surfaceContainer = Color(0xFF122942),
    surfaceContainerHigh = Color(0xFF17324F),
    surfaceContainerHighest = Color(0xFF1C3D5E),
    outline = Color(0xFF8DA4BE),
    outlineVariant = Color(0xFF365778),
    inverseSurface = Color(0xFFE4EEFC),
    inverseOnSurface = Color(0xFF112338),
    inversePrimary = Color(0xFF005DA9),
)

val PosterShade = Color(0xDA06152D)
val PosterGold = Color(0xFFFFCD65)
