package com.gymlog.app.ui.workout

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.CardShape
import com.gymlog.app.ui.common.HOLD_STEP_SECONDS
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MIN_HOLD_SECONDS
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.StepperRow
import com.gymlog.app.ui.common.WideButton
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.common.heldSeconds
import com.gymlog.app.ui.common.holdSecondsLeft
import com.gymlog.app.ui.common.holdText
import com.gymlog.app.ui.common.stepHold
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.theme.SetEasyColor
import com.gymlog.app.ui.theme.SetHardColor
import com.gymlog.app.ui.theme.SetPartialColor
import com.gymlog.app.ui.workouts.DEFAULT_HOLD_SECONDS
import kotlinx.coroutines.delay

private enum class HoldPhase { READY, RUNNING, PAUSED, STOPPED, DONE }

/**
 * Records one set of a timed exercise. The countdown is optional: start it and hold, or skip it
 * and just say how the set went (then the planned time is recorded).
 */
@Composable
fun TimedSetModal(
    info: SelectedSetInfo,
    /** The countdown should run for this many seconds (the service does the alarm at the end). */
    onHoldRun: (seconds: Int) -> Unit,
    /** The countdown should stop: paused, ended early or abandoned. */
    onHoldHalt: () -> Unit,
    onComplete: (status: SetStatus, seconds: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var target by remember { mutableIntStateOf(info.set.durationSec ?: DEFAULT_HOLD_SECONDS) }
    var phase by remember { mutableStateOf(HoldPhase.READY) }
    // Time held before the current run, plus when the current run started (elapsedRealtime).
    var bankedMs by remember { mutableLongStateOf(0L) }
    var runStartedAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    fun elapsedMs(): Long = bankedMs + if (phase == HoldPhase.RUNNING) now - runStartedAt else 0L

    if (phase == HoldPhase.RUNNING) {
        LaunchedEffect(runStartedAt) {
            while (true) {
                now = SystemClock.elapsedRealtime()
                if (holdSecondsLeft(target, elapsedMs()) == 0) {
                    bankedMs = target * 1000L
                    phase = HoldPhase.DONE
                    break
                }
                delay(100)
            }
        }
    }
    // Cancelled, or the screen went away: don't leave an alarm running for a hold nobody's timing.
    DisposableEffect(Unit) { onDispose { if (phase == HoldPhase.RUNNING) onHoldHalt() } }

    // What gets recorded: the plan if the timer wasn't used, else what was actually held.
    val recordedSeconds = if (phase == HoldPhase.READY) target else heldSeconds(target, elapsedMs())

    val c = LocalLianjiColors.current
    val holding = phase == HoldPhase.RUNNING || phase == HoldPhase.PAUSED
    // A stray tap beside it, or a swipe, must not throw away a hold in progress.
    LianjiSheet(
        onDismissRequest = onDismiss,
        title = info.exerciseName,
        subtitle = stringResource(R.string.modal_set_n, info.setIndex + 1),
        dismissible = !holding,
    ) {
        // The big number: time left while holding, otherwise what will be recorded.
        val bigSeconds = if (holding) holdSecondsLeft(target, elapsedMs()) else recordedSeconds
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(c.card)
                .padding(vertical = 14.dp)
        ) {
            Text(
                formatMMSS(bigSeconds),
                fontSize = 56.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = if (phase == HoldPhase.DONE) SetEasyColor else c.label
            )
            Text(
                when (phase) {
                    HoldPhase.READY -> stringResource(R.string.modal_duration)
                    HoldPhase.RUNNING, HoldPhase.PAUSED -> holdText(target)
                    HoldPhase.DONE -> stringResource(R.string.timer_done)
                    HoldPhase.STOPPED -> stringResource(R.string.timer_held, holdText(recordedSeconds))
                },
                color = if (phase == HoldPhase.DONE) SetEasyColor else c.label2,
                fontSize = 15.sp
            )
            if (holding) {
                WorkoutProgressTrack(
                    (elapsedMs() / 1000f / target.coerceAtLeast(1)).coerceIn(0f, 1f),
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp)
                )
            }
        }

        when (phase) {
            HoldPhase.READY -> {
                Section {
                    StepperRow(
                        title = tr("目标时间", "Target", "Obiettivo"),
                        value = holdText(target),
                        onMinus = { target = stepHold(target, -HOLD_STEP_SECONDS) },
                        onPlus = { target = stepHold(target, HOLD_STEP_SECONDS) },
                        minusEnabled = target > MIN_HOLD_SECONDS,
                        valueWidth = 84.dp,
                    )
                }
                WideButton(
                    stringResource(R.string.timer_start),
                    {
                        onHoldRun(target)
                        now = SystemClock.elapsedRealtime()
                        runStartedAt = now
                        phase = HoldPhase.RUNNING
                    },
                    icon = Icons.Default.PlayArrow
                )
                ResultRows(stringResource(R.string.timer_skip_hint), recordedSeconds, onComplete)
            }

            HoldPhase.RUNNING, HoldPhase.PAUSED -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    val running = phase == HoldPhase.RUNNING
                    WideButton(
                        stringResource(if (running) R.string.timer_pause else R.string.timer_resume),
                        {
                            now = SystemClock.elapsedRealtime()
                            if (phase == HoldPhase.RUNNING) {
                                bankedMs += now - runStartedAt
                                phase = HoldPhase.PAUSED
                                onHoldHalt()
                            } else {
                                onHoldRun(holdSecondsLeft(target, bankedMs))
                                runStartedAt = now
                                phase = HoldPhase.RUNNING
                            }
                        },
                        modifier = Modifier.weight(1f),
                        primary = !running,
                        icon = if (running) Icons.Default.Pause else Icons.Default.PlayArrow
                    )
                    WideButton(
                        stringResource(R.string.timer_stop),
                        {
                            now = SystemClock.elapsedRealtime()
                            if (phase == HoldPhase.RUNNING) {
                                bankedMs += now - runStartedAt
                                onHoldHalt()
                            }
                            phase = HoldPhase.STOPPED
                        },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        icon = Icons.Default.Stop
                    )
                }
            }

            HoldPhase.DONE, HoldPhase.STOPPED -> ResultRows(tr("这组怎么样", "How did it go", "Com'è andata"), recordedSeconds, onComplete)
        }

        // Always here, so pausing doesn't resize the sheet and move the buttons from under a
        // finger that wants to tap "resume" in the same spot.
        // (A hold still running is halted as the sheet goes, below.)
        QuietButton(stringResource(R.string.action_cancel), onDismiss)
    }
}

/** How the set went, one tap each, tinted as on the card. */
@Composable
private fun ResultRows(title: String, seconds: Int, onComplete: (SetStatus, Int) -> Unit) {
    Section(title = title) {
        MenuRow(
            stringResource(R.string.status_easy),
            { onComplete(SetStatus.EASY, seconds) },
            subtitle = tr("坚持住了，还有余力", "Held it, with some left", "Tenuta, con margine"),
            icon = Icons.Default.Check,
            tint = SetEasyColor,
        )
        MenuRow(
            stringResource(R.string.status_hard),
            { onComplete(SetStatus.HARD, seconds) },
            subtitle = tr("坚持住了，但很吃力", "Held it, but it was hard", "Tenuta, ma è stata dura"),
            icon = Icons.Default.Whatshot,
            tint = SetHardColor,
            divider = true,
        )
        MenuRow(
            stringResource(R.string.status_could_not_hold),
            { onComplete(SetStatus.PARTIAL, seconds) },
            subtitle = tr("记下实际坚持的时间", "What you held is recorded", "Viene registrato quanto hai tenuto"),
            icon = Icons.Default.Warning,
            tint = SetPartialColor,
            divider = true,
        )
    }
}
