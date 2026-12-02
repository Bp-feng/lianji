package com.gymlog.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymlog.app.R
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.durationMin
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class SessionSummary(
    val sessionId: Long,
    /** Null for a session whose workout was deleted (shown as "Freestyle"). */
    val workoutName: String?,
    val exerciseCount: Int,
    val status: SessionStatus,
    /** Minutes it lasted; null in progress or when it has no end. */
    val durationMin: Int? = null,
) {
    val isInProgress: Boolean get() = status == SessionStatus.IN_PROGRESS
}

/** A workout's length in words: 「2 小时 24 分」, 「45 分钟」. */
@Composable
fun durationText(minutes: Int): String =
    if (minutes >= 60) stringResource(R.string.duration_h_min, minutes / 60, minutes % 60)
    else stringResource(R.string.duration_min, minutes)

/** The same, short enough for a calendar day: 「2h24」, 「45m」. */
@Composable
private fun shortDurationText(minutes: Int): String =
    if (minutes >= 60) stringResource(R.string.duration_short_h_min, minutes / 60, minutes % 60)
    else stringResource(R.string.duration_short_min, minutes)

@Composable
fun SessionStatus.label(): String = stringResource(
    when (this) {
        SessionStatus.IN_PROGRESS -> R.string.session_status_in_progress
        SessionStatus.COMPLETED -> R.string.session_status_completed
    }
)

/** Formats with a pattern from resources, so each language gets its own date order. */
@Composable
fun rememberDateFormatter(patternRes: Int): DateTimeFormatter {
    val pattern = stringResource(patternRes)
    return remember(pattern) { DateTimeFormatter.ofPattern(pattern, Locale.getDefault()) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    onNewWorkoutClick: () -> Unit,
    onResumeWorkout: (Long) -> Unit,
    onWorkoutClick: (Long) -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val sessionDao = db.workoutSessionDao()
    val workoutDao = db.workoutDao()
    val scope = rememberCoroutineScope()

    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var selectedDaySessions by remember { mutableStateOf<List<SessionSummary>>(emptyList()) }
    var inProgressSessionId by remember { mutableStateOf<Long?>(null) }

    val firstDay = currentMonth.atDay(1)
    val lastDay = currentMonth.atEndOfMonth()
    val workoutDates by sessionDao.getWorkoutDatesInRange(firstDay, lastDay)
        .collectAsState(initial = emptyList())
    // Training time per day, from the finished workouts that have an end (several in a day add up).
    val minutesByDate by remember(firstDay, lastDay) {
        sessionDao.getCompletedSessionsInRange(firstDay, lastDay).map { sessions ->
            sessions.mapNotNull { s -> s.durationMin?.let { s.date to it } }
                .groupBy({ it.first }, { it.second }).mapValues { (_, m) -> m.sum() }
        }
    }.collectAsState(initial = emptyMap())

    // Check for in-progress session
    LaunchedEffect(Unit) {
        val session = sessionDao.getInProgressSession()
        inProgressSessionId = session?.id
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.calendar_settings))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewWorkoutClick) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.calendar_new_workout))
            }
        }
    ) { padding ->
        val monthFormatter = rememberDateFormatter(R.string.pattern_month_year)
        val dayFormatter = rememberDateFormatter(R.string.pattern_full_date)
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Resume workout banner
            if (inProgressSessionId != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onResumeWorkout(inProgressSessionId!!) },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Text(
                        stringResource(R.string.calendar_resume_banner),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Month navigation header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.calendar_prev_month)
                    )
                }
                Text(
                    text = currentMonth.format(monthFormatter),
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.calendar_next_month)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Day-of-week headers (Mon through Sun)
            Row(modifier = Modifier.fillMaxWidth()) {
                val daysOfWeek = listOf(
                    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
                    DayOfWeek.SUNDAY
                )
                daysOfWeek.forEach { day ->
                    Text(
                        text = day.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Calendar grid
            val firstDayOfWeek = firstDay.dayOfWeek
            val startOffset = (firstDayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
            val daysInMonth = currentMonth.lengthOfMonth()
            val totalCells = startOffset + daysInMonth
            val rows = (totalCells + 6) / 7

            for (row in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (col in 0..6) {
                        val cellIndex = row * 7 + col
                        val dayNum = cellIndex - startOffset + 1

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .then(
                                    if (dayNum in 1..daysInMonth) {
                                        Modifier.clickable {
                                            val date = currentMonth.atDay(dayNum)
                                            selectedDate = date
                                            scope.launch {
                                                val sessions =
                                                    sessionDao.getSessionsForDate(date)
                                                selectedDaySessions = sessions.map { session ->
                                                    val workoutName = session.title ?:
                                                        session.workoutId?.let {
                                                            workoutDao.getById(it)?.name
                                                        }
                                                    val sets =
                                                        sessionDao.getSetsForSession(session.id)
                                                    val exerciseCount =
                                                        sets.map { it.exerciseId }
                                                            .distinct().size
                                                    SessionSummary(
                                                        sessionId = session.id,
                                                        workoutName = workoutName,
                                                        exerciseCount = exerciseCount,
                                                        status = session.status,
                                                        durationMin = session.durationMin.takeIf {
                                                            session.status == SessionStatus.COMPLETED
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (dayNum in 1..daysInMonth) {
                                val date = currentMonth.atDay(dayNum)
                                val isToday = date == LocalDate.now()
                                val hasWorkout = date in workoutDates

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selectedDate == date)
                                            MaterialTheme.colorScheme.primary
                                        else
                                            MaterialTheme.colorScheme.onSurface
                                    )
                                    val minutes = minutesByDate[date]
                                    if (hasWorkout && minutes != null) {
                                        Text(
                                            text = shortDurationText(minutes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                    } else if (hasWorkout) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected day session cards
            if (selectedDate != null && selectedDaySessions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = selectedDate!!.format(dayFormatter),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                selectedDaySessions.forEach { summary ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable {
                                if (summary.isInProgress) {
                                    onResumeWorkout(summary.sessionId)
                                } else {
                                    onWorkoutClick(summary.sessionId)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = summary.workoutName ?: stringResource(R.string.calendar_freestyle),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                val count = pluralStringResource(
                                    R.plurals.calendar_exercise_count,
                                    summary.exerciseCount,
                                    summary.exerciseCount
                                )
                                Text(
                                    text = summary.durationMin?.let { "$count · ${durationText(it)}" } ?: count,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = summary.status.label(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (selectedDate != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.calendar_no_workouts, selectedDate!!.format(dayFormatter)),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}
