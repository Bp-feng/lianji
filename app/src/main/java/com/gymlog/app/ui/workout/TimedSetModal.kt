package com.gymlog.app.ui.workout

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.SetStatus
import com.gymlog.app.ui.common.HOLD_STEP_SECONDS
import com.gymlog.app.ui.common.MIN_HOLD_SECONDS
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.common.heldSeconds
import com.gymlog.app.ui.common.holdSecondsLeft
import com.gymlog.app.ui.common.holdText
import com.gymlog.app.ui.common.stepHold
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                // A stray tap outside must not throw away a hold in progress.
                if (phase != HoldPhase.RUNNING && phase != HoldPhase.PAUSED) onDismiss()
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { /* consume click */ }
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    info.exerciseName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.modal_set_n, info.setIndex + 1),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                // The big number: time left while holding, otherwise what will be recorded.
                val bigSeconds = when (phase) {
                    HoldPhase.RUNNING, HoldPhase.PAUSED -> holdSecondsLeft(target, elapsedMs())
                    else -> recordedSeconds
                }
                Text(
                    formatMMSS(bigSeconds),
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (phase == HoldPhase.DONE) SetEasyColor else MaterialTheme.colorScheme.primary
                )
                Text(
                    when (phase) {
                        HoldPhase.READY -> stringResource(R.string.modal_duration)
                        HoldPhase.RUNNING, HoldPhase.PAUSED -> holdText(target)
                        HoldPhase.DONE -> stringResource(R.string.timer_done)
                        HoldPhase.STOPPED -> stringResource(R.string.timer_held, holdText(recordedSeconds))
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                when (phase) {
                    HoldPhase.READY -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { target = stepHold(target, -HOLD_STEP_SECONDS) },
                                enabled = target > MIN_HOLD_SECONDS,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.card_decrease_duration))
                            }
                            Text(
                                holdText(target),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(min = 88.dp)
                            )
                            IconButton(
                                onClick = { target = stepHold(target, HOLD_STEP_SECONDS) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.card_increase_duration))
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        BigButton(
                            text = stringResource(R.string.timer_start),
                            icon = Icons.Default.PlayArrow,
                            color = MaterialTheme.colorScheme.primary,
                            onClick = {
                                onHoldRun(target)
                                now = SystemClock.elapsedRealtime()
                                runStartedAt = now
                                phase = HoldPhase.RUNNING
                            }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.timer_skip_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ResultButtons(recordedSeconds, onComplete)
                    }

                    HoldPhase.RUNNING, HoldPhase.PAUSED -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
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
                                modifier = Modifier.weight(1f).height(56.dp)
                            ) {
                                val running = phase == HoldPhase.RUNNING
                                Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(if (running) R.string.timer_pause else R.string.timer_resume))
                            }
                            OutlinedButton(
                                onClick = {
                                    now = SystemClock.elapsedRealtime()
                                    if (phase == HoldPhase.RUNNING) {
                                        bankedMs += now - runStartedAt
                                        onHoldHalt()
                                    }
                                    phase = HoldPhase.STOPPED
                                },
                                modifier = Modifier.weight(1f).height(56.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.timer_stop))
                            }
                        }
                    }

                    HoldPhase.DONE, HoldPhase.STOPPED -> ResultButtons(recordedSeconds, onComplete)
                }

                // Always here, so pausing doesn't resize the dialog and move the buttons from
                // under a finger that wants to tap "resume" in the same spot.
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

@Composable
private fun ResultButtons(seconds: Int, onComplete: (SetStatus, Int) -> Unit) {
    BigButton(stringResource(R.string.status_easy), Icons.Default.Check, SetEasyColor) {
        onComplete(SetStatus.EASY, seconds)
    }
    Spacer(modifier = Modifier.height(8.dp))
    BigButton(stringResource(R.string.status_hard), Icons.Default.Whatshot, SetHardColor) {
        onComplete(SetStatus.HARD, seconds)
    }
    Spacer(modifier = Modifier.height(8.dp))
    BigButton(stringResource(R.string.status_could_not_hold), Icons.Default.Warning, SetPartialColor) {
        onComplete(SetStatus.PARTIAL, seconds)
    }
}

@Composable
private fun BigButton(text: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = color),
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
