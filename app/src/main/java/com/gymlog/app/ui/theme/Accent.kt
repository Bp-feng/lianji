package com.gymlog.app.ui.theme

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.gymlog.app.R
import com.gymlog.app.data.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * One colour of the app: the main colour (buttons, the selected tab, charts), a darker one for
 * text on the light one, a light one for highlighted backgrounds, and one in between. White text
 * on the main colour stays readable (contrast 4.5 or more; AccentTest checks).
 */
data class Palette(val primary: Color, val strong: Color, val soft: Color, val mid: Color)

private val BluePalette = Palette(LianjiBlue, LianjiBlueStrong, LianjiBlueSoft, LianjiBlueMid)
private val TealPalette = Palette(Color(0xFF00796B), Color(0xFF00574D), Color(0xFFD3EFEA), Color(0xFF2B9A8B))
private val GreenPalette = Palette(Color(0xFF2E7D32), Color(0xFF1B5E20), Color(0xFFDDF0DE), Color(0xFF4C9A50))
private val PurplePalette = Palette(Color(0xFF6A3FC8), Color(0xFF4F2C9C), Color(0xFFECE4FB), Color(0xFF8763D9))
private val RosePalette = Palette(Color(0xFFC2185B), Color(0xFF8E1145), Color(0xFFFBE2EC), Color(0xFFD94C80))
private val OrangePalette = Palette(Color(0xFFB85200), Color(0xFF8A3D00), Color(0xFFFDEBDB), Color(0xFFD86E1F))
private val GraphitePalette = Palette(Color(0xFF455A64), Color(0xFF2E3D44), Color(0xFFE2E8EB), Color(0xFF62777F))

// Only in the rainbow. The yellow is a dark gold: a bright yellow can't carry white text.
private val RedPalette = Palette(Color(0xFFC62828), Color(0xFF8E1B1B), Color(0xFFFCE3E3), Color(0xFFD9534F))
private val YellowPalette = Palette(Color(0xFF8C6A00), Color(0xFF5E4800), Color(0xFFFFF3CC), Color(0xFFB08A10))

/** The rainbow's week, Monday first: 红 橙 黄 绿 青 蓝 紫. */
val RainbowWeek: List<Palette> =
    listOf(RedPalette, OrangePalette, YellowPalette, GreenPalette, TealPalette, BluePalette, PurplePalette)

/** The colours picked in Settings. The surfaces and the colours of how a set went stay the same whichever. */
enum class Accent(@StringRes val label: Int, private val palette: Palette?) {
    /** 练迹 blue, as the web app and the launcher icon. */
    BLUE(R.string.accent_blue, BluePalette),
    TEAL(R.string.accent_teal, TealPalette),
    GREEN(R.string.accent_green, GreenPalette),
    PURPLE(R.string.accent_purple, PurplePalette),
    ROSE(R.string.accent_rose, RosePalette),
    ORANGE(R.string.accent_orange, OrangePalette),
    GRAPHITE(R.string.accent_graphite, GraphitePalette),

    /** A different colour each day of the week, round the rainbow (the user's idea, 2026-12-02). */
    RAINBOW(R.string.accent_rainbow, null);

    /** The colours on [day]: the rainbow's for that weekday, otherwise always the same. */
    fun paletteOn(day: LocalDate): Palette = palette ?: RainbowWeek[day.dayOfWeek.value - 1]

    companion object {
        fun fromStored(name: String?): Accent = entries.firstOrNull { it.name == name } ?: BLUE
    }
}

/** 练迹's surfaces with [p]'s colours on them. */
fun colorSchemeFor(p: Palette): ColorScheme = LianjiColorScheme.copy(
    primary = p.primary,
    primaryContainer = p.soft,
    onPrimaryContainer = p.strong,
    secondary = p.mid,
    secondaryContainer = p.soft,
    onSecondaryContainer = p.strong,
    surfaceTint = p.primary,
)

/** The colour picked, for the theme to follow at once when it changes. */
object AppAccent {
    private val state = MutableStateFlow<Accent?>(null)

    /** The picked colour, read from Settings the first time. */
    fun flow(context: Context): StateFlow<Accent?> {
        if (state.value == null) state.value = Accent.fromStored(AppSettings(context).accent)
        return state.asStateFlow()
    }

    fun set(context: Context, accent: Accent) {
        AppSettings(context).accent = accent.name
        state.value = accent
    }
}
