package com.gymlog.app.ui.theme

import com.gymlog.app.data.AppLook
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.time.LocalDate

/** 练迹 blue on blue-grey surfaces; [colorSchemeFor] swaps in the colour picked in Settings. */
internal val LianjiColorScheme = lightColorScheme(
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
    val context = LocalContext.current
    val accent by AppAccent.flow(context).collectAsState()
    val look by AppLookState.flow(context).collectAsState()
    // Checked every minute, so the rainbow moves on to the next colour soon after midnight
    // even with the app left open.
    val today by produceState(LocalDate.now()) {
        while (true) {
            value = LocalDate.now()
            delay(60_000)
        }
    }
    val dark = when (look ?: AppLook.SYSTEM) {
        AppLook.SYSTEM -> isSystemInDarkTheme()
        AppLook.LIGHT -> false
        AppLook.DARK -> true
    }
    val palette = remember(accent, today) { (accent ?: Accent.BLUE).paletteOn(today) }
    val colors = remember(palette, dark) { lianjiColors(palette.primary, dark) }
    val scheme = remember(palette, colors) { if (dark) darkSchemeFor(colors, palette) else lightSchemeFor(palette, colors) }
    SystemBarIcons(light = !dark)
    MaterialTheme(colorScheme = scheme, shapes = LianjiShapes) {
        CompositionLocalProvider(LocalLianjiColors provides colors, content = content)
    }
}
