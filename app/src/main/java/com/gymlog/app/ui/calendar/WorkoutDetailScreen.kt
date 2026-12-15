package com.gymlog.app.ui.calendar

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.LianjiTopBar
import com.gymlog.app.ui.common.BarBack
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.ui.text.input.KeyboardType
import com.gymlog.app.data.MAX_SESSION_MINUTES
import com.gymlog.app.data.cardioMinutes
import com.gymlog.app.data.durationMin
import com.gymlog.app.data.lastingAtLeast
import com.gymlog.app.data.withDuration
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.lianji.BodyWeights
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.tr
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.warmup.warmupKind
import com.gymlog.app.data.warmup.warmupLabel
import com.gymlog.app.data.records.RecordKind
import com.gymlog.app.data.records.entryRecords
import com.gymlog.app.data.records.recordBaseline
import com.gymlog.app.data.records.recordsLine
import com.gymlog.app.ui.workout.CardioExtrasDetail
import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.SessionExtras
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.loggedOrder
import com.gymlog.app.data.orderedExerciseIds
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.displayName
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.common.RpeChips
import com.gymlog.app.ui.common.SESSION_RPE_VALUES
import com.gymlog.app.ui.common.formatRpe
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.common.holdText
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(
    sessionId: Long,
    onNavigateBack: () -> Unit,
    onDelete: () -> Unit = onNavigateBack,
    onReopen: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val bodyWeightKg = androidx.compose.runtime.produceState<Double?>(null) { value = BodyWeights.latestKg(context) }.value
    val db = remember { GymLogDatabase.getDatabase(context) }
    val sessionDao = db.workoutSessionDao()
    val exerciseDao = db.exerciseDao()
    val workoutDao = db.workoutDao()

    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<WorkoutSession?>(null) }
    var workoutName by remember { mutableStateOf<String?>(null) }
    var exerciseGroups by remember {
        mutableStateOf<List<Pair<Exercise, List<ExerciseSet>>>>(emptyList())
    }
    // The records each set beat when it was done, held against the workouts before this one.
    var recordsByExercise by remember { mutableStateOf<Map<Long, List<List<RecordKind>>>>(emptyMap()) }
    // The warm-ups done before each exercise's sets (Warmups.kt), shown apart and counted nowhere.
    var warmupsByExercise by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showReopenBlockedDialog by remember { mutableStateOf(false) }
    /** A set left unticked in a finished workout, being ticked off afterwards. */
    var tickingSet by remember { mutableStateOf<ExerciseSet?>(null) }
    var showDurationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(sessionId) {
        val s = sessionDao.getById(sessionId) ?: return@LaunchedEffect
        session = s
        // The title 练迹 gave a workout logged on the web, else its plan's name.
        workoutName = s.title ?: s.workoutId?.let { workoutDao.getById(it)?.name }

        val sets = sessionDao.getSetsForSession(sessionId)
        // In the order the exercises were put in during the workout, if they were moved.
        val grouped = groupSetsByExercise(sets).toMap()
        // As moved during the workout; a workout logged on the web, as the web lists it.
        val saved = SessionExtras(context).order(sessionId)
            ?: if (s.source == "web") loggedOrder(db.lianjiDao().timedSetsOf(sessionId)) else null
        val order = orderedExerciseIds(grouped.keys.toList(), saved)
        exerciseGroups = order.map { it to grouped.getValue(it) }.mapNotNull { (exerciseId, exerciseSets) ->
            val exercise = exerciseDao.getById(exerciseId)
            exercise?.let { it to exerciseSets }
        }
        val library = ExerciseLibrary.load(context)
        warmupsByExercise = db.warmupDao().forSession(sessionId).filter { it.done }.groupBy { it.exerciseId }
            .mapNotNull { (id, rows) ->
                val exercise = exerciseGroups.firstOrNull { it.first.id == id }?.first ?: return@mapNotNull null
                val kind = warmupKind(exercise, library[exercise.libraryId])
                id to rows.joinToString(" · ") { warmupLabel(it, kind) }
            }.toMap()
        if (AppSettings(context).recordMarks) {
            recordsByExercise = exerciseGroups.filter { it.first.type == ExerciseType.WEIGHT }.associate { (exercise, exerciseSets) ->
                val base = recordBaseline(sessionDao.getSetsBefore(exercise.id, s.id, s.date, s.startedAt))
                exercise.id to entryRecords(exerciseSets, base)
            }
        }
    }

    tickingSet?.let { set ->
        fun tick(status: SetStatus) {
            tickingSet = null
            scope.launch {
                val ticked = set.copy(status = status)
                sessionDao.updateSet(ticked)
                val groups = exerciseGroups.map { (e, sets) -> e to sets.map { if (it.id == set.id) ticked else it } }
                exerciseGroups = groups
                // Cardio ticked off now counts towards the length, as it does when finishing.
                val s = sessionDao.getById(sessionId) ?: return@launch
                val longer = s.lastingAtLeast(cardioMinutes(groups))
                if (longer != s) {
                    sessionDao.update(longer)
                    session = longer
                }
            }
        }
        AlertDialog(
            onDismissRequest = { tickingSet = null },
            title = { Text(stringResource(R.string.detail_tick_title)) },
            text = { Text(stringResource(R.string.detail_tick_text)) },
            confirmButton = {
                Row {
                    TextButton(onClick = { tick(SetStatus.EASY) }) { Text(stringResource(R.string.status_easy)) }
                    TextButton(onClick = { tick(SetStatus.HARD) }) { Text(stringResource(R.string.status_hard)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { tickingSet = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showReopenBlockedDialog) {
        AlertDialog(
            onDismissRequest = { showReopenBlockedDialog = false },
            title = { Text(stringResource(R.string.detail_reopen_blocked_title)) },
            text = { Text(stringResource(R.string.detail_reopen_blocked_text)) },
            confirmButton = {
                TextButton(onClick = { showReopenBlockedDialog = false }) { Text(stringResource(R.string.action_ok)) }
            }
        )
    }

    val datedSession = session
    if (showDatePicker && datedSession != null) {
        // The picker works in UTC midnights; a workout can't be later than today.
        val today = LocalDate.now()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = datedSession.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= today
                override fun isSelectableYear(year: Int) = year <= today.year
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    val picked = pickerState.selectedDateMillis
                        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    if (picked != null && picked != datedSession.date) {
                        scope.launch {
                            val s = sessionDao.getById(sessionId) ?: return@launch
                            val moved = movedToDate(s, picked, ZoneId.systemDefault())
                            sessionDao.update(moved)
                            session = moved
                        }
                    }
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    // A workout left running (finished late, say) can be set to how long it really lasted: the end
    // moves, so the overview's training energy and 练迹 follow.
    if (showDurationDialog && datedSession != null) {
        var minutesText by remember { mutableStateOf(datedSession.durationMin?.toString() ?: "") }
        val minutes = minutesText.trim().toIntOrNull()?.takeIf { it in 1..MAX_SESSION_MINUTES }
        AlertDialog(
            onDismissRequest = { showDurationDialog = false },
            title = { Text(stringResource(R.string.detail_duration_title)) },
            text = {
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { v -> if (v.length <= 4 && v.all(Char::isDigit)) minutesText = v },
                    label = { Text(stringResource(R.string.detail_duration_minutes)) },
                    supportingText = { minutes?.let { Text(durationText(it)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(enabled = minutes != null, onClick = {
                    val m = minutes ?: return@TextButton
                    showDurationDialog = false
                    scope.launch {
                        val s = sessionDao.getById(sessionId) ?: return@launch
                        val updated = s.withDuration(m)
                        sessionDao.update(updated)
                        session = updated
                    }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDurationDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = { Text(stringResource(R.string.dialog_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    scope.launch {
                        sessionDao.deleteById(sessionId)
                        onDelete()
                    }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(stringResource(R.string.detail_title)) },
                navigationIcon = {
                    BarBack(onNavigateBack)
                },
                actions = {
                    if (session?.status == SessionStatus.COMPLETED) {
                        IconButton(onClick = {
                            scope.launch {
                                val inProgress = sessionDao.getInProgressSession()
                                if (inProgress != null && inProgress.id != sessionId) {
                                    showReopenBlockedDialog = true
                                    return@launch
                                }
                                val s = sessionDao.getById(sessionId) ?: return@launch
                                // Keeps completedAt: finishing again leaves the workout as long as
                                // it was, instead of running it on to whenever it's corrected.
                                sessionDao.update(s.copy(status = SessionStatus.IN_PROGRESS))
                                onReopen(sessionId)
                            }
                        }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.detail_reopen))
                        }
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.active_delete))
                    }
                }
            )
        }
    ) { padding ->
        val currentSession = session
        if (currentSession == null) return@Scaffold
        val dayFormatter = rememberDateFormatter(R.string.pattern_full_date)

        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Column {
                    Text(
                        text = workoutName ?: stringResource(R.string.detail_workout_fallback),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Tap to move the workout to another day (logged late, or on the wrong day).
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.detail_change_date)) {
                                showDatePicker = true
                            }
                        ) {
                            Text(
                                text = currentSession.date.format(dayFormatter),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.EditCalendar,
                                contentDescription = stringResource(R.string.detail_change_date),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = currentSession.status.label(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // How long it lasted; tap to correct it.
                    if (currentSession.status == SessionStatus.COMPLETED) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.detail_duration_edit)) {
                                showDurationDialog = true
                            }
                        ) {
                            Text(
                                text = currentSession.durationMin?.let { stringResource(R.string.detail_duration, durationText(it)) }
                                    ?: stringResource(R.string.detail_duration_unknown),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = stringResource(R.string.detail_duration_edit),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Notes and how hard it felt, shared with 练迹
            if (currentSession.status == SessionStatus.COMPLETED) {
                item {
                    SessionFeelCard(currentSession) { notes, rpe ->
                        scope.launch {
                            val s = sessionDao.getById(sessionId) ?: return@launch
                            val updated = s.copy(notes = notes, rpe = rpe)
                            sessionDao.update(updated)
                            session = updated
                        }
                    }
                }
            }

            // Exercise cards
            // In a finished workout a set left unticked can be ticked off here, without reopening it.
            val onTick: ((ExerciseSet) -> Unit)? =
                if (currentSession.status == SessionStatus.COMPLETED) { set -> tickingSet = set } else null
            items(exerciseGroups) { (exercise, sets) ->
                ExerciseDetailCard(
                    exercise = exercise,
                    sets = sets,
                    weightKg = bodyWeightKg,
                    onTick = onTick,
                    records = recordsByExercise[exercise.id].orEmpty(),
                    warmups = warmupsByExercise[exercise.id]
                )
            }
        }
    }
}

@Composable
private fun SessionFeelCard(session: WorkoutSession, onSave: (notes: String?, rpe: Double?) -> Unit) {
    var notes by remember(session.id, session.notes) { mutableStateOf(session.notes ?: "") }
    var rpe by remember(session.id, session.rpe) { mutableStateOf(session.rpe) }
    val changed = notes.trim() != (session.notes ?: "").trim() || rpe != session.rpe
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.detail_feel_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.detail_session_rpe),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RpeChips(SESSION_RPE_VALUES, rpe, { rpe = it })
            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 2000) notes = it },
                label = { Text(stringResource(R.string.detail_notes)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            if (changed) {
                Button(onClick = { onSave(notes.trim().ifEmpty { null }, rpe) }) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Composable
private fun ExerciseDetailCard(
    exercise: Exercise,
    sets: List<ExerciseSet>,
    weightKg: Double?,
    onTick: ((ExerciseSet) -> Unit)? = null,
    /** The records each set beat, by index (weight exercises). */
    records: List<List<RecordKind>> = emptyList(),
    /** The warm-ups done first, as "空杆×10 · 40×5", or null. */
    warmups: String? = null
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = exercise.displayName(),
                style = MaterialTheme.typography.titleMedium
            )
            if (warmups != null) {
                Text(
                    tr("热身 $warmups", "Warm-up $warmups"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            // Column headers
            if (exercise.type == ExerciseType.WEIGHT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "#",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(28.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.col_weight),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.col_reps),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(40.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                }
            } else if (exercise.type == ExerciseType.TIMED) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "#",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(28.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.col_duration),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                }
            } else if (exercise.cardioFixedDimension != null) {
                // New-style cardio: single tracked dimension header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "#",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(28.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(
                            when (exercise.cardioFixedDimension) {
                                CardioFixedDimension.DISTANCE -> R.string.col_time
                                CardioFixedDimension.TIME -> R.string.col_distance
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                }
            } else {
                // Legacy cardio
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "#",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(28.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.col_distance),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.col_duration),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                }
            }

            HorizontalDivider()
            Spacer(modifier = Modifier.height(4.dp))

            sets.forEachIndexed { index, set ->
                if (exercise.type == ExerciseType.WEIGHT) {
                    WeightSetDetailRow(set, onTick, records.getOrNull(index).orEmpty())
                } else if (exercise.type == ExerciseType.TIMED) {
                    TimedSetDetailRow(set, onTick)
                } else if (exercise.cardioFixedDimension != null) {
                    NewCardioSetDetailRow(set, exercise.cardioFixedDimension, onTick)
                    CardioExtrasDetail(exercise, set, weightKg)
                } else {
                    CardioSetDetailRow(set, onTick)
                    if (exercise.type == ExerciseType.CARDIO) CardioExtrasDetail(exercise, set, weightKg)
                }
            }
        }
    }
}

@Composable
private fun WeightSetDetailRow(set: ExerciseSet, onTick: ((ExerciseSet) -> Unit)?, records: List<RecordKind> = emptyList()) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tickOff(set, onTick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${set.setNumber}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(28.dp)
        )
        Text(
            set.weightKg?.let { stringResource(R.string.weight_kg, formatKg(it)) } ?: "-",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            "${set.repsCompleted ?: "-"}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(40.dp)
        )
        Text(
            set.rpe?.let { stringResource(R.string.set_rpe_short, formatRpe(it)) } ?: "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp)
        )
        SetStatusIcon(
            status = set.status,
            modifier = Modifier.size(24.dp)
        )
    }
    if (records.isNotEmpty()) {
        Text(
            "🏆 " + recordsLine(records),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 28.dp, bottom = 2.dp)
        )
    }
}

@Composable
private fun TimedSetDetailRow(set: ExerciseSet, onTick: ((ExerciseSet) -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tickOff(set, onTick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${set.setNumber}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(28.dp)
        )
        Text(
            holdText(set.durationSec),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        SetStatusIcon(
            status = set.status,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun NewCardioSetDetailRow(set: ExerciseSet, fixedDimension: CardioFixedDimension, onTick: ((ExerciseSet) -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tickOff(set, onTick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${set.setNumber}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(28.dp)
        )
        Text(
            when (fixedDimension) {
                CardioFixedDimension.DISTANCE -> formatMMSS(set.durationSec)
                CardioFixedDimension.TIME -> set.distanceM?.let { stringResource(R.string.distance_m, it.toString()) } ?: "-"
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        SetStatusIcon(
            status = set.status,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun CardioSetDetailRow(set: ExerciseSet, onTick: ((ExerciseSet) -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tickOff(set, onTick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${set.setNumber}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(28.dp)
        )
        Text(
            set.distanceM?.let { stringResource(R.string.distance_m, it.toString()) } ?: "-",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            formatDuration(set.durationSec),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        SetStatusIcon(
            status = set.status,
            modifier = Modifier.size(24.dp)
        )
    }
}

/** A set left unticked can be tapped to tick it off, when [onTick] is given (a finished workout). */
@Composable
private fun Modifier.tickOff(set: ExerciseSet, onTick: ((ExerciseSet) -> Unit)?): Modifier =
    if (onTick != null && set.status == SetStatus.PENDING) {
        clickable(onClickLabel = stringResource(R.string.detail_tick_set)) { onTick(set) }
    } else this

@Composable
private fun SetStatusIcon(status: SetStatus, modifier: Modifier = Modifier) {
    when (status) {
        SetStatus.EASY -> Icon(
            Icons.Default.ThumbUp,
            contentDescription = stringResource(R.string.status_easy),
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier
        )
        SetStatus.HARD -> Icon(
            Icons.Default.Whatshot,
            contentDescription = stringResource(R.string.status_hard),
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = modifier
        )
        SetStatus.PARTIAL -> Icon(
            Icons.Default.Remove,
            contentDescription = stringResource(R.string.status_partial),
            tint = MaterialTheme.colorScheme.secondary,
            modifier = modifier
        )
        SetStatus.FAILED -> Icon(
            Icons.Default.Close,
            contentDescription = stringResource(R.string.status_failed),
            tint = MaterialTheme.colorScheme.error,
            modifier = modifier
        )
        SetStatus.PENDING -> Icon(
            Icons.Default.Remove,
            contentDescription = stringResource(R.string.status_pending),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
    }
}

internal fun formatDuration(seconds: Int?): String {
    if (seconds == null) return "-"
    val min = seconds / 60
    val sec = seconds % 60
    return "$min:%02d".format(sec)
}
