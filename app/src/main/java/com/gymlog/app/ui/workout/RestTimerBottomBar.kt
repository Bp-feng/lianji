package com.gymlog.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.AccentPill
import com.gymlog.app.ui.common.Chip
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.WideButton
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.delay

/** What − takes off a rest. */
const val REST_LESS_SECONDS = 15

/**
 * The rest along the bottom of the workout, after openGym's (components/RestTimer.jsx, AGPL-3.0;
 * see NOTICE.md): the time left, which opens a sheet to set it, then less time, more time and 跳过,
 * with the rest's progress along the top edge. A rest that has run out ([readySinceMs]) counts on
 * from its end, "+0:23", until it is closed or the next set starts a new one.
 */
@Composable
fun RestTimerBottomBar(
    remainingSeconds: Int,
    totalSeconds: Int,
    extendSeconds: Int,
    readySinceMs: Long?,
    onLess: () -> Unit,
    onExtend: () -> Unit,
    onSetTime: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLianjiColors.current
    val ready = readySinceMs != null
    val progress = if (!ready && totalSeconds > 0) remainingSeconds.toFloat() / totalSeconds else 0f
    val over by produceState(0, readySinceMs) {
        while (readySinceMs != null) {
            value = ((System.currentTimeMillis() - readySinceMs) / 1000).toInt().coerceAtLeast(0)
            delay(1000)
        }
    }

    Surface(color = c.card, modifier = modifier.fillMaxWidth()) {
        // The bar replaces the app's bottom nav here, so it keeps clear of the system navigation bar itself.
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            WorkoutProgressLine(progress)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // The clock is a button: a tap sets the time left (or a new rest, once it is over).
                Column(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClickLabel = tr("改休息时间", "Change the time left", "Cambia il tempo rimanente"), onClick = onSetTime)
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text(
                        if (ready) "+" + formatMMSS(over) else formatMMSS(remainingSeconds),
                        color = if (ready) c.label2 else c.label,
                        fontSize = 30.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        // Figures of one width, so the time doesn't shift as it counts.
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (ready) stringResource(R.string.timer_complete) else tr("休息", "Rest", "Recupero"),
                            color = if (ready) c.accentInk else c.label2,
                            fontSize = 12.sp
                        )
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = c.label3, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (!ready) {
                    BarButton(Icons.Default.Remove, shortTime(REST_LESS_SECONDS), tr("少休息 $REST_LESS_SECONDS 秒", "$REST_LESS_SECONDS seconds less", "$REST_LESS_SECONDS secondi in meno"), onLess)
                }
                BarButton(Icons.Default.Add, shortTime(extendSeconds), tr("多休息 ${shortTime(extendSeconds)}", "${shortTime(extendSeconds)} more", "${shortTime(extendSeconds)} in più"), onExtend)
                AccentPill(
                    if (ready) tr("关闭", "Dismiss", "Chiudi") else stringResource(R.string.timer_skip),
                    onDismiss,
                    modifier = Modifier.height(40.dp)
                )
            }
        }
    }
}

/** "15s" under a minute, else "1:30". */
private fun shortTime(seconds: Int): String = if (seconds < 60) "${seconds}s" else formatMMSS(seconds)

/** A grey pill with a sign and a time, big enough for a sweaty thumb. */
@Composable
private fun BarButton(icon: ImageVector, text: String, description: String, onClick: () -> Unit) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(c.fill)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = c.label, modifier = Modifier.size(16.dp))
        Text(text, color = c.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"))
    }
}

/** Rest lengths one tap away in the sheet. */
private val REST_PRESETS = listOf(30, 60, 90, 120, 150, 180, 240)

/** The longest rest the sheet sets: 10 minutes. */
private const val MAX_REST_SHEET_SECONDS = 600

/**
 * Sets the rest to a round time rather than many taps of +: [initialSeconds] to start from, ±15 s
 * steps or a preset, then 确定 starts the rest at that time (0 ends it, as 跳过).
 */
@Composable
fun RestTimeSheet(initialSeconds: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = LocalLianjiColors.current
    var seconds by remember { mutableIntStateOf(initialSeconds.coerceIn(0, MAX_REST_SHEET_SECONDS)) }
    LianjiSheet(
        onDismissRequest = onDismiss,
        title = tr("休息时间", "Rest time", "Tempo di recupero"),
        subtitle = tr("调到 0:00 就是不休息了，和跳过一样。", "Set it to 0:00 to end the rest now, as Skip does.", "Impostalo a 0:00 per terminare subito il recupero, come fa Salta."),
    ) {
        Section {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                BarButton(Icons.Default.Remove, "15s", tr("少 15 秒", "15 seconds less", "15 secondi in meno")) { seconds = (seconds - 15).coerceAtLeast(0) }
                Text(
                    formatMMSS(seconds),
                    color = c.label,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.weight(1f)
                )
                BarButton(Icons.Default.Add, "15s", tr("多 15 秒", "15 seconds more", "15 secondi in più")) { seconds = (seconds + 15).coerceAtMost(MAX_REST_SHEET_SECONDS) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            REST_PRESETS.take(4).forEach { p -> Chip(formatMMSS(p), seconds == p, { seconds = p }, Modifier.weight(1f)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            REST_PRESETS.drop(4).forEach { p -> Chip(formatMMSS(p), seconds == p, { seconds = p }, Modifier.weight(1f)) }
            Spacer(Modifier.weight(1f))
        }
        WideButton(tr("确定", "Done", "Fatto"), { onConfirm(seconds) })
        QuietButton(tr("取消", "Cancel", "Annulla"), onDismiss)
    }
}
