package com.gymlog.app.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.NextSet
import com.gymlog.app.data.workoutFlow
import com.gymlog.app.notification.RestTimerNotification
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TimerState(
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val sessionId: Long? = null,
    val endTimeMs: Long = 0L,
    /** Set while this is the hold of a timed exercise rather than rest; the exercise's name. */
    val holdName: String? = null
) {
    /** Whether it is still counting at [nowMs], with its end time yet to come. */
    fun hasTimeLeft(nowMs: Long): Boolean = isRunning && nowMs < endTimeMs
}

/** Whole seconds left until [endTimeMs], rounded up so it reads 1 until the very end. */
internal fun secondsLeft(endTimeMs: Long, nowMs: Long): Int =
    ((endTimeMs - nowMs + 999) / 1000).coerceAtLeast(0).toInt()

/** How long after a whole second the countdown ticks, so a slightly early or late tick still reads right. */
internal const val TICK_MARGIN_MS = 25L

/**
 * Milliseconds from [nowMs] to just past the moment [secondsLeft] next drops by one, so each tick
 * shows the next number. Ticking every 1000 ms from the last tick instead (CountDownTimer) adds up
 * the few ms each tick comes late, and as the ticks land on whole seconds, a number now and then
 * got skipped (23, then 21) while the app was busy.
 */
internal fun msToNextTick(endTimeMs: Long, nowMs: Long): Long {
    val left = endTimeMs - nowMs
    if (left <= 0) return 0
    return ((left - 1) % 1000) + 1 + TICK_MARGIN_MS
}

/**
 * The workout's one countdown, kept in a foreground service so it still ends on time, with its
 * vibration and sound, when the app is in the background: mostly the rest between sets, and also
 * the hold of a timed exercise. Starting one replaces the other.
 */
class RestTimerService : Service() {

    companion object {
        private const val ACTION_START = "com.gymlog.app.action.START_TIMER"
        private const val ACTION_EXTEND = "com.gymlog.app.action.EXTEND_TIMER"
        private const val ACTION_STOP = "com.gymlog.app.action.STOP_TIMER"
        private const val ACTION_SKIP = "com.gymlog.app.action.SKIP_REST"
        private const val ACTION_TIME_UP = "com.gymlog.app.action.TIME_UP"

        private const val EXTRA_DURATION_SECONDS = "duration_seconds"
        private const val EXTRA_ADDITIONAL_SECONDS = "additional_seconds"
        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_HOLD_NAME = "hold_name"

        /** How long "Rest Complete" stays up before the bar and notification go away. */
        private const val COMPLETED_DISMISS_MS = 3000L

        private val _timerState = MutableStateFlow(TimerState())
        val timerState: StateFlow<TimerState> = _timerState.asStateFlow()

        fun start(context: Context, durationSeconds: Int, sessionId: Long? = null) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
                if (sessionId != null) putExtra(EXTRA_SESSION_ID, sessionId)
            }
            context.startForegroundService(intent)
        }

        /** Counts down a hold of [exerciseName] for [durationSeconds]. */
        fun startHold(context: Context, durationSeconds: Int, exerciseName: String) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
                putExtra(EXTRA_HOLD_NAME, exerciseName)
            }
            context.startForegroundService(intent)
        }

        fun extend(context: Context, additionalSeconds: Int) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_EXTEND
                putExtra(EXTRA_ADDITIONAL_SECONDS, additionalSeconds)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        /**
         * The rest notification's 「跳过休息」: ends the rest from the lock screen or the shade, and shows
         * the set that is on. A plain service start, allowed while the countdown runs in the foreground.
         */
        fun skipIntent(context: Context): PendingIntent = PendingIntent.getService(
            context,
            0,
            Intent(context, RestTimerService::class.java).apply { action = ACTION_SKIP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        /** From [RestAlarmReceiver]: the countdown's alarm went off, which doesn't have to mean it is over. */
        fun timeUp(context: Context) {
            val countdown = _timerState.value
            if (countdown.hasTimeLeft(System.currentTimeMillis())) {
                // Early: the countdown goes on and ends by itself (see RestAlarm). Ending it here cut
                // 11 rests short in one workout, some by three minutes (2026-12-04).
                RestAlarm.schedule(context, countdown.endTimeMs)
                return
            }
            try {
                // An exact alarm may start a foreground service from the background.
                context.startForegroundService(Intent(context, RestTimerService::class.java).apply { action = ACTION_TIME_UP })
            } catch (_: Exception) {
                // Not allowed after all: at least pop up and buzz from here.
                vibrateTimerDone(context)
                RestTimerNotification.showDone(context, null, null)
            }
        }
    }

    /** The countdown's next tick, while one is running. */
    private var tick: Runnable? = null
    /** The time left the rest notification's title shows; -1 while it shows none (a hold, or no countdown). */
    private var postedSeconds = -1
    /** Whether the notification showing was made for the island (the Settings switch may change mid-rest). */
    private var postedInIsland = false
    private val handler = Handler(Looper.getMainLooper())
    /**
     * Keeps the processor on during a countdown. With the screen off it otherwise sleeps as soon as
     * nothing else (music, say) needs it, and the ticks, which end the rest on time, stop with it.
     */
    private val wakeLock: PowerManager.WakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lianji:countdown")
            .apply { setReferenceCounted(false) }
    }
    private var autoDismissRunnable: Runnable? = null
    private var ringtone: Ringtone? = null

    private val scope = MainScope()
    private var watching: Job? = null
    /** The set that comes after this rest, for the notifications to show. */
    private var next: NextSet? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val duration = intent.getIntExtra(EXTRA_DURATION_SECONDS, 0)
                val sessionId = if (intent.hasExtra(EXTRA_SESSION_ID)) {
                    intent.getLongExtra(EXTRA_SESSION_ID, 0L)
                } else {
                    null
                }
                startTimer(duration, sessionId, intent.getStringExtra(EXTRA_HOLD_NAME))
            }
            ACTION_EXTEND -> {
                val additional = intent.getIntExtra(EXTRA_ADDITIONAL_SECONDS, 0)
                extendTimer(additional)
            }
            ACTION_STOP -> {
                stopTimer()
            }
            ACTION_SKIP -> {
                val sessionId = _timerState.value.sessionId
                val set = next
                stopTimer()
                if (set != null) RestTimerNotification.showNext(this, sessionId, set)
            }
            ACTION_TIME_UP -> onTimeUp()
            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTimer(durationSeconds: Int, sessionId: Long?, holdName: String?) {
        stopTicking()
        cancelAutoDismiss()
        stopSound()
        RestTimerNotification.cancelDone(this)

        val endTimeMs = System.currentTimeMillis() + durationSeconds * 1000L

        RestTimerNotification.createChannel(this)
        val notification = if (holdName != null) {
            RestTimerNotification.buildHoldNotification(this, endTimeMs, holdName)
        } else {
            RestTimerNotification.buildNotification(this, endTimeMs, sessionId, durationSeconds)
        }
        postedSeconds = if (holdName != null) -1 else durationSeconds
        postedInIsland = AppSettings(this).restCapsule

        startForegroundCompat(notification)
        RestAlarm.schedule(this, endTimeMs)

        _timerState.value = TimerState(
            isRunning = true,
            remainingSeconds = durationSeconds,
            totalSeconds = durationSeconds,
            sessionId = sessionId,
            endTimeMs = endTimeMs,
            holdName = holdName
        )

        watchNext(sessionId)
        runCountdown()
    }

    /** Keeps [next] right during the rest, also when its weight or the sets are changed in the app. */
    private fun watchNext(sessionId: Long?) {
        watching?.cancel()
        next = null
        if (sessionId == null) return
        val db = GymLogDatabase.getDatabase(this)
        val sessions = db.workoutSessionDao()
        watching = scope.launch {
            sessions.watchSets(sessionId).collect {
                val set = sessions.getById(sessionId)?.let { db.workoutFlow(this@RestTimerService, it).next() }
                if (set == next) return@collect
                next = set
                val state = _timerState.value
                if (state.isRunning) {
                    RestTimerNotification.updateRest(this@RestTimerService, state.endTimeMs, state.sessionId, state.remainingSeconds, set)
                }
            }
        }
    }

    private fun extendTimer(additionalSeconds: Int) {
        val current = _timerState.value
        if (!current.isRunning) return

        stopTicking()
        cancelAutoDismiss()

        // From the end time itself, not the last tick: the tick may be stale if the app was paused.
        val now = System.currentTimeMillis()
        val endTimeMs = maxOf(current.endTimeMs, now) + additionalSeconds * 1000L

        val left = secondsLeft(endTimeMs, now)
        val notification = RestTimerNotification.buildNotification(this, endTimeMs, current.sessionId, left, next)
        postedSeconds = left
        postedInIsland = AppSettings(this).restCapsule
        // Started with startForegroundService: answer with startForeground (it also updates the notification).
        startForegroundCompat(notification)
        RestAlarm.schedule(this, endTimeMs)

        _timerState.value = current.copy(
            remainingSeconds = left,
            totalSeconds = current.totalSeconds + additionalSeconds,
            endTimeMs = endTimeMs
        )

        runCountdown()
    }

    /**
     * Ticks the time left for the screen, worked out from the end time each time, so after the
     * system has paused the app it is right again at the next tick. A rest's notification title
     * (the Fluid Cloud capsule) gets the new number too; its chronometer counts down on its own.
     */
    private fun runCountdown() {
        stopTicking()
        // Until the "rest is over" that follows has been dealt with as well; let go in onDestroy.
        wakeLock.acquire(_timerState.value.endTimeMs - System.currentTimeMillis() + COMPLETED_DISMISS_MS)
        val next = object : Runnable {
            override fun run() {
                // The end time from the state, so an extend made meanwhile is followed.
                val end = _timerState.value.endTimeMs
                val now = System.currentTimeMillis()
                if (now >= end) {
                    tick = null
                    onRestFinished()
                    return
                }
                val left = secondsLeft(end, now)
                val state = _timerState.value.copy(remainingSeconds = left)
                _timerState.value = state
                // Only the island needs the number every second; elsewhere the chronometer shows it.
                val inIsland = AppSettings(this@RestTimerService).restCapsule
                if (state.holdName == null && (inIsland != postedInIsland || (inIsland && left != postedSeconds))) {
                    RestTimerNotification.updateRest(this@RestTimerService, end, state.sessionId, left, next)
                    postedSeconds = left
                    postedInIsland = inIsland
                }
                handler.postDelayed(this, msToNextTick(end, now))
            }
        }
        tick = next
        next.run()
    }

    private fun stopTicking() {
        tick?.let { handler.removeCallbacks(it) }
        tick = null
    }

    /** Ends the countdown once, whether the countdown itself or the alarm gets there first. */
    private fun onRestFinished() {
        if (!_timerState.value.isRunning) return
        stopTicking()
        RestAlarm.cancel(this)
        _timerState.value = _timerState.value.copy(isRunning = false, remainingSeconds = 0)
        val finished = _timerState.value

        alert(finished.holdName, finished.sessionId)

        val completedNotification = if (finished.holdName != null) {
            RestTimerNotification.buildHoldCompletedNotification(this, finished.holdName)
        } else {
            RestTimerNotification.buildCompletedNotification(this, finished.sessionId)
        }
        startForegroundCompat(completedNotification)
        // The pop-up says rest is over; the countdown notification can go.
        stopForeground(STOP_FOREGROUND_REMOVE)

        autoDismissRunnable = Runnable {
            _timerState.value = TimerState()
            stopSelf()
        }.also { handler.postDelayed(it, COMPLETED_DISMISS_MS) }
    }

    /**
     * The alarm fired. With the countdown still running here it ends now (the process was paused).
     * With nothing running, the process was killed and restarted, losing the countdown: rest is over
     * all the same. Started with startForegroundService, so startForeground must be called either way.
     */
    private fun onTimeUp() {
        if (_timerState.value.isRunning) {
            onRestFinished()
            return
        }
        RestTimerNotification.createChannel(this)
        startForegroundCompat(RestTimerNotification.buildCompletedNotification(this, null))
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (autoDismissRunnable == null) {
            alert(null, null)
            autoDismissRunnable = Runnable { stopSelf() }.also { handler.postDelayed(it, COMPLETED_DISMISS_MS) }
        }
    }

    private fun alert(holdName: String?, sessionId: Long?) {
        vibrateTimerDone(this)
        val settings = AppSettings(this)
        if (settings.restSound) {
            stopSound()
            ringtone = playAlertSound(this, settings.alertSound, settings.soundInSilentMode)
        }
        RestTimerNotification.showDone(this, holdName, sessionId, next)
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(RestTimerNotification.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(RestTimerNotification.NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // Not allowed from the background right now: the alarm and the pop-up still do their job.
        }
    }

    private fun stopTimer() {
        stopTicking()
        watching?.cancel()
        RestAlarm.cancel(this)
        RestTimerNotification.cancelDone(this)
        cancelAutoDismiss()
        stopSound()
        _timerState.value = TimerState()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cancelAutoDismiss() {
        autoDismissRunnable?.let { handler.removeCallbacks(it) }
        autoDismissRunnable = null
    }

    private fun stopSound() {
        ringtone?.stop()
        ringtone = null
    }

    override fun onDestroy() {
        stopTicking()
        cancelAutoDismiss()
        stopSound()
        if (wakeLock.isHeld) wakeLock.release()
        scope.cancel()
        _timerState.value = TimerState()
        super.onDestroy()
    }
}
