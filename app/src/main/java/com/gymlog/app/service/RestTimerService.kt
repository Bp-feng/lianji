package com.gymlog.app.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.os.Build
import android.os.CountDownTimer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.gymlog.app.data.AppSettings
import com.gymlog.app.notification.RestTimerNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TimerState(
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val sessionId: Long? = null,
    val endTimeMs: Long = 0L,
    /** Set while this is the hold of a timed exercise rather than rest; the exercise's name. */
    val holdName: String? = null
)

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

        /** From [RestAlarmReceiver]: the countdown's end time has come. */
        fun timeUp(context: Context) {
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

    private var countDownTimer: CountDownTimer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var autoDismissRunnable: Runnable? = null
    private var ringtone: Ringtone? = null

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
            ACTION_TIME_UP -> onTimeUp()
            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTimer(durationSeconds: Int, sessionId: Long?, holdName: String?) {
        countDownTimer?.cancel()
        cancelAutoDismiss()
        stopSound()
        RestTimerNotification.cancelDone(this)

        val endTimeMs = System.currentTimeMillis() + durationSeconds * 1000L

        RestTimerNotification.createChannel(this)
        val notification = if (holdName != null) {
            RestTimerNotification.buildHoldNotification(this, endTimeMs, holdName)
        } else {
            RestTimerNotification.buildNotification(this, endTimeMs, sessionId)
        }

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

        runCountdown(durationSeconds)
    }

    private fun extendTimer(additionalSeconds: Int) {
        val current = _timerState.value
        if (!current.isRunning) return

        countDownTimer?.cancel()
        cancelAutoDismiss()

        val newRemaining = current.remainingSeconds + additionalSeconds
        val newTotal = current.totalSeconds + additionalSeconds
        val endTimeMs = System.currentTimeMillis() + newRemaining * 1000L

        val notification = RestTimerNotification.buildNotification(this, endTimeMs, current.sessionId)
        // Started with startForegroundService: answer with startForeground (it also updates the notification).
        startForegroundCompat(notification)
        RestAlarm.schedule(this, endTimeMs)

        _timerState.value = current.copy(
            remainingSeconds = newRemaining,
            totalSeconds = newTotal,
            endTimeMs = endTimeMs
        )

        runCountdown(newRemaining)
    }

    private fun runCountdown(seconds: Int) {
        countDownTimer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val remaining = ((millisUntilFinished + 500) / 1000).toInt()
                _timerState.value = _timerState.value.copy(remainingSeconds = remaining)
                postTimeLeft()
            }

            override fun onFinish() = onRestFinished()
        }.start()
    }

    /** Ends the countdown once, whether the countdown itself or the alarm gets there first. */
    private fun onRestFinished() {
        if (!_timerState.value.isRunning) return
        countDownTimer?.cancel()
        countDownTimer = null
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
        RestTimerNotification.showDone(this, holdName, sessionId)
    }

    /** The countdown notification again with the new time left in its title (the island shows the title). */
    private fun postTimeLeft() {
        val s = _timerState.value
        if (!s.isRunning) return
        val n = if (s.holdName != null) {
            RestTimerNotification.buildHoldNotification(this, s.endTimeMs, s.holdName)
        } else {
            RestTimerNotification.buildNotification(this, s.endTimeMs, s.sessionId)
        }
        try {
            getSystemService(NotificationManager::class.java).notify(RestTimerNotification.NOTIFICATION_ID, n)
        } catch (_: SecurityException) {
        }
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
        countDownTimer?.cancel()
        countDownTimer = null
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
        countDownTimer?.cancel()
        countDownTimer = null
        cancelAutoDismiss()
        stopSound()
        _timerState.value = TimerState()
        super.onDestroy()
    }
}
