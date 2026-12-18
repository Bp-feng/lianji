package com.gymlog.app.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.gymlog.app.MainActivity
import com.gymlog.app.R
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.FORGOTTEN_GRACE_MINUTES
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.SessionExtras
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.cardioMinutes
import com.gymlog.app.data.forgottenAskAt
import com.gymlog.app.data.forgottenEnd
import com.gymlog.app.data.lastingAtLeast
import com.gymlog.app.data.tr
import com.gymlog.app.data.workoutFlow
import com.gymlog.app.notification.RestTimerNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * A workout left running after the gym (ForgottenWorkouts.kt, after openGym's): a while after the
 * last sign of it, unless a rest or a hold is running, a notification asks 「还在练吗？」 with
 * 继续练 and 结束训练. Unanswered for [FORGOTTEN_GRACE_MINUTES], a workout with a set done ends by
 * itself at its last set and the usual rest after it; one with nothing done just keeps the question.
 */
object ForgottenWorkout {
    private const val ACTION_CHECK = "com.gymlog.app.forgotten.CHECK"
    private const val ACTION_GRACE = "com.gymlog.app.forgotten.GRACE"
    private const val ACTION_KEEP = "com.gymlog.app.forgotten.KEEP"
    private const val ACTION_FINISH = "com.gymlog.app.forgotten.FINISH"
    private const val EXTRA_SESSION = "session_id"
    private const val CHANNEL_ID = "forgotten_workout"
    private const val NOTIFICATION_ID = 4201

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _ended = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    /** A workout that ended by itself (its id): the workout screen showing it closes. */
    val ended: SharedFlow<Long> = _ended.asSharedFlow()

    /**
     * A sign of [sessionId] (a set logged when [setLogged], or changed, the workout opened): asks
     * again only later. Nothing for a workout no longer running, as after 完成.
     */
    fun touch(context: Context, sessionId: Long, setLogged: Boolean) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        scope.launch {
            if (inProgress(app)?.id != sessionId) return@launch
            SessionExtras(app).touch(sessionId, now, setLogged)
            cancelQuestion(app)
            cancel(app, ACTION_GRACE)
            schedule(app, sessionId)
        }
    }

    /** The workout was finished or deleted: nothing more to ask. */
    fun clear(context: Context) {
        val app = context.applicationContext
        cancel(app, ACTION_CHECK)
        cancel(app, ACTION_GRACE)
        cancelQuestion(app)
    }

    /** Settings changed how long to wait: the workout running now goes by the new time. */
    fun settingChanged(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val session = GymLogDatabase.getDatabase(app).workoutSessionDao().getInProgressSession()
            if (session == null) clear(app) else schedule(app, session.id)
        }
    }

    /** The check at the last sign of [sessionId] (else its start) plus the minutes from Settings. */
    private fun schedule(context: Context, sessionId: Long, fallbackMs: Long = System.currentTimeMillis()) {
        val last = SessionExtras(context).lastActivity(sessionId) ?: fallbackMs
        val at = forgottenAskAt(last, AppSettings(context).forgottenAskMinutes)
        if (at == null) {
            cancel(context, ACTION_CHECK)
            return
        }
        alarm(context, ACTION_CHECK, sessionId, at)
    }

    /** Exact, as the rest alarm (RestAlarm): an inexact one may come most of an hour late. */
    private fun alarm(context: Context, action: String, sessionId: Long, atMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context, action, sessionId)
        try {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        }
    }

    private fun cancel(context: Context, action: String) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, action, 0L))
    }

    private fun requestCode(action: String) = when (action) {
        ACTION_CHECK -> 41
        ACTION_GRACE -> 42
        ACTION_KEEP -> 43
        else -> 44
    }

    private fun pending(context: Context, action: String, sessionId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode(action),
        Intent(context, ForgottenWorkoutReceiver::class.java).setAction(action).putExtra(EXTRA_SESSION, sessionId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    internal fun handle(context: Context, intent: Intent, done: () -> Unit) {
        val sessionId = intent.getLongExtra(EXTRA_SESSION, 0L)
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_CHECK -> check(context)
                    ACTION_GRACE -> grace(context)
                    ACTION_KEEP -> keep(context, sessionId)
                    ACTION_FINISH -> inProgress(context)?.takeIf { it.id == sessionId }?.let { finish(context, it) } ?: clear(context)
                }
            } finally {
                done()
            }
        }
    }

    /** 「继续练」: ask again the usual while from now. */
    private suspend fun keep(context: Context, sessionId: Long) {
        if (inProgress(context)?.id != sessionId) return clear(context)
        SessionExtras(context).touch(sessionId, System.currentTimeMillis(), setLogged = false)
        cancelQuestion(context)
        cancel(context, ACTION_GRACE)
        schedule(context, sessionId)
    }

    private suspend fun inProgress(context: Context): WorkoutSession? =
        GymLogDatabase.getDatabase(context).workoutSessionDao().getInProgressSession()

    private suspend fun check(context: Context) {
        val session = inProgress(context) ?: return clear(context)
        val now = System.currentTimeMillis()
        // A rest or a hold counting down is the workout going on, however long.
        if (RestTimerService.timerState.value.isRunning) return keep(context, session.id)
        val extras = SessionExtras(context)
        val last = extras.lastActivity(session.id) ?: session.startedAt.toEpochMilli()
        val at = forgottenAskAt(last, AppSettings(context).forgottenAskMinutes) ?: return
        // Something happened since this was set: wait for the new time.
        if (at > now + 60_000L) return alarm(context, ACTION_CHECK, session.id, at)
        if (extras.askedAt(session.id) != null) return
        extras.setAskedAt(session.id, now)
        ask(context, session, Duration.ofMillis(now - last).toMinutes())
        alarm(context, ACTION_GRACE, session.id, now + FORGOTTEN_GRACE_MINUTES * 60_000L)
    }

    private suspend fun grace(context: Context) {
        val session = inProgress(context) ?: return clear(context)
        // Answered, or a set logged since: the question went with it.
        if (SessionExtras(context).askedAt(session.id) == null) return
        val anyDone = GymLogDatabase.getDatabase(context).workoutSessionDao().getSetsForSession(session.id).any { it.status != SetStatus.PENDING }
        // Nothing done: nothing to keep either; the question stays until it's answered.
        if (anyDone) finish(context, session)
    }

    /** Ends [session] at its last set and the usual rest after it, as the workout screen's 完成 saves it. */
    private suspend fun finish(context: Context, session: WorkoutSession) {
        val db = GymLogDatabase.getDatabase(context)
        val sessions = db.workoutSessionDao()
        db.warmupDao().dropUndone(session.id)
        val flow = db.workoutFlow(context, session)
        val now = System.currentTimeMillis()
        val endMs = forgottenEnd(session.startedAt.toEpochMilli(), SessionExtras(context).lastSet(session.id), AppSettings(context).defaultRestSeconds, now)
        val saved = session.copy(
            status = SessionStatus.COMPLETED,
            completedAt = session.completedAt ?: Instant.ofEpochMilli(endMs),
        ).lastingAtLeast(cardioMinutes(flow.exercises))
        sessions.update(saved)
        clear(context)
        SessionExtras(context).clearActivity(session.id)
        try {
            RestTimerService.stop(context)
        } catch (_: Exception) {
            // Not allowed from the background now: no timer is running anyway.
        }
        RestTimerNotification.cancelDone(context)
        val minutes = Duration.between(saved.startedAt, saved.completedAt ?: Instant.ofEpochMilli(endMs)).toMinutes()
        val name = session.workoutId?.let { db.workoutDao().getById(it)?.name } ?: tr("这次训练", "The workout", "L'allenamento")
        post(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(tr("训练已结束", "Workout finished", "Allenamento terminato"))
                .setContentText(tr("$name 按最后一组的时间结束，共 $minutes 分钟。", "$name ended at its last set: $minutes min.", "$name è terminato all'ultima serie: $minutes min."))
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        tr(
                            "$name 一直没有动静，已按最后一组的时间结束，共 $minutes 分钟。要接着练，在日历里打开这次训练点 ▶。",
                            "$name went quiet, so it ended at its last set: $minutes min. To carry on, open it in the calendar and tap ▶.",
                            "$name era fermo, quindi è terminato all'ultima serie: $minutes min. Per continuare, aprilo nel calendario e tocca ▶."
                        )
                    )
                )
                .setAutoCancel(true)
                .setContentIntent(openApp(context, null))
                .build()
        )
        _ended.tryEmit(session.id)
    }

    private suspend fun ask(context: Context, session: WorkoutSession, minutes: Long) {
        val name = session.workoutId?.let { GymLogDatabase.getDatabase(context).workoutDao().getById(it)?.name } ?: tr("这次训练", "The workout", "L'allenamento")
        post(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(tr("还在练吗？", "Still training?", "Ti stai ancora allenando?"))
                .setContentText(tr("$name 已经 $minutes 分钟没动静了", "Nothing logged in $name for $minutes min", "Niente registrato in $name da $minutes min"))
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        tr(
                            "$name 已经 $minutes 分钟没动静了。$FORGOTTEN_GRACE_MINUTES 分钟内不回答，就按最后一组的时间结束。",
                            "Nothing logged in $name for $minutes min. With no answer in $FORGOTTEN_GRACE_MINUTES min it ends at its last set.",
                            "Niente registrato in $name da $minutes min. Senza risposta entro $FORGOTTEN_GRACE_MINUTES min termina all'ultima serie."
                        )
                    )
                )
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openApp(context, session.id))
                .addAction(R.drawable.ic_notification, tr("继续练", "Keep going", "Continua"), pending(context, ACTION_KEEP, session.id))
                .addAction(R.drawable.ic_notification, tr("结束训练", "Finish", "Termina"), pending(context, ACTION_FINISH, session.id))
                .build()
        )
    }

    private fun openApp(context: Context, sessionId: Long?): PendingIntent = PendingIntent.getActivity(
        context,
        45,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (sessionId != null) putExtra(RestTimerNotification.EXTRA_SESSION_ID, sessionId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun post(context: Context, notification: android.app.Notification) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, tr("忘了结束的训练", "Forgotten workouts", "Allenamenti dimenticati"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("训练很久没动静时问一声，没人回答就按最后一组结束。", "Asks when a workout goes quiet, and ends it at its last set if nobody answers.", "Chiede conferma quando un allenamento resta fermo e, se nessuno risponde, lo termina all'ultima serie.")
            }
        )
        try {
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notifications not allowed: the workout keeps running until it is finished by hand.
        }
    }

    private fun cancelQuestion(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }
}

/** The forgotten-workout alarms and the question's buttons. */
class ForgottenWorkoutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        ForgottenWorkout.handle(context.applicationContext, intent) { result.finish() }
    }
}
