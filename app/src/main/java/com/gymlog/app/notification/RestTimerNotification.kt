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
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.NextSet
import com.gymlog.app.data.displayName
import com.gymlog.app.service.LogSetReceiver
import com.gymlog.app.service.RestTimerService
import com.gymlog.app.service.secondsLeft
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.common.formatMMSS

object RestTimerNotification {

    const val CHANNEL_ID = "rest_timer"

    /**
     * The countdown while it stays out of the island (Settings, the default): never pops up over
     * another app, still shown in the shade and on the lock screen. A channel of its own because an
     * existing channel's importance can't be lowered from the app.
     */
    private const val QUIET_CHANNEL_ID = "rest_timer_quiet"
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
     * countdown posted while the app is on screen otherwise only shows up there at its end). It also
     * has the buttons that log the next set.
     */
    private const val DONE_TIMEOUT_MS = 60 * 60_000L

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
                QUIET_CHANNEL_ID,
                context.getString(R.string.notif_quiet_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_quiet_channel_desc)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
        )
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

    /** 「高位下拉 · 第 3/5 组」 */
    private fun place(context: Context, next: NextSet): String =
        context.getString(R.string.notif_next_place, next.exercise.displayName(), next.number, next.of)

    /** What is planned for it: 「70 kg × 12」, 「12 次」, 「45 秒」. Null for cardio, whose details are on its card. */
    private fun amount(context: Context, next: NextSet): String? {
        val reps = next.set.repsCompleted
        val seconds = next.set.durationSec
        return when {
            next.exercise.type == ExerciseType.WEIGHT && reps != null -> {
                val kg = next.set.weightKg ?: 0.0
                if (kg > 0) context.getString(R.string.notif_weight_reps, formatKg(kg), reps) else context.getString(R.string.notif_reps, reps)
            }
            next.exercise.type == ExerciseType.TIMED && seconds != null ->
                if (seconds < 60) context.getString(R.string.duration_seconds, seconds) else formatMMSS(seconds)
            else -> null
        }
    }

    private fun dotted(vararg parts: String?): String = parts.filterNotNull().joinToString(" · ")

    /** Buttons that log [next] as planned (LogSetReceiver). */
    private fun NotificationCompat.Builder.logs(context: Context, next: NextSet?) = apply {
        if (next == null) return@apply
        addAction(R.drawable.ic_notification, context.getString(R.string.notif_log_easy), LogSetReceiver.intent(context, next.set.id, hard = false))
        addAction(R.drawable.ic_notification, context.getString(R.string.notif_log_hard), LogSetReceiver.intent(context, next.set.id, hard = true))
    }

    /**
     * The next set with no rest running, in the place of [showDone]'s notification and without a sound:
     * after leaving the app or skipping the rest, and between the exercises of a superset. With no set
     * left, that the workout is done.
     */
    fun showNext(context: Context, sessionId: Long?, next: NextSet?) {
        createChannel(context)
        post(
            context,
            NotificationCompat.Builder(context, QUIET_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(if (next != null) place(context, next) else context.getString(R.string.notif_all_done_title))
                .setContentText(if (next != null) amount(context, next) else context.getString(R.string.notif_all_done_text))
                .setCategory(NotificationCompat.CATEGORY_WORKOUT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setOngoing(next != null)
                .setAutoCancel(true)
                // Not sent on to a watch: nothing happened, it is only kept at hand.
                .setLocalOnly(true)
                .setTimeoutAfter(DONE_TIMEOUT_MS)
                .setContentIntent(tapIntent(context, sessionId))
                .logs(context, next)
                .build()
        )
    }

    private fun post(context: Context, notification: Notification) {
        try {
            context.getSystemService(NotificationManager::class.java).notify(DONE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notifications not allowed: the sound and vibration still go off.
        }
    }

    /** Pops up "rest is over" (or "hold done"), with the [next] set; goes away by itself after a while or on tap. */
    fun showDone(context: Context, holdName: String?, sessionId: Long?, next: NextSet? = null) {
        createChannel(context)
        val title = when {
            holdName != null -> context.getString(R.string.timer_done)
            next != null -> dotted(context.getString(R.string.notif_done_title), amount(context, next))
            // A workout's rest with no set after it: what's left is to finish the workout.
            sessionId != null -> context.getString(R.string.notif_all_done_title)
            else -> context.getString(R.string.notif_done_title)
        }
        val text = when {
            holdName != null -> context.getString(R.string.notif_hold_done_text, holdName)
            next != null -> place(context, next)
            sessionId != null -> context.getString(R.string.notif_all_done_text)
            else -> context.getString(R.string.notif_done_text)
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
            .logs(context, next.takeIf { holdName == null })
            .build()
        post(context, n)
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

    // The title is the time left (「1:29」): Fluid Cloud's capsule shows the title, and the user wants
    // the countdown there rather than 「组间休息」 (2026-12-02; from 11-28 to then the title was that
    // fixed word). The service posts it again at each tick, which lands just after each whole second,
    // silently (setOnlyAlertOnce). Should ColorOS pause the app, the capsule's number waits until it
    // runs again; opened up, the notification still counts down by itself (the chronometer, run by
    // the system) and says when rest ends, and the alarm ends the rest on time.
    // Kept out of the island (Settings), the title is the next set, or 「组间休息」 without one.
    fun buildNotification(
        context: Context,
        endTimeMs: Long,
        sessionId: Long? = null,
        secondsLeft: Int = secondsLeft(endTimeMs, System.currentTimeMillis()),
        next: NextSet? = null
    ): Notification {
        val inIsland = AppSettings(context).restCapsule
        val place = next?.let { place(context, it) }
        val amount = next?.let { amount(context, it) }
        return running(
            context,
            endTimeMs,
            when {
                inIsland -> formatMMSS(secondsLeft)
                else -> place ?: context.getString(R.string.notif_rest_title)
            },
            when {
                next == null -> context.getString(if (inIsland) R.string.notif_rest_text else R.string.notif_text_until, endClock(endTimeMs))
                inIsland -> dotted(place, amount)
                else -> dotted(amount, context.getString(R.string.notif_rest_until, endClock(endTimeMs)))
            },
            sessionId,
            skippable = true
        )
    }

    /** The rest countdown with [secondsLeft] and the [next] set, in place of the one showing. */
    fun updateRest(context: Context, endTimeMs: Long, sessionId: Long?, secondsLeft: Int, next: NextSet?) {
        try {
            context.getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(context, endTimeMs, sessionId, secondsLeft, next))
        } catch (_: SecurityException) {
            // Notifications not allowed: the bar in the app still counts down.
        }
    }

    // Holds carry no session id: tapping must only bring the app back, because navigating to the
    // session would rebuild the workout screen and throw away the hold timer that's on it.
    fun buildHoldNotification(context: Context, endTimeMs: Long, exerciseName: String): Notification =
        running(
            context,
            endTimeMs,
            exerciseName,
            context.getString(R.string.notif_hold_until, endClock(endTimeMs)),
            null
        )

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
        sessionId: Long?,
        /** A rest, which can be ended early from the notification; a hold can't. */
        skippable: Boolean = false
    ): Notification {
        val inIsland = AppSettings(context).restCapsule
        return NotificationCompat.Builder(context, if (inIsland) CHANNEL_ID else QUIET_CHANNEL_ID)
            .apply {
                if (skippable) addAction(R.drawable.ic_notification, context.getString(R.string.notif_skip_rest), RestTimerService.skipIntent(context))
            }
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            // The chronometer drops the part of a second left, the title (like the bar in the app)
            // rounds it up, so the two read 1:18 and 1:19 side by side (seen on the phone). Counting
            // down to 999 ms past the end makes the chronometer read the same; the countdown is
            // replaced at the end itself, so its late zero never shows.
            .setWhen(endTimeMs + 999)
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
            // Re-posting the title every second to show the time left made the capsule jump: the
            // system pauses the app now and then, the number stopped, and then rest "suddenly" ended.
            // Over a fullscreen app the capsule stays up and forces the status bar back (seen on the
            // phone 2026-12-03), so it is only asked for when switched on in Settings.
            .setRequestPromotedOngoing(inIsland)
            .setContentIntent(tapIntent(context, sessionId))
            .build()
    }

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
