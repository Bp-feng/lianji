package com.gymlog.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A system alarm at the moment the countdown ends. The service's own countdown runs in the app's
 * process, which the system (and more so some phone makers' battery savers) may pause once the user
 * switches to another app or the screen goes off; the alarm wakes the app on time anyway.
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

/** The alarm went off: let the service end the countdown (it may have been paused or killed). */
class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        RestTimerService.timeUp(context)
    }
}
