package com.gymlog.app.ui.exercises

import com.gymlog.app.ui.common.PageDialog
import androidx.compose.foundation.lazy.itemsIndexed
import com.gymlog.app.ui.common.GroupTitle
import com.gymlog.app.ui.common.groupedRow
import com.gymlog.app.ui.library.ThumbRow
import com.gymlog.app.ui.library.ThumbRowInset
import com.gymlog.app.ui.library.NoThumb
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
import com.gymlog.app.data.library.entryFor
import com.gymlog.app.data.library.exerciseType
import com.gymlog.app.data.library.sameMuscle
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import com.gymlog.app.ui.library.LibraryFilters
import com.gymlog.app.ui.library.rememberLibraryFilter
import com.gymlog.app.data.library.LibraryFilter
import com.gymlog.app.ui.library.LibraryRow
import com.gymlog.app.ui.library.LibraryThumbnail
import com.gymlog.app.ui.workouts.label
import kotlinx.coroutines.launch

/**
 * Pick an exercise for a workout or a plan: the user's own first, then the rest of the library.
 * Picking from the library also adds it to their exercises, so a plan or a workout never has to
 * be left to go and add one. [excludeIds] are already in use and aren't offered.
 * [swapFrom]: the exercise being swapped out; until a search or a category is picked, the list
 * opens on the exercises for the same main muscle, those on the same equipment first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerDialog(
    title: String,
    excludeIds: Set<Long>,
    onPick: (Exercise) -> Unit,
    onDismiss: () -> Unit,
    swapFrom: Exercise? = null,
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
    var filter by rememberLibraryFilter()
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

    PageDialog(onDismissRequest = onDismiss) {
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
            val myMatches = remember(mine, excludeIds, lib, query, category, filter) {
                mine.filter { it.id !in excludeIds && lib.matches(it.name, it.libraryId, query, category, filter) }
            }
            val libraryMatches = remember(addedIds, lib, query, category, filter) {
                lib.search(query, category, filter).filter { it.id !in addedIds }
            }
            // Same muscle: the user's own exercises first (by their library link), then the library's.
            val swapEntry = remember(lib, swapFrom) { swapFrom?.let { lib.entryFor(it.name, it.libraryId) } }
            val same = remember(lib, swapEntry, mine, excludeIds) {
                val e = swapEntry ?: return@remember emptyList<Pair<Exercise?, LibraryEntry>>()
                val mineById = mine.filter { it.id !in excludeIds && it.libraryId != null }.associateBy { it.libraryId }
                lib.sameMuscle(e).mapNotNull { entry ->
                    val own = mineById[entry.id]
                    if (own == null && entry.id in addedIds) null else own to entry
                }.sortedBy { if (it.first != null) 0 else 1 }.take(12)
            }
            val showSame = same.isNotEmpty() && query.isBlank() && category == null && filter == LibraryFilter()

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
                    },
                    filter, { filter = it; listState.requestScrollToItem(0) },
                    myMatches.size + libraryMatches.size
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

                LazyColumn(state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                    if (showSame) {
                        val muscle = swapEntry?.primaryMuscles?.firstOrNull()?.let(::term).orEmpty()
                        item(key = "header-same") { GroupTitle(tr("同样练$muscle", "Also works the ${muscle.lowercase()}", "Per lo stesso muscolo: ${muscle.lowercase()}")) }
                        itemsIndexed(same, key = { _, it -> "same-${it.second.id}" }) { i, (own, entry) ->
                            val m = Modifier.groupedRow(i, same.size, inset = ThumbRowInset)
                            if (own != null) MyExerciseRow(own, entry, m) { onPick(own) }
                            else LibraryRow(entry, added = false, onClick = { pickFromLibrary(entry) }, modifier = m)
                        }
                    }
                    if (myMatches.isNotEmpty()) {
                        item(key = "header-mine") { GroupTitle(stringResource(R.string.picker_section_mine)) }
                        itemsIndexed(myMatches, key = { _, it -> "mine-${it.id}" }) { i, exercise ->
                            MyExerciseRow(exercise, lib[exercise.libraryId], Modifier.groupedRow(i, myMatches.size, inset = ThumbRowInset)) { onPick(exercise) }
                        }
                    }
                    if (libraryMatches.isNotEmpty()) {
                        item(key = "header-library") { GroupTitle(stringResource(R.string.library_title)) }
                        itemsIndexed(libraryMatches, key = { _, it -> "library-${it.id}" }) { i, entry ->
                            LibraryRow(entry, added = false, onClick = { pickFromLibrary(entry) }, part = filter.part, modifier = Modifier.groupedRow(i, libraryMatches.size, inset = ThumbRowInset))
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
private fun MyExerciseRow(exercise: Exercise, guide: LibraryEntry?, modifier: Modifier, onClick: () -> Unit) {
    ThumbRow(
        title = exercise.displayName(),
        subtitle = exercise.type.label(),
        thumb = { if (guide != null) LibraryThumbnail(guide, it) else NoThumb(it) },
        modifier = modifier,
        onClick = onClick
    )
}
