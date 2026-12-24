package com.gymlog.app

import com.gymlog.app.data.AppLook
import android.graphics.drawable.ColorDrawable
import android.content.res.Configuration
import com.gymlog.app.data.sync.SyncManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.notification.RestTimerNotification
import com.gymlog.app.service.LogSetReceiver
import com.gymlog.app.ui.navigation.GymLogNavigation
import com.gymlog.app.ui.theme.GymLogTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    var pendingSessionId by mutableStateOf<Long?>(null)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RestTimerNotification.createChannel(this)
        SyncManager.init(this)
        // The food library, read now so its English names are there wherever a food is shown.
        lifecycleScope.launch(Dispatchers.IO) { FoodDb.load(applicationContext) }
        handleTimerIntent(intent)
        routeToInProgressSessionIfAny()
        // Black behind the first frame when the app is dark, so opening it doesn't flash white.
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = when (AppSettings(this).look) {
            AppLook.DARK -> true
            AppLook.LIGHT -> false
            AppLook.SYSTEM -> night
        }
        if (dark) window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
        setContent {
            val sync by SyncManager.status.collectAsState()
            // Never reuse a previous database's saved navigation, forms or row IDs.
            key(sync.dataKey) {
                GymLogTheme {
                    GymLogNavigation(
                        pendingSessionId = pendingSessionId,
                        onPendingSessionConsumed = { pendingSessionId = null }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Opening the app is the main time to sync; does nothing unless signed in.
        SyncManager.requestSync()
        // The workout itself shows the next set. (In the island this notification has a job to do: DONE_TIMEOUT_MS.)
        if (!AppSettings(this).restCapsule) RestTimerNotification.cancelDone(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) LogSetReceiver.offerNext(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTimerIntent(intent)
    }

    private fun handleTimerIntent(intent: Intent?) {
        val sessionId = intent?.getLongExtra(RestTimerNotification.EXTRA_SESSION_ID, -1L)
        if (sessionId != null && sessionId != -1L) {
            pendingSessionId = sessionId
        }
    }

    private fun routeToInProgressSessionIfAny() {
        if (pendingSessionId != null) return
        lifecycleScope.launch {
            val session = GymLogDatabase.getDatabase(this@MainActivity)
                .workoutSessionDao()
                .getInProgressSession()
            if (session != null && pendingSessionId == null) {
                pendingSessionId = session.id
            }
        }
    }
}
