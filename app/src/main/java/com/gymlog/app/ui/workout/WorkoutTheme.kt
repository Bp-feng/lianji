package com.gymlog.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.gymlog.app.ui.common.AccentPill
import com.gymlog.app.ui.theme.LocalLianjiColors
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.tr
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/** A round grey button with an icon, as openGym's "···". */
@Composable
fun WorkoutRoundButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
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

/** A thin bar filled to [fraction] in the accent. */
@Composable
fun WorkoutProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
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
    val c = LocalLianjiColors.current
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
