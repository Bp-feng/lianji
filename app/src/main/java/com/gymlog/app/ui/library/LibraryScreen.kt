package com.gymlog.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.term

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(onEntryClick: (String) -> Unit, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val library by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }
    val exerciseDao = remember { GymLogDatabase.getDatabase(context).exerciseDao() }
    val exercises by exerciseDao.getAll().collectAsState(initial = emptyList())
    val addedIds = remember(exercises) { exercises.mapNotNull { it.libraryId }.toSet() }

    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.library_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                }
            )
        }
    ) { padding ->
        val lib = library ?: return@Scaffold
        val results = remember(lib, query, category) { lib.search(query, category) }

        Column(Modifier.padding(padding).fillMaxSize()) {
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

            if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.library_no_match),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(results, key = { it.id }) { entry ->
                        LibraryRow(
                            entry = entry,
                            added = entry.id in addedIds,
                            onClick = { onEntryClick(entry.id) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * The search box and the row of category chips. Callers should send their list back to the top
 * when these change: a keyed list otherwise stays on whichever row was first, wherever it moved.
 */
@Composable
internal fun LibraryFilters(
    library: ExerciseLibrary,
    query: String,
    onQueryChange: (String) -> Unit,
    category: String?,
    onCategoryChange: (String?) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.library_search_hint)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.action_cancel))
                }
            }
        },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    )

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        item {
            FilterChip(
                selected = category == null,
                onClick = { onCategoryChange(null) },
                label = { Text(stringResource(R.string.library_all)) }
            )
        }
        items(library.categories, key = { it.key }) { c ->
            FilterChip(
                selected = category == c.key,
                onClick = { onCategoryChange(c.key) },
                label = { Text(term(c.name)) }
            )
        }
    }
}

@Composable
internal fun LibraryRow(entry: LibraryEntry, added: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(exerciseTerm(entry.name)) },
        supportingContent = {
            Text(
                (entry.primaryMuscles + entry.equipment).joinToString(" · ") { term(it) },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingContent = {
            LibraryThumbnail(
                entry,
                Modifier
                    .size(width = 80.dp, height = 60.dp)
                    .clip(MaterialTheme.shapes.small)
            )
        },
        trailingContent = if (added) {
            {
                Text(
                    stringResource(R.string.library_added_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else null,
        modifier = Modifier.clickable(onClick = onClick)
    )
}
