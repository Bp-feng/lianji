package com.gymlog.app.ui.library

import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymlog.app.R
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.inEnglish
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.library.LibraryKind
import com.gymlog.app.data.term
import com.gymlog.app.data.tr

/** Frames, facts, steps and tips for one library entry. Scrolls on its own. */
@Composable
fun ExerciseGuideContent(entry: LibraryEntry, library: ExerciseLibrary, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        LibraryFrames(
            entry,
            Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
        )
        Column(Modifier.padding(16.dp)) {
            Text(exerciseTerm(entry.name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (!inEnglish) {
                Text(
                    entry.nameEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))

            val kind = stringResource(
                when (entry.kind) {
                    LibraryKind.STRENGTH -> R.string.guide_kind_strength
                    LibraryKind.TIMED -> R.string.guide_kind_timed
                    LibraryKind.CARDIO -> R.string.guide_kind_cardio
                }
            )
            fun list(words: List<String>) = words.joinToString(tr("、", ", ")) { term(it) }
            Fact(stringResource(R.string.guide_category), "${term(library.categoryName(entry.category))} · $kind")
            Fact(stringResource(R.string.guide_equipment), list(entry.equipment))
            Fact(stringResource(R.string.guide_primary_muscles), list(entry.primaryMuscles))
            if (entry.secondaryMuscles.isNotEmpty()) {
                Fact(stringResource(R.string.guide_secondary_muscles), list(entry.secondaryMuscles))
            }

            SectionTitle(stringResource(R.string.guide_steps))
            entry.steps.forEachIndexed { i, step ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text(
                        "${i + 1}.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(24.dp)
                    )
                    Text(step, style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (entry.tips.isNotEmpty()) {
                SectionTitle(stringResource(R.string.guide_tips))
                entry.tips.forEach { tip ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            tip,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.guide_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 20.dp, bottom = 6.dp)
    )
}

/** Full-screen guide over the current screen, e.g. mid-workout without leaving the workout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseGuideDialog(entry: LibraryEntry, library: ExerciseLibrary, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                LianjiTopBar(
                    title = { Text(stringResource(R.string.guide_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                )
            }
        ) { padding ->
            ExerciseGuideContent(entry, library, Modifier.padding(padding).fillMaxSize())
        }
    }
}
