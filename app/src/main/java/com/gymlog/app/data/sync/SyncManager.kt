package com.gymlog.app.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import androidx.room.InvalidationTracker
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.ai.AiState
import com.gymlog.app.data.backup.BackupException
import com.gymlog.app.data.backup.BackupStore
import com.gymlog.app.data.backup.OfflineBackupStore
import com.gymlog.app.data.lianji.BodyWeights
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
    val dataKey: String = "",
    val inRestore: Boolean = false,
    val hasRestore: Boolean = false,
    val canOpenUnlinked: Boolean = false,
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

    @Volatile private var initialized = false
    private class Binding(val store: SyncStore, val db: GymLogDatabase)
    @Volatile private lateinit var active: Binding
    private val store get() = active.store
    private val db get() = active.db
    private var observer: InvalidationTracker.Observer? = null
    private lateinit var app: Context
    private val api = SupabaseApi()
    private var delayed: Job? = null

    /** Select local files even on offline builds. Only the original can have a cloud session. */
    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            app = context.applicationContext
            val initial = SyncStore(app).let { if (SyncConfig.enabled) it.useServer(SyncConfig.URL) else it }
            bind(initial, GymLogDatabase.forSpace(app, initial.space))
            initialized = true
            if (!SyncConfig.enabled) return
            runCatching {
                app.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            if (_status.value.pending > 0 || _status.value.error is SyncError.Offline) requestSync(2_000)
                        }
                    },
                )
            }
            scope.launch { mutex.withLock { refreshStatus(running = false) } }
        }
    }

    // Called at startup or with mutex held. Invalidation callbacks and queued jobs retain
    // their binding, so a late callback can never start a sync on behalf of the next account.
    @Synchronized
    private fun bind(next: SyncStore, target: GymLogDatabase) {
        check(next.space.databaseName == target.storageName)
        if (initialized) {
            delayed?.cancel()
            observer?.let { db.invalidationTracker.removeObserver(it) }
        }
        val binding = Binding(next, target)
        active = binding
        val online = SyncConfig.enabled && !next.space.restored
        val session = if (online) next.session else null
        if (initialized) AiState.refresh(app)
        _status.value = SyncStatus(
            signedIn = session != null, email = session?.email ?: next.lastEmail,
            lastSyncAt = if (online) next.lastSyncAt else null,
            dataKey = next.space.suffix, inRestore = next.space.restored, hasRestore = next.hasRestore,
            canOpenUnlinked = next.canOpenUnlinked,
        )
        observer = null
        if (!online) return
        val watcher = object : InvalidationTracker.Observer(
            arrayOf("exercises", "workouts", "workout_exercises", "workout_sessions", "exercise_sets",
                "meal_items", "coach_notes", "body_logs", "profile"),
        ) {
            override fun onInvalidated(tables: Set<String>) {
                scope.launch {
                    mutex.withLock {
                        if (binding !== active) return@withLock
                        refreshStatus(running = false)
                        if (db.workoutSessionDao().getInProgressSession() == null) requestSync(CHANGE_DELAY_MS)
                    }
                }
            }
        }
        observer = watcher
        target.invalidationTracker.addObserver(watcher)
    }

    fun requestSync(delayMs: Long = 0) {
        if (!initialized || !SyncConfig.enabled) return
        val binding = active
        if (binding.store.session == null) return
        synchronized(this) {
            if (binding !== active) return
            delayed?.cancel()
            delayed = scope.launch {
                delay(delayMs)
                scope.launch { runSync(binding) }
            }
        }
    }

    /**
     * Before an AI request, which reads the cloud: sends the changes still waiting (they would
     * otherwise go [CHANGE_DELAY_MS] after they were made), so the coach sees the latest. Waits at
     * most [timeoutMs]; the sync itself goes on if it takes longer. Never fails.
     */
    suspend fun pushPending(dataKey: String, timeoutMs: Long = 8_000) {
        if (!initialized || !SyncConfig.enabled || _status.value.pending == 0) return
        val binding = active
        if (dataKey != binding.store.space.suffix || binding.store.session == null) return
        val job = scope.launch { runSync(binding) }
        withTimeoutOrNull(timeoutMs) { job.join() }
    }

    private suspend fun runSync(binding: Binding) = mutex.withLock {
        if (active !== binding || store.session == null || !SyncConfig.enabled) return@withLock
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
    }

    /**
     * The session for the AI requests (the coach function), with at least two minutes left: refreshed and saved
     * here when it's about to run out, because a refresh token works only once and the app is
     * its only owner. Null when signed out (or when the refresh says the session is gone).
     */
    suspend fun freshSession(dataKey: String): AuthSession? = withContext(Dispatchers.IO) {
        if (!initialized || !SyncConfig.enabled) return@withContext null
        val binding = active
        if (dataKey != binding.store.space.suffix) return@withContext null
        fun usable(s: AuthSession?) = s != null && s.expiresAt - System.currentTimeMillis() / 1000 > 120
        binding.store.session?.let { if (usable(it)) return@withContext it }
        mutex.withLock {
            if (binding !== active) return@withLock null
            val s = store.session ?: return@withLock null
            if (usable(s)) return@withLock s
            try {
                api.refresh(s.refreshToken).also { store.session = it }
            } catch (e: SyncError.SessionExpired) {
                store.session = null
                refreshStatus(running = false)
                null
            } catch (e: Exception) {
                // Offline or a server hiccup: the old token may still have a little time left.
                s.takeIf { it.expiresAt > System.currentTimeMillis() / 1000 }
            }
        }
    }

    private suspend fun refreshStatus(
        running: Boolean = mutex.isLocked,
        error: Throwable? = _status.value.error,
        rejected: Int = _status.value.rejected,
    ) {
        if (!initialized || !SyncConfig.enabled || store.space.restored) return
        val session = store.session
        val pending = runCatching { db.syncDao().pendingCount() }.getOrDefault(0)
        _status.value = _status.value.copy(
            signedIn = session != null,
            email = session?.email ?: store.lastEmail,
            canOpenUnlinked = store.canOpenUnlinked,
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

    private suspend fun accept(session: AuthSession) {
        val next = store.spaceFor(session)
        if (next.home != store.space.home && db.backupDao().hasWorkoutInProgress()) throw SyncError.ActiveWorkout()
        val target = GymLogDatabase.forSpace(app, next)
        // Open and validate the database before committing the new identity.
        target.backupDao().countSessions()
        bind(store.login(session), target)
        requestSync()
    }

    suspend fun signIn(email: String, password: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(SyncConfig.enabled && !store.space.restored && store.session == null)
            accept(api.signIn(email, password))
        }
    }

    suspend fun signUp(email: String, password: String): SignUpResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(SyncConfig.enabled && !store.space.restored && store.session == null)
            val session = api.signUp(email, password) ?: return@withLock SignUpResult.CONFIRM_EMAIL
            accept(session)
            SignUpResult.SIGNED_IN
        }
    }

    /** Local data, its owner and pending changes stay on the phone. */
    suspend fun signOut() = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.session?.let { api.signOut(it.accessToken) }
            store.session = null
            refreshStatus(running = false, error = null, rejected = 0)
        }
    }

    /** The data stay on the phone, and go to the next new account that signs in here. */
    suspend fun deleteAccount() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val s = store.session ?: throw NotSignedIn()
            val auth = if (s.expiresAt - System.currentTimeMillis() / 1000 > 60) s else api.refresh(s.refreshToken)
            check(store.space.accepts(auth.userId))
            api.deleteMyAccount(auth.accessToken)
            store.release()
            refreshStatus(running = false, error = null, rejected = 0)
        }
    }

    /** Records no account can open: a deleted one's, or an old installation's with no surviving user ID. */
    suspend fun openUnlinked() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = checkNotNull(store.unlinked)
            if (db.backupDao().hasWorkoutInProgress()) throw SyncError.ActiveWorkout()
            val target = GymLogDatabase.forSpace(app, next)
            target.backupDao().countSessions()
            bind(store.openUnlinked(), target)
        }
    }

    /** Export and preview the visible data. A confirmed import only ever writes the offline database. */
    internal fun backupStore(): BackupStore {
        val binding = active
        val copySpace = binding.store.space.copy(restored = true)
        val copy by lazy { GymLogDatabase.forSpace(app, copySpace) }
        return OfflineBackupStore(
            source = binding.db.backupDao(),
            lock = mutex,
            current = { binding === active },
            destination = { copy.backupDao() },
            activate = {
                if (!store.space.restored) bind(store.selectRestore(open = true, newlyImported = true), copy)
            },
        )
    }

    /** No database is copied back. Resume the original session only after leaving the copy. */
    suspend fun showRestore(open: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (store.space.restored == open) return@withLock
            if (!store.hasRestore) throw BackupException.DataChanged()
            if (db.backupDao().hasWorkoutInProgress()) throw BackupException.WorkoutInProgress()
            val target = GymLogDatabase.forSpace(app, store.space.copy(restored = open))
            target.backupDao().countSessions()
            bind(store.selectRestore(open), target)
            if (!open) requestSync()
        }
    }
}
