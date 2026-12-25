package com.gymlog.app.ui.coach

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.InvalidationTracker
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.ai.ChatMessage
import com.gymlog.app.data.ai.ChatStore
import com.gymlog.app.data.ai.Ai
import com.gymlog.app.data.ai.AiPrefs
import com.gymlog.app.data.ai.AiSetup
import com.gymlog.app.data.ai.AiState
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.ai.CoachTasks
import com.gymlog.app.data.ai.askJson
import com.gymlog.app.data.ai.chatToSend
import com.gymlog.app.data.ai.chatTurns
import com.gymlog.app.data.core.LianjiNames
import com.gymlog.app.data.core.PlanDay
import com.gymlog.app.data.core.coreSource
import com.gymlog.app.data.core.fitPlanFile
import com.gymlog.app.data.core.normFitPlans
import com.gymlog.app.data.lianji.PlanSaveBlocked
import com.gymlog.app.data.sync.SyncConfig
import com.gymlog.app.data.sync.SyncManager
import com.gymlog.app.data.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** A short message for the snackbar; [toPlans] offers to open 计划. */
data class Notice(val text: String, val toPlans: Boolean = false)

/** The AI's 7-day plan: being written, ready to look at, or why there is none. */
sealed interface PlanDraft {
    data object Writing : PlanDraft
    data class Ready(val days: List<PlanDay>, val checks: PlanChecks) : PlanDraft
    data class Failed(val message: String, val limit: Boolean = false) : PlanDraft
}

/**
 * The native 教练: a chat with the coach function's chat task (the answer streams in and can be
 * stopped), kept on this phone only; and the AI's 7-day plan, which goes straight into 计划.
 */
/** [AiSetup.blocker] in words, naming the user's AI company. */
private fun blockedText(setup: AiSetup?, signedIn: Boolean): String? =
    (setup ?: AiSetup()).blocker(signedIn, SyncConfig.enabled && !SyncManager.status.value.inRestore)?.let { CoachApi.message(it, (setup?.prefs ?: AiPrefs()).provider.label) }

@OptIn(ExperimentalCoroutinesApi::class)
class CoachViewModel(app: Application) : AndroidViewModel(app) {
    private val db = GymLogDatabase.getDatabase(app)
    private val dao = db.lianjiDao()
    private val ai = Ai.of(app)
    private val store = ChatStore(app)

    private val _chat = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chat: StateFlow<List<ChatMessage>> = _chat.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _tier = MutableStateFlow("default")
    val tier: StateFlow<String> = _tier.asStateFlow()

    private val _plan = MutableStateFlow<PlanDraft?>(null)
    val plan: StateFlow<PlanDraft?> = _plan.asStateFlow()

    private val _messages = MutableSharedFlow<Notice>(extraBufferCapacity = 4)
    val messages: SharedFlow<Notice> = _messages

    /** Signed in: without an account the coach function can't be called. */
    /** Why the AI can't be asked now (off, signed out, no key…), in words; null when it can. */
    val aiBlocked: StateFlow<String?> = combine(SyncManager.status, AiState.flow(app)) { sync, setup -> blockedText(setup, sync.signedIn) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, blockedText(AiState.flow(app).value, SyncManager.status.value.signedIn))

    /** What is asked now runs on the user's ChatGPT plan. */
    val onChatGptPlan: StateFlow<Boolean> = AiState.flow(app).map { it?.onChatGptPlan == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AiState.flow(app).value?.onChatGptPlan == true)

    /** 教练能看到什么, counted again whenever those records change. */
    val sees: StateFlow<List<SeesLine>> = tablesChanged()
        .mapLatest { withContext(Dispatchers.IO) { coachSees(dao.coreSource(LianjiNames.load(app))) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var asking: Job? = null
    private var abort: CoachApi.Abort? = null
    private var planning: Job? = null
    private var planAbort: CoachApi.Abort? = null

    init {
        viewModelScope.launch { _chat.value = withContext(Dispatchers.IO) { store.load() } }
    }

    private fun tablesChanged() = callbackFlow {
        val observer = object : InvalidationTracker.Observer(arrayOf("profile", "workout_sessions", "exercise_sets", "body_logs", "meal_items")) {
            override fun onInvalidated(tables: Set<String>) {
                trySend(Unit)
            }
        }
        db.invalidationTracker.addObserver(observer)
        awaitClose { db.invalidationTracker.removeObserver(observer) }
    }.onStart { emit(Unit) }

    fun setTier(t: String) {
        if (tiers().any { it.first == t }) _tier.value = t
    }

    /** The note under an answer that was stopped, or whose page was closed while it was being written. */
    private fun stopped() = tr("已停止", "Stopped", "Interrotto")

    /** The last message (the answer being written) changed. */
    private fun updateAnswer(f: (ChatMessage) -> ChatMessage) = _chat.update { list ->
        if (list.isEmpty() || list.last().fromUser) list else list.dropLast(1) + f(list.last())
    }

    /** Asks [text]; the answer appears below it as it is written (sendChat). */
    fun send(text: String): Boolean {
        val q = text.trim()
        if (q.isEmpty() || _busy.value) return false
        val asked = chatToSend(_chat.value, q)
        _chat.value = _chat.value + ChatMessage(ChatMessage.USER, q) + ChatMessage(ChatMessage.ASSISTANT, "")
        _busy.value = true
        val stop = CoachApi.Abort().also { abort = it }
        val tier = _tier.value
        asking = viewModelScope.launch {
            var soFar = ""
            try {
                val answer = ai.ask(
                    CoachTasks.chat(chatTurns(asked), tier, LocalDate.now()),
                    onText = { t -> soFar = t; updateAnswer { it.copy(content = t) } },
                    abort = stop,
                )
                updateAnswer { it.copy(content = answer) }
            } catch (e: CancellationException) { // the page was closed
                updateAnswer { it.copy(note = stopped()) }
                throw e
            } catch (e: CoachApi.CoachError) {
                val content = if (e.code == "refused") "" else soFar
                updateAnswer {
                    when (e.code) {
                        "cancelled" -> it.copy(content = content, note = stopped())
                        else -> it.copy(content = content, note = CoachApi.message(e), err = content.isEmpty(), limit = e.atLimit)
                    }
                }
            } finally {
                _busy.value = false
                if (abort === stop) abort = null
                withContext(NonCancellable + Dispatchers.IO) { store.save(_chat.value) }
            }
        }
        return true
    }

    override fun onCleared() {
        abort?.abort()
        planAbort?.abort()
    }

    /** 停止: the words so far stay, marked as stopped. */
    fun stop() {
        abort?.abort()
    }

    /** 清空对话. */
    fun clear() {
        abort?.abort()
        asking?.cancel()
        _busy.value = false
        _chat.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) { store.clear() }
    }

    /** Asks the AI for the next 7 days (genFitPlan); the preview shows it when it's done. */
    fun writePlan() {
        planAbort?.abort()
        planning?.cancel()
        val stop = CoachApi.Abort().also { planAbort = it }
        _plan.value = PlanDraft.Writing
        planning = viewModelScope.launch {
            val next = try {
                val names = withContext(Dispatchers.IO) { LianjiNames.load(getApplication()) }
                val days = ai.askJson(CoachTasks.plan(LocalDate.now()), abort = stop) { answer -> normFitPlans(answer, names).ifEmpty { null } }
                if (days.any { !it.restDay }) {
                    PlanDraft.Ready(days, withContext(Dispatchers.IO) { checkPlan(days, dao.coreSource(names), dao.exercisesById(), dao.plansById()) })
                } else {
                    PlanDraft.Failed(tr("AI 没有排出可以导入 App 的训练，再试一次。", "The AI planned nothing the app can use. Try again.", "L'IA non ha pianificato niente che l'app possa usare. Riprova."))
                }
            } catch (e: CoachApi.CoachError) {
                when (e.code) {
                    "cancelled" -> null
                    "invalid_json", "empty_completion" -> PlanDraft.Failed(tr("AI 返回的格式不对，再试一次。", "The AI's answer was in the wrong format. Try again.", "La risposta dell'IA era nel formato sbagliato. Riprova."))
                    else -> PlanDraft.Failed(CoachApi.message(e), e.atLimit)
                }
            }
            if (planAbort === stop) {
                planAbort = null
                _plan.value = next
            }
        }
    }

    /** Closes the plan dialog; a plan still being written is stopped. */
    fun closePlan() {
        planAbort?.abort()
        planAbort = null
        planning?.cancel()
        _plan.value = null
    }

    /** 放进计划: the plan's training days become plans on this phone (and sync to the web from there). */
    fun savePlan() {
        val draft = _plan.value as? PlanDraft.Ready ?: return
        viewModelScope.launch {
            val notice = try {
                val saved = withContext(Dispatchers.IO) {
                    val names = LianjiNames.load(getApplication())
                    dao.savePlans(fitPlanFile(draft.days, names), names)
                }
                SyncManager.requestSync(2_000)
                _plan.value = null
                Notice(plansSaved(saved.plans.size), toPlans = true)
            } catch (e: PlanSaveBlocked) {
                Notice(tr("正在训练中：结束这次训练后再放进计划。", "You're in a workout: finish it first, then add the plan.", "Sei in un allenamento: prima terminalo, poi aggiungi la scheda."))
            }
            _messages.tryEmit(notice)
        }
    }
}
