package com.gymlog.app.ui.workout

import com.gymlog.app.ui.workouts.planLine
import com.gymlog.app.ui.common.Tints
import com.gymlog.app.ui.common.RowText
import com.gymlog.app.ui.common.PagePadding
import com.gymlog.app.ui.common.ItemCard
import com.gymlog.app.ui.common.IconSquare
import com.gymlog.app.ui.common.EmptyNote
import com.gymlog.app.ui.common.CardLabel
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.GymLogDatabase

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutPickerScreen(
    onWorkoutPicked: (Long) -> Unit,
    onFreeWorkout: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val workouts by remember { db.workoutDao().getAllWithStats() }.collectAsState(initial = emptyList())

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(stringResource(R.string.picker_title)) },
                navigationIcon = {
                    BarBack(onNavigateBack)
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "free") {
                ItemCard(onClick = onFreeWorkout) {
                    IconSquare(Icons.Default.PlayArrow, size = 36.dp)
                    RowText(stringResource(R.string.picker_free_title), stringResource(R.string.picker_free_hint), titleWeight = FontWeight.Medium)
                }
            }
            if (workouts.isNotEmpty()) {
                item(key = "plans") { CardLabel(stringResource(R.string.nav_workouts), Modifier.padding(start = 4.dp, top = 10.dp)) }
            }
            if (workouts.isEmpty()) {
                item(key = "empty") { EmptyNote(stringResource(R.string.picker_empty)) }
            }
            items(workouts, key = { it.id }) { plan ->
                ItemCard(onClick = { onWorkoutPicked(plan.id) }) {
                    IconSquare(Icons.AutoMirrored.Filled.ListAlt, tint = Tints.of(plan.id), size = 36.dp)
                    RowText(plan.name, planLine(plan), titleWeight = FontWeight.Medium)
                }
            }
        }
    }
}
