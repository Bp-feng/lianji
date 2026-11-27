package com.gymlog.app.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.gymlog.app.MainActivity
import com.gymlog.app.R

object RestTimerNotification {

    const val CHANNEL_ID = "rest_timer"
    const val NOTIFICATION_ID = 1
    const val EXTRA_SESSION_ID = "rest_timer_session_id"

    /**
     * "Rest is over" as a notification of its own on a channel of its own, so it pops up over
     * whatever app is open (an update of the ongoing countdown notification doesn't). Silent and
     * without vibration: the service plays the chosen sound and buzzes itself.
     */
    const val DONE_CHANNEL_ID = "rest_done"
    const val DONE_NOTIFICATION_ID = 2
    /**
     * Long enough to still be there when the next rest starts. Clearing it then is what makes
     * ColorOS's Fluid Cloud take the new countdown in at once (seen on a Find N3, ColorOS 16: a
     * countdown posted while the app is on screen otherwise only shows up there at its end).
     */
    private const val DONE_TIMEOUT_MS = 15 * 60_000L

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Do NOT delete the channel here. deleteNotificationChannel throws
        // SecurityException ("Not allowed to delete channel ... with a foreground
        // service") whenever the rest-timer foreground service is using it, which
        // crashed the app when finishing a set (or relaunching) mid-timer (#28).
        // createNotificationChannel only refreshes name/description when the channel
        // already exists, so it is safe to call on every launch and every timer start
        // (and it keeps the name in the current language). The channel stays silent:
        // RestTimerService plays the end-of-rest sound itself when Settings allow it.
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
        manager.createNotificationChannel(
            NotificationChannel(
                DONE_CHANNEL_ID,
                context.getString(R.string.notif_done_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_done_channel_desc)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    /** Pops up "rest is over" (or "hold done"); goes away by itself after a while or on tap. */
    fun showDone(context: Context, holdName: String?, sessionId: Long?) {
        createChannel(context)
        val title = if (holdName != null) context.getString(R.string.timer_done) else context.getString(R.string.notif_done_title)
        val text = if (holdName != null) {
            context.getString(R.string.notif_hold_done_text, holdName)
        } else {
            context.getString(R.string.notif_done_text)
        }
        val n = NotificationCompat.Builder(context, DONE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(DONE_TIMEOUT_MS)
            .setContentIntent(tapIntent(context, if (holdName != null) null else sessionId))
            .build()
        try {
            context.getSystemService(NotificationManager::class.java).notify(DONE_NOTIFICATION_ID, n)
        } catch (_: SecurityException) {
            // Notifications not allowed: the sound and vibration still go off.
        }
    }

    fun cancelDone(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(DONE_NOTIFICATION_ID)
    }

    private fun tapIntent(context: Context, sessionId: Long?): PendingIntent {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (sessionId != null) putExtra(EXTRA_SESSION_ID, sessionId)
        }
        return PendingIntent.getActivity(
            context,
            0,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // The title carries the time left ("休息 1:23"), because island capsules (Fluid Cloud) show the
    // title; RestTimerService posts it again every second. The text has the end time, which stays
    // right even if the system pauses the app for a moment, and the chronometer counts on its own.
    fun buildNotification(context: Context, endTimeMs: Long, sessionId: Long? = null): Notification =
        running(
            context,
            endTimeMs,
            context.getString(R.string.notif_left, timeLeft(endTimeMs)),
            context.getString(R.string.notif_text_until, endClock(endTimeMs)),
            sessionId
        )

    // Holds carry no session id: tapping must only bring the app back, because navigating to the
    // session would rebuild the workout screen and throw away the hold timer that's on it.
    fun buildHoldNotification(context: Context, endTimeMs: Long, exerciseName: String): Notification =
        running(
            context,
            endTimeMs,
            context.getString(R.string.notif_hold_left, exerciseName, timeLeft(endTimeMs)),
            context.getString(R.string.notif_hold_text),
            null
        )

    /** Time left until [endTimeMs] as m:ss, rounded up so it reads 0:01 until the very end. */
    internal fun timeLeft(endTimeMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val s = ((endTimeMs - nowMs + 999) / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    fun buildCompletedNotification(context: Context, sessionId: Long? = null): Notification =
        done(
            context,
            context.getString(R.string.notif_done_title),
            context.getString(R.string.notif_done_text),
            sessionId
        )

    fun buildHoldCompletedNotification(context: Context, exerciseName: String): Notification =
        done(
            context,
            context.getString(R.string.timer_done),
            context.getString(R.string.notif_hold_done_text, exerciseName),
            null
        )

    private fun running(
        context: Context,
        endTimeMs: Long,
        title: String,
        text: String,
        sessionId: Long?
    ): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setWhen(endTimeMs)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // Shown in full on the lock screen, countdown included.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // Android 16 "Live updates": the countdown as a chip in the status bar and at the top of
            // the lock screen; phones whose island shows live updates show it there.
            // No setShortCriticalText: ColorOS stops showing the notification in Fluid Cloud when it
            // has one (checked on a Find N3, ColorOS 16). The capsule shows the title instead.
            .setRequestPromotedOngoing(true)
            .setContentIntent(tapIntent(context, sessionId))
            .build()

    /** The countdown's end as a wall-clock time, e.g. 20:18:30. */
    internal fun endClock(endTimeMs: Long): String =
        java.time.Instant.ofEpochMilli(endTimeMs).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))

    private fun done(context: Context, title: String, text: String, sessionId: Long?): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(tapIntent(context, sessionId))
            .build()

    fun show(context: Context, endTimeMs: Long, sessionId: Long? = null) {
        val notification = buildNotification(context, endTimeMs, sessionId)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(NOTIFICATION_ID)
    }
}
