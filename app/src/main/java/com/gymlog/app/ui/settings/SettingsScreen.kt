package com.gymlog.app.ui.settings

import com.gymlog.app.ui.common.LianjiField
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.theme.AppLookState
import com.gymlog.app.ui.theme.AppAccent
import com.gymlog.app.ui.theme.Accent
import com.gymlog.app.ui.common.Tints
import com.gymlog.app.ui.common.Tag
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.RowText
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.PagePadding
import com.gymlog.app.ui.common.PageHeader
import com.gymlog.app.ui.common.ListRow
import com.gymlog.app.ui.common.LianjiSwitch
import com.gymlog.app.ui.common.LianjiCard
import com.gymlog.app.ui.common.ItemCard
import com.gymlog.app.ui.common.IconSquare
import com.gymlog.app.data.sync.SyncConfig
import com.gymlog.app.data.sync.SyncManager
import com.gymlog.app.data.tr
import com.gymlog.app.data.AppLook
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import com.gymlog.app.data.ai.AiState
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.AnimatedContent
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
    val sync by SyncManager.status.collectAsState()
    val service = remember(sync.dataKey, sync.signedIn) {
        BackupService(SyncManager.backupStore(), onDataReplaced = {
            DataReplaced.signal()
            // A leftover rest timer would point at a session id that now means something else.
            val timer = RestTimerService.timerState.value
            if (timer.isRunning || timer.sessionId != null) RestTimerService.stop(context)
        })
    }
    val weights = remember { GymLogDatabase.getDatabase(context).lianjiDao() }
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

    // Settings is a list of groups; each row opens a page of its own (openGym's Settings).
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    BackHandler(enabled = page != null && !busy) { page = null }
    val look by AppLookState.flow(context).collectAsState()
    val accent by AppAccent.flow(context).collectAsState()
    val aiSetup by AiState.flow(context).collectAsState()
    val c = LocalLianjiColors.current
    val settingsTitle = stringResource(R.string.settings_title)

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (targetState != null) slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 3 }
                else slideInHorizontally { -it / 3 } togetherWith slideOutHorizontally { it }
            },
            label = "settings page",
            modifier = Modifier.padding(padding),
        ) { shown ->
            Column(
                Modifier
                    .fillMaxSize()
                    .background(c.page)
                    .verticalScroll(rememberScrollState())
                    .padding(start = PagePadding, end = PagePadding, bottom = 32.dp),
            ) {
                val back = { page = null }
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    when (shown) {
                        null -> {
                            PageHeader(
                                title = settingsTitle,
                                backLabel = stringResource(R.string.nav_calendar),
                                onBack = { if (!busy) onNavigateBack() },
                            )
                            // The account only in a build with a server (SyncConfig); the published code has none.
                            if (sync.inRestore) {
                                ItemCard(chevron = false, onClick = { if (!busy) runBackupTask { SyncManager.showRestore(false); null } }) {
                                    IconSquare(Icons.Default.Archive, tint = Tints.Blue, size = 40.dp)
                                    RowText(stringResource(R.string.restore_active), stringResource(R.string.restore_paused).takeIf { SyncConfig.enabled })
                                    Tag(stringResource(R.string.restore_return), accent = true)
                                }
                            } else if (SyncConfig.enabled) {
                                ItemCard(onClick = { page = SettingsPage.ACCOUNT }) {
                                    IconSquare(Icons.Default.Person, tint = if (sync.signedIn) Tints.Green else Tints.Gray, size = 40.dp)
                                    RowText(
                                        stringResource(R.string.sync_title),
                                        if (sync.signedIn) sync.email.orEmpty() else tr("未登录 · 登录后数据存到云端", "Signed out · sign in to keep your data in the cloud", "Disconnesso · accedi per tenere i tuoi dati nel cloud"),
                                        titleWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            Section(title = tr("训练", "Training", "Allenamento")) {
                                ListRow(
                                    stringResource(R.string.settings_rest_section),
                                    icon = Icons.Default.Timer, iconTint = Tints.Orange,
                                    value = formatMMSS(defaultRest), chevron = true,
                                    onClick = { page = SettingsPage.REST },
                                )
                                ListRow(
                                    tr("训练中", "During a workout", "Durante l'allenamento"),
                                    subtitle = tr("进阶规则、热身组、纪录、有氧体重", "Progression, warm-ups, records, weight for cardio", "Progressione, riscaldamento, record, peso per il cardio"),
                                    icon = Icons.Default.FitnessCenter, iconTint = Tints.Blue,
                                    chevron = true, divider = true,
                                    onClick = { page = SettingsPage.TRAINING },
                                )
                            }
                            Section(title = stringResource(R.string.settings_appearance)) {
                                ListRow(
                                    tr("配色与主题颜色", "Colours", "Colori"),
                                    icon = Icons.Default.Palette, iconTint = Tints.Purple,
                                    value = (look ?: AppLook.SYSTEM).label + " · " + stringResource((accent ?: Accent.BLUE).label),
                                    chevron = true,
                                    onClick = { page = SettingsPage.LOOK },
                                )
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    ListRow(
                                        tr("语言", "Language", "Lingua"),
                                        icon = Icons.Default.Language, iconTint = Tints.Teal,
                                        value = currentLanguageLabel(), chevron = true, divider = true,
                                        onClick = { page = SettingsPage.LOOK },
                                    )
                                }
                            }
                            Section(title = tr("个人", "You", "Tu")) {
                                ListRow(
                                    stringResource(R.string.settings_lianji),
                                    subtitle = tr("身高、年龄、目标、伤病", "Height, age, goals, injuries", "Altezza, età, obiettivi, infortuni"),
                                    icon = Icons.Default.Badge, iconTint = Tints.Pink,
                                    chevron = true,
                                    onClick = onOpenProfile,
                                )
                            }
                            Section(title = tr("AI", "AI", "IA")) {
                                ListRow(
                                    tr("AI 教练", "AI coach", "Coach IA"),
                                    subtitle = if (SyncConfig.enabled && !sync.inRestore) tr("关闭、练迹服务器、自己的 ChatGPT 或 Key", "Off, the Lianji server, or your own ChatGPT or key", "Disattivata, server di Lianji, il tuo ChatGPT o la tua chiave")
                                    else tr("关闭、自己的 ChatGPT 或 Key", "Off, or your own ChatGPT or key", "Disattivata, il tuo ChatGPT o la tua chiave"),
                                    icon = Icons.Default.AutoAwesome, iconTint = Tints.Indigo,
                                    value = aiSummary(aiSetup, sync.signedIn, SyncConfig.enabled && !sync.inRestore), chevron = true,
                                    onClick = { page = SettingsPage.AI },
                                )
                            }
                            Section(title = tr("数据", "Data", "Dati")) {
                                ListRow(
                                    tr("备份与导入", "Backup and import", "Backup e importazione"),
                                    icon = Icons.Default.Archive, iconTint = Tints.Gray,
                                    chevron = true,
                                    onClick = { page = SettingsPage.DATA },
                                )
                                // The web version signs in to the same account, so it needs the server too.
                                if (SyncConfig.enabled && !sync.inRestore && SyncConfig.WEB_URL.isNotEmpty()) {
                                    ListRow(
                                        tr("练迹网页版", "Lianji on the web", "Lianji sul web"),
                                        subtitle = tr("电脑上用浏览器打开，登录同一个账号", "In a computer's browser, with the same account", "Nel browser di un computer, con lo stesso account"),
                                        icon = Icons.Default.Public, iconTint = Tints.Indigo,
                                        divider = true,
                                        onClick = {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, SyncConfig.WEB_URL.toUri()))
                                            } catch (_: ActivityNotFoundException) {
                                            }
                                        },
                                        trailing = {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = c.label3, modifier = Modifier.size(18.dp))
                                        },
                                    )
                                }
                                // Trying out follow-along videos (YouTube, B站) before they go into the exercises.
                                ListRow(
                                    tr("跟练视频试验", "Follow-along video test", "Prova dei video guida"),
                                    icon = Icons.Default.OndemandVideo, iconTint = Tints.Red,
                                    chevron = true, divider = true,
                                    onClick = onOpenVideoTest,
                                )
                            }
                            Text(
                                stringResource(R.string.settings_version, appVersion),
                                color = c.label3,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        SettingsPage.ACCOUNT -> {
                            PageHeader(title = stringResource(R.string.sync_title), backLabel = settingsTitle, onBack = back)
                            LianjiCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { AccountSyncSection() }
                            }
                        }

                        SettingsPage.REST -> {
                            PageHeader(title = stringResource(R.string.settings_rest_section), backLabel = settingsTitle, onBack = back)
                            Section {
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
                                    divider = true,
                                )
                            }
                            Section {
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
                                    divider = true,
                                )
                                if (restSound) {
                                    ListRow(
                                        stringResource(R.string.settings_sound_choice),
                                        value = stringResource(alertSound.label),
                                        chevron = true, divider = true,
                                        onClick = { showSoundDialog = true },
                                    )
                                    SettingSwitch(
                                        title = stringResource(R.string.settings_sound_silent),
                                        hint = stringResource(R.string.settings_sound_silent_hint),
                                        checked = soundInSilentMode,
                                        onCheckedChange = { soundInSilentMode = it; settings.soundInSilentMode = it },
                                        divider = true,
                                    )
                                }
                                SettingSwitch(
                                    title = stringResource(R.string.settings_keep_screen_on),
                                    hint = null,
                                    checked = keepScreenOn,
                                    onCheckedChange = { keepScreenOn = it; settings.keepScreenOn = it },
                                    divider = true,
                                )
                            }
                            LianjiCard { TimerAlertsSection(showLiveUpdates = restCapsule) }
                        }

                        SettingsPage.TRAINING -> {
                            PageHeader(title = tr("训练中", "During a workout", "Durante l'allenamento"), backLabel = settingsTitle, onBack = back)
                            Section { TrainingSection() }
                            Section(title = stringResource(R.string.settings_cardio), footer = stringResource(R.string.settings_body_weight_hint)) {
                                LianjiField(
                                    value = weightText,
                                    onValueChange = { v ->
                                        if (v.length <= 5 && v.all { it.isDigit() || it == '.' || it == ',' }) {
                                            weightText = v
                                            weightTyped = true
                                            val kg = parseDecimal(v)
                                            // Today's weight in the body log (练迹's 身体数据); uploaded once typing stops.
                                            if (v.isBlank() || BodyWeights.valid(kg)) scope.launch { BodyWeights.setToday(weights, kg) }
                                            com.gymlog.app.data.sync.SyncManager.requestSync(20_000)
                                        }
                                    },
                                    label = { Text(stringResource(R.string.settings_body_weight)) },
                                    suffix = { Text("kg") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                )
                            }
                        }

                        SettingsPage.LOOK -> {
                            PageHeader(title = stringResource(R.string.settings_appearance), backLabel = settingsTitle, onBack = back)
                            Section(
                                title = tr("配色", "Light or dark", "Chiaro o scuro"),
                                footer = tr(
                                    "整个 App 都跟着变。深色是黑底深灰卡片，在健身房里不刺眼；跟随手机就是看系统有没有开深色模式。",
                                    "The whole app follows it. Dark is a black page with dark-grey cards, easy on the eyes in the gym; as the phone follows the system's dark mode.",
                                    "Vale per tutta l'app. Scuro è una pagina nera con riquadri grigio scuro, riposante per gli occhi in palestra; Come il telefono segue la modalità scura di sistema.",
                                ),
                            ) {
                                AppLook.entries.forEachIndexed { i, option ->
                                    val picked = (look ?: AppLook.SYSTEM) == option
                                    ListRow(
                                        option.label,
                                        divider = i > 0,
                                        onClick = { AppLookState.set(context, option) },
                                        trailing = {
                                            if (picked) Icon(Icons.Default.Check, contentDescription = tr("已选", "Picked", "Selezionato"), tint = c.accentInk, modifier = Modifier.size(22.dp))
                                        },
                                    )
                                }
                            }
                            LianjiCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { AccentSection() }
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                LianjiCard { LanguageSetting() }
                            }
                        }

                        SettingsPage.AI -> {
                            PageHeader(title = tr("AI 教练", "AI coach", "Coach IA"), backLabel = settingsTitle, onBack = back)
                            AiSettingsPage()
                        }

                        SettingsPage.DATA -> {
                            PageHeader(title = tr("备份与导入", "Backup and import", "Backup e importazione"), backLabel = settingsTitle, onBack = back)
                            if (sync.hasRestore) {
                                val paused = stringResource(R.string.restore_paused).takeIf { SyncConfig.enabled }
                                val inCopy = listOfNotNull(stringResource(R.string.restore_active), paused).joinToString(" · ")
                                Section(footer = if (sync.inRestore) inCopy else stringResource(R.string.restore_saved)) {
                                    ListRow(
                                        stringResource(if (sync.inRestore) R.string.restore_return else R.string.restore_open),
                                        icon = Icons.Default.Archive, iconTint = Tints.Blue,
                                        onClick = if (busy) null else { {
                                            val open = !sync.inRestore
                                            runBackupTask { SyncManager.showRestore(open); null }
                                        } },
                                    )
                                }
                            }
                            Section(footer = stringResource(R.string.settings_backup_text)) {
                                ListRow(
                                    stringResource(R.string.settings_export),
                                    icon = Icons.Default.FileUpload, iconTint = Tints.Blue,
                                    onClick = if (busy) null else { { launchPicker { exportLauncher.launch(backupFileName(LocalDate.now())) } } },
                                )
                                ListRow(
                                    stringResource(R.string.settings_import),
                                    icon = Icons.Default.FileDownload, iconTint = Tints.Green,
                                    divider = true,
                                    // Some file managers label .json as text/plain or octet-stream.
                                    onClick = if (busy) null else { { launchPicker { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } } },
                                )
                            }
                            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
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
            text = { Text(importConfirmText(res, preview, sync.hasRestore)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    pickedUri = null
                    runBackupTask {
                        service.import(preview)
                        res.getString(R.string.backup_imported, workoutCount(res, preview.fileWorkouts))
                    }
                }) {
                    Text(stringResource(if (sync.hasRestore) R.string.action_replace else R.string.restore_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null; pickedUri = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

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

/** A row with a switch; the whole row flips it. */
@Composable
internal fun SettingSwitch(title: String, hint: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, divider: Boolean = false) {
    ListRow(
        title,
        subtitle = hint,
        divider = divider,
        onClick = { onCheckedChange(!checked) },
        trailing = { LianjiSwitch(checked, onCheckedChange) },
    )
}

/** A time in [range], changed with − and + in [REST_STEP_SECONDS] steps. */
@Composable
private fun SecondsStepper(title: String, hint: String, seconds: Int, range: IntRange, onChange: (Int) -> Unit, divider: Boolean = false) {
    val c = LocalLianjiColors.current
    ListRow(
        title,
        subtitle = hint,
        divider = divider,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(
                    Icons.Default.Remove, stringResource(R.string.settings_rest_shorter),
                    { onChange((seconds - REST_STEP_SECONDS).coerceAtLeast(range.first)) },
                    enabled = seconds > range.first, container = c.fill, modifier = Modifier.size(32.dp),
                )
                Text(
                    formatMMSS(seconds),
                    color = c.label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                RoundIconButton(
                    Icons.Default.Add, stringResource(R.string.settings_rest_longer),
                    { onChange((seconds + REST_STEP_SECONDS).coerceAtMost(range.last)) },
                    enabled = seconds < range.last, container = c.fill, modifier = Modifier.size(32.dp),
                )
            }
        },
    )
}

/** The pages under Settings. */
private enum class SettingsPage { ACCOUNT, REST, TRAINING, LOOK, AI, DATA }
