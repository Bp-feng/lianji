package com.gymlog.app.ui.settings

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.gymlog.app.R
import com.gymlog.app.service.RestTimerService

/** What decides whether the end of rest gets through with the app in the background, with a fix for each. */
private data class AlertChecks(val notifications: Boolean, val liveUpdates: Boolean?, val battery: Boolean)

private fun checks(context: Context): AlertChecks {
    val nm = context.getSystemService(NotificationManager::class.java)
    val live = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) nm.canPostPromotedNotifications() else null
    val pm = context.getSystemService(PowerManager::class.java)
    return AlertChecks(
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        liveUpdates = live,
        battery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true,
    )
}

@Composable
fun TimerAlertsSection(
    /** Live updates only matter with the countdown in the island. */
    showLiveUpdates: Boolean
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val state = remember(refresh) { checks(context) }
    // Coming back from a system settings page: look again.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    fun open(intent: Intent) {
        runCatching { launcher.launch(intent) }.onFailure {
            runCatching {
                launcher.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
            }
        }
    }
    val appNotifications = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.alerts_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.alerts_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CheckRow(
            ok = state.notifications,
            text = stringResource(if (state.notifications) R.string.alerts_notif_ok else R.string.alerts_notif_off),
            action = stringResource(R.string.alerts_fix),
        ) { open(appNotifications) }
        if (showLiveUpdates) when (state.liveUpdates) {
            null -> CheckRow(ok = true, text = stringResource(R.string.alerts_live_unsupported), action = null) {}
            else -> CheckRow(
                ok = state.liveUpdates,
                text = stringResource(if (state.liveUpdates) R.string.alerts_live_ok else R.string.alerts_live_off),
                action = stringResource(R.string.alerts_fix),
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                    open(
                        Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                }
            }
        }
        CheckRow(
            ok = state.battery,
            text = stringResource(if (state.battery) R.string.alerts_battery_ok else R.string.alerts_battery_off),
            action = stringResource(R.string.alerts_allow),
        ) {
            @Suppress("BatteryLife") // a workout timer that must go off while another app is open
            open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
        }
        Text(
            stringResource(R.string.alerts_oem_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = { RestTimerService.start(context, TEST_SECONDS) }) {
            Text(stringResource(R.string.alerts_test, TEST_SECONDS))
        }
    }
}

private const val TEST_SECONDS = 10

@Composable
private fun CheckRow(ok: Boolean, text: String, action: String?, onFix: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            (if (ok) "✓ " else "! ") + text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f)
        )
        if (!ok && action != null) TextButton(onClick = onFix) { Text(action) }
    }
}
