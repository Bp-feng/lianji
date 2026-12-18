package com.gymlog.app.ui.workout

import com.gymlog.app.service.ForgottenWorkout
import com.gymlog.app.data.records.liftText
import com.gymlog.app.data.records.liftTrend
import com.gymlog.app.data.records.setTrends
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.ui.video.ExerciseVideosDialog
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.RpeChips
import com.gymlog.app.ui.common.SESSION_RPE_VALUES
import com.gymlog.app.R
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseSet
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.progression.ExerciseProgression
import com.gymlog.app.data.progression.Prescription
import com.gymlog.app.data.progression.ProgressionConfig
import com.gymlog.app.data.progression.ProgressionRule
import com.gymlog.app.data.progression.SessionRead
import com.gymlog.app.data.progression.nextPrescription
import com.gymlog.app.data.progression.sessionsOf
import com.gymlog.app.data.progression.DatedSet
import com.gymlog.app.data.deloadSets
import com.gymlog.app.data.isDeloadDay
import com.gymlog.app.data.withoutDeloads
import com.gymlog.app.data.records.RecordBaseline
import com.gymlog.app.data.warmup.WarmupAuto
import com.gymlog.app.data.warmup.WarmupKind
import com.gymlog.app.data.warmup.autoWarmups
import com.gymlog.app.data.warmup.warmupBlock
import com.gymlog.app.data.warmup.warmupKind
import com.gymlog.app.data.records.entryRecords
import com.gymlog.app.data.records.plus
import com.gymlog.app.data.records.recordBaseline
import com.gymlog.app.data.records.recordHint
import com.gymlog.app.data.records.recordHintText
import com.gymlog.app.data.records.recordsLine
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.SessionExtras
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.PlanSupersets
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.SupersetProgress
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.cardioMinutes
import com.gymlog.app.data.displayName
import com.gymlog.app.data.isJoinedToNext
import com.gymlog.app.data.joinNext
import com.gymlog.app.data.lastingAtLeast
import com.gymlog.app.data.nextInSuperset
import com.gymlog.app.data.roundFinished
import com.gymlog.app.data.splitAfter
import com.gymlog.app.data.supersets
import com.gymlog.app.data.lianji.BodyWeights
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.restSecondsFor
import com.gymlog.app.data.restTimesFor
import com.gymlog.app.data.workoutFlow
import com.gymlog.app.service.LogSetReceiver
import com.gymlog.app.service.RestTimerService
import com.gymlog.app.ui.exercises.ExercisePickerDialog
import com.gymlog.app.ui.library.ExerciseGuideDialog
import com.gymlog.app.ui.common.LianjiSheet
import com.gymlog.app.ui.common.MenuRow
import com.gymlog.app.ui.common.QuietButton
import com.gymlog.app.ui.common.Section
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timer
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** An exercise picked to add, waiting for its sets, reps and rest. */
private data class PendingAdd(val exercise: Exercise, val targets: SetTargets)

/** No workout yet (a free workout before its first exercise): no session to leave out of "last time". */
private const val NO_SESSION = 0L

@Composable
fun ActiveWorkoutScreen(
    workoutId: Long? = null,
    resumeSessionId: Long? = null,
    /** Start with no plan: the session is only created once the first exercise is added. */
    freeWorkout: Boolean = false,
    onFinish: () -> Unit,
    onDelete: () -> Unit = onFinish,
    /** ⌄: away from the screen with the workout still going (the tab bar's round button brings it back). */
    onMinimize: () -> Unit = onFinish
) {
    // Light or dark comes from the app's theme (Settings → 外观).
    ActiveWorkoutBody(workoutId, resumeSessionId, freeWorkout, onFinish, onDelete, onMinimize)
}

@Composable
private fun ActiveWorkoutBody(
    workoutId: Long?,
    resumeSessionId: Long?,
    freeWorkout: Boolean,
    onFinish: () -> Unit,
    onDelete: () -> Unit,
    onMinimize: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalLianjiColors.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val sessionDao = db.workoutSessionDao()
    val workoutDao = db.workoutDao()
    val exerciseDao = db.exerciseDao()
    val scope = rememberCoroutineScope()
    val settings = remember { AppSettings(context) }
    val bodyWeightKg = produceState<Double?>(null) { value = BodyWeights.latestKg(context) }.value
    val defaultRestSeconds = remember { settings.defaultRestSeconds }
    val restExtendSeconds = remember { settings.restExtendSeconds }
    val keepScreenOn = remember { settings.keepScreenOn }
    val extras = remember { SessionExtras(context) }

    var sessionId by remember { mutableStateOf<Long?>(null) }
    val workoutState = remember { ActiveWorkoutState() }
    // Each exercise's own rest time from the workout; missing/null means the Settings default.
    var restByExercise by remember { mutableStateOf<Map<Long, Int?>>(emptyMap()) }
    // Exercises done in turn share a number (Supersets.kt).
    var groupOf by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    val listState = rememberLazyListState()
    var isLoading by remember { mutableStateOf(true) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var finishRpe by remember { mutableStateOf<Double?>(null) }
    val library by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }
    var guideEntry by remember { mutableStateOf<LibraryEntry?>(null) }
    var videosFor by remember { mutableStateOf<Exercise?>(null) }
    val videoOwners by remember { db.videoDao().owners() }.collectAsState(initial = emptyList())
    // How each exercise went in its previous session.
    var lastByExercise by remember { mutableStateOf<Map<Long, LastPerformance>>(emptyMap()) }
    // What each exercise's records stand at before this workout (SetRecords.kt).
    var baselineByExercise by remember { mutableStateOf<Map<Long, RecordBaseline>>(emptyMap()) }
    val recordMarks = remember { settings.recordMarks }
    val recordHints = remember { settings.recordHints }
    val setTrendOn = remember { settings.setTrend }
    val snackbar = remember { SnackbarHostState() }
    // Each exercise's own progression rule (none: the default from Settings) and the sessions it reads.
    val progressionDao = db.progressionDao()
    val ownRules by remember { progressionDao.watchAll() }.collectAsState(initial = emptyList())
    val defaultRule = remember { settings.defaultProgression }
    var historyByExercise by remember { mutableStateOf<Map<Long, List<SessionRead>>>(emptyMap()) }
    // Started in a deload week (Deload.kt): fewer sets, no suggestions, and kept out of the history the rules read.
    var deloadSession by remember { mutableStateOf(false) }
    // The reps the plan asks for, where it does: double progression's range tops out there by default.
    var planRepsByExercise by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    var ruleFor by remember { mutableStateOf<Exercise?>(null) }
    // Warm-up sets (Warmups.kt): a table of their own, so nothing that reads the sets counts them.
    val warmupDao = db.warmupDao()
    val warmupAuto = remember { settings.warmupAuto }
    val warmupRows by remember(sessionId) { sessionId?.let { warmupDao.watch(it) } ?: flowOf(emptyList()) }
        .collectAsState(initial = emptyList())
    // A warm-up ticked is a sign of the workout too (ForgottenWorkout).
    LaunchedEffect(warmupRows) {
        val sid = sessionId ?: return@LaunchedEffect
        if (warmupRows.isNotEmpty()) ForgottenWorkout.touch(context, sid, setLogged = false)
    }
    var warmupFor by remember { mutableStateOf<Exercise?>(null) }
    var showAddPicker by remember { mutableStateOf(false) }
    var pendingAdd by remember { mutableStateOf<PendingAdd?>(null) }
    var showReorder by remember { mutableStateOf(false) }
    var swappingExerciseId by remember { mutableStateOf<Long?>(null) }
    // The one card open in full; the others fold to a line. Null: the exercise whose turn it is.
    var openId by remember { mutableStateOf<Long?>(null) }
    // For the top bar: the plan's name and when the workout started.
    var workoutName by remember { mutableStateOf<String?>(null) }
    var startedAt by remember { mutableStateOf<Instant?>(null) }
    // The workout's note (训练备注), the same one its page in the calendar shows.
    var sessionNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sessionId) {
        val session = sessionId?.let { sessionDao.getById(it) } ?: return@LaunchedEffect
        startedAt = session.startedAt
        workoutName = session.workoutId?.let { workoutDao.getById(it)?.name }
        sessionNote = session.notes
    }
    // Signs of the workout for the "still training?" check (ForgottenWorkout): opening it, and every
    // change to its sets or warm-ups. A set seen to go from to-do to done also moves where the workout
    // would end by itself; sets arriving already done (the workout loading) don't.
    val seenPending = remember { mutableSetOf<Pair<Long, Int>>() }
    val allSets = workoutState.exercises.flatMap { workoutState.getExerciseSets(it.id).orEmpty() }
    LaunchedEffect(sessionId, allSets.hashCode()) {
        val sid = sessionId ?: return@LaunchedEffect
        val logged = allSets.any { it.status != SetStatus.PENDING && (it.exerciseId to it.setNumber) in seenPending }
        seenPending.clear()
        allSets.filter { it.status == SetStatus.PENDING }.mapTo(seenPending) { it.exerciseId to it.setNumber }
        ForgottenWorkout.touch(context, sid, setLogged = logged)
    }
    // Ended by itself while the screen is open: back to the calendar.
    LaunchedEffect(Unit) {
        ForgottenWorkout.ended.collect { ended -> if (ended == sessionId) onFinish() }
    }
    var showMenu by remember { mutableStateOf(false) }
    var showNoteSheet by remember { mutableStateOf(false) }
    var showRestSheet by remember { mutableStateOf(false) }
    // Saved: what it came to, shown before leaving.
    var summary by remember { mutableStateOf<WorkoutSummary?>(null) }

    // Rest timer state from service
    val timerState by RestTimerService.timerState.collectAsState()
    // When this workout's rest ran out by itself: the bar stays and counts on from then ("+0:23"),
    // until it is closed or the next rest starts. Skipped or stopped rests never get here (the
    // service clears its state at once then; only a rest that ran out stays ended for a moment).
    var readySince by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(timerState) {
        val t = timerState
        if (t.isRunning || t.holdName != null) {
            readySince = null
        } else if (t.sessionId != null && t.sessionId == sessionId && t.remainingSeconds == 0 && t.endTimeMs > 0) {
            readySince = t.endTimeMs
        }
    }
    val showRestTimer = timerState.holdName == null && (timerState.isRunning || readySince != null)

    fun startRest(exerciseId: Long) {
        val sid = sessionId ?: return
        RestTimerService.start(context, restSecondsFor(exerciseId, restByExercise, defaultRestSeconds), sid)
    }

    /** How far each exercise of [group] is. */
    fun progressOf(group: List<Long>): List<SupersetProgress> = group.map { id ->
        val sets = workoutState.getExerciseSetsCopy(id)
        val pending = sets.count { it.status == SetStatus.PENDING }
        SupersetProgress(id, sets.size - pending, pending)
    }

    fun currentSupersets(): List<List<Long>> = supersets(workoutState.exercises.map { it.id }, groupOf)

    /**
     * A set of [exerciseId] was just done. Usually rest starts; in a superset only once the round is
     * done, and until then the list moves on to the exercise whose turn it is.
     */
    fun afterSet(exerciseId: Long) {
        val group = currentSupersets().firstOrNull { exerciseId in it }
        if (group == null) {
            startRest(exerciseId)
            // Its last set: the card folds and the next exercise with sets to do opens.
            if (workoutState.getExerciseSetsCopy(exerciseId).none { it.status == SetStatus.PENDING }) openId = null
            return
        }
        val progress = progressOf(group)
        if (roundFinished(progress, exerciseId)) {
            startRest(exerciseId)
        } else if (timerState.isRunning && timerState.holdName == null) {
            // The next round was started before the last rest was over.
            RestTimerService.stop(context)
        }
        val next = nextInSuperset(progress)
        // The exercise whose turn it is opens; with the superset done, the next one with sets to do.
        openId = next
        next ?: return
        val index = workoutState.exercises.indexOfFirst { it.id == next }
        if (index >= 0) scope.launch { listState.animateScrollToItem(index) }
    }

    /** Every set of every exercise is done: the finish sheet comes up, as openGym's "that's the whole workout". */
    fun offerFinishIfAllDone() {
        val all = workoutState.exercises.flatMap { workoutState.getExerciseSetsCopy(it.id) }
        if (all.isNotEmpty() && all.none { it.status == SetStatus.PENDING }) showFinishDialog = true
    }

    fun changeGroups(changed: Map<Long, Int>) {
        groupOf = changed
        sessionId?.let { extras.setGroups(it, changed) }
    }

    if (keepScreenOn) KeepScreenOn()

    // Modal state
    var selectedSetInfo by remember { mutableStateOf<SelectedSetInfo?>(null) }

    // Notification permission (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or not - in-app timer works regardless */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** The history without the workouts of deload weeks, which were lighter on purpose (Deload.kt). */
    fun withoutDeloads(rows: List<DatedSet>): List<DatedSet> = withoutDeloads(rows, extras.deloadSessions())

    /** Looks up [exercise]'s previous session, and what its records stand at, and remembers them for its card. */
    suspend fun loadLastTime(exercise: Exercise, currentSessionId: Long): LastPerformance? {
        if (exercise.type == ExerciseType.WEIGHT) {
            val current = sessionDao.getById(currentSessionId)
            val history = sessionDao.getSetsBefore(
                exercise.id,
                currentSessionId,
                current?.date ?: LocalDate.now(),
                current?.startedAt ?: Instant.now()
            )
            baselineByExercise = baselineByExercise + (exercise.id to recordBaseline(history))
            val dated = sessionDao.getDatedSetsBefore(
                exercise.id,
                currentSessionId,
                current?.date ?: LocalDate.now(),
                current?.startedAt ?: Instant.now()
            )
            historyByExercise = historyByExercise + (exercise.id to sessionsOf(withoutDeloads(dated)))
            current?.workoutId
                ?.let { wid -> workoutDao.getExercisesForWorkout(wid).firstOrNull { it.exerciseId == exercise.id }?.targetReps }
                ?.let { planRepsByExercise = planRepsByExercise + (exercise.id to it) }
        }
        val session = sessionDao.getPreviousSessionForExercise(exercise.id, currentSessionId) ?: return null
        val last = LastPerformance(session.date, sessionDao.getSetsForExercise(session.id, exercise.id))
        lastByExercise = lastByExercise + (exercise.id to last)
        return last
    }

    /** What [exercise]'s rule ([own], else the default) suggests from the sessions loaded for it; nothing in a deload. */
    fun prescriptionWith(exercise: Exercise, own: ExerciseProgression?): Prescription? {
        if (exercise.type != ExerciseType.WEIGHT || deloadSession) return null
        val cfg = ProgressionConfig(
            rule = ProgressionRule.fromStored(own?.rule) ?: defaultRule,
            repsMin = own?.repsMin,
            repsMax = own?.repsMax,
            planReps = planRepsByExercise[exercise.id],
            incrementKg = exercise.weightIncrementKg
        )
        return nextPrescription(cfg, historyByExercise[exercise.id].orEmpty())
    }

    /** The same, reading the rule from the database: at the start the rules may not have arrived yet. */
    suspend fun prescriptionNow(exercise: Exercise): Prescription? =
        prescriptionWith(exercise, progressionDao.get(exercise.id))

    suspend fun kindOf(exercise: Exercise): WarmupKind = warmupKind(exercise, ExerciseLibrary.load(context)[exercise.libraryId])

    /** The weight the work sets are at: the next one still to do, else the last. */
    fun workWeight(exerciseId: Long): Double {
        val sets = workoutState.getExerciseSetsCopy(exerciseId)
        return (sets.firstOrNull { it.status == SetStatus.PENDING } ?: sets.lastOrNull())?.weightKg ?: 0.0
    }

    /** A new exercise's warm-ups, when Settings gives it them by itself. */
    suspend fun autoWarmupsFor(exercise: Exercise, sid: Long) {
        if (exercise.type != ExerciseType.WEIGHT) return
        val kind = kindOf(exercise)
        if (!autoWarmups(warmupAuto, kind) || warmupDao.forExercise(sid, exercise.id).isNotEmpty()) return
        warmupDao.replace(sid, exercise.id, warmupBlock(workWeight(exercise.id), kind, exercise.weightIncrementKg))
    }

    /** The work weight changed: warm-ups still as the ramp made them, none done yet, follow it. */
    suspend fun rerampWarmups(exercise: Exercise) {
        val sid = sessionId ?: return
        val rows = warmupDao.forExercise(sid, exercise.id)
        if (rows.isEmpty() || rows.any { !it.auto || it.done }) return
        warmupDao.replace(sid, exercise.id, warmupBlock(workWeight(exercise.id), kindOf(exercise), exercise.weightIncrementKg))
    }

    /** What's left of [exerciseId] went: its warm-ups not done go too, all of them if no work set was done. */
    suspend fun dropWarmups(sid: Long, exerciseId: Long, anyDone: Boolean) {
        if (anyDone) warmupDao.dropUndoneFor(sid, exerciseId) else warmupDao.clear(sid, exerciseId)
    }

    /** Sets for an exercise with no plan behind it, not yet saved. */
    suspend fun setsWithoutPlan(exercise: Exercise, sid: Long, count: Int? = null): List<ExerciseSet> {
        val last = loadLastTime(exercise, sid)
        val p = prescriptionNow(exercise)
        val targets = targetsWithoutPlan(exercise, last?.sets.orEmpty(), p?.weightKg, p?.reps)
        return newSets(
            exercise,
            sid,
            if (count != null) targets.copy(count = count) else targets,
            sessionDao.getLastCompletedSet(exercise.id)
        )
    }

    /** Remembers the exercises' order, so moving them (or a reload after a change) keeps it. */
    fun saveOrder() {
        sessionId?.let { sid -> extras.setOrder(sid, workoutState.exercises.map { it.id }) }
    }

    /** Picked from the list: work out what it starts from, then ask for sets, reps and rest. */
    fun pickToAdd(exercise: Exercise) {
        scope.launch {
            val last = loadLastTime(exercise, sessionId ?: NO_SESSION)
            val p = prescriptionNow(exercise)
            pendingAdd = PendingAdd(exercise, targetsWithoutPlan(exercise, last?.sets.orEmpty(), p?.weightKg, p?.reps))
        }
    }

    fun addExercise(exercise: Exercise, targets: SetTargets, restSeconds: Int?) {
        scope.launch {
            val sid = sessionId ?: sessionDao.insert(
                WorkoutSession(
                    workoutId = null,
                    date = LocalDate.now(),
                    status = SessionStatus.IN_PROGRESS,
                    startedAt = Instant.now()
                )
            ).also { sessionId = it }
            val sets = newSets(exercise, sid, targets, sessionDao.getLastCompletedSet(exercise.id))
                .map { it.copy(id = sessionDao.insertSet(it)) }
            workoutState.addExercise(exercise, sets)
            autoWarmupsFor(exercise, sid)
            if (restSeconds != null) {
                restByExercise = restByExercise + (exercise.id to restSeconds)
                extras.setRest(sid, exercise.id, restSeconds)
            }
            saveOrder()
        }
    }

    fun moveExercise(from: Int, to: Int) {
        workoutState.move(from, to)
        saveOrder()
    }

    // The sets still to do become the new exercise's by reusing their rows. A session's exercises
    // are ordered by their lowest set id, so this keeps it in the same place after a reload too.
    fun swapExercise(oldExerciseId: Long, exercise: Exercise) {
        scope.launch {
            val sid = sessionId ?: return@launch
            val before = workoutState.getExerciseSetsCopy(oldExerciseId)
            val pending = before.filter { it.status == SetStatus.PENDING }
            if (pending.isEmpty()) return@launch
            val sets = setsWithoutPlan(exercise, sid, count = pending.size)
                .zip(pending) { new, old -> new.copy(id = old.id) }
            sets.forEach { sessionDao.updateSet(it) }
            workoutState.replacePending(oldExerciseId, exercise, sets)
            dropWarmups(sid, oldExerciseId, anyDone = before.size > pending.size)
            autoWarmupsFor(exercise, sid)
            // The new exercise takes the old one's turn in its superset.
            groupOf[oldExerciseId]?.let { changeGroups(groupOf + (exercise.id to it)) }
            saveOrder()
        }
    }

    fun removeExercise(exerciseId: Long) {
        scope.launch {
            val before = workoutState.getExerciseSetsCopy(exerciseId)
            before.filter { it.status == SetStatus.PENDING }.forEach { sessionDao.deleteSet(it.id) }
            sessionId?.let { dropWarmups(it, exerciseId, anyDone = before.any { s -> s.status != SetStatus.PENDING }) }
            workoutState.removePending(exerciseId)
            // Nothing left: don't keep an empty workout around to be resumed on the next launch.
            if (workoutState.exercises.isEmpty()) {
                ForgottenWorkout.clear(context)
                sessionId?.let {
                    sessionDao.deleteById(it)
                    extras.clear(it)
                }
                sessionId = null
            } else {
                saveOrder()
            }
        }
    }

    // Initialize: either resume existing session or create new from workout
    LaunchedEffect(workoutId, resumeSessionId, freeWorkout) {
        // A session whose sets are already in the database.
        suspend fun loadExisting(session: WorkoutSession) {
            sessionId = session.id
            deloadSession = extras.isDeload(session.id)
            val flow = db.workoutFlow(context, session)
            restByExercise = flow.restByExercise
            groupOf = flow.groupOf
            for ((exercise, sets) in flow.exercises) {
                workoutState.addExercise(exercise, sets)
                loadLastTime(exercise, session.id)
            }
            isLoading = false
        }

        if (resumeSessionId != null) {
            val session = sessionDao.getById(resumeSessionId)
            if (session != null) loadExisting(session) else isLoading = false
        } else if (workoutId != null || freeWorkout) {
            // Only one workout can be in progress; carry on with it instead of starting another.
            val existingSession = sessionDao.getInProgressSession()
            if (existingSession != null) {
                loadExisting(existingSession)
                return@LaunchedEffect
            }

            if (workoutId == null) {
                isLoading = false
                showAddPicker = true
                return@LaunchedEffect
            }

            // Create new session from workout
            workoutDao.getById(workoutId) ?: return@LaunchedEffect
            val workoutExercises = workoutDao.getExercisesForWorkout(workoutId)
            restByExercise = restTimesFor(workoutExercises)

            val newSessionId = sessionDao.insert(
                WorkoutSession(
                    workoutId = workoutId,
                    date = LocalDate.now(),
                    status = SessionStatus.IN_PROGRESS,
                    startedAt = Instant.now()
                )
            )
            sessionId = newSessionId
            // A deload week: about 60% of each exercise's sets, the plan's weight or the last one, nothing raised.
            val deload = isDeloadDay(settings.deload, LocalDate.now())
            if (deload) extras.setDeload(newSessionId, true)
            deloadSession = deload
            changeGroups(PlanSupersets(context).groups(workoutId))

            // An exercise can only be in a workout once (older plans could list one twice).
            for (te in workoutExercises.distinctBy { it.exerciseId }) {
                val exercise = exerciseDao.getById(te.exerciseId) ?: continue
                loadLastTime(exercise, newSessionId)
                val targets = SetTargets(
                    count = if (deload) deloadSets(te.targetSets) else te.targetSets,
                    reps = te.targetReps,
                    // The weight set in the plan is the user's: it isn't swapped for the progression
                    // rule's suggestion (it used to be), which only fills in when the plan has none and
                    // is otherwise offered on the card. In a deload week there is no suggestion: last time's weight.
                    weightKg = if (exercise.type == ExerciseType.WEIGHT) {
                        te.targetWeightKg ?: if (deload) {
                            sessionDao.getLastCompletedSet(te.exerciseId)?.weightKg
                        } else {
                            prescriptionNow(exercise)?.weightKg
                        }
                    } else {
                        null
                    },
                    distanceM = te.targetDistanceM,
                    durationSec = te.targetDurationSec,
                    speedKmh = te.targetSpeedKmh,
                    inclinePct = te.targetInclinePct
                )
                val sets = newSets(exercise, newSessionId, targets, sessionDao.getLastCompletedSet(te.exerciseId))
                    .map { it.copy(id = sessionDao.insertSet(it)) }
                workoutState.addExercise(exercise, sets)
                autoWarmupsFor(exercise, newSessionId)
            }
            isLoading = false
        }
    }

    // Sets logged from a notification, maybe while this was in the background: take them over, and
    // bring the exercise whose turn it is now into view.
    val loggedOutside by LogSetReceiver.logged.collectAsState()
    LaunchedEffect(loggedOutside) {
        val session = sessionId?.let { sessionDao.getById(it) } ?: return@LaunchedEffect
        val flow = db.workoutFlow(context, session)
        workoutState.syncFrom(flow.exercises.flatMap { it.second })
        val turn = flow.next()?.exercise?.id
        val index = workoutState.exercises.indexOfFirst { it.id == turn }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    /** Saves the workout as done, then shows what it came to; 好的 there leaves. */
    /** What [e]'s rule suggests for the next session, read with this one saved: what Start will offer. */
    suspend fun nextAfterSave(e: Exercise): Prescription? {
        val own = progressionDao.get(e.id)
        val cfg = ProgressionConfig(
            rule = ProgressionRule.fromStored(own?.rule) ?: defaultRule,
            repsMin = own?.repsMin,
            repsMax = own?.repsMax,
            planReps = planRepsByExercise[e.id],
            incrementKg = e.weightIncrementKg
        )
        val dated = sessionDao.getDatedSetsBefore(e.id, NO_SESSION, LocalDate.now().plusDays(1), Instant.now().plusSeconds(60))
        return nextPrescription(cfg, sessionsOf(withoutDeloads(dated)))
    }

    fun saveWorkout() {
        showFinishDialog = false
        RestTimerService.stop(context)
        ForgottenWorkout.clear(context)
        readySince = null
        val exercises = workoutState.exercises.map { it to workoutState.getExerciseSetsCopy(it.id) }
        scope.launch {
            var minutes = 0
            sessionId?.let { sid ->
                // A warm-up not ticked is not kept.
                warmupDao.dropUndone(sid)
                val session = sessionDao.getById(sid)
                if (session != null) {
                    val saved = session.copy(
                        status = SessionStatus.COMPLETED,
                        // A workout reopened to correct it keeps the time it first
                        // ended at, so its length isn't stretched to now.
                        completedAt = session.completedAt ?: Instant.now(),
                        rpe = finishRpe ?: session.rpe
                    ).lastingAtLeast(cardioMinutes(exercises))
                    sessionDao.update(saved)
                    extras.clearActivity(sid)
                    minutes = java.time.Duration.between(saved.startedAt, saved.completedAt ?: Instant.now()).toMinutes().toInt().coerceAtLeast(0)
                }
            }
            val done = exercises.flatMap { it.second }.count { it.status != SetStatus.PENDING }
            if (done == 0) {
                onFinish()
                return@launch
            }
            summary = WorkoutSummary(
                minutes = minutes,
                volumeKg = exercises.filter { it.first.type == ExerciseType.WEIGHT }.flatMap { it.second }
                    .filter { it.status != SetStatus.PENDING }
                    .sumOf { (it.weightKg ?: 0.0) * (it.repsCompleted ?: 0) },
                setsDone = done,
                setsTotal = exercises.sumOf { it.second.size },
                records = if (!recordMarks) emptyList() else exercises.mapNotNull { (e, sets) ->
                    val base = baselineByExercise[e.id]?.takeIf { e.type == ExerciseType.WEIGHT } ?: return@mapNotNull null
                    val kinds = entryRecords(sets, base).flatten().distinct()
                    if (kinds.isEmpty()) null else e.displayName() to recordsLine(kinds)
                },
                // Each lift today against last time, and what the next session opens at (openGym's finish-compare).
                lifts = exercises.filter { it.first.type == ExerciseType.WEIGHT }.mapNotNull { (e, sets) ->
                    val today = liftText(sets) ?: return@mapNotNull null
                    val last = lastByExercise[e.id]?.sets.orEmpty()
                    val next = nextAfterSave(e)?.let { p ->
                        when {
                            p.weightKg != null && p.reps != null -> tr("${formatKg(p.weightKg)} kg × ${p.reps}", "${formatKg(p.weightKg)} kg × ${p.reps}", "${formatKg(p.weightKg)} kg × ${p.reps}")
                            p.weightKg != null -> "${formatKg(p.weightKg)} kg"
                            p.reps != null -> tr("每组 ${p.reps} 次", "${p.reps} reps", "${p.reps} ripetizioni")
                            else -> null
                        }
                    }
                    LiftCompare(e.displayName(), today, liftText(last), next, liftTrend(sets, last))
                }
            )
        }
    }

    if (showFinishDialog) {
        FinishWorkoutSheet(
            setsDone = workoutState.exercises.sumOf { e -> workoutState.getExerciseSetsCopy(e.id).count { it.status != SetStatus.PENDING } },
            // Sets left unticked count nowhere: name them, so a forgotten tick (a cardio row done
            // to the end, say) can still be made before finishing.
            unticked = workoutState.exercises.mapNotNull { e ->
                val n = workoutState.getExerciseSetsCopy(e.id).count { it.status == SetStatus.PENDING }
                if (n > 0) Unticked(e.displayName(), n) else null
            },
            rpe = finishRpe,
            onRpe = { finishRpe = it },
            onSave = ::saveWorkout,
            onDiscard = if (sessionId != null) {
                { showFinishDialog = false; showDeleteDialog = true }
            } else {
                null
            },
            onDismiss = { showFinishDialog = false }
        )
    }

    if (showDeleteDialog) {
        DiscardWorkoutSheet(
            title = stringResource(R.string.dialog_delete_title),
            text = stringResource(R.string.dialog_delete_text),
            deleteLabel = stringResource(R.string.action_delete),
            onConfirm = {
                showDeleteDialog = false
                RestTimerService.stop(context)
                ForgottenWorkout.clear(context)
                scope.launch {
                    sessionId?.let {
                        sessionDao.deleteById(it)
                        extras.clear(it)
                    }
                    onDelete()
                }
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    summary?.let { WorkoutSummaryDialog(it, onDone = { summary = null; onFinish() }) }

    val reorderLabel = stringResource(R.string.active_reorder)
    val deleteLabel = stringResource(R.string.active_delete)
    // Wrap Scaffold in a Box so the modal can overlay everything
    Box(modifier = Modifier.fillMaxSize()) {
        val allSets = workoutState.exercises.flatMap { workoutState.getExerciseSets(it.id).orEmpty() }
        Scaffold(
            containerColor = colors.page,
            topBar = {
                WorkoutTopBar(
                    title = (workoutName ?: stringResource(R.string.active_title)) + if (deloadSession) tr(" · 减载", " · deload", " · scarico") else "",
                    startedAt = startedAt,
                    setsDone = allSets.count { it.status != SetStatus.PENDING },
                    setsTotal = allSets.size,
                    canFinish = sessionId != null,
                    onFinish = { showFinishDialog = true },
                    finishLabel = stringResource(R.string.action_finish),
                    onMinimize = onMinimize,
                    onMenu = if (workoutState.exercises.size > 1 || sessionId != null) {
                        { showMenu = true }
                    } else {
                        null
                    },
                    volumeKg = workoutState.exercises.filter { it.type == ExerciseType.WEIGHT }
                        .flatMap { workoutState.getExerciseSets(it.id).orEmpty() }
                        .filter { it.status != SetStatus.PENDING }
                        .sumOf { (it.weightKg ?: 0.0) * (it.repsCompleted ?: 0) }
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (showRestTimer) {
                    RestTimerBottomBar(
                        remainingSeconds = timerState.remainingSeconds,
                        totalSeconds = timerState.totalSeconds,
                        extendSeconds = restExtendSeconds,
                        readySinceMs = readySince.takeIf { !timerState.isRunning },
                        onLess = {
                            if (timerState.remainingSeconds > REST_LESS_SECONDS) {
                                RestTimerService.extend(context, -REST_LESS_SECONDS)
                            } else {
                                RestTimerService.stop(context)
                            }
                        },
                        onExtend = {
                            // Running: more of it. Over: a new short rest.
                            if (timerState.isRunning) {
                                RestTimerService.extend(context, restExtendSeconds)
                            } else {
                                RestTimerService.start(context, restExtendSeconds, sessionId)
                            }
                        },
                        onSetTime = { showRestSheet = true },
                        onDismiss = {
                            readySince = null
                            RestTimerService.stop(context)
                        }
                    )
                } else {
                    // Clear of the system navigation bar, which the screen is drawn behind (edge-to-edge).
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    )
                }
            }
        ) { padding ->
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
                return@Scaffold
            }

            val inTurn = currentSupersets()
            val order = workoutState.exercises.map { it.id }
            // The card open in full: the one tapped, else the first exercise with sets still to do
            // (in a superset, the one whose turn it is). The others fold to a line.
            val turnId = workoutState.exercises.firstOrNull { e ->
                workoutState.getExerciseSets(e.id)?.any { it.status == SetStatus.PENDING } == true
            }?.id
            val expandedId = openId?.takeIf { it in order }
                ?: inTurn.firstOrNull { turnId in it }?.let { nextInSuperset(progressOf(it)) }
                ?: turnId
            LaunchedEffect(expandedId) {
                val index = order.indexOf(expandedId)
                if (index >= 0) listState.animateScrollToItem(index)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = workoutState.exercises,
                    key = { it.id }
                ) { exercise ->
                    val sets = workoutState.getExerciseSets(exercise.id)
                        ?: return@items
                    val group = inTurn.indexOfFirst { exercise.id in it }
                    val joined = isJoinedToNext(order, groupOf, exercise.id)
                    CompactExerciseCard(
                        superset = inTurn.getOrNull(group)?.let { members ->
                            SupersetTag(
                                letter = 'A' + group,
                                position = members.indexOf(exercise.id) + 1,
                                size = members.size,
                                isNext = nextInSuperset(progressOf(members)) == exercise.id
                            )
                        },
                        joinedToNext = if (exercise.id == order.lastOrNull()) null else joined,
                        onToggleJoin = {
                            changeGroups(if (joined) splitAfter(order, groupOf, exercise.id) else joinNext(order, groupOf, exercise.id))
                        },
                        exercise = exercise,
                        sets = sets,
                        bodyWeightKg = bodyWeightKg,
                        prescription = prescriptionWith(exercise, ownRules.firstOrNull { it.exerciseId == exercise.id }),
                        onApplyPrescription = { p ->
                            // Only sets still to do, as with the +/- buttons.
                            scope.launch {
                                workoutState.getExerciseSetsCopy(exercise.id).forEachIndexed { index, s ->
                                    if (s.status != SetStatus.PENDING) return@forEachIndexed
                                    val updated = s.copy(weightKg = p.weightKg ?: s.weightKg, repsCompleted = p.reps ?: s.repsCompleted)
                                    if (updated != s) {
                                        workoutState.updateSet(exercise.id, index, updated)
                                        sessionDao.updateSet(updated)
                                    }
                                }
                                rerampWarmups(exercise)
                            }
                        },
                        onEditRule = if (exercise.type == ExerciseType.WEIGHT) {
                            { ruleFor = exercise }
                        } else {
                            null
                        },
                        records = baselineByExercise[exercise.id]
                            ?.takeIf { recordMarks && exercise.type == ExerciseType.WEIGHT }
                            ?.let { entryRecords(sets, it) }
                            .orEmpty(),
                        // Held against this workout's done sets too: once set 1 beat the record, set 2 has a new one to beat.
                        trends = if (setTrendOn && exercise.type == ExerciseType.WEIGHT) {
                            lastByExercise[exercise.id]?.let { last ->
                                setTrends(sets, last.sets, assisted = library?.let { warmupKind(exercise, it[exercise.libraryId]).assisted } == true)
                            }.orEmpty()
                        } else {
                            emptyList()
                        },
                        recordHint = baselineByExercise[exercise.id]
                            ?.takeIf { recordHints && exercise.type == ExerciseType.WEIGHT && it.any }
                            ?.let { base ->
                                sets.firstOrNull { it.status == SetStatus.PENDING }?.let { next ->
                                    recordHintText(recordHint(next.weightKg ?: 0.0, next.repsCompleted ?: 0, base.plus(sets)))
                                }
                            },
                        onSetTapped = { setIndex, set ->
                            selectedSetInfo = SelectedSetInfo(
                                exerciseId = exercise.id,
                                setIndex = setIndex,
                                set = set,
                                exerciseName = exercise.displayName(),
                                targetReps = set.repsCompleted,
                                weightIncrementKg = exercise.weightIncrementKg,
                                exerciseType = exercise.type
                            )
                        },
                        onDurationChangedForRemaining = { newSeconds ->
                            scope.launch {
                                workoutState.getExerciseSetsCopy(exercise.id).forEachIndexed { index, s ->
                                    if (s.status == SetStatus.PENDING && s.durationSec != newSeconds) {
                                        val updated = s.copy(durationSec = newSeconds)
                                        workoutState.updateSet(exercise.id, index, updated)
                                        sessionDao.updateSet(updated)
                                    }
                                }
                            }
                        },
                        onRepsChangedFrom = { from, newReps ->
                            // This set and the ones still to do after it, as with the weight: done sets keep what was done.
                            scope.launch {
                                workoutState.getExerciseSetsCopy(exercise.id).forEachIndexed { index, s ->
                                    if (index >= from && s.status == SetStatus.PENDING && s.repsCompleted != newReps) {
                                        val updated = s.copy(repsCompleted = newReps)
                                        workoutState.updateSet(exercise.id, index, updated)
                                        sessionDao.updateSet(updated)
                                    }
                                }
                            }
                        },
                        onWeightChangedFrom = { from, newWeight ->
                            // This set and the ones still to do after it (a pyramid or drop set from there
                            // on): finished sets keep the weight they were done with.
                            scope.launch {
                                workoutState.getExerciseSetsCopy(exercise.id).forEachIndexed { index, s ->
                                    if (index >= from && s.status == SetStatus.PENDING && s.weightKg != newWeight) {
                                        val updated = s.copy(weightKg = newWeight)
                                        workoutState.updateSet(exercise.id, index, updated)
                                        sessionDao.updateSet(updated)
                                    }
                                }
                                rerampWarmups(exercise)
                            }
                        },
                        onSetUpdated = { setIndex, updatedSet ->
                            val before = workoutState.getExerciseSets(exercise.id)?.getOrNull(setIndex)
                            workoutState.updateSet(exercise.id, setIndex, updatedSet)
                            scope.launch { sessionDao.updateSet(updatedSet) }
                            // Rest starts when a set is marked done, not on every edit of a done set.
                            if (updatedSet.status != SetStatus.PENDING && updatedSet.status != before?.status) {
                                afterSet(exercise.id)
                                offerFinishIfAllDone()
                            }
                        },
                        onAddSet = {
                            scope.launch {
                                val currentSets = workoutState.getExerciseSetsCopy(exercise.id)
                                val lastSet = currentSets.lastOrNull()
                                val newSet = if (exercise.cardioFixedDimension != null) {
                                    // New-style cardio: only copy the variable dimension
                                    when (exercise.cardioFixedDimension) {
                                        CardioFixedDimension.DISTANCE -> ExerciseSet(
                                            sessionId = sessionId!!,
                                            exerciseId = exercise.id,
                                            setNumber = currentSets.size + 1,
                                            durationSec = lastSet?.durationSec,
                                            speedKmh = lastSet?.speedKmh,
                                            inclinePct = lastSet?.inclinePct,
                                            status = SetStatus.PENDING
                                        )
                                        CardioFixedDimension.TIME -> ExerciseSet(
                                            sessionId = sessionId!!,
                                            exerciseId = exercise.id,
                                            setNumber = currentSets.size + 1,
                                            distanceM = lastSet?.distanceM,
                                            speedKmh = lastSet?.speedKmh,
                                            inclinePct = lastSet?.inclinePct,
                                            status = SetStatus.PENDING
                                        )
                                    }
                                } else {
                                    // Weight or legacy cardio
                                    ExerciseSet(
                                        sessionId = sessionId!!,
                                        exerciseId = exercise.id,
                                        setNumber = currentSets.size + 1,
                                        weightKg = lastSet?.weightKg,
                                        repsCompleted = lastSet?.repsCompleted,
                                        distanceM = lastSet?.distanceM,
                                        durationSec = lastSet?.durationSec,
                                        speedKmh = lastSet?.speedKmh,
                                        inclinePct = lastSet?.inclinePct,
                                        status = SetStatus.PENDING
                                    )
                                }
                                val insertedId = sessionDao.insertSet(newSet)
                                workoutState.addSet(exercise.id, newSet.copy(id = insertedId))
                            }
                        },
                        onShowGuide = library?.get(exercise.libraryId)?.let { entry -> { guideEntry = entry } },
                        onShowVideos = { videosFor = exercise },
                        hasVideos = ExerciseVideo.ownerOf(exercise) in videoOwners,
                        lastPerformance = lastByExercise[exercise.id],
                        onSwap = { swappingExerciseId = exercise.id },
                        onRemove = { removeExercise(exercise.id) },
                        warmups = warmupRows.filter { it.exerciseId == exercise.id },
                        warmupKind = library?.let { warmupKind(exercise, it[exercise.libraryId]) },
                        onWarmupTapped = { w -> scope.launch { warmupDao.update(w.copy(done = !w.done)) } },
                        onEditWarmups = if (exercise.type == ExerciseType.WEIGHT) {
                            { warmupFor = exercise }
                        } else {
                            null
                        },
                        offerWarmups = warmupAuto != WarmupAuto.OFF,
                        bestKg = baselineByExercise[exercise.id]?.weightKg,
                        collapsed = exercise.id != expandedId,
                        onExpand = { openId = exercise.id }
                    )
                }
                item(key = "add-exercise") {
                    if (deloadSession) {
                        Text(
                            tr(
                                "减载周：每个动作约 6 成组数，重量不加。这次训练不算进加重和退重。",
                                "Deload week: about 60% of the sets, no weight added. This workout stays out of the progression rules.",
                                "Settimana di scarico: circa il 60% delle serie, nessun aumento di peso. Questo allenamento resta fuori dalle regole di progressione.",
                            ),
                            color = colors.label2,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (workoutState.exercises.isEmpty()) {
                        Text(
                            stringResource(R.string.active_empty),
                            textAlign = TextAlign.Center,
                            color = colors.label2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    }
                    val perExercise = workoutState.exercises.map { workoutState.getExerciseSets(it.id).orEmpty() }
                    val exercisesDone = perExercise.count { sets -> sets.isNotEmpty() && sets.none { it.status == SetStatus.PENDING } }
                    WorkoutEndRows(
                        note = sessionNote,
                        exercisesDone = exercisesDone,
                        exercisesTotal = perExercise.size,
                        allDone = perExercise.isNotEmpty() && exercisesDone == perExercise.size,
                        canFinish = sessionId != null,
                        onAddExercise = { showAddPicker = true },
                        onNote = if (sessionId != null) {
                            { showNoteSheet = true }
                        } else {
                            null
                        },
                        onFinish = { showFinishDialog = true },
                    )
                }
            }
        }

        if (showMenu) {
            LianjiSheet(onDismissRequest = { showMenu = false }, title = workoutName ?: stringResource(R.string.active_title)) {
                Section {
                    var first = true
                    if (workoutState.exercises.size > 1) {
                        MenuRow(reorderLabel, { showMenu = false; showReorder = true }, icon = Icons.Default.SwapVert)
                        first = false
                    }
                    MenuRow(
                        tr("改这次的休息时间", "Change this rest", "Cambia questo recupero"),
                        { showMenu = false; showRestSheet = true },
                        icon = Icons.Default.Timer,
                        divider = !first,
                    )
                    if (sessionId != null) {
                        MenuRow(
                            tr("训练备注", "Workout note", "Nota dell'allenamento"),
                            { showMenu = false; showNoteSheet = true },
                            subtitle = sessionNote?.takeIf { it.isNotBlank() },
                            icon = Icons.AutoMirrored.Outlined.Notes,
                            divider = true,
                        )
                    }
                }
                if (sessionId != null) {
                    Section {
                        MenuRow(deleteLabel, { showMenu = false; showDeleteDialog = true }, icon = Icons.Default.Delete, danger = true)
                    }
                }
                QuietButton(tr("取消", "Cancel", "Annulla"), { showMenu = false })
            }
        }
        if (showRestSheet) {
            RestTimeSheet(
                initialSeconds = if (timerState.isRunning) timerState.remainingSeconds else defaultRestSeconds,
                onConfirm = { secs ->
                    showRestSheet = false
                    readySince = null
                    if (secs <= 0) RestTimerService.stop(context) else RestTimerService.start(context, secs, sessionId)
                },
                onDismiss = { showRestSheet = false }
            )
        }
        if (showNoteSheet) {
            SessionNoteSheet(
                initial = sessionNote.orEmpty(),
                onSave = { text ->
                    showNoteSheet = false
                    sessionNote = text.ifBlank { null }
                    scope.launch {
                        sessionId?.let { sid -> sessionDao.getById(sid)?.let { sessionDao.update(it.copy(notes = text.ifBlank { null })) } }
                    }
                },
                onDismiss = { showNoteSheet = false }
            )
        }

        if (showAddPicker) {
            ExercisePickerDialog(
                title = stringResource(R.string.edit_workout_pick_title),
                excludeIds = workoutState.exercises.map { it.id }.toSet(),
                onPick = { exercise ->
                    showAddPicker = false
                    pickToAdd(exercise)
                },
                onDismiss = { showAddPicker = false }
            )
        }
        pendingAdd?.let { add ->
            AddExerciseTargetsDialog(
                exercise = add.exercise,
                initial = add.targets,
                initialRestSeconds = restByExercise[add.exercise.id],
                defaultRestSeconds = defaultRestSeconds,
                onConfirm = { targets, rest ->
                    pendingAdd = null
                    addExercise(add.exercise, targets, rest)
                },
                onDismiss = { pendingAdd = null }
            )
        }
        if (showReorder) {
            ReorderExercisesDialog(
                exercises = workoutState.exercises,
                progress = workoutState.exercises.associate { e ->
                    val sets = workoutState.getExerciseSetsCopy(e.id)
                    e.id to "${sets.count { it.status != SetStatus.PENDING }}/${sets.size}"
                },
                onMove = ::moveExercise,
                onDismiss = { showReorder = false }
            )
        }
        swappingExerciseId?.let { oldExerciseId ->
            ExercisePickerDialog(
                title = stringResource(R.string.active_swap_title),
                excludeIds = workoutState.exercises.map { it.id }.toSet(),
                onPick = { exercise ->
                    swappingExerciseId = null
                    swapExercise(oldExerciseId, exercise)
                },
                onDismiss = { swappingExerciseId = null },
                swapFrom = workoutState.exercises.firstOrNull { it.id == oldExerciseId },
            )
        }

        // Shown over the workout rather than navigated to, so the workout screen keeps its state.
        guideEntry?.let { entry ->
            library?.let { lib ->
                ExerciseGuideDialog(entry, lib, onDismiss = { guideEntry = null })
            }
        }

        warmupFor?.let { exercise ->
            val sid = sessionId
            WarmupDialog(
                exerciseName = exercise.displayName(),
                workKg = workWeight(exercise.id),
                kind = warmupKind(exercise, library?.get(exercise.libraryId)),
                stepKg = exercise.weightIncrementKg,
                rows = warmupRows.filter { it.exerciseId == exercise.id },
                onSave = { rows, auto ->
                    warmupFor = null
                    if (sid != null) scope.launch { warmupDao.replace(sid, exercise.id, rows.map { it.copy(auto = auto) }) }
                },
                onDismiss = { warmupFor = null }
            )
        }

        ruleFor?.let { exercise ->
            ProgressionRuleDialog(
                exerciseId = exercise.id,
                exerciseName = exercise.displayName(),
                current = ownRules.firstOrNull { it.exerciseId == exercise.id },
                defaultRule = defaultRule,
                // What the rule reads as the top of the range when none is set (Progression.kt).
                fallbackTop = planRepsByExercise[exercise.id] ?: historyByExercise[exercise.id]?.lastOrNull()?.high?.takeIf { it > 0 },
                onSave = { row ->
                    ruleFor = null
                    scope.launch { if (row == null) progressionDao.clear(exercise.id) else progressionDao.save(row) }
                },
                onDismiss = { ruleFor = null }
            )
        }

        videosFor?.let { exercise ->
            ExerciseVideosDialog(
                owner = ExerciseVideo.ownerOf(exercise),
                exerciseName = exercise.displayName(),
                onDismiss = { videosFor = null },
            )
        }

        // Modal overlay - outside Scaffold so it covers everything
        selectedSetInfo?.let { info ->
            fun finishSet(updatedSet: ExerciseSet) {
                workoutState.updateSet(info.exerciseId, info.setIndex, updatedSet)
                scope.launch { sessionDao.updateSet(updatedSet) }
                // A set just done that beat a record says so (it keeps its trophy on the card too).
                val base = baselineByExercise[info.exerciseId]
                if (recordMarks && base != null && info.set.status == SetStatus.PENDING) {
                    val kinds = entryRecords(workoutState.getExerciseSetsCopy(info.exerciseId), base).getOrNull(info.setIndex).orEmpty()
                    if (kinds.isNotEmpty()) scope.launch { snackbar.showSnackbar("🏆 " + recordsLine(kinds)) }
                }
                // Rest starts when a set is done, not when a done set is corrected afterwards
                // (that used to start the rest over).
                if (info.set.status == SetStatus.PENDING) {
                    afterSet(info.exerciseId)
                    offerFinishIfAllDone()
                }
                selectedSetInfo = null
            }

            if (info.exerciseType == ExerciseType.TIMED) {
                TimedSetModal(
                    info = info,
                    // Starting a hold replaces any rest still counting down, so the rest alarm
                    // can't go off mid-hold and sound like the hold ended.
                    onHoldRun = { seconds -> RestTimerService.startHold(context, seconds, info.exerciseName) },
                    onHoldHalt = { RestTimerService.stop(context) },
                    onComplete = { status, seconds ->
                        finishSet(info.set.copy(status = status, durationSec = seconds))
                    },
                    onDismiss = { selectedSetInfo = null }
                )
            } else {
                SetCompletionModal(
                    info = info,
                    onComplete = { status, reps, weightKg, rpe ->
                        finishSet(info.set.copy(status = status, repsCompleted = reps, weightKg = weightKg, rpe = rpe))
                    },
                    onDismiss = { selectedSetInfo = null }
                )
            }
        }
    }
}

/** Keeps the screen on while this is in the composition (i.e. while the workout is open). */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
