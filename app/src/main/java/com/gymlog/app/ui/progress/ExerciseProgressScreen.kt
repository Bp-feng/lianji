package com.gymlog.app.ui.progress

import androidx.compose.foundation.layout.Arrangement
import com.gymlog.app.ui.common.LianjiCard
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.coreSource
import com.gymlog.app.data.library.entryFor
import com.gymlog.app.data.records.StandardLift
import com.gymlog.app.data.records.liftPoints
import com.gymlog.app.data.records.strengthLevel
import com.gymlog.app.data.tr
import com.gymlog.app.ui.overview.StrengthLine
import com.gymlog.app.ui.overview.StrengthRow
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.CardioFixedDimension
import com.gymlog.app.data.CardioProgressEntry
import com.gymlog.app.data.DistanceProgressEntry
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.ExerciseType
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.HoldProgressEntry
import com.gymlog.app.data.ProgressEntry
import com.gymlog.app.data.TimeProgressEntry
import com.gymlog.app.data.displayName
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.ui.calendar.rememberDateFormatter
import com.gymlog.app.ui.common.formatKg
import com.gymlog.app.ui.common.formatMMSS
import com.gymlog.app.ui.common.holdText
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseProgressScreen(exerciseId: Long, onNavigateBack: () -> Unit, onOpenGuide: (String) -> Unit) {
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val sessionDao = db.workoutSessionDao()
    val exerciseDao = db.exerciseDao()
    val library by produceState<ExerciseLibrary?>(null) { value = ExerciseLibrary.load(context) }

    var exercise by remember { mutableStateOf<Exercise?>(null) }
    var weightProgress by remember { mutableStateOf<List<ProgressEntry>>(emptyList()) }
    var cardioProgress by remember { mutableStateOf<List<CardioProgressEntry>>(emptyList()) }
    var timeProgress by remember { mutableStateOf<List<TimeProgressEntry>>(emptyList()) }
    var distanceProgress by remember { mutableStateOf<List<DistanceProgressEntry>>(emptyList()) }
    var holdProgress by remember { mutableStateOf<List<HoldProgressEntry>>(emptyList()) }
    val modelProducer = remember { CartesianChartModelProducer() }
    var chartData by remember { mutableStateOf<ProgressChartData?>(null) }
    // Its strength level, for the lifts that have a standard (StrengthLevel.kt).
    var strength by remember { mutableStateOf<StrengthRow?>(null) }

    suspend fun plot(metric: ProgressMetric, values: List<Double>, dates: List<LocalDate>) {
        if (values.isEmpty()) return
        chartData = ProgressChartData(metric, values, dates)
        modelProducer.runTransaction { lineSeries { series(values) } }
    }

    LaunchedEffect(exerciseId) {
        exercise = exerciseDao.getById(exerciseId)
        exercise?.let { ex ->
            if (ex.type == ExerciseType.TIMED) {
                // Longest hold per day (higher is better)
                holdProgress = sessionDao.getHoldProgressForExercise(exerciseId)
                plot(ProgressMetric.HOLD, holdProgress.map { it.maxDuration.toDouble() }, holdProgress.map { it.date })
            } else if (ex.type == ExerciseType.WEIGHT) {
                val lib = ExerciseLibrary.load(context)
                StandardLift.of(lib.entryFor(ex.name, ex.libraryId)?.id)?.let { lift ->
                    val src = withContext(Dispatchers.IO) { db.lianjiDao().coreSource(LianjiNames.load(context)) }
                    val female = src.profile.sex == "女"
                    strength = strengthLevel(lift, src.liftPoints(lift), src.body, female, src.profile.age?.toInt(), src.today)
                        ?.let { StrengthRow(ex.displayName(), it) }
                }
                weightProgress = sessionDao.getWeightProgressForExercise(exerciseId)
                plot(ProgressMetric.WEIGHT, weightProgress.map { it.maxWeight }, weightProgress.map { it.date })
            } else if (ex.cardioFixedDimension == CardioFixedDimension.DISTANCE) {
                // Fixed distance: track time (lower is better)
                timeProgress = sessionDao.getTimeProgressForExercise(exerciseId)
                plot(ProgressMetric.TIME, timeProgress.map { it.minDuration.toDouble() }, timeProgress.map { it.date })
            } else if (ex.cardioFixedDimension == CardioFixedDimension.TIME) {
                // Fixed time: track distance (higher is better)
                distanceProgress = sessionDao.getDistanceProgressForExercise(exerciseId)
                plot(ProgressMetric.DISTANCE, distanceProgress.map { it.maxDistance.toDouble() }, distanceProgress.map { it.date })
            } else {
                // Legacy cardio
                cardioProgress = sessionDao.getCardioProgressForExercise(exerciseId)
                plot(ProgressMetric.DISTANCE, cardioProgress.map { it.maxDistance.toDouble() }, cardioProgress.map { it.date })
            }
        }
    }

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(exercise?.displayName() ?: stringResource(R.string.progress_title)) },
                navigationIcon = {
                    BarBack(onNavigateBack)
                },
                actions = {
                    val guide = library?.get(exercise?.libraryId)
                    if (guide != null) {
                        IconButton(onClick = { onOpenGuide(guide.id) }) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = stringResource(R.string.guide_title))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
            val ex = exercise ?: return@Scaffold
            val hasData = when {
                ex.type == ExerciseType.TIMED -> holdProgress.isNotEmpty()
                ex.type == ExerciseType.WEIGHT -> weightProgress.isNotEmpty()
                ex.cardioFixedDimension == CardioFixedDimension.DISTANCE -> timeProgress.isNotEmpty()
                ex.cardioFixedDimension == CardioFixedDimension.TIME -> distanceProgress.isNotEmpty()
                else -> cardioProgress.isNotEmpty()
            }

            if (!hasData) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.progress_no_data, ex.displayName()))
                }
                return@Scaffold
            }

            chartData?.let { LianjiCard(padding = 12.dp) { ProgressChart(it, modelProducer) } }

            Spacer(modifier = Modifier.height(12.dp))

            val dateFormatter = rememberDateFormatter(R.string.pattern_short_date)
            val style = MaterialTheme.typography.bodyLarge

            LianjiCard { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { when {
                ex.type == ExerciseType.TIMED && holdProgress.isNotEmpty() -> {
                    val latest = holdProgress.last()
                    val best = holdProgress.maxBy { it.maxDuration }
                    Text(stringResource(R.string.progress_sessions, holdProgress.size), style = style)
                    Text(
                        stringResource(R.string.progress_last, holdText(latest.maxDuration), latest.date.format(dateFormatter)),
                        style = style
                    )
                    Text(
                        stringResource(R.string.progress_best, holdText(best.maxDuration), best.date.format(dateFormatter)),
                        style = style
                    )
                }
                ex.type == ExerciseType.WEIGHT && weightProgress.isNotEmpty() -> {
                    val latest = weightProgress.last()
                    val best = weightProgress.maxBy { it.maxWeight }
                    Text(stringResource(R.string.progress_sessions, weightProgress.size), style = style)
                    Text(
                        stringResource(
                            R.string.progress_last,
                            stringResource(R.string.weight_kg, formatKg(latest.maxWeight)),
                            latest.date.format(dateFormatter)
                        ),
                        style = style
                    )
                    Text(
                        stringResource(
                            R.string.progress_best,
                            stringResource(R.string.weight_kg, formatKg(best.maxWeight)),
                            best.date.format(dateFormatter)
                        ),
                        style = style
                    )
                }
                ex.cardioFixedDimension == CardioFixedDimension.DISTANCE && timeProgress.isNotEmpty() -> {
                    // Fixed distance: PB = lowest time
                    val latest = timeProgress.last()
                    val best = timeProgress.minBy { it.minDuration }
                    Text(stringResource(R.string.progress_sessions, timeProgress.size), style = style)
                    Text(
                        stringResource(R.string.progress_last, formatMMSS(latest.minDuration), latest.date.format(dateFormatter)),
                        style = style
                    )
                    Text(
                        stringResource(R.string.progress_best, formatMMSS(best.minDuration), best.date.format(dateFormatter)),
                        style = style
                    )
                }
                ex.cardioFixedDimension == CardioFixedDimension.TIME && distanceProgress.isNotEmpty() -> {
                    // Fixed time: PB = highest distance
                    val latest = distanceProgress.last()
                    val best = distanceProgress.maxBy { it.maxDistance }
                    Text(stringResource(R.string.progress_sessions, distanceProgress.size), style = style)
                    Text(
                        stringResource(
                            R.string.progress_last,
                            stringResource(R.string.distance_m, latest.maxDistance.toString()),
                            latest.date.format(dateFormatter)
                        ),
                        style = style
                    )
                    Text(
                        stringResource(
                            R.string.progress_best,
                            stringResource(R.string.distance_m, best.maxDistance.toString()),
                            best.date.format(dateFormatter)
                        ),
                        style = style
                    )
                }
                cardioProgress.isNotEmpty() -> {
                    // Legacy cardio
                    val latest = cardioProgress.last()
                    val best = cardioProgress.maxBy { it.maxDistance }
                    Text(stringResource(R.string.progress_sessions, cardioProgress.size), style = style)
                    Text(
                        stringResource(
                            R.string.progress_last,
                            stringResource(R.string.distance_m, latest.maxDistance.toString()),
                            latest.date.format(dateFormatter)
                        ),
                        style = style
                    )
                    Text(
                        stringResource(
                            R.string.progress_best_distance,
                            stringResource(R.string.distance_m, best.maxDistance.toString()),
                            best.date.format(dateFormatter)
                        ),
                        style = style
                    )
                }
            } } }

            strength?.let { row ->
                Spacer(modifier = Modifier.height(12.dp))
                LianjiCard {
                    Text(tr("力量水平", "Strength level", "Livello di forza"), color = LocalLianjiColors.current.label2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                    StrengthLine(row)
                }
            }
        }
    }
}
