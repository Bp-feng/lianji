package com.gymlog.app.ui.diet

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.InvalidationTracker
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.ai.Ai
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.ai.CoachTasks
import com.gymlog.app.data.ai.ImagePrep
import com.gymlog.app.data.ai.askJson
import com.gymlog.app.data.ai.foodEstimate
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.ai.FoodEstimate
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.data.food.MyFood
import com.gymlog.app.data.food.withMine
import com.gymlog.app.data.core.FoodParse
import com.gymlog.app.data.core.FoodPick
import com.gymlog.app.data.core.FrequentFood
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.coreSource
import com.gymlog.app.data.core.frequentFoods
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.term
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import java.time.LocalDate
import java.time.LocalTime

/** The AI estimate card: idle, asking, a preview to confirm, or why it didn't work. */
sealed interface Estimate {
    data object Idle : Estimate
    data class Running(val withPhoto: Boolean) : Estimate
    data class Failed(val message: String, val limit: Boolean = false) : Estimate
    /**
     * Foods to confirm. [unknown]: words the library didn't match, which the AI can be asked about
     * ([asking] while it is); [text]: the line they came from, for asking the AI about all of it.
     */
    data class Preview(
        val items: List<DraftFood>,
        val note: String,
        val unknown: List<String> = emptyList(),
        val text: String = "",
        val asking: Boolean = false,
        val error: String? = null,
        val limit: Boolean = false,
    ) : Estimate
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
    private val ai = Ai.of(app)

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

    private val myFoodDao = db.myFoodDao()

    /** The food library as shipped (FoodDb): read at start-up, so this is quick. */
    private val library: FoodDb by lazy { FoodDb.load(app) }

    /** The user's own foods (食材库 → 我的), by name. */
    val myFoods: StateFlow<List<MyFood>> = myFoodDao.all()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The library with the user's foods in it, which come first. */
    val foodsFlow: StateFlow<FoodDb> = myFoods.map { library.withMine(it) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, library)

    /** The library as it is now, for search, the gram dialog and the one-line parser. */
    val foods: FoodDb get() = foodsFlow.value

    /** Adds one of the user's foods, or saves the changes to one ([food] has its id). */
    fun saveMyFood(food: MyFood) = viewModelScope.launch {
        if (food.id == 0L) {
            myFoodDao.insert(food)
            say(tr("已加入食材库：${food.name}", "${food.name} added to the library", "${food.name} aggiunto alla libreria"))
        } else {
            myFoodDao.update(food)
            say(tr("已保存修改", "Changes saved", "Modifiche salvate"))
        }
    }

    /** Meals already logged from it keep their figures. */
    fun deleteMyFood(id: Long) = viewModelScope.launch {
        val food = myFoodDao.byId(id) ?: return@launch
        myFoodDao.delete(food)
        say(tr("已从食材库删除：${food.name}", "${food.name} deleted from the library", "${food.name} eliminato dalla libreria"))
    }

    suspend fun myFood(id: Long): MyFood? = myFoodDao.byId(id)

    /** Keys for the preview's rows. */
    private var nextDraft = 0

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

    private fun sayAdded(food: String, meal: String) = say(tr("已添加 $food 到$meal", "${term(food)} added to ${term(meal).lowercase()}", "${term(food)} aggiunto a ${term(meal).lowercase()}"))

    /** One serving of a 常吃 food, as it was logged before. */
    fun addFrequent(food: FrequentFood, meal: String) = viewModelScope.launch {
        dao.insertMeals(listOf(newMealItem(_day.value, meal, food.name, food.unit, food.kcal, food.p, food.c, food.f, "lib")))
        sayAdded(food.name, meal)
    }

    /** Some grams of a library food. */
    fun addPick(pick: FoodPick, meal: String) = viewModelScope.launch {
        dao.insertMeals(listOf(pickItem(pick, _day.value, meal)))
        sayAdded(pick.food.name, meal)
    }

    /** From the form: a new item (src manual) or, with [editing], that item's new values. */
    fun saveForm(editing: MealItem?, meal: String, name: String, unit: String, kcal: Double, p: Double?, c: Double?, f: Double?) =
        viewModelScope.launch {
            if (editing != null) {
                val now = dao.meal(editing.id) ?: return@launch
                dao.updateMeal(editedMealItem(now, name, unit, kcal, p, c, f))
                say(tr("已保存修改", "Changes saved", "Modifiche salvate"))
            } else {
                val item = newMealItem(_day.value, meal, name, unit, kcal, p, c, f, "manual")
                dao.insertMeals(listOf(item))
                sayAdded(item.name, meal)
            }
        }

    fun delete(item: MealItem) = viewModelScope.launch {
        dao.deleteMeal(item.id)
        say(tr("已删除 ${item.name}", "${term(item.name)} deleted", "${term(item.name)} eliminato"))
    }

    fun stepQty(item: MealItem, up: Boolean) = viewModelScope.launch {
        val now = dao.meal(item.id) ?: return@launch
        val q = steppedQty(now.qty, up) ?: return@launch
        dao.updateMeal(now.copy(qty = q))
    }

    /**
     * What [text] and/or the photo at [photo] add up to, as a preview. Words alone are read on the
     * phone first (FoodParse): the foods the library knows are worked out at once, and the rest can
     * go to the AI. A photo, another day or several meals go to the AI whole.
     */
    fun estimate(text: String, photo: Uri?) {
        estimating?.cancel()
        if (text.isBlank() && photo == null) {
            _estimate.value = Estimate.Failed(tr("先说说吃了什么，或者选一张饭菜的照片。", "First say what you ate, or choose a photo of it.", "Prima scrivi cosa hai mangiato, o scegli una foto."))
            return
        }
        if (photo == null) {
            val parsed = FoodParse.parse(text, foods)
            if (!parsed.askAi && parsed.foods.isNotEmpty()) {
                parsed.meal?.let { pickAiMeal(it) }
                _estimate.value = Estimate.Preview(
                    parsed.foods.map { libDraft(it.pick, it.guessed, nextDraft++) }, "", parsed.unknown, text.trim(),
                )
                return
            }
        }
        askAi(text, photo)
    }

    /** The whole line (and photo) to the AI. */
    fun estimateAllWithAi() {
        val p = _estimate.value as? Estimate.Preview ?: return
        askAi(p.text, null)
    }

    /** The words the library didn't know to the AI; its foods join the preview. */
    fun estimateUnknown() {
        val p = _estimate.value as? Estimate.Preview ?: return
        if (p.unknown.isEmpty() || p.asking) return
        estimating?.cancel()
        _estimate.value = p.copy(asking = true, error = null, limit = false)
        estimating = viewModelScope.launch {
            try {
                val answer = askCoach(p.unknown.joinToString("，"), null)
                changePreview { it.withAnswer(answer) { nextDraft++ } }
            } catch (e: CoachApi.CoachError) {
                ensureActive() // it failed just as it was stopped
                changePreview { it.copy(asking = false, error = aiMessage(e), limit = e.atLimit) }
            }
        }
    }

    /** Changes the preview as it is now: while the AI is asked, grams can be changed and foods taken out. */
    private fun changePreview(change: (Estimate.Preview) -> Estimate.Preview) {
        _estimate.value = change(_estimate.value as? Estimate.Preview ?: return)
    }

    private suspend fun askCoach(text: String, photo: Uri?): FoodEstimate {
        val images = withContext(Dispatchers.IO) {
            photo?.let {
                listOf(runCatching { ImagePrep.jpegBase64(getApplication(), it) }.getOrElse { throw CoachApi.CoachError("image_rejected") })
            }.orEmpty()
        }
        return ai.askJson(CoachTasks.food(text.trim(), LocalDate.now()), images) { answer ->
            foodEstimate(answer).takeIf { answer["items"] is JsonArray }
        }
    }

    private fun aiMessage(e: CoachApi.CoachError) =
        if (e.code == "invalid_json") tr("没能识别出食物，换个说法再试一次。", "Couldn't make out the food. Try other words.", "Alimento non riconosciuto. Prova con altre parole.") else CoachApi.message(e)

    /** Asks the AI what [text] and/or the photo at [photo] add up to; the answer becomes a preview. */
    private fun askAi(text: String, photo: Uri?) {
        estimating?.cancel()
        _estimate.value = Estimate.Running(photo != null)
        estimating = viewModelScope.launch {
            _estimate.value = try {
                val result = askCoach(text, photo)
                if (result.items.isEmpty()) {
                    Estimate.Failed(
                        tr("没识别出食物。换个说法试试，比如“一碗米饭、一份宫保鸡丁”。", "No food recognised. Try other words, such as “a bowl of rice and a plate of kung pao chicken”.", "Nessun alimento riconosciuto. Prova con altre parole, per esempio “un piatto di pasta al pomodoro e un'insalata”."),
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
                    Estimate.Preview(items.map { DraftFood(it, it.kcal, it.kcal, id = nextDraft++) }, result.note, text = text.trim())
                }
            } catch (e: CoachApi.CoachError) {
                ensureActive()
                Estimate.Failed(aiMessage(e), e.atLimit)
            }
        }
    }

    /** A library food's grams in the preview, as typed. */
    fun editDraftGrams(index: Int, grams: Double) {
        val p = _estimate.value as? Estimate.Preview ?: return
        _estimate.value = p.copy(items = p.items.mapIndexed { i, d ->
            val pick = d.pick
            if (i == index && pick != null) libDraft(pick.copy(grams = grams, serving = null), false, d.id) else d
        })
    }

    fun editDraftKcal(index: Int, kcal: Double) {
        val p = _estimate.value as? Estimate.Preview ?: return
        _estimate.value = p.copy(items = p.items.mapIndexed { i, d -> if (i == index) d.copy(kcal = kcal) else d })
    }

    fun removeDraft(index: Int) {
        val p = _estimate.value as? Estimate.Preview ?: return
        val left = p.items.filterIndexed { i, _ -> i != index }
        _estimate.value = if (left.isEmpty() && p.unknown.isEmpty()) Estimate.Idle else p.copy(items = left)
    }

    /** 取消: the AI stops as well, if it is being asked. */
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
        estimating?.cancel()
        viewModelScope.launch {
            dao.insertMeals(rows)
            _estimate.value = Estimate.Idle
            say(if (rows.any { it.meal != meal }) tr("已按餐次添加", "Added to each meal", "Aggiunto a ogni pasto") else tr("已添加到$meal", "Added to ${term(meal).lowercase()}", "Aggiunto a ${term(meal).lowercase()}"))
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
