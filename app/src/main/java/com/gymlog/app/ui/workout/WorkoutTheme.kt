package com.gymlog.app.ui.workout

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.gymlog.app.data.WorkoutLook
import com.gymlog.app.data.tr
import com.gymlog.app.ui.theme.SetHardColor
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/**
 * The workout screen's colours, after openGym's (frontend/src/index.css, AGPL-3.0; see NOTICE.md):
 * iOS-like greys with the cards a step off the page, faint secondary text, and the colour picked
 * in Settings as the one accent. Dark is a black page with dark-grey cards.
 */
@Immutable
data class WorkoutColors(
    val dark: Boolean,
    /** Behind the cards. */
    val page: Color,
    val card: Color,
    /** Fields on a card: steppers, chips, round buttons. */
    val fill: Color,
    val label: Color,
    /** Secondary text. */
    val label2: Color,
    /** Faint: the ring of a set still to do, a button that can't be used. */
    val label3: Color,
    val accent: Color,
    /** Text and icons on [accent]. */
    val onAccent: Color,
    /** A wash of [accent] for chips that are on. */
    val accentSoft: Color,
    /** Records. */
    val gold: Color,
)

private val DarkCard = Color(0xFF1C1C1E)

fun workoutColors(accent: Color, dark: Boolean): WorkoutColors = if (dark) {
    // The app's accents are dark enough to carry white text; on black they need lifting, and then
    // carry black text instead (as openGym's do).
    val lifted = lerp(accent, Color.White, 0.35f)
    WorkoutColors(
        dark = true,
        page = Color.Black,
        card = DarkCard,
        fill = Color(0xFF2C2C2E),
        label = Color.White,
        label2 = Color(0x99EBEBF5),
        label3 = Color(0x4DEBEBF5),
        accent = lifted,
        onAccent = Color.Black,
        accentSoft = lerp(DarkCard, lifted, 0.22f),
        gold = Color(0xFFFFD60A),
    )
} else {
    WorkoutColors(
        dark = false,
        page = Color(0xFFF2F2F7),
        card = Color.White,
        fill = Color(0xFFEFEFF4),
        label = Color.Black,
        label2 = Color(0xBF3C3C43),
        label3 = Color(0x4D3C3C43),
        accent = accent,
        onAccent = Color.White,
        accentSoft = lerp(Color.White, accent, 0.12f),
        gold = Color(0xFF9A6700),
    )
}

/** Light until a [WorkoutTheme] says otherwise (previews, anything shown outside the workout). */
val LocalWorkoutColors = staticCompositionLocalOf { workoutColors(Color(0xFF2347D5), dark = false) }

/** Material's colours for the dialogs and menus opened from a dark workout screen. */
private fun darkSchemeFor(c: WorkoutColors, light: ColorScheme): ColorScheme {
    val container = lerp(c.card, c.accent, 0.3f)
    return darkColorScheme(
        primary = c.accent,
        onPrimary = c.onAccent,
        primaryContainer = container,
        onPrimaryContainer = Color.White,
        inversePrimary = light.primary,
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
        onSurfaceVariant = c.label2,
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
        surfaceContainerHigh = c.fill,
        surfaceContainerHighest = Color(0xFF3A3A3C),
    )
}

/** The workout screen in [look], with everything opened from it (dialogs, menus) to match. */
@Composable
fun WorkoutTheme(look: WorkoutLook, content: @Composable () -> Unit) {
    val dark = when (look) {
        WorkoutLook.SYSTEM -> isSystemInDarkTheme()
        WorkoutLook.LIGHT -> false
        WorkoutLook.DARK -> true
    }
    val app = MaterialTheme.colorScheme
    val colors = remember(app.primary, dark) { workoutColors(app.primary, dark) }
    val scheme = remember(app, colors) { if (dark) darkSchemeFor(colors, app) else app.copy(background = colors.page) }
    SystemBarIcons(light = !dark)
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalWorkoutColors provides colors, content = content)
    }
}

/** Dark status and navigation bar icons over a light screen, light ones over a dark one; back to the app's (dark icons) on leaving. */
@Composable
private fun SystemBarIcons(light: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view, light) {
        val controller = view.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = light
        controller?.isAppearanceLightNavigationBars = light
        onDispose {
            controller?.isAppearanceLightStatusBars = true
            controller?.isAppearanceLightNavigationBars = true
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** A round grey button with an icon, as openGym's "···". */
@Composable
fun WorkoutRoundButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalWorkoutColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(c.fill)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
    ) {
        Icon(icon, contentDescription = description, tint = c.label, modifier = Modifier.size(20.dp))
    }
}

/** The one filled button of a bar: 完成, 跳过. */
@Composable
fun AccentPill(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    val c = LocalWorkoutColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) c.accent else c.fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp)
    ) {
        Text(
            text,
            color = if (enabled) c.onAccent else c.label3,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** A thin bar filled to [fraction] in the accent. */
@Composable
fun WorkoutProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    val c = LocalWorkoutColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(c.fill)
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(c.accent)
        )
    }
}

/** "1:05:09" or "24:10": how long since [from]. */
fun elapsedText(from: Instant, now: Instant): String {
    val s = Duration.between(from, now).seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * The top of the workout: its name, the time since it started and the sets done, a menu for the
 * rarer things, 完成, and a line filling up as the sets are done.
 */
@Composable
fun WorkoutTopBar(
    title: String,
    startedAt: Instant?,
    setsDone: Int,
    setsTotal: Int,
    canFinish: Boolean,
    onFinish: () -> Unit,
    finishLabel: String,
    menu: List<Pair<String, () -> Unit>>,
) {
    val c = LocalWorkoutColors.current
    // Only this line ticks every second, not the whole screen.
    val now by produceState(Instant.now()) {
        while (true) {
            delay(1000)
            value = Instant.now()
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.page)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = c.label,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sets = tr("$setsDone/$setsTotal 组", "$setsDone/$setsTotal sets")
                Text(
                    listOfNotNull(startedAt?.let { elapsedText(it, now) }, sets).joinToString(" · "),
                    color = c.label2,
                    fontSize = 13.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            if (menu.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                Box {
                    WorkoutRoundButton(Icons.Default.MoreHoriz, tr("更多", "More"), { open = true })
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        menu.forEach { (label, action) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
                        }
                    }
                }
            }
            AccentPill(finishLabel, onFinish, enabled = canFinish)
        }
        Spacer(Modifier.height(10.dp))
        WorkoutProgressLine(if (setsTotal > 0) setsDone.toFloat() / setsTotal else 0f, Modifier.padding(end = 4.dp))
    }
}
