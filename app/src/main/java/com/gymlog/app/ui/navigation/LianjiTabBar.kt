package com.gymlog.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.workout.elapsedText
import kotlinx.coroutines.delay
import java.time.Instant

/** A tab: its label, and its icon when open and when not (filled and outlined, as iOS does). */
data class TabSpec(val route: String, val label: String, val icon: ImageVector, val iconOff: ImageVector)

/**
 * The bottom bar, after openGym's: two tabs, a round raised start button, two tabs. The start
 * button opens the workout picker; with a workout going it turns orange, counts up, and goes back
 * to that workout.
 */
@Composable
fun LianjiTabBar(
    tabs: List<TabSpec>,
    isOpen: (TabSpec) -> Boolean,
    onTab: (TabSpec) -> Unit,
    live: WorkoutSession?,
    onStart: () -> Unit,
) {
    val c = LocalLianjiColors.current
    val half = tabs.size / 2
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.bar)
            .hairlineTop(c.sep)
            .navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().height(54.dp)) {
            tabs.take(half).forEach { Tab(it, isOpen(it)) { onTab(it) } }
            StartSlot(live, onStart)
            tabs.drop(half).forEach { Tab(it, isOpen(it)) { onTab(it) } }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(tab: TabSpec, open: Boolean, onClick: () -> Unit) {
    val c = LocalLianjiColors.current
    val tint = if (open) c.accentInk else c.label2
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics { selected = open }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
    ) {
        Icon(if (open) tab.icon else tab.iconOff, contentDescription = null, tint = tint, modifier = Modifier.size(25.dp))
        Text(tab.label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.StartSlot(live: WorkoutSession?, onStart: () -> Unit) {
    val c = LocalLianjiColors.current
    val elapsed = live?.let { rememberElapsed(it.startedAt) }
    val color = if (live != null) c.live else c.accent
    val label = elapsed ?: tr("开始", "Start", "Inizia")
    val description = if (elapsed != null) tr("回到训练，已练 $elapsed", "Back to the workout, $elapsed in", "Torna all'allenamento, in corso da $elapsed") else tr("开始训练", "Start a workout", "Inizia un allenamento")
    Box(Modifier.weight(1f).fillMaxHeight()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset(y = (-18).dp)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onStart,
                ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .shadow(6.dp, CircleShape, ambientColor = color, spotColor = color)
                    .clip(CircleShape)
                    .background(color),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(3.dp))
            Text(
                label,
                color = if (live != null) c.live else c.accentInk,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

/** The round start button alone, for the rail on a short screen. */
@Composable
fun StartButton(live: WorkoutSession?, onStart: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalLianjiColors.current
    val elapsed = live?.let { rememberElapsed(it.startedAt) }
    val color = if (live != null) c.live else c.accent
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = if (elapsed != null) tr("回到训练，已练 $elapsed", "Back to the workout, $elapsed in", "Torna all'allenamento, in corso da $elapsed") else tr("开始训练", "Start a workout", "Inizia un allenamento")
            }
            .clickable(role = Role.Button, onClick = onStart)
            .padding(vertical = 6.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp).clip(CircleShape).background(color)) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(28.dp))
        }
        Text(elapsed ?: tr("开始", "Start", "Inizia"), color = if (live != null) c.live else c.accentInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** "24:10", ticking once a second. */
@Composable
private fun rememberElapsed(from: Instant): String {
    val now by produceState(Instant.now(), from) {
        while (true) {
            value = Instant.now()
            delay(1000)
        }
    }
    return elapsedText(from, now)
}
