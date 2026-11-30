package com.gymlog.app.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import androidx.room.InvalidationTracker
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.lianji.BodyWeights
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the settings screen shows about the account and sync. */
data class SyncStatus(
    val signedIn: Boolean = false,
    val email: String? = null,
    val running: Boolean = false,
    val lastSyncAt: Long? = null,
    /** The last sync's failure, or null if it worked. */
    val error: Throwable? = null,
    /** Rows that failed the server's checks last time; they stay due. */
    val rejected: Int = 0,
    /** Local changes not on the server yet (a workout in progress counts once it's finished). */
    val pending: Int = 0,
)

/** Result of signing up. */
enum class SignUpResult { SIGNED_IN, CONFIRM_EMAIL }

/**
 * When to sync, and the account actions. Sync runs in the app's process: on opening the app,
 * shortly after changes (not during a workout: finishing it triggers one), when the network
 * comes back, and from the settings screen. Off entirely until the user signs in.
 */
object SyncManager {
    private const val CHANGE_DELAY_MS = 20_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()
    private val _synced = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Fires after each sync that worked, so the embedded web pages can re-read the cloud. */
    val synced: SharedFlow<Unit> = _synced

    @Volatile private var initialized = false
    private lateinit var db: GymLogDatabase
    private lateinit var store: SyncStore
    private lateinit var app: Context
    private val api = SupabaseApi()
    private var delayed: Job? = null

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            app = context.applicationContext
            db = GymLogDatabase.getDatabase(app)
            store = SyncStore(app)
            initialized = true
            db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(
                arrayOf(
                    "exercises", "workouts", "workout_exercises", "workout_sessions", "exercise_sets",
                    "meal_items", "coach_notes", "body_logs", "profile",
                ),
            ) {
                override fun onInvalidated(tables: Set<String>) {
                    scope.launch {
                        refreshStatus()
                        if (db.workoutSessionDao().getInProgressSession() == null) requestSync(CHANGE_DELAY_MS)
                    }
                }
            })
            runCatching {
                app.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            if (_status.value.pending > 0 || _status.value.error is SyncError.Offline) requestSync(2_000)
                        }
                    },
                )
            }
            scope.launch { refreshStatus() }
        }
    }

    /** Sync after [delayMs], replacing a sync already waiting. Does nothing when signed out. */
    fun requestSync(delayMs: Long = 0) {
        if (!initialized || store.session == null) return
        synchronized(this) {
            delayed?.cancel()
            delayed = scope.launch {
                delay(delayMs)
                // Outside the cancellable job: a later request must not cut a running sync short.
                scope.launch { runSync() }
            }
        }
    }

    /**
     * Before an AI request, which reads the cloud: sends the changes still waiting (they would
     * otherwise go [CHANGE_DELAY_MS] after they were made), so the coach sees the latest. Waits at
     * most [timeoutMs]; the sync itself goes on if it takes longer. Never fails.
     */
    suspend fun pushPending(timeoutMs: Long = 8_000) {
        if (!initialized || store.session == null || _status.value.pending == 0) return
        val job = scope.launch { runSync() }
        withTimeoutOrNull(timeoutMs) { job.join() }
    }

    private suspend fun runSync() = mutex.withLock {
        if (store.session == null) return@withLock
        _status.update { it.copy(running = true) }
        val outcome = runCatching {
            // A weight typed in Settings before version 13 and never synced: into the body log first.
            BodyWeights.moveLegacyOnce(app)
            SyncEngine(db, api, store).sync()
        }
        outcome.onSuccess {
            store.lastSyncAt = System.currentTimeMillis()
            store.lastError = null
            val counts = runCatching { db.lianjiDao().counts() }.getOrDefault("?")
            Log.i("LianjiSync", "pulled ${it.pulled}, pushed ${it.pushed}, rejected ${it.rejected}; $counts")
        }
        outcome.onFailure { store.lastError = it.message }
        refreshStatus(running = false, error = outcome.exceptionOrNull(), rejected = outcome.getOrNull()?.rejected ?: 0)
        if (outcome.isSuccess) _synced.tryEmit(Unit)
    }

    /**
     * The session for the embedded web pages, with at least two minutes left: refreshed and saved
     * here when it's about to run out, because a refresh token works only once and the app is
     * its only owner. Null when signed out (or when the refresh says the session is gone).
     */
    suspend fun freshSession(): AuthSession? = withContext(Dispatchers.IO) {
        if (!initialized) return@withContext null
        fun usable(s: AuthSession?) = s != null && s.expiresAt - System.currentTimeMillis() / 1000 > 120
        store.session?.let { if (usable(it)) return@withContext it }
        val out = mutex.withLock {
            val s = store.session ?: return@withLock null
            if (usable(s)) return@withLock s
            try {
                api.refresh(s.refreshToken).also { store.session = it }
            } catch (e: SyncError.SessionExpired) {
                store.session = null
                null
            } catch (e: Exception) {
                // Offline or a server hiccup: the old token may still have a little time left.
                s.takeIf { it.expiresAt > System.currentTimeMillis() / 1000 }
            }
        }
        if (out == null) refreshStatus()
        out
    }

    private suspend fun refreshStatus(
        running: Boolean = mutex.isLocked,
        error: Throwable? = _status.value.error,
        rejected: Int = _status.value.rejected,
    ) {
        if (!initialized) return
        val session = store.session
        val pending = runCatching { db.syncDao().pendingCount() }.getOrDefault(0)
        _status.value = SyncStatus(
            signedIn = session != null,
            email = session?.email ?: store.lastEmail,
            running = running,
            lastSyncAt = store.lastSyncAt,
            // Signed out, the only error worth showing is why: the session ran out.
            error = if (session == null) error as? SyncError.SessionExpired else error,
            rejected = rejected,
            pending = pending,
        )
    }

    val lastEmail: String? get() = if (initialized) store.lastEmail else null

    // --- account actions (call from a coroutine; they switch to IO themselves) ---

    suspend fun signIn(email: String, password: String) = withContext(Dispatchers.IO) {
        store.session = api.signIn(email, password)
        refreshStatus(error = null, rejected = 0)
        requestSync()
    }

    suspend fun signUp(email: String, password: String): SignUpResult = withContext(Dispatchers.IO) {
        val session = api.signUp(email, password)
        if (session == null) {
            SignUpResult.CONFIRM_EMAIL
        } else {
            store.session = session
            refreshStatus(error = null, rejected = 0)
            requestSync()
            SignUpResult.SIGNED_IN
        }
    }

    /** Local data stays on the phone. */
    suspend fun signOut() = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.session?.let { api.signOut(it.accessToken) }
            store.session = null
        }
        refreshStatus(error = null, rejected = 0)
    }

    /** Deletes the account and everything stored with it on the server; local data stays. */
    suspend fun deleteAccount() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val s = store.session ?: throw NotSignedIn()
            val token = if (s.expiresAt - System.currentTimeMillis() / 1000 > 60) s.accessToken else api.refresh(s.refreshToken).accessToken
            api.deleteMyAccount(token)
            store.session = null
            store.resetSyncState()
            store.syncedUserId = null
            db.syncDao().markEverythingForUpload()
            db.syncDao().clearAllTombstones()
        }
        refreshStatus(error = null, rejected = 0)
    }
}
