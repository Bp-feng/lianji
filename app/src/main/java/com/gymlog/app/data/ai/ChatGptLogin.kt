package com.gymlog.app.data.ai

import android.content.Context
import android.content.Intent
import com.gymlog.app.MainActivity
import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.service.ChatGptSignInService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * The sign-in to ChatGPT that is going on, if there is one: one for the whole app, since it is the browser's turn while
 * the app is out of sight. [ChatGptSignInService] keeps the app going there.
 */
object ChatGptLogin {
    sealed interface State {
        /** Nothing going on: the outcome of a sign-in is in [AiState]. */
        data object Idle : State

        /** OpenAI's page is in the browser, or can be opened there again at [url]. */
        data class Waiting(val url: String) : State

        /** The browser has come back; the rest is between the app and OpenAI. */
        data object Finishing : State

        data class Failed(val error: CoachError) : State

        val going: Boolean get() = this is Waiting || this is Finishing
    }

    private val current = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = current.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** Begins a sign-in and returns the page for the browser to open, or null when that failed already. [anew]: see [ChatGptAccount.signIn]. */
    suspend fun start(context: Context, anew: Boolean = false): String? {
        val app = context.applicationContext
        val page = CompletableDeferred<String?>()
        synchronized(this) {
            job?.cancel()
            job = scope.launch { signIn(app, anew, page) }
        }
        return page.await()
    }

    private suspend fun signIn(app: Context, anew: Boolean, page: CompletableDeferred<String?>) {
        try {
            ChatGptAccount.of(app).signIn(
                anew,
                open = { url ->
                    show(State.Waiting(url))
                    ChatGptSignInService.start(app)
                    page.complete(url)
                },
                back = {
                    show(State.Finishing)
                    // Allowed while the browser's page lies over the app. If not, the page has a link that leads back.
                    runCatching { app.startActivity(openApp(app)) }
                },
            )
            show(State.Idle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            show(State.Failed(e as? CoachError ?: CoachError("chatgpt_not_signed_in", e.toString(), AiProvider.CHATGPT.label)))
        } finally {
            page.complete(null)
        }
    }

    /** Not from a sign-in that has been given up, or that another has taken the place of. */
    private suspend fun show(s: State) {
        val from = currentCoroutineContext().job
        synchronized(this) { if (job === from) current.value = s }
    }

    /** Ends the wait: the user gave up, or there is no browser ([error]). Also puts away the error of the last one. */
    fun cancel(error: CoachError? = null) = synchronized(this) {
        job?.cancel()
        job = null
        current.value = error?.let { State.Failed(it) } ?: State.Idle
    }

    /** Brings the app to the front as it was, and closes the browser's page if that lies over it. */
    internal fun openApp(context: Context): Intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}
