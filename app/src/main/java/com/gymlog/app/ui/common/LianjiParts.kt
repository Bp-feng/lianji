package com.gymlog.app.ui.common

import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.tr
import com.gymlog.app.ui.theme.LocalLianjiColors

/*
 * The parts every page is built from, redrawn in Compose after openGym's (frontend/src/index.css
 * and components/ui.jsx, AGPL-3.0; see NOTICE.md): a large title, white (or dark-grey) cards with
 * 14 dp corners on a grey (or black) page, grouped rows with coloured icon squares, round icon
 * buttons, small tags and a segmented control. No code, name or icon of openGym's is used.
 */

val CardShape = RoundedCornerShape(14.dp)

/** iOS's system colours, for icon squares that tell things apart (plans, settings groups). */
object Tints {
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF30C158)
    val Orange = Color(0xFFFF9500)
    val Red = Color(0xFFFF3B30)
    val Teal = Color(0xFF30B0C7)
    val Indigo = Color(0xFF5856D6)
    val Pink = Color(0xFFFF2D55)
    val Purple = Color(0xFFAF52DE)
    val Gray = Color(0xFF8E8E93)
    val Yellow = Color(0xFFFFB800)

    /** [Orange] dark or light enough for small text on a wash of it: something to look at. */
    fun orangeInk(dark: Boolean) = if (dark) Color(0xFFFFB340) else Color(0xFF9A6200)

    private val cycle = listOf(Blue, Green, Orange, Purple, Teal, Pink, Indigo)

    /** The same colour for the same thing every time. */
    fun of(key: Long): Color = cycle[Math.floorMod(key, cycle.size.toLong()).toInt()]
}

/** Space between the page's edge and its cards. */
val PagePadding = 16.dp

/** The padding of a scrolling page: its sides, and room below the last card. */
val PageContentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 24.dp)

/**
 * A page's top: [title] large and bold, [subtitle] faint under it, round buttons on the right
 * ([actions]); on a page opened from another, a back link above the title. It scrolls with the page.
 */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backLabel: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalLianjiColors.current
    Column(modifier.fillMaxWidth().padding(top = if (onBack != null) 2.dp else 10.dp, bottom = 14.dp)) {
        if (onBack != null) BackLink(backLabel ?: tr("返回", "Back", "Indietro"), onBack)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = c.label,
                    fontSize = 32.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle != null) {
                    Text(subtitle, color = c.label2, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp), maxLines = 2)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

/** "‹ 日历": back to the page this one was opened from, in the accent. */
@Composable
fun BackLink(label: String, onClick: () -> Unit) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(end = 8.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = c.accentInk, modifier = Modifier.size(28.dp))
        Text(label, color = c.accentInk, fontSize = 17.sp)
    }
}

/** A round button with an icon, on the card colour (on the page) or [container]. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color? = null,
    tint: Color? = null,
) {
    val c = LocalLianjiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(container ?: c.card)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (enabled) tint ?: c.label else c.label3, modifier = Modifier.size(20.dp))
    }
}

/** A pill in a wash of the accent, for a page's own action ("✦ 教练", "动作"). */
@Composable
fun TintedPill(text: String, onClick: () -> Unit, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(c.accentSoft)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = c.accentInk, modifier = Modifier.size(18.dp))
        Text(text, color = c.accentInk, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** The one filled button of a bar or a card: 完成, 跳过, 开始. */
@Composable
fun AccentPill(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) c.accent else c.fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
    ) {
        Text(text, color = if (enabled) c.onAccent else c.label3, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A card: rounded, a step off the page, nothing drawn round it. */
@Composable
fun LianjiCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalLianjiColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(c.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** A card's top line: an icon square, a title (and a faint line under it), something on the right. */
@Composable
fun CardHead(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color? = null,
    subtitle: String? = null,
    action: @Composable (() -> Unit)? = null,
) {
    val c = LocalLianjiColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (icon != null) IconSquare(icon, tint)
        Column(Modifier.weight(1f)) {
            Text(title, color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
            if (subtitle != null) Text(subtitle, color = c.label2, fontSize = 13.sp, lineHeight = 17.sp)
        }
        action?.invoke()
    }
}

/** A small faint label over a card's content ("每周训练量"). */
@Composable
fun CardLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = LocalLianjiColors.current.label2, fontSize = 13.sp, modifier = modifier.padding(bottom = 8.dp))
}

/** A rounded square with a white icon, as at the start of a settings row. [tint] null: the accent. */
@Composable
fun IconSquare(icon: ImageVector, tint: Color? = null, size: Dp = 30.dp) {
    val c = LocalLianjiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .background(tint ?: c.accent),
    ) {
        Icon(icon, contentDescription = null, tint = if (tint == null) c.onAccent else Color.White, modifier = Modifier.size(size * 0.6f))
    }
}

/** One row standing on its own as a card (a plan, a workout, a food): [content] in a row, a chevron if it opens. */
@Composable
fun ItemCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = onClick != null,
    content: @Composable RowScope.() -> Unit,
) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(CardShape)
            .background(c.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        content()
        if (chevron) Chevron()
    }
}

/** Title and faint subtitle, taking the room left in a row. */
@Composable
fun RowScope.RowText(title: String, subtitle: String? = null, titleWeight: FontWeight = FontWeight.Normal, titleColor: Color? = null) {
    val c = LocalLianjiColors.current
    Column(Modifier.weight(1f)) {
        Text(title, color = titleColor ?: c.label, fontSize = 17.sp, fontWeight = titleWeight, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) Text(subtitle, color = c.label2, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 1.dp))
    }
}

@Composable
fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = LocalLianjiColors.current.label3,
        modifier = Modifier.size(22.dp),
    )
}

/** A group of rows on one card, with a faint title above and an optional note below. */
@Composable
fun Section(
    modifier: Modifier = Modifier,
    title: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalLianjiColors.current
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            Text(title, color = c.label2, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 7.dp).semantics { heading() })
        }
        Column(Modifier.fillMaxWidth().clip(CardShape).background(c.card), content = content)
        if (footer != null) {
            Text(footer, color = c.label2, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 7.dp))
        }
    }
}

/**
 * A row of a [Section]: an icon square, a title (and subtitle), a value on the right, a chevron when
 * it opens something. [divider]: a hairline above it (every row but the first).
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    value: String? = null,
    chevron: Boolean = false,
    divider: Boolean = false,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = LocalLianjiColors.current
    val inset = if (icon != null) 56.dp else 16.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(c.sep, inset) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (icon != null) IconSquare(icon, iconTint)
        val titleColor = if (danger) Color(0xFFFF3B30) else null
        if (value == null) RowText(title, subtitle, titleColor = titleColor) else TitleAndValue(title, subtitle, value, titleColor ?: c.label)
        trailing?.invoke()
        if (chevron) Chevron()
    }
}

/**
 * A row's title (and [subtitle]) with its [value] on the right. A value so long that the title would be cut or squeezed to
 * a character a line (「2026年12月21日 星期一」 on a narrow phone) goes under the title instead.
 */
@Composable
private fun RowScope.TitleAndValue(title: String, subtitle: String?, value: String, titleColor: Color) {
    val c = LocalLianjiColors.current
    Layout(
        content = {
            Text(title, color = titleColor, fontSize = 17.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(value, color = c.label2, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = c.label2, fontSize = 13.sp, lineHeight = 17.sp)
        },
        modifier = Modifier.weight(1f),
    ) { parts, limits ->
        val gap = 16.dp.roundToPx()
        val titleWidth = parts[0].maxIntrinsicWidth(Constraints.Infinity)
        val valueWidth = parts[1].maxIntrinsicWidth(Constraints.Infinity)
        val width = if (limits.hasBoundedWidth) limits.maxWidth else titleWidth + gap + valueWidth
        val left = width - gap - valueWidth
        // Beside its value a title may take two lines, if each has room for a few characters.
        val beside = titleWidth <= left || (left >= 96.dp.roundToPx() && titleWidth <= left * 1.8f)
        val room = Constraints(maxWidth = if (beside) left else width)
        val t = parts[0].measure(room)
        val v = parts[1].measure(Constraints(maxWidth = if (beside) valueWidth else width))
        val s = parts.getOrNull(2)?.measure(room)
        val under = if (s != null) s.height + 1.dp.roundToPx() else 0
        if (beside) {
            val height = maxOf(t.height + under, v.height)
            layout(width, height) {
                val top = (height - t.height - under) / 2
                t.placeRelative(0, top)
                s?.placeRelative(0, top + t.height + under - s.height)
                v.placeRelative(width - v.width, (height - v.height) / 2)
            }
        } else {
            val height = t.height + v.height + under
            layout(width, height) {
                t.placeRelative(0, 0)
                v.placeRelative(0, t.height)
                s?.placeRelative(0, height - s.height)
            }
        }
    }
}

/** A hairline across the top, starting [inset] in from the left (iOS lists' separators). */
fun Modifier.hairlineTop(color: Color, inset: Dp = 0.dp): Modifier = drawBehind {
    drawLine(color, Offset(inset.toPx(), 0f), Offset(size.width, 0f), strokeWidth = 0.5.dp.toPx())
}

/** A small label: faint grey, or in the accent. */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, accent: Boolean = false, color: Color? = null, icon: ImageVector? = null) {
    val c = LocalLianjiColors.current
    val fg = color ?: if (accent) c.accentInk else c.label2
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) c.accentSoft else c.fill)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** One of a few choices side by side, the picked one raised (1月 3月 1年 全部). */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(c.segTrack)
            .padding(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (on) c.segOn else Color.Transparent)
                    .semantics { this.selected = on }
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Text(
                    label,
                    color = if (on) c.label else c.label2,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * [size], or smaller (down to 12 sp) when one of [values] is too long for a line [width] wide: numbers that stand
 * together keep one size, and none loses its end.
 */
@Composable
fun fittingSize(values: List<String>, size: TextUnit, weight: FontWeight, width: Dp): TextUnit {
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontWeight = weight)
    val room = with(LocalDensity.current) { width.toPx() }
    return remember(measurer, values, size, style, room) {
        fun fits(sp: Float) = values.all { measurer.measure(it, style.copy(fontSize = sp.sp), softWrap = false, maxLines = 1).size.width <= room }
        var sp = size.value
        while (sp > 12f && !fits(sp)) sp -= 0.5f
        sp.sp
    }
}

/** A few numbers on one card, side by side with hairlines between ("训练 3 次 | 组数 46 | …"). */
@Composable
fun NumberStrip(items: List<Pair<String, String>>, modifier: Modifier = Modifier, highlight: Set<Int> = emptySet()) {
    val c = LocalLianjiColors.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val size = fittingSize(items.map { it.second }, 21.sp, FontWeight.SemiBold, maxWidth / items.size - 25.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(CardShape)
                .background(c.card),
        ) {
            items.forEachIndexed { i, (label, value) ->
                if (i > 0) Box(Modifier.width(0.5.dp).fillMaxHeight().background(c.sep))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 11.dp)) {
                    Text(label, color = c.label2, fontSize = 13.sp, maxLines = 2, lineHeight = 17.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        value,
                        color = if (i in highlight) c.accentInk else c.label,
                        fontSize = size,
                        // The same for figures and 汉字, whose lines are taller, so that they stand level.
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A thin bar filled to [fraction] in the accent (or [color]). */
@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp, color: Color? = null) {
    val c = LocalLianjiColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(c.fill),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .background(color ?: c.accent),
        )
    }
}

/** Faint centred text for a page or card with nothing in it yet. */
@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = LocalLianjiColors.current.label2,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp),
    )
}

/** An on/off switch in the accent, its knob white and full size in both states (iOS's). */
@Composable
fun LianjiSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    androidx.compose.material3.Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        // A thumb with content is drawn full size even when off.
        thumbContent = {},
        colors = androidx.compose.material3.SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = c.accent,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = if (c.dark) Color(0xFF39393D) else Color(0xFFE5E5EA),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

/**
 * A row of a group drawn as separate list items (in a LazyColumn): the card colour behind it,
 * the group's top corners on the first, its bottom corners on the last, a hairline above the rest.
 */
@Composable
fun Modifier.groupedRow(index: Int, count: Int, inset: Dp = 16.dp): Modifier {
    val c = LocalLianjiColors.current
    val r = 14.dp
    val shape = RoundedCornerShape(
        topStart = if (index == 0) r else 0.dp,
        topEnd = if (index == 0) r else 0.dp,
        bottomStart = if (index == count - 1) r else 0.dp,
        bottomEnd = if (index == count - 1) r else 0.dp,
    )
    return this
        .clip(shape)
        .background(c.card)
        .then(if (index > 0) Modifier.hairlineTop(c.sep, inset) else Modifier)
}

/** The faint heading over a group of rows in a LazyColumn. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = LocalLianjiColors.current.label2,
        fontSize = 13.sp,
        modifier = modifier.padding(start = 4.dp, top = 14.dp, bottom = 7.dp).semantics { heading() },
    )
}

/** A search box: a soft grey rounded field with a magnifier, and a clear button once typed in. */
@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.segTrack)
            .padding(start = 10.dp, end = 4.dp),
    ) {
        Icon(androidx.compose.material.icons.Icons.Default.Search, contentDescription = null, tint = c.label2, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f).padding(vertical = 9.dp)) {
            if (value.isEmpty()) Text(placeholder, color = c.label2, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = c.label, fontSize = 16.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = tr("清空", "Clear", "Cancella")) { onValueChange("") },
            ) {
                Icon(androidx.compose.material.icons.Icons.Default.Cancel, contentDescription = tr("清空", "Clear", "Cancella"), tint = c.label3, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** A pill to pick or filter by; filled with the accent when on. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, onCard: Boolean = false, enabled: Boolean = true) {
    val c = LocalLianjiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) c.accent else if (onCard) c.fill else c.card)
            .semantics { this.selected = selected }
            .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(text, color = if (selected) c.onAccent else if (enabled) c.label else c.label3, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
