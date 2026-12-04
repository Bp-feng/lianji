package com.gymlog.app.ui.diet

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.InvalidationTracker
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.ai.CoachTasks
import com.gymlog.app.data.ai.ImagePrep
import com.gymlog.app.data.ai.foodEstimate
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.FoodLibrary
import com.gymlog.app.data.core.FrequentFood
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.LibraryFood
import com.gymlog.app.data.core.coreSource
import com.gymlog.app.data.core.frequentFoods
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.sync.SyncManager
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/** The AI estimate card: idle, asking, a preview to confirm, or why it didn't work. */
sealed interface Estimate {
    data object Idle : Estimate
    data class Running(val withPhoto: Boolean) : Estimate
    data class Failed(val message: String) : Estimate
    data class Preview(val items: List<DraftFood>, val note: String) : Estimate
}

/**
 * The 饮食 page's state: the day shown, its food, and the summary worked out with 练迹's rules from
 * everything on the phone. Edits go straight to the database; the sync sends them to the cloud
 * (and to the web page) on its own, and food logged elsewhere shows up when the sync brings it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DietViewModel(app: Application) : AndroidViewModel(app) {
    private val db = GymLogDatabase.getDatabase(app)
    private val dao = db.lianjiDao()
    private val coach = CoachApi()

    private val _day = MutableStateFlow(LocalDate.now())
    val day: StateFlow<LocalDate> = _day.asStateFlow()

    /** The day's food, in the order logged. */
    val items: StateFlow<List<MealItem>> = _day.flatMapLatest { dao.mealsOnFlow(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Bumped when the page is shown again, so "today" in the rules is today. */
    private val shown = MutableStateFlow(0)

    /** Everything the rules read, loaded again whenever a table they read changes. */
    private val source: StateFlow<CoreSource?> = combine(tablesChanged(), shown) { _, _ -> }
        .mapLatest { withContext(Dispatchers.IO) { dao.coreSource(LianjiNames.load(app)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val summary: StateFlow<DietSummary?> = combine(source, _day) { src, d -> src?.let { dietSummary(it, d) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val frequent: StateFlow<List<FrequentFood>> = source.map { it?.frequentFoods().orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val library: List<LibraryFood> by lazy { FoodLibrary.all(app) }

    /** The meal the AI card adds to; follows the clock until the user picks one. */
    private val _aiMeal = MutableStateFlow(defaultMeal(LocalTime.now().hour))
    val aiMeal: StateFlow<String> = _aiMeal.asStateFlow()
    private var aiMealTouched = false

    private val _estimate = MutableStateFlow<Estimate>(Estimate.Idle)
    val estimate: StateFlow<Estimate> = _estimate.asStateFlow()
    private var estimating: Job? = null

    /** Short confirmations and errors for the snackbar. */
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

    /** The page was opened again: today may have moved on, and the meal with the clock. */
    fun onShown() {
        if (!aiMealTouched) _aiMeal.value = defaultMeal(LocalTime.now().hour)
        // Left open on "today" overnight: follow the date.
        val today = LocalDate.now()
        if (_day.value == lastToday && today != lastToday) _day.value = today
        lastToday = today
        // Opened from the 总览 for a particular day.
        requested.value?.let {
            requested.value = null
            showDay(it)
        }
        shown.value++
    }

    private var lastToday = LocalDate.now()

    fun showDay(d: LocalDate) {
        _day.value = minOf(d, LocalDate.now())
    }

    fun pickAiMeal(meal: String) {
        aiMealTouched = true
        _aiMeal.value = meal
    }

    private fun say(msg: String) {
        _messages.tryEmit(msg)
    }

    private fun sayAdded(food: String, meal: String) = say(tr("已添加 $food 到$meal", "${term(food)} added to ${term(meal).lowercase()}"))

    fun addFromLibrary(food: LibraryFood, meal: String) = viewModelScope.launch {
        dao.insertMeals(listOf(newMealItem(_day.value, meal, food.name, food.unit, food.kcal, food.p, food.c, food.f, "lib")))
        sayAdded(food.name, meal)
    }

    /** From the form: a new item (src manual) or, with [editing], that item's new values. */
    fun saveForm(editing: MealItem?, meal: String, name: String, unit: String, kcal: Double, p: Double?, c: Double?, f: Double?) =
        viewModelScope.launch {
            if (editing != null) {
                val now = dao.meal(editing.id) ?: return@launch
                dao.updateMeal(editedMealItem(now, name, unit, kcal, p, c, f))
                say(tr("已保存修改", "Changes saved"))
            } else {
                val item = newMealItem(_day.value, meal, name, unit, kcal, p, c, f, "manual")
                dao.insertMeals(listOf(item))
                sayAdded(item.name, meal)
            }
        }

    fun delete(item: MealItem) = viewModelScope.launch {
        dao.deleteMeal(item.id)
        say(tr("已删除 ${item.name}", "${term(item.name)} deleted"))
    }

    fun stepQty(item: MealItem, up: Boolean) = viewModelScope.launch {
        val now = dao.meal(item.id) ?: return@launch
        val q = steppedQty(now.qty, up) ?: return@launch
        dao.updateMeal(now.copy(qty = q))
    }

    /** Asks the AI what [text] and/or the photo at [photo] add up to; the answer becomes a preview. */
    fun estimate(text: String, photo: Uri?) {
        if (text.isBlank() && photo == null) {
            _estimate.value = Estimate.Failed(tr("先说说吃了什么，或者选一张饭菜的照片。", "First say what you ate, or choose a photo of it."))
            return
        }
        estimating?.cancel()
        _estimate.value = Estimate.Running(photo != null)
        estimating = viewModelScope.launch {
            _estimate.value = try {
                val result = withContext(Dispatchers.IO) {
                    val token = SyncManager.freshSession()?.accessToken ?: throw CoachApi.CoachError("signed_out")
                    val images = photo?.let {
                        listOf(runCatching { ImagePrep.jpegBase64(getApplication(), it) }.getOrElse { throw CoachApi.CoachError("image_rejected") })
                    }.orEmpty()
                    foodEstimate(CoachApi.parseJson(coach.ask(CoachTasks.food(text.trim(), LocalDate.now()), images, token)))
                }
                if (result.items.isEmpty()) {
                    Estimate.Failed(
                        tr("没识别出食物。换个说法试试，比如“一碗米饭、一份宫保鸡丁”。", "No food recognised. Try other words, such as “a bowl of rice and a plate of kung pao chicken”."),
                    )
                } else {
                    // One meal for everything: pick it in the card and file the items under it.
                    val meals = result.items.mapNotNull { it.meal }.distinct()
                    val items = if (meals.size <= 1) {
                        (meals.firstOrNull() ?: result.meal)?.let { pickAiMeal(it) }
                        result.items.map { it.copy(meal = null) }
                    } else {
                        result.items
                    }
                    // "昨天晚饭……": show that day.
                    result.date?.takeIf { it <= LocalDate.now() && it != _day.value }?.let { _day.value = it }
                    Estimate.Preview(items.mapIndexed { i, it -> DraftFood(it, it.kcal, it.kcal, id = i) }, result.note)
                }
            } catch (e: CoachApi.CoachError) {
                Estimate.Failed(
                    if (e.code == "invalid_json") tr("没能识别出食物，换个说法再试一次。", "Couldn't make out the food. Try other words.")
                    else CoachApi.message(e.code),
                )
            }
        }
    }

    fun editDraftKcal(index: Int, kcal: Double) {
        val p = _estimate.value as? Estimate.Preview ?: return
        _estimate.value = p.copy(items = p.items.mapIndexed { i, d -> if (i == index) d.copy(kcal = kcal) else d })
    }

    fun removeDraft(index: Int) {
        val p = _estimate.value as? Estimate.Preview ?: return
        val left = p.items.filterIndexed { i, _ -> i != index }
        _estimate.value = if (left.isEmpty()) Estimate.Idle else p.copy(items = left)
    }

    fun cancelEstimate() {
        estimating?.cancel()
        _estimate.value = Estimate.Idle
    }

    /** Saves the preview; true when it did (so the card can clear its text and photo). */
    fun addDraft(onAdded: () -> Unit) {
        val p = _estimate.value as? Estimate.Preview ?: return
        val meal = _aiMeal.value
        val rows = draftItems(p.items, _day.value, meal)
        if (rows.isEmpty()) return
        viewModelScope.launch {
            dao.insertMeals(rows)
            _estimate.value = Estimate.Idle
            say(if (rows.any { it.meal != meal }) tr("已按餐次添加", "Added to each meal") else tr("已添加到$meal", "Added to ${term(meal).lowercase()}"))
            onAdded()
        }
    }

    companion object {
        private val requested = MutableStateFlow<LocalDate?>(null)

        /** The next time the 饮食 page is shown, it shows [day]. */
        fun requestDay(day: LocalDate) {
            requested.value = day
        }

        /** The tables 练迹's rules read (sync_ids: the order food was logged in). */
        private val WATCHED = arrayOf(
            "meal_items", "body_logs", "profile", "workout_sessions", "exercise_sets", "exercises", "sync_ids",
        )
    }
}
