package com.gymlog.app.ui.workout

import com.gymlog.app.ui.common.AccentPill
import com.gymlog.app.ui.theme.LocalLianjiColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.formatMMSS

/** The rest counting down along the bottom of the workout, with more time and 跳过. */
@Composable
fun RestTimerBottomBar(
    remainingSeconds: Int,
    totalSeconds: Int,
    extendSeconds: Int,
    onExtend: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLianjiColors.current
    val progress = if (totalSeconds > 0) remainingSeconds.toFloat() / totalSeconds else 0f

    Surface(color = c.card, modifier = modifier.fillMaxWidth()) {
        // The bar replaces the app's bottom nav here, so it keeps clear of the system navigation bar itself.
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            WorkoutProgressLine(progress)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (remainingSeconds > 0) {
                    Column {
                        Text(
                            formatMMSS(remainingSeconds),
                            color = c.label,
                            fontSize = 34.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.SemiBold,
                            // Figures of one width, so the time doesn't shift as it counts.
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(tr("休息", "Rest"), color = c.label2, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        "+${formatMMSS(extendSeconds)}",
                        color = c.label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onExtend)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    // Ends the rest now, for when you're ready before the time is up.
                    AccentPill(stringResource(R.string.timer_skip), onDismiss)
                } else {
                    Text(
                        stringResource(R.string.timer_complete),
                        color = c.label,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    WorkoutRoundButton(Icons.Default.Close, stringResource(R.string.timer_dismiss), onDismiss)
                }
            }
        }
    }
}
