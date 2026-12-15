package com.gymlog.app.ui.workouts

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.PlanSupersets
import com.gymlog.app.data.Workout
import com.gymlog.app.data.WorkoutExercise
import com.gymlog.app.data.displayName
import com.gymlog.app.data.isJoinedToNext
import com.gymlog.app.data.joinNext
import com.gymlog.app.data.parseExerciseRest
import com.gymlog.app.data.splitAfter
import com.gymlog.app.data.supersets
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.exercises.ExercisePickerDialog
import com.gymlog.app.ui.workout.parseDecimal
import kotlinx.coroutines.launch

data class WorkoutExerciseEntry(
    val exerciseId: Long,
    val exerciseName: String,
    val exerciseType: ExerciseType,
    val cardioFixedDimension: CardioFixedDimension? = null,
    val targetSets: Int = 3,
    val targetReps: Int? = 8,
    val targetWeightKg: Double? = null,
    val targetDistanceM: Int? = null,
    val targetDurationSec: Int? = null,
    /** Rest after each set; null uses the default from Settings. */
    val restSeconds: Int? = null,
    /** Cardio targets from an imported 练迹 plan; kept as they are when the plan is edited here. */
    val targetSpeedKmh: Double? = null,
    val targetInclinePct: Double? = null
)

@Composable
fun ExerciseType.label(): String = stringResource(
    when (this) {
        ExerciseType.WEIGHT -> R.string.exercise_type_weight
        ExerciseType.CARDIO -> R.string.exercise_type_cardio
        ExerciseType.TIMED -> R.string.exercise_type_timed
    }
)

/** Seconds per set a timed exercise starts with in a new workout plan. */
const val DEFAULT_HOLD_SECONDS = 30

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditWorkoutScreen(workoutId: Long?, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val workoutDao = db.workoutDao()
    val exerciseDao = db.exerciseDao()
    val scope = rememberCoroutineScope()
    val defaultRestSeconds = remember { AppSettings(context).defaultRestSeconds }

    var workoutName by remember { mutableStateOf("") }
    val exerciseEntries = remember { mutableStateListOf<WorkoutExerciseEntry>() }
    // Exercises done in turn share a number (Supersets.kt).
    var groupOf by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    var showExercisePicker by remember { mutableStateOf(false) }
    var isLoaded by remember { mutableStateOf(workoutId == null || workoutId == 0L) }

    // Load existing workout if editing
    LaunchedEffect(workoutId) {
        if (workoutId != null && workoutId != 0L) {
            val workout = workoutDao.getById(workoutId)
            if (workout != null) {
                workoutName = workout.name
                groupOf = PlanSupersets(context).groups(workoutId)
                val workoutExercises = workoutDao.getExercisesForWorkout(workoutId)
                exerciseEntries.clear()
                for (we in workoutExercises) {
                    val exercise = exerciseDao.getById(we.exerciseId)
                    if (exercise != null) {
                        exerciseEntries.add(
                            WorkoutExerciseEntry(
                                exerciseId = exercise.id,
                                exerciseName = exercise.displayName(),
                                exerciseType = exercise.type,
                                cardioFixedDimension = exercise.cardioFixedDimension,
                                targetSets = we.targetSets,
                                targetReps = we.targetReps,
                                targetWeightKg = we.targetWeightKg,
                                targetDistanceM = we.targetDistanceM,
                                targetDurationSec = we.targetDurationSec,
                                restSeconds = we.restSeconds,
                                targetSpeedKmh = we.targetSpeedKmh,
                                targetInclinePct = we.targetInclinePct
                            )
                        )
                    }
                }
            }
            isLoaded = true
        }
    }

    val isEditing = workoutId != null && workoutId != 0L

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = {
                    Text(stringResource(if (isEditing) R.string.edit_workout_title_edit else R.string.edit_workout_title_new))
                },
                navigationIcon = {
                    BarBack(onNavigateBack)
                },
                actions = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                val id = if (isEditing) {
                                    workoutDao.update(
                                        Workout(
                                            id = workoutId!!,
                                            name = workoutName.trim()
                                        )
                                    )
                                    workoutId
                                } else {
                                    workoutDao.insert(
                                        Workout(name = workoutName.trim())
                                    )
                                }
                                workoutDao.deleteAllExercisesForWorkout(id)
                                exerciseEntries.forEachIndexed { index, entry ->
                                    workoutDao.insertWorkoutExercise(
                                        WorkoutExercise(
                                            workoutId = id,
                                            exerciseId = entry.exerciseId,
                                            targetSets = entry.targetSets,
                                            targetReps = entry.targetReps,
                                            targetWeightKg = entry.targetWeightKg,
                                            targetDistanceM = entry.targetDistanceM,
                                            targetDurationSec = entry.targetDurationSec,
                                            sortOrder = index,
                                            restSeconds = entry.restSeconds,
                                            targetSpeedKmh = entry.targetSpeedKmh,
                                            targetInclinePct = entry.targetInclinePct
                                        )
                                    )
                                }
                                val ids = exerciseEntries.map { it.exerciseId }
                                PlanSupersets(context).setGroups(id, groupOf.filterKeys { it in ids })
                                onNavigateBack()
                            }
                        },
                        enabled = workoutName.isNotBlank()
                    ) { Text(stringResource(R.string.action_save)) }
                }
            )
        }
    ) { padding ->
        if (!isLoaded) return@Scaffold

        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                OutlinedTextField(
                    value = workoutName,
                    onValueChange = { workoutName = it },
                    label = { Text(stringResource(R.string.edit_workout_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            itemsIndexed(exerciseEntries) { index, entry ->
                val order = exerciseEntries.map { it.exerciseId }
                val inTurn = supersets(order, groupOf)
                val group = inTurn.indexOfFirst { entry.exerciseId in it }
                if (group >= 0) {
                    Text(
                        stringResource(
                            R.string.superset_place,
                            ('A' + group).toString(),
                            inTurn[group].indexOf(entry.exerciseId) + 1,
                            inTurn[group].size
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
                    )
                }
                ExerciseEntryCard(
                    entry = entry,
                    defaultRestSeconds = defaultRestSeconds,
                    onUpdate = { updated -> exerciseEntries[index] = updated },
                    onRemove = { exerciseEntries.removeAt(index) },
                    onMoveUp = if (index > 0) {
                        { exerciseEntries.add(index - 1, exerciseEntries.removeAt(index)) }
                    } else null,
                    onMoveDown = if (index < exerciseEntries.lastIndex) {
                        { exerciseEntries.add(index + 1, exerciseEntries.removeAt(index)) }
                    } else null
                )
                if (index < exerciseEntries.lastIndex) {
                    val joined = isJoinedToNext(order, groupOf, entry.exerciseId)
                    TextButton(
                        onClick = {
                            groupOf = if (joined) splitAfter(order, groupOf, entry.exerciseId) else joinNext(order, groupOf, entry.exerciseId)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(if (joined) R.string.superset_split else R.string.superset_join))
                    }
                }
            }

            item {
                TextButton(onClick = { showExercisePicker = true }) {
                    Text(stringResource(R.string.edit_workout_add_exercise))
                }
            }
        }
    }

    if (showExercisePicker) {
        ExercisePickerDialog(
            title = stringResource(R.string.edit_workout_pick_title),
            excludeIds = exerciseEntries.map { it.exerciseId }.toSet(),
            onPick = { exercise ->
                exerciseEntries.add(defaultEntryFor(exercise))
                showExercisePicker = false
            },
            onDismiss = { showExercisePicker = false }
        )
    }
}

/** What a newly picked exercise starts with in a plan. */
private fun defaultEntryFor(exercise: Exercise): WorkoutExerciseEntry {
    val entry = WorkoutExerciseEntry(
        exerciseId = exercise.id,
        exerciseName = exercise.displayName(),
        exerciseType = exercise.type
    )
    return when {
        exercise.type == ExerciseType.WEIGHT -> entry.copy(targetSets = 3, targetReps = 8, targetWeightKg = 20.0)
        exercise.type == ExerciseType.TIMED ->
            entry.copy(targetSets = 3, targetReps = null, targetDurationSec = DEFAULT_HOLD_SECONDS)
        // New-style cardio: sets only, fixed dimension on exercise
        exercise.cardioFixedDimension != null ->
            entry.copy(cardioFixedDimension = exercise.cardioFixedDimension, targetSets = 1, targetReps = null)
        // Legacy cardio
        else -> entry.copy(targetSets = 1, targetReps = null, targetDistanceM = 2000, targetDurationSec = 600)
    }
}

@Composable
private fun ExerciseEntryCard(
    entry: WorkoutExerciseEntry,
    defaultRestSeconds: Int,
    onUpdate: (WorkoutExerciseEntry) -> Unit,
    onRemove: () -> Unit,
    /** Null when it's already first. */
    onMoveUp: (() -> Unit)?,
    /** Null when it's already last. */
    onMoveDown: (() -> Unit)?
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    entry.exerciseName,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onMoveUp?.invoke() }, enabled = onMoveUp != null) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.edit_workout_move_up))
                }
                IconButton(onClick = { onMoveDown?.invoke() }, enabled = onMoveDown != null) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.edit_workout_move_down))
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.edit_workout_remove))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (entry.exerciseType == ExerciseType.WEIGHT) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetsField(entry, onUpdate, Modifier.weight(1f))
                    OutlinedTextField(
                        value = entry.targetReps?.toString() ?: "",
                        onValueChange = { onUpdate(entry.copy(targetReps = it.toIntOrNull())) },
                        label = { Text(stringResource(R.string.field_reps)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    PlanNumberField(
                        value = entry.targetWeightKg,
                        parse = { parseDecimal(it)?.takeIf { kg -> kg >= 0.0 } },
                        onValue = { onUpdate(entry.copy(targetWeightKg = it)) },
                        label = stringResource(R.string.field_kg),
                        modifier = Modifier.weight(1f),
                        decimal = true,
                        format = { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }
                    )
                }
            } else if (entry.exerciseType == ExerciseType.TIMED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetsField(entry, onUpdate, Modifier.weight(1f))
                    OutlinedTextField(
                        value = entry.targetDurationSec?.toString() ?: "",
                        onValueChange = {
                            onUpdate(entry.copy(targetDurationSec = it.toIntOrNull()?.takeIf { s -> s > 0 }))
                        },
                        label = { Text(stringResource(R.string.field_hold_seconds)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            } else if (entry.cardioFixedDimension != null) {
                // New-style cardio: only sets field
                SetsField(entry, onUpdate, Modifier.fillMaxWidth())
            } else {
                // Legacy cardio
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = entry.targetDistanceM?.toString() ?: "",
                        onValueChange = {
                            onUpdate(entry.copy(targetDistanceM = it.toIntOrNull()))
                        },
                        label = { Text(stringResource(R.string.field_meters)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = entry.targetDurationSec?.toString() ?: "",
                        onValueChange = {
                            onUpdate(entry.copy(targetDurationSec = it.toIntOrNull()))
                        },
                        label = { Text(stringResource(R.string.field_seconds)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            }

            // Rest after each set of this exercise; empty means the Settings default.
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = entry.restSeconds?.toString() ?: "",
                onValueChange = { onUpdate(entry.copy(restSeconds = parseExerciseRest(it))) },
                label = { Text(stringResource(R.string.field_rest_seconds)) },
                placeholder = { Text(stringResource(R.string.field_rest_default, formatMMSS(defaultRestSeconds))) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}

/** The plan's sets count. Emptied, it stays empty to type in; left empty, it goes back to the last count. */
@Composable
private fun SetsField(entry: WorkoutExerciseEntry, onUpdate: (WorkoutExerciseEntry) -> Unit, modifier: Modifier) {
    PlanNumberField(
        value = entry.targetSets,
        parse = { it.trim().toIntOrNull()?.takeIf { n -> n > 0 } },
        onValue = { n -> if (n != null) onUpdate(entry.copy(targetSets = n)) },
        label = stringResource(R.string.field_sets),
        modifier = modifier
    )
}

/**
 * A number in the plan, edited as text. The text stays as typed, so it can be emptied and a
 * decimal point isn't dropped while the decimals are still to come (the field used to show the
 * stored number, so "22." became "22" and an emptied sets count came straight back). [parse] reads
 * the text, null when it's empty or not a number; [onValue] gets null only for an emptied field,
 * text that isn't a number leaves the value as it was. [value] replaces the text only when the two
 * no longer agree, as when a card moves, or when the field is left with text that doesn't give it
 * (an emptied sets count shows its count again), so what's shown is what gets saved. Nothing is
 * shown greyed in an emptied field: the user found a grey 3 there confusing.
 */
@Composable
private fun <T : Any> PlanNumberField(
    value: T?,
    parse: (String) -> T?,
    onValue: (T?) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    format: (T) -> String = { it.toString() }
) {
    val shown = value?.let(format) ?: ""
    var text by remember { mutableStateOf(shown) }
    LaunchedEffect(value) { if (parse(text) != value) text = shown }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            val v = parse(it)
            if (v != null || it.isBlank()) onValue(v)
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier.onFocusChanged { if (!it.isFocused && parse(text) != value) text = shown },
        singleLine = true
    )
}
