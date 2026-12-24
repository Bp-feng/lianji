package com.gymlog.app.ui.settings

import com.gymlog.app.ui.common.SoftButton
import com.gymlog.app.ui.common.LianjiField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.sync.SignUpResult
import com.gymlog.app.data.sync.SyncError
import com.gymlog.app.data.sync.SyncManager
import com.gymlog.app.data.sync.SyncStatus
import com.gymlog.app.data.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Settings → 账号与同步: sign in or up, sync status, sync now, sign out, delete the cloud account. */
@Composable
fun AccountSyncSection() {
    val status by SyncManager.status.collectAsState()
    val scope = rememberCoroutineScope()
    val res = LocalContext.current.resources
    var authMode by remember { mutableStateOf<Boolean?>(null) } // true = sign up, false = sign in
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    if (!status.signedIn) {
        Text(stringResource(R.string.sync_signed_out_text), style = MaterialTheme.typography.bodyMedium)
        if (status.canOpenUnlinked) {
            TextButton(onClick = {
                scope.launch {
                    try {
                        SyncManager.openUnlinked()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        note = authErrorText(res, e)
                    }
                }
            }) { Text(tr("打开没有账号的本机数据", "Open data on this phone with no account", "Apri i dati senza account su questo telefono")) }
        }
        if (status.error is SyncError.SessionExpired && note == null) {
            // Signed out by an expired session rather than by choice.
            Text(
                stringResource(R.string.sync_err_expired),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { authMode = false }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.sync_sign_in)) }
            SoftButton(onClick = { authMode = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.sync_sign_up)) }
        }
    } else {
        Text(stringResource(R.string.sync_signed_in_as, status.email ?: ""), style = MaterialTheme.typography.bodyLarge)
        Text(
            statusLine(status),
            style = MaterialTheme.typography.bodySmall,
            color = if (status.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { SyncManager.requestSync() }, enabled = !status.running && !busy, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (status.running) R.string.sync_running else R.string.sync_now))
            }
            SoftButton(onClick = { confirmSignOut = true }, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.sync_sign_out))
            }
        }
        TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
            Text(stringResource(R.string.sync_delete_account), color = MaterialTheme.colorScheme.error)
        }
    }
    note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }

    authMode?.let { signUp ->
        AuthDialog(
            signUp = signUp,
            initialEmail = status.email ?: "",
            onDismiss = { authMode = null },
            onDone = { message ->
                authMode = null
                note = message
            },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.sync_sign_out_title)) },
            text = { Text(stringResource(R.string.sync_sign_out_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    busy = true
                    scope.launch {
                        try { SyncManager.signOut(); note = null } finally { busy = false }
                    }
                }) { Text(stringResource(R.string.sync_sign_out)) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.sync_delete_title)) },
            text = { Text(stringResource(R.string.sync_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    busy = true
                    scope.launch {
                        note = try {
                            SyncManager.deleteAccount()
                            res.getString(R.string.sync_deleted)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            authErrorText(res, e)
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun statusLine(s: SyncStatus): String {
    if (s.running) return stringResource(R.string.sync_running)
    when (val e = s.error) {
        null -> {}
        is SyncError.Offline -> return stringResource(R.string.sync_err_offline)
        is SyncError.SessionExpired -> return stringResource(R.string.sync_err_expired)
        else -> return stringResource(R.string.sync_err_server, (e as? SyncError.Server)?.code?.toString() ?: (e.message ?: "?"))
    }
    val last = s.lastSyncAt ?: return stringResource(R.string.sync_status_never)
    val parts = mutableListOf(stringResource(R.string.sync_status_last, relativeTime(last)))
    parts += if (s.pending > 0) stringResource(R.string.sync_status_pending, s.pending) else stringResource(R.string.sync_status_up_to_date)
    if (s.rejected > 0) parts += stringResource(R.string.sync_status_rejected, s.rejected)
    return parts.joinToString(" · ")
}

@Composable
private fun relativeTime(epochMs: Long): String {
    val minutes = (System.currentTimeMillis() - epochMs) / 60_000
    return when {
        minutes < 1 -> stringResource(R.string.time_just_now)
        minutes < 60 -> stringResource(R.string.time_minutes_ago, minutes.toInt())
        minutes < 24 * 60 -> stringResource(R.string.time_hours_ago, (minutes / 60).toInt())
        else -> DateTimeFormatter.ofPattern(tr("M/d HH:mm", "MMM d, HH:mm", "d MMM, HH:mm")).format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
    }
}

private fun authErrorText(res: android.content.res.Resources, e: Throwable): String = when (e) {
    is SyncError.ActiveWorkout -> res.getString(R.string.switch_workout)
    is SyncError.WrongCredentials -> res.getString(R.string.auth_err_wrong)
    is SyncError.EmailNotConfirmed -> res.getString(R.string.auth_err_unconfirmed)
    is SyncError.WeakPassword -> res.getString(R.string.auth_err_weak)
    is SyncError.SignupDisabled -> res.getString(R.string.auth_err_signup_disabled)
    is SyncError.RateLimited -> res.getString(R.string.auth_err_rate)
    is SyncError.Offline -> res.getString(R.string.auth_err_offline)
    is SyncError.SessionExpired -> res.getString(R.string.sync_err_expired)
    else -> res.getString(R.string.auth_err_other, e.message ?: e.javaClass.simpleName)
}

@Composable
private fun AuthDialog(signUp: Boolean, initialEmail: String, onDismiss: () -> Unit, onDone: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    val res = LocalContext.current.resources
    var email by remember { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = email.contains('@') && password.length >= 6 && (!signUp || again.isNotEmpty())

    fun submit() {
        if (signUp && password != again) {
            error = res.getString(R.string.auth_err_mismatch)
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                if (signUp) {
                    val r = SyncManager.signUp(email.trim(), password)
                    onDone(if (r == SignUpResult.CONFIRM_EMAIL) res.getString(R.string.auth_confirm_sent, email.trim()) else null)
                } else {
                    SyncManager.signIn(email.trim(), password)
                    onDone(null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = authErrorText(res, e)
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (signUp) R.string.auth_sign_up_title else R.string.auth_sign_in_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LianjiField(
                    value = email,
                    onValueChange = { email = it.trim() },
                    label = { Text(stringResource(R.string.auth_email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                LianjiField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.auth_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (signUp) {
                    LianjiField(
                        value = again,
                        onValueChange = { again = it },
                        label = { Text(stringResource(R.string.auth_password_again)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.auth_sign_up_hint), style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    stringResource(R.string.auth_backup_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = valid && !busy) {
                Text(stringResource(if (signUp) R.string.sync_sign_up else R.string.sync_sign_in))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
    )
}
