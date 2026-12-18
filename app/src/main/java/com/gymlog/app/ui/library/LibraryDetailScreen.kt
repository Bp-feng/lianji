package com.gymlog.app.ui.library

import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.common.SoftButton
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.material.icons.outlined.SmartDisplay
import com.gymlog.app.data.tr
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.ui.video.ExerciseVideosDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.exerciseType
import com.gymlog.app.ui.exercises.ExerciseDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryDetailScreen(libraryId: String, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val library by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }
    val exerciseDao = remember { GymLogDatabase.getDatabase(context).exerciseDao() }
    val exercises by exerciseDao.getAll().collectAsState(initial = emptyList())
    val alreadyAdded = exercises.any { it.libraryId == libraryId }

    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val addedMessage = stringResource(R.string.library_added_message)
    var showAddDialog by remember { mutableStateOf(false) }
    var showVideos by remember { mutableStateOf(false) }
    val videoOwners by remember { GymLogDatabase.getDatabase(context).videoDao().owners() }.collectAsState(initial = emptyList())
    val hasVideos = ExerciseVideo.libraryOwner(libraryId) in videoOwners

    val entry = library?.get(libraryId)

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(entry?.let { exerciseTerm(it.name) } ?: stringResource(R.string.library_title)) },
                navigationIcon = {
                    BarBack(onNavigateBack)
                },
                actions = {
                    if (entry != null) {
                        IconButton(onClick = { showVideos = true }) {
                            Icon(
                                Icons.Outlined.SmartDisplay,
                                contentDescription = tr("跟练视频", "Follow-along videos", "Video guida"),
                                tint = if (hasVideos) LocalLianjiColors.current.accentInk else LocalLianjiColors.current.label2,
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (entry != null) {
                val c = LocalLianjiColors.current
                Surface(color = c.bar) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .hairlineTop(c.sep)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (alreadyAdded) {
                            Text(
                                stringResource(R.string.library_already_added),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            // Adding twice is useful for cardio, e.g. "treadmill - 5k" and "- 30min".
                            SoftButton(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.library_add_another))
                            }
                        } else {
                            Button(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.library_add))
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        val lib = library ?: return@Scaffold
        if (entry == null) return@Scaffold
        ExerciseGuideContent(entry, lib, Modifier.padding(padding).fillMaxSize(), showName = false)
    }

    if (showVideos && entry != null) {
        ExerciseVideosDialog(
            owner = ExerciseVideo.libraryOwner(libraryId),
            exerciseName = exerciseTerm(entry.name),
            onDismiss = { showVideos = false },
        )
    }

    if (showAddDialog && entry != null) {
        ExerciseDialog(
            initialName = entry.name,
            initialType = entry.exerciseType(),
            libraryId = entry.id,
            onDismiss = { showAddDialog = false },
            onConfirm = { exercise ->
                showAddDialog = false
                scope.launch {
                    exerciseDao.insert(exercise)
                    snackbar.showSnackbar(addedMessage)
                }
            }
        )
    }
}
