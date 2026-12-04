package com.gymlog.app.ui.workouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.Workout
import com.gymlog.app.ui.common.DeleteDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutListScreen(
    onWorkoutClick: (Long) -> Unit,
    onCreateClick: () -> Unit,
    onExercisesClick: () -> Unit,
) {
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val dao = db.workoutDao()
    val workouts by dao.getAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Workout?>(null) }

    deleting?.let { workout ->
        DeleteDialog(
            title = stringResource(R.string.workout_delete_title, workout.name),
            text = stringResource(R.string.workout_delete_text),
            onDelete = { scope.launch { dao.delete(workout) } },
            onDismiss = { deleting = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.workouts_title)) },
                actions = {
                    // The exercise list lives here now that the bottom bar has the web tabs.
                    IconButton(onClick = onExercisesClick) {
                        Icon(Icons.Default.FitnessCenter, contentDescription = stringResource(R.string.exercises_title))
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateClick) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.workouts_create))
            }
        }
    ) { padding ->
        if (workouts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.workouts_empty))
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp)
            ) {
                items(workouts, key = { it.id }) { workout ->
                    ListItem(
                        headlineContent = { Text(workout.name) },
                        modifier = Modifier.clickable { onWorkoutClick(workout.id) },
                        trailingContent = {
                            IconButton(onClick = { deleting = workout }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    )
                }
            }
        }
    }
}
