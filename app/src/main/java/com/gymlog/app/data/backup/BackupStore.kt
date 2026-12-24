package com.gymlog.app.data.backup

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Whole-database access for backup and restore. Implemented by [BackupDao]. */
interface BackupStore {
    suspend fun readAll(): BackupData

    /**
     * Atomically replaces all data; on any failure nothing changes. Throws
     * [BackupException.WorkoutInProgress] if a workout is in progress when the replace starts.
     */
    suspend fun replaceAll(data: BackupData)

    suspend fun countSessions(): Int

    suspend fun hasWorkoutInProgress(): Boolean
}

/**
 * The UI reads the visible database. Only the detached copy may receive a restore. The same lock
 * serializes login, sync and restore, including the final switch after the Room transaction commits.
 */
internal class OfflineBackupStore(
    private val source: BackupStore,
    private val lock: Mutex,
    private val current: () -> Boolean,
    private val destination: () -> BackupStore,
    private val activate: () -> Unit,
) : BackupStore by source {
    override suspend fun replaceAll(data: BackupData) = lock.withLock {
        if (!current()) throw BackupException.DataChanged()
        if (source.hasWorkoutInProgress()) throw BackupException.WorkoutInProgress()
        val target = destination()
        if (target.hasWorkoutInProgress()) throw BackupException.WorkoutInProgress()
        target.replaceAll(data.withLocalDefaults(source.readAll()))
        activate()
    }
}
