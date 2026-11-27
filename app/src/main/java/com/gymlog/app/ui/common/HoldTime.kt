package com.gymlog.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.gymlog.app.R

// Hold times of timed exercises (planks, wall sits), in whole seconds.

const val HOLD_STEP_SECONDS = 5
const val MIN_HOLD_SECONDS = 5
const val MAX_HOLD_SECONDS = 3600

/** [seconds] moved by [delta], kept within [MIN_HOLD_SECONDS]..[MAX_HOLD_SECONDS]. */
fun stepHold(seconds: Int, delta: Int): Int = (seconds + delta).coerceIn(MIN_HOLD_SECONDS, MAX_HOLD_SECONDS)

/**
 * Whole seconds still to go: rounded up, so the display reads 1 until the very end and 0 only
 * once the time is actually up.
 */
fun holdSecondsLeft(targetSeconds: Int, elapsedMs: Long): Int {
    val leftMs = targetSeconds * 1000L - elapsedMs
    return if (leftMs <= 0) 0 else ((leftMs + 999) / 1000).toInt()
}

/** Seconds actually held when stopped after [elapsedMs]: whole seconds, never more than the target. */
fun heldSeconds(targetSeconds: Int, elapsedMs: Long): Int = (elapsedMs / 1000).toInt().coerceIn(0, targetSeconds)

/** "45秒" / "45 s" under a minute, "1:30" from a minute up. */
@Composable
fun holdText(seconds: Int?): String = when {
    seconds == null -> "-"
    seconds < 60 -> stringResource(R.string.duration_seconds, seconds)
    else -> formatMMSS(seconds)
}
