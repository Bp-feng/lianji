package com.gymlog.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LianjiColorScheme = lightColorScheme(
    primary = LianjiBlue,
    onPrimary = Color.White,
    primaryContainer = LianjiBlueSoft,
    onPrimaryContainer = LianjiBlueStrong,
    secondary = LianjiBlueMid,
    onSecondary = Color.White,
    secondaryContainer = LianjiBlueSoft,
    onSecondaryContainer = LianjiBlueStrong,
    tertiary = SetHardColor,
    onTertiary = Color.White,
    error = SetFailedColor,
    onError = Color.White,
    surface = Color.White,
    onSurface = Color(0xFF1B1F27),
    background = LianjiBackground,
    onBackground = Color(0xFF1B1F27),
    surfaceVariant = LianjiSurface,
    onSurfaceVariant = Color(0xFF4A5161),
    // Bars, cards and sheets: blue-grey like the web app instead of Material's default lavender.
    surfaceTint = LianjiBlue,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LianjiSurfaceLow,
    surfaceContainer = LianjiSurface,
    surfaceContainerHigh = LianjiSurfaceHigh,
    surfaceContainerHighest = LianjiSurfaceHighest,
    outline = LianjiOutline,
    outlineVariant = LianjiOutlineVariant,
)

@Composable
fun GymLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LianjiColorScheme,
        content = content
    )
}
