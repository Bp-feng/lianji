package com.gymlog.app.data.backup

import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.lianji.BodyLog
import com.gymlog.app.data.lianji.Profile
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

class OfflineRestoreTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val recent = sampleBackupData().let { sample ->
        sample.copy(
            sessions = sample.sessions.map { it.copy(status = SessionStatus.COMPLETED) },
            lianji = LianjiBackup(
                emptyList(), listOf(BodyLog(today, steps = 1234, modifiedAt = 300L, dirty = true)),
                Profile(goal = "local", modifiedAt = 200L, dirty = false), emptyList(),
            ),
        )
    }
    private val old = recent.copy(
        sessions = emptyList(), sets = emptyList(),
        lianji = LianjiBackup(emptyList(), emptyList(), Profile(goal = "old", modifiedAt = 0, dirty = true), emptyList()),
    )
    private val original = MemoryStore(recent)
    private val copy = MemoryStore(old)
    private val lock = Mutex()
    private var current = true
    private var activated = false
    private val service = BackupService(
        OfflineBackupStore(original, lock, { current }, { copy }) {
            assertEquals(1, copy.writes)
            activated = true
        },
        onDataReplaced = {},
    )

    @Test
    fun `old file writes only to the copy and preserves newer sessions profile and pending body logs`() = runBlocking {
        val preview = service.preview(BackupCodec.encode(old, Instant.EPOCH, "1"))
        assertEquals(2, preview.deviceWorkouts)
        assertEquals(0, preview.fileWorkouts)
        assertEquals(0, copy.writes)
        service.import(preview)
        assertTrue(activated)
        assertEquals(0, original.writes)
        assertEquals(recent, original.data)
        assertTrue(copy.data.sessions.isEmpty())
        assertTrue(copy.data.lianji!!.bodyLogs.isEmpty())
        assertEquals("old", copy.data.lianji!!.profile!!.goal)
    }

    @Test
    fun `legacy import fills missing data from the currently visible records`() = runBlocking {
        val legacy = javaClass.getResource("/backup-v1.json")!!.readText()
        service.import(service.preview(legacy))
        assertEquals(recent.lianji, copy.data.lianji)
        assertEquals(0, original.writes)
    }

    @Test
    fun `switch during preview prevents a delayed restore even when sync holds the lock`() = runBlocking {
        val preview = service.preview(BackupCodec.encode(old, Instant.EPOCH, "1"))
        lock.lock()
        val pending = launch(start = CoroutineStart.UNDISPATCHED) {
            assertTrue(runCatching { service.import(preview) }.exceptionOrNull() is BackupException.DataChanged)
        }
        assertFalse(pending.isCompleted)
        current = false
        lock.unlock()
        pending.join()
        assertFalse(activated)
        assertEquals(0, original.writes + copy.writes)
    }

    @Test
    fun `failed transaction and active workout never switch the visible database`() = runBlocking {
        val preview = service.preview(BackupCodec.encode(recent, Instant.EPOCH, "1"))
        copy.busy = true
        assertTrue(runCatching { service.import(preview) }.exceptionOrNull() is BackupException.WorkoutInProgress)
        copy.busy = false
        copy.failWrite = true
        assertTrue(runCatching { service.import(preview) }.exceptionOrNull() is IOException)
        assertFalse(activated)
        assertEquals(recent, original.data)
        assertEquals(old, copy.data)
        assertEquals(0, original.writes + copy.writes)
    }

    private class MemoryStore(var data: BackupData) : BackupStore {
        var writes = 0
        var busy = false
        var failWrite = false
        override suspend fun readAll() = data
        override suspend fun countSessions() = data.sessions.size
        override suspend fun hasWorkoutInProgress() = busy
        override suspend fun replaceAll(data: BackupData) {
            if (failWrite) throw IOException("disk")
            writes++
            this.data = data
        }
    }
}
