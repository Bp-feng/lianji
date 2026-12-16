package com.gymlog.app.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.restSecondsFor
import com.gymlog.app.data.workoutFlow
import com.gymlog.app.notification.RestTimerNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 「做完」 on a notification: logs the set it shows as planned, on the lock screen too, then starts
 * the rest (or, in a superset, shows whose turn it is). Anything else about a set is done in the app.
 */
class LogSetReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val setId = intent.getLongExtra(EXTRA_SET_ID, 0L)
        val status = if (intent.getBooleanExtra(EXTRA_HARD, false)) SetStatus.HARD else SetStatus.EASY
        // The next set's buttons can come up right where these were: a double tap would log both.
        val now = SystemClock.elapsedRealtime()
        if (now - lastTapMs < DOUBLE_TAP_MS) return
        lastTapMs = now
        val result = goAsync()
        scope.launch {
            try {
                log(context.applicationContext, setId, status)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_SET_ID = "set_id"
        private const val EXTRA_HARD = "hard"
        private const val DOUBLE_TAP_MS = 2000L

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var lastTapMs = -DOUBLE_TAP_MS

        private val _logged = MutableStateFlow(0)
        /** Goes up with each set logged here, for the workout screen to take over what changed. */
        val logged: StateFlow<Int> = _logged.asStateFlow()

        fun intent(context: Context, setId: Long, hard: Boolean): PendingIntent = PendingIntent.getBroadcast(
            context,
            if (hard) 1 else 0,
            Intent(context, LogSetReceiver::class.java).putExtra(EXTRA_SET_ID, setId).putExtra(EXTRA_HARD, hard),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        /** Leaving the app during a workout: its next set stays at hand, unless a countdown is showing it. */
        fun offerNext(context: Context) {
            scope.launch {
                val db = GymLogDatabase.getDatabase(context)
                val session = db.workoutSessionDao().getInProgressSession() ?: return@launch
                val next = db.workoutFlow(context, session).next() ?: return@launch
                // Checked last: the countdown of a set logged just before leaving may only be starting.
                if (!RestTimerService.timerState.value.isRunning) RestTimerNotification.showNext(context, session.id, next)
            }
        }

        private suspend fun log(context: Context, setId: Long, status: SetStatus) {
            val db = GymLogDatabase.getDatabase(context)
            val sessions = db.workoutSessionDao()
            val set = sessions.getSet(setId)
            val session = set?.let { sessions.getById(it.sessionId) }
            if (set == null || session?.status != SessionStatus.IN_PROGRESS) {
                // The workout was finished or deleted meanwhile.
                RestTimerNotification.cancelDone(context)
                return
            }
            // Already logged in the app: just show what comes next now.
            val logsIt = set.status == SetStatus.PENDING
            if (logsIt) {
                sessions.updateSet(set.copy(status = status))
                _logged.update { it + 1 }
                ForgottenWorkout.touch(context, session.id, setLogged = true)
            }
            val flow = db.workoutFlow(context, session)
            val next = flow.next()
            if (logsIt && next != null && flow.restsAfter(set.exerciseId)) {
                val seconds = restSecondsFor(set.exerciseId, flow.restByExercise, AppSettings(context).defaultRestSeconds)
                try {
                    RestTimerService.start(context, seconds, session.id)
                    return
                } catch (_: Exception) {
                    // Not allowed from the background right now: the next set then, without a countdown.
                }
            }
            RestTimerNotification.showNext(context, session.id, next)
        }
    }
}
