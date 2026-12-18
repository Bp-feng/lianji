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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.ItemCard
import com.gymlog.app.ui.common.LianjiCard
import com.gymlog.app.ui.common.ListRow
import com.gymlog.app.ui.common.NoteField
import com.gymlog.app.ui.common.PageContentPadding
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.Tag
import com.gymlog.app.ui.theme.LocalLianjiColors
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
            contentPadding = PageContentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Section(title = stringResource(R.string.edit_workout_name)) {
                    NoteField(
                        value = workoutName,
                        onValueChange = { workoutName = it },
                        placeholder = tr("比如：推日 A", "e.g. Push day A", "es. Push A"),
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            itemsIndexed(exerciseEntries) { index, entry ->
                val order = exerciseEntries.map { it.exerciseId }
                val inTurn = supersets(order, groupOf)
                val group = inTurn.indexOfFirst { entry.exerciseId in it }
                val place = if (group >= 0) {
                    stringResource(
                        R.string.superset_place,
                        ('A' + group).toString(),
                        inTurn[group].indexOf(entry.exerciseId) + 1,
                        inTurn[group].size
                    )
                } else null
                ExerciseEntryCard(
                    entry = entry,
                    superset = place,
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
                    val c = LocalLianjiColors.current
                    Text(
                        stringResource(if (joined) R.string.superset_split else R.string.superset_join),
                        color = c.accentInk,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                groupOf = if (joined) splitAfter(order, groupOf, entry.exerciseId) else joinNext(order, groupOf, entry.exerciseId)
                            }
                            .padding(vertical = 6.dp)
                    )
                }
            }

            item {
                val c = LocalLianjiColors.current
                ItemCard(onClick = { showExercisePicker = true }, chevron = false) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = c.accentInk)
                    Text(
                        stringResource(R.string.edit_workout_add_exercise).removePrefix("+ "),
                        color = c.accentInk,
                        fontSize = 17.sp,
                        modifier = Modifier.weight(1f)
                    )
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
    /** "超级组 A · 1/2" when it is done in turn with others. */
    superset: String?,
    defaultRestSeconds: Int,
    onUpdate: (WorkoutExerciseEntry) -> Unit,
    onRemove: () -> Unit,
    /** Null when it's already first. */
    onMoveUp: (() -> Unit)?,
    /** Null when it's already last. */
    onMoveDown: (() -> Unit)?
) {
    val c = LocalLianjiColors.current
    var menu by remember { mutableStateOf(false) }
    LianjiCard(padding = 0.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.exerciseName, color = c.label, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)
                if (superset != null) Tag(superset, accent = true, modifier = Modifier.padding(top = 4.dp))
            }
            Box {
                RoundIconButton(Icons.Default.MoreHoriz, tr("更多", "More", "Più"), { menu = true }, container = c.fill)
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_workout_move_up)) },
                        leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                        enabled = onMoveUp != null,
                        onClick = { menu = false; onMoveUp?.invoke() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_workout_move_down)) },
                        leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                        enabled = onMoveDown != null,
                        onClick = { menu = false; onMoveDown?.invoke() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_workout_remove), color = Color(0xFFFF3B30)) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF3B30)) },
                        onClick = { menu = false; onRemove() }
                    )
                }
            }
        }

        if (entry.exerciseType == ExerciseType.WEIGHT) {
            SetsRow(entry, onUpdate)
            PlanNumberRow(
                title = stringResource(R.string.field_reps),
                value = entry.targetReps,
                parse = { it.trim().toIntOrNull()?.takeIf { n -> n > 0 } },
                onValue = { onUpdate(entry.copy(targetReps = it)) },
                step = { v, d -> ((v ?: 8) + d).coerceAtLeast(1) },
                canMinus = (entry.targetReps ?: 0) > 1
            )
            PlanNumberRow(
                title = tr("重量（kg）", "Weight (kg)", "Peso (kg)"),
                value = entry.targetWeightKg,
                parse = { parseDecimal(it)?.takeIf { kg -> kg >= 0.0 } },
                onValue = { onUpdate(entry.copy(targetWeightKg = it)) },
                step = { v, d -> ((v ?: 0.0) + d * 2.5).coerceAtLeast(0.0) },
                canMinus = (entry.targetWeightKg ?: 0.0) > 0.0,
                decimal = true,
                format = { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }
            )
        } else if (entry.exerciseType == ExerciseType.TIMED) {
            SetsRow(entry, onUpdate)
            PlanNumberRow(
                title = stringResource(R.string.field_hold_seconds),
                value = entry.targetDurationSec,
                parse = { it.trim().toIntOrNull()?.takeIf { s -> s > 0 } },
                onValue = { onUpdate(entry.copy(targetDurationSec = it)) },
                step = { v, d -> ((v ?: DEFAULT_HOLD_SECONDS) + d * 5).coerceAtLeast(5) },
                canMinus = (entry.targetDurationSec ?: 0) > 5
            )
        } else if (entry.cardioFixedDimension != null) {
            // New-style cardio: only the sets
            SetsRow(entry, onUpdate)
        } else {
            // Legacy cardio
            PlanNumberRow(
                title = stringResource(R.string.field_meters),
                value = entry.targetDistanceM,
                parse = { it.trim().toIntOrNull() },
                onValue = { onUpdate(entry.copy(targetDistanceM = it)) },
                step = { v, d -> ((v ?: 0) + d * 100).coerceAtLeast(0) },
                canMinus = (entry.targetDistanceM ?: 0) > 0
            )
            PlanNumberRow(
                title = stringResource(R.string.field_seconds),
                value = entry.targetDurationSec,
                parse = { it.trim().toIntOrNull() },
                onValue = { onUpdate(entry.copy(targetDurationSec = it)) },
                step = { v, d -> ((v ?: 0) + d * 60).coerceAtLeast(0) },
                canMinus = (entry.targetDurationSec ?: 0) > 0
            )
        }

        // Rest after each set of this exercise; empty means the Settings default.
        PlanNumberRow(
            title = stringResource(R.string.field_rest_seconds),
            subtitle = if (entry.restSeconds == null) stringResource(R.string.field_rest_default, formatMMSS(defaultRestSeconds)) else null,
            value = entry.restSeconds,
            parse = { parseExerciseRest(it) },
            onValue = { onUpdate(entry.copy(restSeconds = it)) },
            step = { v, d -> parseExerciseRest(((v ?: defaultRestSeconds) + d * 15).toString()) },
            canMinus = (entry.restSeconds ?: defaultRestSeconds) > 15,
            placeholder = defaultRestSeconds.toString()
        )
        Spacer(Modifier.height(4.dp))
    }
}

/** The plan's sets count. Emptied, it stays empty to type in; left empty, it goes back to the last count. */
@Composable
private fun SetsRow(entry: WorkoutExerciseEntry, onUpdate: (WorkoutExerciseEntry) -> Unit) {
    PlanNumberRow(
        title = stringResource(R.string.field_sets),
        value = entry.targetSets,
        parse = { it.trim().toIntOrNull()?.takeIf { n -> n > 0 } },
        onValue = { n -> if (n != null) onUpdate(entry.copy(targetSets = n)) },
        step = { v, d -> ((v ?: 3) + d).coerceAtLeast(1) },
        canMinus = entry.targetSets > 1
    )
}

/**
 * A number in the plan: a row with − and + round it, and the number itself typed in. The text
 * stays as typed, so it can be emptied and a decimal point isn't dropped while the decimals are
 * still to come (the field used to show the stored number, so "22." became "22" and an emptied
 * sets count came straight back). [parse] reads the text, null when it's empty or not a number;
 * [onValue] gets null only for an emptied field, text that isn't a number leaves the value as it
 * was. [value] replaces the text only when the two no longer agree, as when a card moves or − / +
 * is tapped, or when the field is left with text that doesn't give it (an emptied sets count shows
 * its count again), so what's shown is what gets saved. Nothing is shown greyed in an emptied
 * field (the user found a grey 3 there confusing), except [placeholder] where empty means a default.
 */
@Composable
private fun <T : Any> PlanNumberRow(
    title: String,
    value: T?,
    parse: (String) -> T?,
    onValue: (T?) -> Unit,
    /** The value one step down (−1) or up (+1). */
    step: (T?, Int) -> T?,
    canMinus: Boolean,
    subtitle: String? = null,
    placeholder: String = "",
    decimal: Boolean = false,
    format: (T) -> String = { it.toString() }
) {
    val c = LocalLianjiColors.current
    val shown = value?.let(format) ?: ""
    var text by remember { mutableStateOf(shown) }
    LaunchedEffect(value) { if (parse(text) != value) text = shown }
    ListRow(
        title,
        subtitle = subtitle,
        divider = true,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(
                    Icons.Default.Remove, tr("减少", "Less", "Meno"), { onValue(step(value, -1)) },
                    enabled = canMinus, container = c.fill, modifier = Modifier.size(32.dp)
                )
                Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
                    if (text.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, color = c.label3, fontSize = 17.sp, textAlign = TextAlign.Center, maxLines = 1)
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            val v = parse(it)
                            if (v != null || it.isBlank()) onValue(v)
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center, fontFeatureSettings = "tnum"
                        ),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = title }
                            .onFocusChanged { if (!it.isFocused && parse(text) != value) text = shown }
                    )
                }
                RoundIconButton(
                    Icons.Default.Add, tr("增加", "More", "Più"), { onValue(step(value, 1)) },
                    container = c.fill, modifier = Modifier.size(32.dp)
                )
            }
        },
    )
}
