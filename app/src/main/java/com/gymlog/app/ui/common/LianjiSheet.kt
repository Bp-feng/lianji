package com.gymlog.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.ui.theme.LocalLianjiColors

/*
 * Sheets from the bottom of the screen, redrawn in Compose after openGym's (frontend/src/sheets.jsx
 * and index.css, AGPL-3.0; see NOTICE.md): a grey (or black) ground with a handle and round top
 * corners, a title, and the choices as rows on cards, each with a small square in front. No code,
 * name or icon of openGym's is used.
 */

private val Red = Color(0xFFFF3B30)

/**
 * A sheet over the bottom of the screen, opened all the way; [content] goes under [title] and
 * [subtitle]. While [dismissible] is false (a hold being timed), a tap beside it, a swipe down or
 * Back leaves it where it is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LianjiSheet(
    onDismissRequest: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalLianjiColors.current
    val canDismiss by rememberUpdatedState(dismissible)
    ModalBottomSheet(
        onDismissRequest = { if (canDismiss) onDismissRequest() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || canDismiss },
        ),
        sheetGesturesEnabled = dismissible,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissible),
        containerColor = c.page,
        contentColor = c.label,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.label3.copy(alpha = 0.6f))
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (title != null) {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Text(title, color = c.label, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
                    if (subtitle != null) {
                        Text(subtitle, color = c.label2, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
            content()
        }
    }
}

/**
 * One choice of a sheet, on a [Section]: a small square ([icon], or [badge] such as "8"), a title
 * and a line under it, a tick when it is the [selected] one. [tint] colours the square (and the
 * row, faintly, when selected); none: a grey square. [accent] and [danger] colour the whole row.
 */
@Composable
fun MenuRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    badge: String? = null,
    tint: Color? = null,
    accent: Boolean = false,
    danger: Boolean = false,
    selected: Boolean = false,
    divider: Boolean = false,
    enabled: Boolean = true,
    chevron: Boolean = false,
) {
    val c = LocalLianjiColors.current
    val square = when {
        danger -> Red.copy(alpha = 0.14f)
        accent -> c.accent
        tint != null -> tint
        else -> c.fill
    }
    val ink = when {
        danger -> Red
        accent -> c.onAccent
        tint != null -> Color.White
        else -> c.label
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(c.sep, if (icon != null || badge != null) 58.dp else 14.dp) else Modifier)
            .background(if (selected && tint != null) tint.copy(alpha = 0.12f) else Color.Transparent)
            .semantics { this.selected = selected }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .alpha(if (enabled) 1f else 0.4f),
    ) {
        if (icon != null || badge != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(square),
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(19.dp))
                } else {
                    Text(badge.orEmpty(), color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        RowText(
            title,
            subtitle,
            titleColor = when {
                danger -> Red
                accent -> c.accentInk
                else -> null
            },
        )
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = tint ?: c.accentInk, modifier = Modifier.size(20.dp))
        if (chevron) Chevron()
    }
}

/** A button across the sheet or page: filled in the accent ([primary]), or grey. */
@Composable
fun WideButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = LocalLianjiColors.current
    val bg = when {
        !enabled -> c.fill
        primary -> c.accent
        else -> c.card
    }
    val fg = when {
        !enabled -> c.label3
        primary -> c.onAccent
        else -> c.accentInk
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(text, color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** Quiet text under the buttons of a sheet (取消). */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(vertical = 10.dp),
    ) {
        Text(text, color = c.label2, fontSize = 16.sp)
    }
}
