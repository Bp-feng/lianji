package com.gymlog.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.gymlog.app.R
import com.gymlog.app.data.ai.ChatGptLogin
import com.gymlog.app.data.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the app going while the user signs in to ChatGPT in the browser. An app out of sight soon loses its network and is
 * paused, and then the browser would find nobody to come back to. It ends with the sign-in, by itself: stopped from
 * outside before it is in the foreground, it would take the app down.
 */
class ChatGptSignInService : Service() {
    private val scope = MainScope()
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification())
            }
        } catch (_: Exception) {
            // Not allowed just now. The sign-in goes on, for as long as the system leaves the app alone.
        }
        if (intent?.action == ACTION_CANCEL) ChatGptLogin.cancel()
        watching?.cancel()
        watching = scope.launch {
            ChatGptLogin.state.first { !it.going }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId) // not when it has been started again since
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification() = run {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, tr("登录 ChatGPT", "ChatGPT sign-in", "Accesso a ChatGPT"), NotificationManager.IMPORTANCE_LOW).apply {
                description = tr("只在你去浏览器里登录的时候出现。", "Only while you sign in in the browser.", "Solo mentre accedi nel browser.")
            },
        )
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(tr("正在登录 ChatGPT", "Signing in to ChatGPT", "Accesso a ChatGPT in corso"))
            .setContentText(tr("在浏览器里登录，练迹在等结果。", "Sign in in the browser. Lianji is waiting.", "Accedi nel browser. Lianji è in attesa."))
            .setContentIntent(PendingIntent.getActivity(this, 0, ChatGptLogin.openApp(this), PendingIntent.FLAG_IMMUTABLE))
            .addAction(
                0, tr("取消", "Cancel", "Annulla"),
                PendingIntent.getService(this, 0, Intent(this, ChatGptSignInService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE),
            )
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val ACTION_CANCEL = "com.gymlog.app.action.CANCEL_CHATGPT_SIGN_IN"
        private const val CHANNEL_ID = "chatgpt_sign_in"
        private const val NOTIFICATION_ID = 4202

        /** To be called while the app is in sight. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, ChatGptSignInService::class.java))
            } catch (_: IllegalStateException) {
                // The app has just gone out of sight: the sign-in goes on without it.
            }
        }
    }
}
