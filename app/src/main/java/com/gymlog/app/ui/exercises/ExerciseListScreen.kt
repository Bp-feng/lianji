package com.gymlog.app.ui.exercises

import com.gymlog.app.ui.common.groupedRow
import com.gymlog.app.ui.common.PagePadding
import com.gymlog.app.ui.common.GroupTitle
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.ExerciseUse
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.data.displayName
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.ui.common.DeleteDialog
import com.gymlog.app.ui.library.LibraryThumbnail
import com.gymlog.app.ui.workouts.label
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseListScreen(onExerciseClick: (Long) -> Unit, onLibraryClick: () -> Unit, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val exerciseDao = db.exerciseDao()
    val exercises by exerciseDao.getAll().collectAsState(initial = emptyList())
    val library by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }
    val scope = rememberCoroutineScope()

    var showAddDialog by remember { mutableStateOf(false) }
    var editingExercise by remember { mutableStateOf<Exercise?>(null) }
    var deleting by remember { mutableStateOf<Pair<Exercise, ExerciseUse>?>(null) }

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(stringResource(R.string.exercises_title)) },
                navigationIcon = {
                    BarBack(onNavigateBack)
                },
                actions = {
                    IconButton(onClick = onLibraryClick) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = stringResource(R.string.library_title))
                    }
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.exercises_add))
                    }
                }
            )
        },
    ) { padding ->
        if (exercises.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Text(stringResource(R.string.exercises_empty), textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onLibraryClick) {
                        Text(stringResource(R.string.exercises_open_library))
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 32.dp)
            ) {
                for (type in listOf(ExerciseType.WEIGHT, ExerciseType.TIMED, ExerciseType.CARDIO)) {
                    val ofType = exercises.filter { it.type == type }
                    if (ofType.isEmpty()) continue
                    item(key = "header-$type") { GroupTitle(type.label()) }
                    itemsIndexed(ofType, key = { _, it -> it.id }) { i, exercise ->
                        ExerciseRow(
                            modifier = Modifier.groupedRow(i, ofType.size, inset = 92.dp),
                            exercise = exercise,
                            guide = library?.get(exercise.libraryId),
                            onClick = { onExerciseClick(exercise.id) },
                            onEdit = { editingExercise = exercise },
                            onDelete = { scope.launch { deleting = exercise to exerciseDao.useOf(exercise.id) } }
                        )
                    }
                }
            }
        }
    }

    deleting?.let { (exercise, use) ->
        DeleteDialog(
            title = stringResource(R.string.exercise_delete_title, exercise.displayName()),
            text = listOfNotNull(
                if (use.sets > 0) stringResource(R.string.exercise_delete_sets, use.sets) else null,
                if (use.plans > 0) stringResource(R.string.exercise_delete_plans, use.plans) else null
            ).joinToString("\n").ifEmpty { stringResource(R.string.exercise_delete_unused) },
            onDelete = {
                scope.launch {
                    exerciseDao.delete(exercise)
                    // Its own videos go with it; library videos stay for the library entry.
                    if (exercise.libraryId == null) {
                        GymLogDatabase.getDatabase(context).videoDao().deleteOwner(ExerciseVideo.ownerOf(exercise))
                    }
                }
            },
            onDismiss = { deleting = null }
        )
    }

    if (showAddDialog || editingExercise != null) {
        ExerciseDialog(
            existing = editingExercise,
            onDismiss = {
                showAddDialog = false
                editingExercise = null
            },
            onConfirm = { exercise ->
                scope.launch {
                    if (exercise.id != 0L) exerciseDao.update(exercise)
                    else exerciseDao.insert(exercise)
                }
                showAddDialog = false
                editingExercise = null
            }
        )
    }
}

@Composable
private fun ExerciseRow(
    modifier: Modifier,
    exercise: Exercise,
    guide: LibraryEntry?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        // The long English words break with a hyphen.
        headlineContent = { Text(exercise.displayName(), style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)) },
        leadingContent = {
            val thumbModifier = Modifier
                .size(width = 64.dp, height = 48.dp)
                .clip(MaterialTheme.shapes.small)
            if (guide != null) {
                LibraryThumbnail(guide, thumbModifier)
            } else {
                // Same footprint as a thumbnail so names line up.
                Box(
                    thumbModifier.background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FitnessCenter,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        modifier = modifier.clickable(onClick = onClick),
        trailingContent = {
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }
        }
    )
}

/**
 * Add or edit an exercise. When adding from the library, [initialName], [initialType] and
 * [libraryId] prefill it; editing keeps the exercise's existing library link.
 */
@Composable
internal fun ExerciseDialog(
    existing: Exercise? = null,
    initialName: String = "",
    initialType: ExerciseType = ExerciseType.WEIGHT,
    libraryId: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Exercise) -> Unit
) {
    val isEdit = existing != null
    val linkedLibraryId = existing?.libraryId ?: libraryId

    // Pre-fill the cardio fixed-value text in its display units (km vs m, min vs s).
    val initialFixedValueText = remember(existing) {
        val ex = existing ?: return@remember ""
        val v = ex.fixedValue ?: return@remember ""
        when (ex.cardioFixedDimension) {
            CardioFixedDimension.DISTANCE -> if (ex.distanceDisplayKm) (v / 1000).toString() else v.toString()
            CardioFixedDimension.TIME -> (v / 60).toString()
            null -> ""
        }
    }

    val storedName = existing?.name ?: initialName
    var typedName by remember { mutableStateOf(exerciseTerm(storedName)) }
    // Left as it was, the name is kept in Chinese whatever language it was shown in (exerciseTerm).
    val name = if (typedName.trim() == exerciseTerm(storedName)) storedName else typedName
    var selectedType by remember { mutableStateOf(existing?.type ?: initialType) }
    var fixedDimension by remember {
        // Cardio machines from the library are usually done for a set time.
        mutableStateOf(
            existing?.cardioFixedDimension
                ?: if (libraryId != null) CardioFixedDimension.TIME else CardioFixedDimension.DISTANCE
        )
    }
    var fixedValueText by remember { mutableStateOf(initialFixedValueText) }
    var distanceDisplayKm by remember { mutableStateOf(existing?.distanceDisplayKm ?: true) }
    var levelText by remember { mutableStateOf(existing?.level?.toString() ?: "") }
    var incrementText by remember { mutableStateOf(existing?.weightIncrementKg?.toString() ?: "2.5") }

    fun parsedIncrement(): Double? = incrementText.toDoubleOrNull()?.takeIf { it > 0 }

    fun buildExercise(): Exercise {
        val id = existing?.id ?: 0L
        if (selectedType == ExerciseType.TIMED) {
            return Exercise(id = id, name = name.trim(), type = ExerciseType.TIMED, libraryId = linkedLibraryId)
        }
        if (selectedType == ExerciseType.WEIGHT) {
            return Exercise(
                id = id,
                name = name.trim(),
                type = ExerciseType.WEIGHT,
                weightIncrementKg = parsedIncrement() ?: 2.5,
                libraryId = linkedLibraryId
            )
        }
        val rawValue = fixedValueText.toIntOrNull()
        val fixedValue = when {
            rawValue == null -> null
            fixedDimension == CardioFixedDimension.DISTANCE && distanceDisplayKm -> rawValue * 1000
            fixedDimension == CardioFixedDimension.TIME -> rawValue * 60
            else -> rawValue
        }
        return Exercise(
            id = id,
            name = name.trim(),
            type = ExerciseType.CARDIO,
            cardioFixedDimension = fixedDimension,
            fixedValue = fixedValue,
            level = levelText.toIntOrNull(),
            distanceDisplayKm = distanceDisplayKm,
            libraryId = linkedLibraryId
        )
    }

    val previewExercise = buildExercise()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isEdit) R.string.exercise_dialog_edit else R.string.exercise_dialog_add)) },
        text = {
            Column {
                OutlinedTextField(
                    value = typedName,
                    onValueChange = { typedName = it },
                    label = { Text(stringResource(R.string.exercise_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                // The type can't change later: existing sets are recorded in that type's fields.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (type in listOf(ExerciseType.WEIGHT, ExerciseType.TIMED, ExerciseType.CARDIO)) {
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label()) },
                            enabled = !isEdit
                        )
                    }
                }
                if (selectedType == ExerciseType.TIMED) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.exercise_timed_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (selectedType == ExerciseType.WEIGHT) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = incrementText,
                        onValueChange = { incrementText = it },
                        label = { Text(stringResource(R.string.exercise_increment)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = parsedIncrement() == null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (selectedType == ExerciseType.CARDIO) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.exercise_fixed_dimension),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = fixedDimension == CardioFixedDimension.DISTANCE,
                            onClick = { fixedDimension = CardioFixedDimension.DISTANCE },
                            label = { Text(stringResource(R.string.exercise_distance)) }
                        )
                        FilterChip(
                            selected = fixedDimension == CardioFixedDimension.TIME,
                            onClick = { fixedDimension = CardioFixedDimension.TIME },
                            label = { Text(stringResource(R.string.exercise_time)) }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (fixedDimension == CardioFixedDimension.DISTANCE) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = fixedValueText,
                                onValueChange = { fixedValueText = it },
                                label = {
                                    Text(stringResource(if (distanceDisplayKm) R.string.exercise_distance_km else R.string.exercise_distance_m))
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = distanceDisplayKm,
                                onClick = { distanceDisplayKm = true },
                                label = { Text(stringResource(R.string.unit_km)) }
                            )
                            FilterChip(
                                selected = !distanceDisplayKm,
                                onClick = { distanceDisplayKm = false },
                                label = { Text(stringResource(R.string.unit_m)) }
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = fixedValueText,
                            onValueChange = { fixedValueText = it },
                            label = { Text(stringResource(R.string.exercise_duration_minutes)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = levelText,
                        onValueChange = { levelText = it },
                        label = { Text(stringResource(R.string.exercise_level)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (name.isNotBlank() && fixedValueText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            previewExercise.displayName(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            val isValid = name.isNotBlank() && when (selectedType) {
                ExerciseType.WEIGHT -> parsedIncrement() != null
                ExerciseType.CARDIO -> fixedValueText.toIntOrNull() != null
                ExerciseType.TIMED -> true
            }
            TextButton(
                onClick = { onConfirm(buildExercise()) },
                enabled = isValid
            ) { Text(stringResource(if (isEdit) R.string.action_save else R.string.action_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
