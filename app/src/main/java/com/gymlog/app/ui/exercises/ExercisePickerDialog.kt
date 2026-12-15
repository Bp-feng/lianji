package com.gymlog.app.ui.exercises

import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymlog.app.R
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.displayName
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.library.exerciseType
import com.gymlog.app.ui.library.LibraryFilters
import com.gymlog.app.ui.library.LibraryRow
import com.gymlog.app.ui.library.LibraryThumbnail
import com.gymlog.app.ui.workouts.label
import kotlinx.coroutines.launch

/**
 * Pick an exercise for a workout or a plan: the user's own first, then the rest of the library.
 * Picking from the library also adds it to their exercises, so a plan or a workout never has to
 * be left to go and add one. [excludeIds] are already in use and aren't offered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerDialog(
    title: String,
    excludeIds: Set<Long>,
    onPick: (Exercise) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val exerciseDao = remember { GymLogDatabase.getDatabase(context).exerciseDao() }
    // Null until loaded: showing the list early would leave it anchored on the library section,
    // with "my exercises" arriving above the top of the screen.
    val loadedExercises by remember { exerciseDao.getAll() }.collectAsState(initial = null)
    val library by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    // Cardio needs its distance or time set before it can be added.
    var cardioEntry by remember { mutableStateOf<LibraryEntry?>(null) }

    fun pickFromLibrary(entry: LibraryEntry) {
        if (entry.exerciseType() == ExerciseType.CARDIO) {
            cardioEntry = entry
            return
        }
        scope.launch {
            val exercise = Exercise(name = entry.name, type = entry.exerciseType(), libraryId = entry.id)
            onPick(exercise.copy(id = exerciseDao.insert(exercise)))
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                LianjiTopBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                )
            }
        ) { padding ->
            val lib = library ?: return@Scaffold
            val mine = loadedExercises ?: return@Scaffold
            val addedIds = remember(mine) { mine.mapNotNull { it.libraryId }.toSet() }
            val myMatches = remember(mine, excludeIds, lib, query, category) {
                mine.filter { it.id !in excludeIds && lib.matches(it.name, it.libraryId, query, category) }
            }
            val libraryMatches = remember(addedIds, lib, query, category) {
                lib.search(query, category).filter { it.id !in addedIds }
            }

            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .imePadding()
            ) {
                LibraryFilters(
                    lib,
                    query,
                    {
                        query = it
                        listState.requestScrollToItem(0)
                    },
                    category,
                    {
                        category = it
                        listState.requestScrollToItem(0)
                    }
                )

                if (myMatches.isEmpty() && libraryMatches.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.library_no_match),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    return@Column
                }

                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (myMatches.isNotEmpty()) {
                        item(key = "header-mine") { SectionHeader(stringResource(R.string.picker_section_mine)) }
                        items(myMatches, key = { "mine-${it.id}" }) { exercise ->
                            MyExerciseRow(exercise, lib[exercise.libraryId]) { onPick(exercise) }
                        }
                    }
                    if (libraryMatches.isNotEmpty()) {
                        item(key = "header-library") { SectionHeader(stringResource(R.string.library_title)) }
                        items(libraryMatches, key = { "library-${it.id}" }) { entry ->
                            LibraryRow(entry, added = false) { pickFromLibrary(entry) }
                        }
                    }
                }
            }
        }
    }

    cardioEntry?.let { entry ->
        ExerciseDialog(
            initialName = entry.name,
            initialType = ExerciseType.CARDIO,
            libraryId = entry.id,
            onDismiss = { cardioEntry = null },
            onConfirm = { exercise ->
                cardioEntry = null
                scope.launch { onPick(exercise.copy(id = exerciseDao.insert(exercise))) }
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun MyExerciseRow(exercise: Exercise, guide: LibraryEntry?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(exercise.displayName()) },
        supportingContent = {
            Text(exercise.type.label(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        leadingContent = {
            val thumbModifier = Modifier
                .size(width = 80.dp, height = 60.dp)
                .clip(MaterialTheme.shapes.small)
            if (guide != null) {
                LibraryThumbnail(guide, thumbModifier)
            } else {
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
        modifier = Modifier.clickable(onClick = onClick)
    )
}
