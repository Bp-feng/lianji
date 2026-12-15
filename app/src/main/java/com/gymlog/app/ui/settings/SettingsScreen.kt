package com.gymlog.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.net.toUri
import android.media.Ringtone
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.gymlog.app.ui.workout.formatDecimal
import com.gymlog.app.ui.workout.parseDecimal
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.AlertSound
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.MAX_REST_EXTEND_SECONDS
import com.gymlog.app.data.MAX_REST_SECONDS
import com.gymlog.app.data.MIN_REST_EXTEND_SECONDS
import com.gymlog.app.data.MIN_REST_SECONDS
import com.gymlog.app.data.REST_STEP_SECONDS
import com.gymlog.app.data.backup.BackupService
import com.gymlog.app.data.backup.DataReplaced
import com.gymlog.app.data.backup.ImportPreview
import com.gymlog.app.data.lianji.BodyWeights
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.service.RestTimerService
import com.gymlog.app.service.playAlertSound
import com.gymlog.app.ui.common.formatMMSS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onNavigateBack: () -> Unit, onOpenProfile: () -> Unit, onOpenVideoTest: () -> Unit = {}) {
    val context = LocalContext.current
    val res = context.resources
    val service = remember {
        BackupService(GymLogDatabase.getDatabase(context).backupDao(), onDataReplaced = {
            DataReplaced.signal()
            // A leftover rest timer would point at a session id that now means something else.
            val timer = RestTimerService.timerState.value
            if (timer.isRunning || timer.sessionId != null) RestTimerService.stop(context)
        })
    }
    val settings = remember { AppSettings(context) }
    var defaultRest by remember { mutableIntStateOf(settings.defaultRestSeconds) }
    var restExtend by remember { mutableIntStateOf(settings.restExtendSeconds) }
    var restCapsule by remember { mutableStateOf(settings.restCapsule) }
    var restSound by remember { mutableStateOf(settings.restSound) }
    var alertSound by remember { mutableStateOf(settings.alertSound) }
    var soundInSilentMode by remember { mutableStateOf(settings.soundInSilentMode) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var previewSound by remember { mutableStateOf<Ringtone?>(null) }
    DisposableEffect(Unit) { onDispose { previewSound?.stop() } }
    var keepScreenOn by remember { mutableStateOf(settings.keepScreenOn) }
    var weightText by remember { mutableStateOf("") }
    var weightTyped by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val kg = BodyWeights.latestKg(context)
        if (!weightTyped) weightText = kg?.let(::formatDecimal) ?: ""
    }

    val appVersion = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    // The picked file survives rotation; its preview (not saveable) is rebuilt from it.
    var pickedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingImport by remember { mutableStateOf<ImportPreview?>(null) }

    // Runs [work] off the main thread with the buttons disabled; its result or error goes to
    // the snackbar. A null result means "nothing to announce" (e.g. the confirm dialog opened).
    fun runBackupTask(work: suspend () -> String?) {
        busy = true
        scope.launch {
            val message = try {
                runToCompletion { work() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                res.getString(backupErrorRes(e))
            }
            busy = false
            message?.let { snackbar.showSnackbar(it) }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult // picker cancelled
        runBackupTask {
            val export = service.export(appVersion)
            openForOverwrite { mode -> context.contentResolver.openOutputStream(uri, mode) }
                ?.use { it.write(export.json.toByteArray()) }
                ?: throw IOException("could not open $uri")
            res.getString(R.string.backup_exported, workoutCount(res, export.workoutCount))
        }
    }

    fun previewPicked(uri: Uri) = runBackupTask {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { readBackupText(it) }
                ?: throw IOException("could not open $uri")
            val preview = service.preview(text)
            withContext(Dispatchers.Main) { pendingImport = preview }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) { pickedUri = null }
            throw e
        }
        null
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult // picker cancelled
        pickedUri = uri
        previewPicked(uri)
    }

    // After a rotation the dialog's preview is gone but the picked file is remembered.
    LaunchedEffect(Unit) {
        // busy covers a picker result delivered on recreation that already started a preview.
        pickedUri?.let { if (pendingImport == null && !busy) previewPicked(it) }
    }

    // A ROM without a document picker would otherwise crash on launch.
    fun launchPicker(launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(res.getString(R.string.settings_no_file_manager)) }
        }
    }

    // Stay put while an export or import runs, so the user sees how it ended.
    BackHandler(enabled = busy) {}

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccentSection()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LanguageSetting()

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Rest timer
            Text(stringResource(R.string.settings_rest_section), style = MaterialTheme.typography.titleMedium)
            SecondsStepper(
                title = stringResource(R.string.settings_default_rest),
                hint = stringResource(R.string.settings_default_rest_hint),
                seconds = defaultRest,
                range = MIN_REST_SECONDS..MAX_REST_SECONDS,
                onChange = { defaultRest = it; settings.defaultRestSeconds = it },
            )
            SecondsStepper(
                title = stringResource(R.string.settings_rest_extend),
                hint = stringResource(R.string.settings_rest_extend_hint),
                seconds = restExtend,
                range = MIN_REST_EXTEND_SECONDS..MAX_REST_EXTEND_SECONDS,
                onChange = { restExtend = it; settings.restExtendSeconds = it },
            )
            SettingSwitch(
                title = stringResource(R.string.settings_capsule),
                hint = stringResource(R.string.settings_capsule_hint),
                checked = restCapsule,
                onCheckedChange = { restCapsule = it; settings.restCapsule = it },
            )
            SettingSwitch(
                title = stringResource(R.string.settings_sound),
                hint = stringResource(R.string.settings_sound_hint),
                checked = restSound,
                onCheckedChange = { restSound = it; settings.restSound = it },
            )
            if (restSound) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSoundDialog = true }
                        .padding(vertical = 4.dp),
                ) {
                    Text(
                        stringResource(R.string.settings_sound_choice),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(alertSound.label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                SettingSwitch(
                    title = stringResource(R.string.settings_sound_silent),
                    hint = stringResource(R.string.settings_sound_silent_hint),
                    checked = soundInSilentMode,
                    onCheckedChange = { soundInSilentMode = it; settings.soundInSilentMode = it },
                )
            }
            SettingSwitch(
                title = stringResource(R.string.settings_keep_screen_on),
                hint = null,
                checked = keepScreenOn,
                onCheckedChange = { keepScreenOn = it; settings.keepScreenOn = it },
            )

            TimerAlertsSection(showLiveUpdates = restCapsule)

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            TrainingSection()

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            AccountSyncSection()

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Cardio
            Text(stringResource(R.string.settings_cardio), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = weightText,
                onValueChange = { v ->
                    if (v.length <= 5 && v.all { it.isDigit() || it == '.' || it == ',' }) {
                        weightText = v
                        weightTyped = true
                        val kg = parseDecimal(v)
                        // Today's weight in the body log (练迹's 身体数据); uploaded once typing stops.
                        if (v.isBlank() || BodyWeights.valid(kg)) scope.launch { BodyWeights.setToday(context, kg) }
                        com.gymlog.app.data.sync.SyncManager.requestSync(20_000)
                    }
                },
                label = { Text(stringResource(R.string.settings_body_weight)) },
                supportingText = { Text(stringResource(R.string.settings_body_weight_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Backup
            Text(stringResource(R.string.settings_backup), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.settings_backup_text), style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = { launchPicker { exportLauncher.launch(backupFileName(LocalDate.now())) } },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.settings_export)) }
            OutlinedButton(
                // Some file managers label .json as text/plain or octet-stream.
                onClick = { launchPicker { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.settings_import)) }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Profile and goals (ProfileScreen); the 练迹 web app shows the same data on a computer.
            Text(stringResource(R.string.settings_lianji), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.settings_lianji_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onOpenProfile, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_profile_open))
            }
            TextButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, LIANJI_SITE.toUri()))
                    } catch (_: ActivityNotFoundException) {
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.settings_open_web)) }
            // Trying out follow-along videos (YouTube, B站) before they go into the exercises.
            TextButton(onClick = onOpenVideoTest, modifier = Modifier.fillMaxWidth()) {
                Text(com.gymlog.app.data.tr("跟练视频试验", "Follow-along video test"))
            }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.settings_version, appVersion), style = MaterialTheme.typography.bodySmall)
        }
    }

    if (showSoundDialog) {
        AlertSoundDialog(
            selected = alertSound,
            onSelect = { sound ->
                alertSound = sound
                settings.alertSound = sound
                previewSound?.stop()
                previewSound = playAlertSound(context, sound, soundInSilentMode)
            },
            onDismiss = { showSoundDialog = false },
        )
    }

    pendingImport?.let { preview ->
        AlertDialog(
            onDismissRequest = { pendingImport = null; pickedUri = null },
            title = { Text(stringResource(R.string.settings_replace_title)) },
            text = { Text(importConfirmText(res, preview)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    pickedUri = null
                    runBackupTask {
                        service.import(preview)
                        res.getString(R.string.backup_imported, workoutCount(res, preview.fileWorkouts))
                    }
                }) { Text(stringResource(R.string.action_replace)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null; pickedUri = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** The 练迹 web app (Cloudflare); sign in there with the same account. */
private const val LIANJI_SITE = "https://lianji.example.workers.dev"

/** Picking a sound keeps the dialog open and plays it, so they can be compared. */
@Composable
private fun AlertSoundDialog(selected: AlertSound, onSelect: (AlertSound) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_sound_choice)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.settings_sound_choice_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                AlertSound.entries.forEach { sound ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = sound == selected,
                                onClick = { onSelect(sound) },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(selected = sound == selected, onClick = null)
                        Text(
                            stringResource(sound.label),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        },
    )
}

@Composable
internal fun SettingSwitch(title: String, hint: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** A time in [range], changed with − and + in [REST_STEP_SECONDS] steps. */
@Composable
private fun SecondsStepper(title: String, hint: String, seconds: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(
            onClick = { onChange((seconds - REST_STEP_SECONDS).coerceAtLeast(range.first)) },
            enabled = seconds > range.first,
        ) { Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.settings_rest_shorter)) }
        Text(formatMMSS(seconds), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        IconButton(
            onClick = { onChange((seconds + REST_STEP_SECONDS).coerceAtMost(range.last)) },
            enabled = seconds < range.last,
        ) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.settings_rest_longer)) }
    }
}
