package com.gymlog.app.data

/*
 * A workout left running after the gym, after openGym's "forgotten workouts" (frontend/src/lib/
 * forgotten-workout.js, AGPL-3.0; see NOTICE.md): after a while with nothing logged the phone asks
 * "still training?", and if nobody answers the workout ends by itself, at its last set and the
 * usual rest after it, never at "now", so it still reads as the time it really took.
 */

/** How long after the last sign of the workout to ask, in minutes; 0: never ask. */
val FORGOTTEN_ASK_CHOICES = listOf(30, 45, 60, 90, 0)
const val FORGOTTEN_ASK_DEFAULT = 60

/** How long the question waits for an answer before the workout ends by itself. */
const val FORGOTTEN_GRACE_MINUTES = 10

/** When to ask whether the workout still runs, [askMinutes] after [lastActivityMs]; null: never. */
fun forgottenAskAt(lastActivityMs: Long, askMinutes: Int): Long? =
    if (askMinutes <= 0) null else lastActivityMs + askMinutes * 60_000L

/** Asking can fail even after the permission check, for example if notifications are disabled in between. */
internal inline fun postIfAllowed(allowed: () -> Boolean, post: () -> Unit): Boolean = try {
    if (allowed()) {
        post()
        true
    } else false
} catch (_: RuntimeException) {
    false
}

/** Only this still-visible question, after its full grace period, can end the same idle workout. */
internal fun canAutoFinish(
    askedAt: Long,
    visibleAskedAt: Long?,
    now: Long,
    lastActivity: Long,
    askMinutes: Int,
    timerRunning: Boolean,
    anyDone: Boolean,
): Boolean {
    val due = forgottenAskAt(lastActivity, askMinutes) ?: return false
    return anyDone && !timerRunning && askedAt > 0 && visibleAskedAt == askedAt &&
        askedAt >= due && now - askedAt >= FORGOTTEN_GRACE_MINUTES * 60_000L
}

/**
 * The end saved for a workout that ended by itself: its last set ([lastSetMs], else the start)
 * and [restSeconds] after it, not before it started and not after [nowMs].
 */
fun forgottenEnd(startedAtMs: Long, lastSetMs: Long?, restSeconds: Int, nowMs: Long): Long =
    ((lastSetMs ?: startedAtMs) + restSeconds * 1000L).coerceAtMost(nowMs).coerceAtLeast(startedAtMs)

/** 「60 分钟」, 「不问」: the setting's value in Settings. */
fun forgottenAskLabel(minutes: Int): String =
    if (minutes <= 0) tr("不问", "Never", "Mai") else tr("$minutes 分钟", "$minutes min", "$minutes min")
