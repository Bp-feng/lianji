package com.gymlog.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.FitnessCenter
import com.gymlog.app.ui.common.Chevron
import com.gymlog.app.ui.common.RowText
import com.gymlog.app.ui.common.Tag
import com.gymlog.app.ui.common.groupedRow
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.common.Chip
import com.gymlog.app.ui.common.SearchField
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.gymlog.app.data.library.LibraryFilter
import com.gymlog.app.data.library.MuscleRole
import com.gymlog.app.data.tr
import com.gymlog.app.data.term

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(onEntryClick: (String) -> Unit, onNavigateBack: () -> Unit, initialPart: String? = null) {
    val context = LocalContext.current
    val library by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }
    val exerciseDao = remember { GymLogDatabase.getDatabase(context).exerciseDao() }
    val exercises by exerciseDao.getAll().collectAsState(initial = emptyList())
    val addedIds = remember(exercises) { exercises.mapNotNull { it.libraryId }.toSet() }

    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberLibraryFilter(initialPart)
    val listState = rememberLazyListState()

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(stringResource(R.string.library_title)) },
                navigationIcon = {
                    BarBack(onNavigateBack)
                }
            )
        }
    ) { padding ->
        val lib = library ?: return@Scaffold
        val results = remember(lib, query, category, filter) { lib.search(query, category, filter) }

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
                },
                filter, { filter = it; listState.requestScrollToItem(0) }, results.size
            )

            if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.library_no_match),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)) {
                    itemsIndexed(results, key = { _, it -> it.id }) { i, entry ->
                        LibraryRow(
                            entry = entry, part = filter.part,
                            added = entry.id in addedIds,
                            onClick = { onEntryClick(entry.id) },
                            modifier = Modifier.groupedRow(i, results.size, inset = ThumbRowInset)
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
    onCategoryChange: (String?) -> Unit,
    filter: LibraryFilter,
    onFilterChange: (LibraryFilter) -> Unit,
    count: Int,
) {
    SearchField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = stringResource(R.string.library_search_hint),
        modifier = Modifier.padding(horizontal = 16.dp),
    )

    MuscleFilters(library, filter, onFilterChange, count)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    ) {
        item { Chip(stringResource(R.string.library_all), selected = category == null, onClick = { onCategoryChange(null) }) }
        items(library.categories, key = { it.key }) { c ->
            Chip(term(c.name), selected = category == c.key, onClick = { onCategoryChange(c.key) })
        }
    }
}

@Composable
internal fun LibraryRow(entry: LibraryEntry, added: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, part: String? = null) {
    val involvement = when (entry.roles[part]) {
        MuscleRole.PRIMARY -> tr("主要", "Primary", "Principale")
        MuscleRole.SECONDARY -> tr("辅助", "Assisting", "Secondario")
        null -> null
    }
    ThumbRow(
        title = exerciseTerm(entry.name),
        subtitle = (listOfNotNull(involvement) + (entry.primaryMuscles + entry.equipment).map(::term)).joinToString(" · "),
        thumb = { LibraryThumbnail(entry, it) },
        modifier = modifier,
        onClick = onClick,
        trailing = if (added) {
            { Tag(stringResource(R.string.library_added_badge), accent = true) }
        } else null
    )
}

/** Where a [ThumbRow]'s hairline starts: past the picture. */
internal val ThumbRowInset = 88.dp

/** A row of a grouped list with a picture at the start (an exercise, a library entry). */
@Composable
internal fun ThumbRow(
    title: String,
    subtitle: String?,
    thumb: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = onClick != null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
    ) {
        thumb(Modifier.size(width = 64.dp, height = 48.dp).clip(RoundedCornerShape(8.dp)))
        RowText(title, subtitle)
        trailing?.invoke()
        if (chevron) Chevron()
    }
}

/** In place of a picture: a grey box with a dumbbell, the same size, so names line up. */
@Composable
internal fun NoThumb(modifier: Modifier) {
    val c = LocalLianjiColors.current
    Box(modifier.background(c.fill), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = c.label3)
    }
}
