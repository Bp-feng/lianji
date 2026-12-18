package com.gymlog.app.ui.workouts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.WorkoutStats
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.CardShape
import com.gymlog.app.ui.common.Chevron
import com.gymlog.app.ui.common.DeleteDialog
import com.gymlog.app.ui.common.EmptyNote
import com.gymlog.app.ui.common.IconSquare
import com.gymlog.app.ui.common.PageHeader
import com.gymlog.app.ui.common.PagePadding
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.RowText
import com.gymlog.app.ui.common.Tints
import com.gymlog.app.ui.common.TintedPill
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WorkoutListScreen(
    onWorkoutClick: (Long) -> Unit,
    onCreateClick: () -> Unit,
    onExercisesClick: () -> Unit,
) {
    val c = LocalLianjiColors.current
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val dao = db.workoutDao()
    val plans by remember { dao.getAllWithStats() }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<WorkoutStats?>(null) }

    deleting?.let { plan ->
        DeleteDialog(
            title = stringResource(R.string.workout_delete_title, plan.name),
            text = stringResource(R.string.workout_delete_text),
            onDelete = { scope.launch { dao.getById(plan.id)?.let { dao.delete(it) } } },
            onDismiss = { deleting = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.page).statusBarsPadding(),
        contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            val count = plans?.size ?: 0
            PageHeader(
                title = stringResource(R.string.nav_workouts),
                subtitle = plans?.let { tr("$count 个训练计划", if (count == 1) "1 plan" else "$count plans", if (count == 1) "1 scheda" else "$count schede") },
            ) {
                // The exercise list lives here now that the bottom bar has the web tabs.
                TintedPill(stringResource(R.string.exercises_title), onExercisesClick, icon = Icons.Default.FitnessCenter)
                RoundIconButton(Icons.Default.Add, stringResource(R.string.workouts_create), onCreateClick)
            }
        }
        val list = plans
        if (list != null && list.isEmpty()) {
            item { EmptyNote(stringResource(R.string.workouts_empty)) }
        }
        items(list.orEmpty(), key = { it.id }) { plan ->
            PlanCard(plan, onOpen = { onWorkoutClick(plan.id) }, onDelete = { deleting = plan })
        }
        if (!list.isNullOrEmpty()) {
            item {
                Text(
                    tr("长按一个计划可以删除。", "Long-press a plan to delete it.", "Tieni premuta una scheda per eliminarla."),
                    color = c.label2,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
        }
    }
}

/** A plan as its own card: a coloured square, its name, how many exercises and when it was last done. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlanCard(plan: WorkoutStats, onOpen: () -> Unit, onDelete: () -> Unit) {
    val c = LocalLianjiColors.current
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(CardShape)
                .background(c.card)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { menu = true },
                    onLongClickLabel = stringResource(R.string.action_delete),
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            IconSquare(Icons.AutoMirrored.Filled.ListAlt, tint = Tints.of(plan.id), size = 36.dp)
            RowText(plan.name, planLine(plan), titleWeight = FontWeight.Medium)
            Chevron()
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menu = false; onDelete() })
        }
    }
}

/** 「6 个动作 · 上次 12月11日」 */
internal fun planLine(plan: WorkoutStats): String {
    val n = plan.exerciseCount
    val exercises = tr("$n 个动作", if (n == 1) "1 exercise" else "$n exercises", if (n == 1) "1 esercizio" else "$n esercizi")
    val last = plan.lastDone?.let { tr("上次 ${shortDate(it)}", "last ${shortDate(it)}", "ultima volta ${shortDate(it)}") } ?: tr("还没练过", "not done yet", "non ancora fatta")
    return "$exercises · $last"
}

private fun shortDate(d: LocalDate): String {
    val sameYear = d.year == LocalDate.now().year
    val pattern = tr(if (sameYear) "M月d日" else "yyyy年M月d日", if (sameYear) "d MMM" else "d MMM yyyy", if (sameYear) "d MMM" else "d MMM yyyy")
    return d.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}
