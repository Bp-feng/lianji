package com.gymlog.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.gymlog.app.data.AppLook
import com.gymlog.app.data.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The app's colours, after openGym's (frontend/src/index.css, AGPL-3.0; see NOTICE.md): iOS-like
 * greys with the cards a step off the page, faint secondary text, and the colour picked in Settings
 * as the one accent. Dark is a black page with dark-grey cards.
 */
@Immutable
data class LianjiColors(
    val dark: Boolean,
    /** Behind the cards. */
    val page: Color,
    val card: Color,
    /** Fields on a card: steppers, chips, round buttons. */
    val fill: Color,
    val label: Color,
    /** Secondary text. */
    val label2: Color,
    /** Faint: the ring of a set still to do, a chevron, a button that can't be used. */
    val label3: Color,
    /** Hairlines between the rows of a group. */
    val sep: Color,
    val accent: Color,
    /** Text and icons on [accent]. */
    val onAccent: Color,
    /** A wash of [accent] for chips that are on, tinted buttons and days with a workout. */
    val accentSoft: Color,
    /** The accent as text on the page or a card (the same as [accent] here, kept apart for clarity). */
    val accentInk: Color,
    /** Records. */
    val gold: Color,
    /** A workout in progress (openGym's orange). */
    val live: Color,
    /** A segmented control's track and its selected segment. */
    val segTrack: Color,
    val segOn: Color,
    /** The tab bar, a little see-through over the page. */
    val bar: Color,
)

private val DarkCard = Color(0xFF1C1C1E)

fun lianjiColors(accent: Color, dark: Boolean): LianjiColors = if (dark) {
    // The app's accents are dark enough to carry white text; on black they need lifting, and then
    // carry black text instead (as openGym's do).
    val lifted = lerp(accent, Color.White, 0.35f)
    LianjiColors(
        dark = true,
        page = Color.Black,
        card = DarkCard,
        fill = Color(0xFF2C2C2E),
        label = Color.White,
        label2 = Color(0x99EBEBF5),
        label3 = Color(0x4DEBEBF5),
        sep = Color(0x99545458),
        accent = lifted,
        onAccent = Color.Black,
        accentSoft = lerp(DarkCard, lifted, 0.22f),
        accentInk = lifted,
        gold = Color(0xFFFFD60A),
        live = Color(0xFFFF9F0A),
        segTrack = Color(0x3D767680),
        segOn = Color(0xFF636366),
        bar = Color(0xF20E0E10),
    )
} else {
    LianjiColors(
        dark = false,
        page = Color(0xFFF2F2F7),
        card = Color.White,
        fill = Color(0xFFEFEFF4),
        label = Color.Black,
        label2 = Color(0xBF3C3C43),
        label3 = Color(0x4D3C3C43),
        sep = Color(0x2E3C3C43),
        accent = accent,
        onAccent = Color.White,
        accentSoft = lerp(Color.White, accent, 0.12f),
        accentInk = accent,
        gold = Color(0xFF9A6700),
        live = Color(0xFFE07800),
        segTrack = Color(0x1F767680),
        segOn = Color.White,
        bar = Color(0xF2F9F9FB),
    )
}

/** Rounder than Material's small parts, less round than its dialogs and sheets (28 dp). */
internal val LianjiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

/** Light until [GymLogTheme] says otherwise (previews). */
val LocalLianjiColors = staticCompositionLocalOf { lianjiColors(LianjiBlue, dark = false) }

/** Material's colours on the light pages: white cards (and dialogs, menus, sheets) on a grey page. */
internal fun lightSchemeFor(p: Palette, c: LianjiColors): ColorScheme = colorSchemeFor(p).copy(
    background = c.page,
    onBackground = c.label,
    surface = c.card,
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = c.fill,
    onSurfaceVariant = Color(0xFF6C6C70),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    // Material's cards are filled with this: white on the grey page, like the app's own.
    surfaceContainerHighest = c.card,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE3E3E8),
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFFD1D1D6),
)

/** Material's colours on the dark pages, so dialogs and menus match them. */
internal fun darkSchemeFor(c: LianjiColors, p: Palette): ColorScheme {
    val container = lerp(c.card, c.accent, 0.3f)
    return darkColorScheme(
        primary = c.accent,
        onPrimary = c.onAccent,
        primaryContainer = container,
        onPrimaryContainer = Color.White,
        inversePrimary = p.primary,
        secondary = c.accent,
        onSecondary = c.onAccent,
        secondaryContainer = container,
        onSecondaryContainer = Color.White,
        tertiary = SetHardColor,
        onTertiary = Color.Black,
        error = Color(0xFFFF453A),
        onError = Color.Black,
        errorContainer = Color(0xFF5C1A16),
        onErrorContainer = Color(0xFFFFDAD6),
        background = c.page,
        onBackground = c.label,
        surface = c.card,
        onSurface = c.label,
        surfaceVariant = c.fill,
        onSurfaceVariant = Color(0xFFAEAEB2),
        surfaceTint = c.accent,
        inverseSurface = Color(0xFFE5E5EA),
        inverseOnSurface = DarkCard,
        outline = Color(0xFF8E8E93),
        outlineVariant = Color(0xFF3A3A3C),
        scrim = Color.Black,
        surfaceBright = Color(0xFF3A3A3C),
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0E0E10),
        surfaceContainer = c.card,
        // Dialogs: the card's grey, so the grey fields inside them show.
        surfaceContainerHigh = c.card,
        // Material's cards are filled with this: dark grey on the black page.
        surfaceContainerHighest = c.card,
    )
}

/** The look picked in Settings, for the theme to follow at once when it changes. */
object AppLookState {
    private val state = MutableStateFlow<AppLook?>(null)

    fun flow(context: Context): StateFlow<AppLook?> {
        if (state.value == null) state.value = AppSettings(context).look
        return state.asStateFlow()
    }

    fun set(context: Context, look: AppLook) {
        AppSettings(context).look = look
        state.value = look
    }
}

/** Dark status and navigation bar icons over light pages, light ones over dark pages. */
@Composable
internal fun SystemBarIcons(light: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view, light) {
        val controller = view.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = light
        controller?.isAppearanceLightNavigationBars = light
        onDispose {}
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
