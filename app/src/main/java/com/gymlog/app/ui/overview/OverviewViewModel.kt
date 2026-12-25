package com.gymlog.app.ui.overview

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.InvalidationTracker
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.ai.Ai
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.ai.CoachTasks
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.Tip
import com.gymlog.app.data.core.coreSource
import com.gymlog.app.data.core.md2
import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.library.ExerciseLibrary
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.CoachNote
import com.gymlog.app.data.lianji.bodyDelete
import com.gymlog.app.data.lianji.bodyFormSave
import com.gymlog.app.data.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything the 总览 shows, worked out once per change of the data (OverviewRules). */
data class OverviewUi(
    val header: String,
    val stats: List<Stat>,
    val energy: EnergyCard,
    val tips: List<Tip>,
    val volume: List<VolumeBar>?,
    val weight: WeightChart?,
    val lifts: List<LiftRow>?,
    val groups: Pair<List<GroupBar>, Int>?,
    val recent: List<RecentRow>,
    val advice: CoachNote?,
    /** How tired each muscle is and the week's sets on it (Recovery.kt). */
    val muscles: MuscleUi,
    /** The graded lifts, strongest first (StrengthLevel.kt). */
    val strength: StrengthUi,
    /** The language it is worded in: what was kept from before a change isn't shown. */
    val lang: Lang = appLang,
)

/** The weekly review being written: the words so far, or why it stopped. */
sealed interface Review {
    data object Idle : Review
    data class Writing(val text: String) : Review
    /** [text]: the words it got to, shown but not kept. */
    data class Failed(val message: String, val text: String = "", val limit: Boolean = false) : Review
}

/**
 * The native 总览: the same numbers as the web page's, from everything on the phone, worked out
 * again whenever a table they come from changes (also when the sync brings changes from the web).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModel(app: Application) : AndroidViewModel(app) {
    private val db = GymLogDatabase.getDatabase(app)
    private val dao = db.lianjiDao()
    private val ai = Ai.of(app)
    private val zone = ZoneId.systemDefault()

    /** Bumped when the page is shown again, so "today" is today. */
    private val shown = MutableStateFlow(0)

    /** The day the energy card shows; null is today. */
    private val _energyDay = MutableStateFlow<LocalDate?>(null)

    private val loaded: StateFlow<Loaded?> = combine(tablesChanged(), shown) { _, _ -> }
        .mapLatest {
            withContext(Dispatchers.IO) {
                val src = dao.coreSource(LianjiNames.load(app))
                val lib = ExerciseLibrary.load(app)
                Loaded(src, dao.latestCoachNote(), muscleUi(src, lib, System.currentTimeMillis()), strengthUi(src, lib))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private class Loaded(val src: CoreSource, val note: CoachNote?, val muscles: MuscleUi, val strength: StrengthUi)

    val ui: StateFlow<OverviewUi?> = combine(loaded, _energyDay) { l, day ->
        l?.let { ld ->
            val src = ld.src
            OverviewUi(
                header = headerDate(src.today),
                stats = stats(src),
                energy = energyCard(src, day?.takeIf { it <= src.today && it > src.today.minusDays(7) } ?: src.today),
                tips = tips(src),
                volume = volumeChart(src),
                weight = weightChart(src),
                lifts = liftRows(src),
                groups = groupBars(src),
                recent = recentRows(src),
                advice = ld.note,
                muscles = ld.muscles,
                strength = ld.strength,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _review = MutableStateFlow<Review>(Review.Idle)
    val review: StateFlow<Review> = _review.asStateFlow()
    private var writing: Job? = null

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private fun tablesChanged() = callbackFlow {
        val observer = object : InvalidationTracker.Observer(arrayOf(*WATCHED)) {
            override fun onInvalidated(tables: Set<String>) {
                trySend(Unit)
            }
        }
        db.invalidationTracker.addObserver(observer)
        awaitClose { db.invalidationTracker.removeObserver(observer) }
    }.onStart { emit(Unit) }

    fun onShown() {
        shown.value++
    }

    /** A bar of the energy card tapped: that day's breakdown. */
    fun showEnergyDay(day: LocalDate) {
        _energyDay.value = day
    }

    fun zone(): ZoneId = zone

    /**
     * Asks the AI for this week's review; the answer streams in and is kept as the latest review. When it
     * fails, the review before stays, and the words it got to stay in view (not those of a declined answer).
     */
    fun writeReview() {
        if (_review.value is Review.Writing) return
        _review.value = Review.Writing("")
        writing = viewModelScope.launch {
            var soFar = ""
            _review.value = try {
                val text = ai.ask(
                    CoachTasks.review(LocalDate.now()),
                    onText = { t ->
                        soFar = t
                        // Not after 停止: a last piece can still come then.
                        _review.update { if (isActive) Review.Writing(t) else it }
                    },
                )
                dao.insertCoachNote(CoachNote(text = text, createdAt = Instant.now()))
                Review.Idle
            } catch (e: CoachApi.CoachError) {
                ensureActive() // it failed just as it was stopped
                Review.Failed(CoachApi.message(e), if (e.code == "refused") "" else soFar, e.atLimit)
            }
        }
    }

    fun stopReview() {
        writing?.cancel()
        _review.value = Review.Idle
    }

    suspend fun bodyLog(date: LocalDate): BodyLog? = withContext(Dispatchers.IO) { dao.bodyLog(date)?.takeUnless { it.deleted } }

    /** Saves the 记身体数据 form; false (and a message) if none of the four was given. */
    fun saveBody(date: LocalDate, weight: Double?, fat: Double?, waist: Double?, steps: Double?, notes: String, done: () -> Unit) {
        viewModelScope.launch {
            val row = bodyFormSave(dao.bodyLog(date), date, weight, fat, waist, steps, notes, System.currentTimeMillis())
            if (row == null) {
                _messages.tryEmit(tr("体重、体脂率、腰围、步数至少填一项", "Enter at least one: weight, body fat, waist or steps", "Inserisci almeno un valore: peso, grasso corporeo, vita o passi"))
                return@launch
            }
            dao.putBodyLog(row)
            _messages.tryEmit(tr("身体数据已保存", "Body data saved", "Dati corporei salvati"))
            done()
        }
    }

    fun deleteBody(date: LocalDate, done: () -> Unit) {
        viewModelScope.launch {
            bodyDelete(dao.bodyLog(date), System.currentTimeMillis())?.let {
                dao.putBodyLog(it)
                _messages.tryEmit(tr("已删除 ${md2(date)} 的身体数据", "Body data of ${md2(date)} deleted", "Dati corporei del ${md2(date)} eliminati"))
            }
            done()
        }
    }

    private companion object {
        val WATCHED = arrayOf(
            "meal_items", "body_logs", "profile", "workout_sessions", "exercise_sets", "exercises", "workouts", "coach_notes",
        )
    }
}
