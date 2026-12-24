package com.gymlog.app.ui.calendar

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.R
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.SetStatus
import com.gymlog.app.data.durationMin
import com.gymlog.app.data.sync.SyncConfig
import com.gymlog.app.data.sync.SyncManager
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.CardLabel
import com.gymlog.app.ui.common.IconSquare
import com.gymlog.app.ui.common.ItemCard
import com.gymlog.app.ui.common.LianjiCard
import com.gymlog.app.ui.common.PageHeader
import com.gymlog.app.ui.common.PagePadding
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.RowText
import com.gymlog.app.ui.common.Tag
import com.gymlog.app.ui.settings.backupErrorRes
import com.gymlog.app.ui.settings.runToCompletion
import com.gymlog.app.ui.theme.LocalLianjiColors
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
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
    /** Sets ticked, and their kg × reps added up. */
    val setsDone: Int = 0,
    val volumeKg: Double = 0.0,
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

@Composable
fun CalendarScreen(
    onNewWorkoutClick: () -> Unit,
    onResumeWorkout: (Long) -> Unit,
    onWorkoutClick: (Long) -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    val c = LocalLianjiColors.current
    val context = LocalContext.current
    val db = remember { GymLogDatabase.getDatabase(context) }
    val sessionDao = db.workoutSessionDao()
    val workoutDao = db.workoutDao()

    val today = LocalDate.now()
    var currentMonth by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var selectedDate by rememberSaveable { mutableStateOf(today) }
    var selectedDaySessions by remember { mutableStateOf<List<SessionSummary>?>(null) }
    val live by remember { sessionDao.observeInProgressSession() }.collectAsState(initial = null)
    val home: HomeViewModel = viewModel()
    val homeUi by home.ui.collectAsState()
    LaunchedEffect(Unit) { home.onShown() }

    val firstDay = currentMonth.atDay(1)
    val lastDay = currentMonth.atEndOfMonth()
    val workoutDates by remember(firstDay, lastDay) { sessionDao.getWorkoutDatesInRange(firstDay, lastDay) }
        .collectAsState(initial = emptyList())
    // Training time per day, from the finished workouts that have an end (several in a day add up).
    val minutesByDate by remember(firstDay, lastDay) {
        sessionDao.getCompletedSessionsInRange(firstDay, lastDay).map { sessions ->
            sessions.mapNotNull { s -> s.durationMin?.let { s.date to it } }
                .groupBy({ it.first }, { it.second }).mapValues { (_, m) -> m.sum() }
        }
    }.collectAsState(initial = emptyMap())

    // The picked day's workouts; looked up again when a workout starts or ends.
    LaunchedEffect(selectedDate, live?.id) {
        selectedDaySessions = sessionDao.getSessionsForDate(selectedDate).map { session ->
            val workoutName = session.title ?: session.workoutId?.let { workoutDao.getById(it)?.name }
            val sets = sessionDao.getSetsForSession(session.id)
            val done = sets.filter { it.status != SetStatus.PENDING }
            SessionSummary(
                sessionId = session.id,
                workoutName = workoutName,
                exerciseCount = sets.map { it.exerciseId }.distinct().size,
                status = session.status,
                durationMin = session.durationMin.takeIf { session.status == SessionStatus.COMPLETED },
                setsDone = done.size,
                volumeKg = done.sumOf { (it.weightKg ?: 0.0) * (it.repsCompleted ?: 0) },
            )
        }
    }

    val monthFormatter = rememberDateFormatter(R.string.pattern_month_year)
    val dayFormatter = rememberDateFormatter(R.string.pattern_full_date)
    Column(
        Modifier
            .fillMaxSize()
            .background(c.page)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = PagePadding, end = PagePadding, bottom = 32.dp),
    ) {
        PageHeader(
            title = stringResource(R.string.nav_calendar),
            subtitle = currentMonth.format(monthFormatter),
        ) {
            RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_prev_month), { currentMonth = currentMonth.minusMonths(1) })
            RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next_month), { currentMonth = currentMonth.plusMonths(1) })
            RoundIconButton(Icons.Outlined.Settings, stringResource(R.string.calendar_settings), onSettingsClick)
        }

        val sync by SyncManager.status.collectAsState()
        if (sync.inRestore) {
            val scope = rememberCoroutineScope()
            ItemCard(chevron = false, onClick = {
                scope.launch {
                    try {
                        runToCompletion { SyncManager.showRestore(false) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(context, backupErrorRes(e), Toast.LENGTH_LONG).show()
                    }
                }
            }) {
                RowText(stringResource(R.string.restore_active), stringResource(R.string.restore_paused).takeIf { SyncConfig.enabled })
                Tag(stringResource(R.string.restore_return), accent = true)
            }
            Spacer(Modifier.height(12.dp))
        }

        // Today: start a workout, or go back to the one going on.
        val going = live
        if (going != null) {
            ItemCard(onClick = { onResumeWorkout(going.id) }) {
                IconSquare(Icons.Default.PlayArrow, tint = c.live)
                RowText(tr("训练进行中", "Workout in progress", "Allenamento in corso"), stringResource(R.string.calendar_resume_banner))
                Tag(tr("继续", "Resume", "Riprendi"), color = c.live)
            }
        } else {
            ItemCard(onClick = onNewWorkoutClick, chevron = false) {
                IconSquare(Icons.Default.PlayArrow)
                RowText(tr("今天", "Today", "Oggi"), today.format(dayFormatter))
                Tag(tr("开始", "Start", "Inizia"), accent = true)
            }
        }
        Spacer(Modifier.height(12.dp))
        homeUi?.let { HomeCards(it, home) }

        LianjiCard(padding = 10.dp) {
            // Day-of-week headers (Mon through Sun)
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                DayOfWeek.entries.forEach { day ->
                    Text(
                        day.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        color = c.label2,
                    )
                }
            }
            val startOffset = (firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
            val daysInMonth = currentMonth.lengthOfMonth()
            val rows = (startOffset + daysInMonth + 6) / 7
            for (row in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0..6) {
                        val dayNum = row * 7 + col - startOffset + 1
                        if (dayNum !in 1..daysInMonth) {
                            Spacer(Modifier.weight(1f))
                            continue
                        }
                        val date = currentMonth.atDay(dayNum)
                        DayCell(
                            day = dayNum,
                            minutes = minutesByDate[date]?.let { shortDurationText(it) },
                            trained = date in workoutDates,
                            today = date == today,
                            selected = date == selectedDate,
                            onClick = { selectedDate = date },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // The picked day's workouts
        Spacer(Modifier.height(18.dp))
        CardLabel(selectedDate.format(dayFormatter), Modifier.padding(start = 4.dp))
        val sessions = selectedDaySessions
        if (sessions != null && sessions.isEmpty()) {
            LianjiCard {
                Text(tr("这天没有训练", "No workout this day", "Nessun allenamento in questo giorno"), color = c.label2, fontSize = 15.sp)
            }
        }
        sessions?.forEach { summary ->
            ItemCard(
                onClick = { if (summary.isInProgress) onResumeWorkout(summary.sessionId) else onWorkoutClick(summary.sessionId) },
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                IconSquare(Icons.Default.FitnessCenter, tint = if (summary.isInProgress) c.live else null)
                RowText(
                    summary.workoutName ?: stringResource(R.string.calendar_freestyle),
                    sessionLine(summary),
                    titleWeight = FontWeight.Medium,
                )
                if (summary.isInProgress) Tag(summary.status.label(), color = c.live)
            }
        }
    }
}

/** 「52 分钟 · 18 组 · 6,240 kg」, or the exercise count when nothing was ticked. */
@Composable
private fun sessionLine(s: SessionSummary): String {
    val parts = mutableListOf<String>()
    s.durationMin?.let { parts += durationText(it) }
    if (s.setsDone > 0) {
        parts += tr("${s.setsDone} 组", "${s.setsDone} sets", "${s.setsDone} serie")
        if (s.volumeKg > 0) parts += "%,d kg".format(Math.round(s.volumeKg))
    } else {
        parts += pluralStringResource(R.plurals.calendar_exercise_count, s.exerciseCount, s.exerciseCount)
    }
    return parts.joinToString(" · ")
}

/** A day of the month: a rounded square, washed in the accent on a training day, ringed today, filled when picked. */
@Composable
private fun DayCell(
    day: Int,
    minutes: String?,
    trained: Boolean,
    today: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalLianjiColors.current
    val shape = RoundedCornerShape(9.dp)
    val fg = when {
        selected -> c.onAccent
        trained -> c.accentInk
        else -> c.label
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(0.9f)
            .padding(2.dp)
            .clip(shape)
            .background(
                when {
                    selected -> c.accent
                    trained -> c.accentSoft
                    else -> Color.Transparent
                },
            )
            .then(if (today && !selected) Modifier.border(1.5.dp, c.accent, shape) else Modifier)
            .semantics { if (trained) contentDescription = "$day " + tr("有训练", "trained", "allenato") }
            .clickable(onClick = onClick),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                day.toString(),
                color = fg,
                fontSize = 15.sp,
                fontWeight = if (today || trained) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (minutes != null) Text(minutes, color = fg.copy(alpha = 0.8f), fontSize = 9.sp, maxLines = 1, lineHeight = 10.sp)
        }
    }
}
