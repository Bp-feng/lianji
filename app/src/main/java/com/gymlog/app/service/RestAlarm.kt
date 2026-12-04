package com.gymlog.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A system alarm for the moment the countdown ends, in case the system has paused the app by then
 * and with it the service's own countdown. Only a fallback, and its time is not to be trusted:
 * ColorOS makes a sideloaded app's exact alarm inexact (a window of three quarters of the time to
 * go, none under 10 s, so short tests look fine), and once the screen is off moves it to a round
 * five minutes since boot, before or after the time asked for (seen on a Find N3, ColorOS 16).
 */
object RestAlarm {
    private const val REQUEST_CODE = 7

    fun schedule(context: Context, endTimeMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context)
        try {
            // USE_EXACT_ALARM (API 33+) / SCHEDULE_EXACT_ALARM (31-32) normally make this true.
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTimeMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTimeMs, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTimeMs, pi)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, RestAlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** The alarm went off: if the countdown is over, let the service end it (it may have been paused or killed). */
class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        RestTimerService.timeUp(context)
    }
}
