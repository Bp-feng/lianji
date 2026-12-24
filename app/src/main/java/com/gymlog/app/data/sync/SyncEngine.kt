package com.gymlog.app.data.sync

import androidx.room.withTransaction
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.SessionStatus
import com.gymlog.app.data.lianji.BodyLog
import kotlinx.serialization.json.JsonObject
import java.time.OffsetDateTime

/** Bump when sessions or sets start keeping more of the server's columns (12: notes and RPE). */
const val COLUMNS_VERSION = 14

/** The server tables whose rows carry no id: one row per (user, day), and one per user. */
const val BODY_LOGS = "body_logs"
const val PROFILES = "profiles"

class NotSignedIn : Exception("not signed in")

data class SyncReport(val pulled: Int, val pushed: Int, val rejected: Int)

/**
 * One sync: pull what changed on the server since last time, then push local changes.
 * Pulling first lets last-writer-wins settle conflicts before anything is sent; the server
 * also refuses a write older than what it has (supabase/migrations). Blocking network calls:
 * run on Dispatchers.IO, one sync at a time ([SyncManager]).
 *
 * Most tables sync through `sync_ids` ([SyncTable]). 练迹's body log and the profile have no row
 * id on the server, so their rows keep their own state and sync separately, by the same rules.
 */
class SyncEngine(
    private val db: GymLogDatabase,
    private val api: SupabaseApi,
    private val store: SyncStore,
) {
    private val dao = db.syncDao()
    private var pulled = 0

    suspend fun sync(): SyncReport {
        val session = store.session ?: throw NotSignedIn()
        // A database's upload flags, deletions and cursors stay with it, and with its account.
        check(store.space.accepts(session.userId) && db.storageName == store.space.databaseName)
        if (store.cloudOwner != session.userId) {
            // Taken over from an account that is gone ([SyncStore.spaceFor]): everything uploads afresh.
            dao.markEverythingForUpload()
            store.cloudOwner = session.userId
        }
        if (store.columnsVersion < COLUMNS_VERSION) {
            // Columns added since this phone last pulled (12: notes and RPE; 14: a session's title and
            // source): pull sessions and sets again (see SyncSchema.refetchSessionsAndSets, migration13to14).
            store.clearCursor(SyncTable.SESSIONS.server)
            store.clearCursor(SyncTable.SETS.server)
        }
        pulled = 0
        for (t in SyncTable.entries) pullRows(t.server, "id") { applyRow(t, it) }
        pullRows(BODY_LOGS, "date", ::applyBodyLog)
        pullProfile()
        var (pushed, rejected) = push()
        pushBodyLogs(session.userId).let { pushed += it.first; rejected += it.second }
        pushProfile(session.userId).let { pushed += it.first; rejected += it.second }
        store.firstSyncDone = true
        store.columnsVersion = COLUMNS_VERSION
        return SyncReport(pulled, pushed, rejected)
    }

    // --- tokens ---

    private fun currentSession(): AuthSession {
        val s = store.session ?: throw NotSignedIn()
        return if (s.expiresAt - System.currentTimeMillis() / 1000 > 60) s else refresh(s)
    }

    private fun refresh(s: AuthSession): AuthSession = try {
        api.refresh(s.refreshToken).also { store.session = it }
    } catch (e: SyncError.SessionExpired) {
        store.session = null // signed out elsewhere or too long ago: sign in again
        throw e
    }

    private fun <T> authed(block: (String) -> T): T {
        val s = currentSession()
        return try {
            block(s.accessToken)
        } catch (_: SyncError.SessionExpired) {
            block(refresh(s).accessToken)
        }
    }

    // --- pull ---

    /**
     * Pages through [server]'s rows changed since the saved cursor, oldest first, applying each
     * with [applyOne] (false: its parent isn't here yet, try again next sync). [key] breaks ties
     * between rows with the same server time.
     */
    private suspend fun pullRows(server: String, key: String, applyOne: suspend (JsonObject) -> Boolean) {
        val saved = store.cursor(server)
        // Start a little before the cursor: a write that committed late can carry an earlier
        // server time. Re-applying a row is harmless.
        var since = saved?.first?.let { overlap(it) } ?: EPOCH
        var afterKey: String? = null
        var stuck = false
        while (true) {
            val rows = authed { api.changedSince(server, since, afterKey, PAGE, it, key) }
            if (rows.isEmpty()) break
            var lastGood: Pair<String, String>? = null
            db.withTransaction {
                dao.setApplying(true)
                try {
                    for (row in rows) {
                        if (!applyOne(row)) stuck = true
                        val ts = SyncRows.serverUpdatedAt(row)
                        val k = SyncRows.ref(row, key)
                        // The cursor stops before the first row that couldn't be applied yet.
                        if (!stuck && ts != null && k != null) lastGood = ts to k
                    }
                } finally {
                    dao.setApplying(false)
                }
            }
            lastGood?.let { store.setCursor(server, it.first, it.second) }
            if (rows.size < PAGE) break
            val last = rows.last()
            since = SyncRows.serverUpdatedAt(last) ?: break
            afterKey = SyncRows.ref(last, key)
        }
    }

    /** False when the row's parent isn't here yet; it is tried again next sync. */
    private suspend fun applyRow(t: SyncTable, row: JsonObject): Boolean {
        val uid = SyncRows.uid(row) ?: return true
        val remoteAt = SyncRows.modifiedAt(row)
        val deleted = SyncRows.deleted(row)
        var local = dao.byUid(uid)
        if (local != null && local.tbl != t.local) return true
        if (local == null && !deleted && !store.firstSyncDone) local = adoptMatching(t, row, uid)
        val deletedHereAt = if (local == null) dao.tombstoneAt(t.local, uid) else null
        return when (pullAction(local, remoteAt, deleted, deletedHereAt)) {
            PullAction.NOTHING, PullAction.KEEP_LOCAL -> true
            PullAction.DELETE_LOCAL -> {
                deleteLocal(t, local!!.localId)
                pulled++
                true
            }
            PullAction.UPDATE_LOCAL -> writeLocal(t, row, local!!.localId, uid, remoteAt)
            PullAction.INSERT_LOCAL -> {
                // Changed elsewhere after this phone deleted it: it stays, so don't send the deletion.
                if (deletedHereAt != null) dao.clearTombstones(t.local, listOf(uid))
                writeLocal(t, row, null, uid, remoteAt)
            }
        }
    }

    /** One day of the body log, newer wins (a deletion included). */
    private suspend fun applyBodyLog(row: JsonObject): Boolean {
        val remote = SyncRows.toBodyLog(row) ?: return true
        val local = dao.bodyLog(remote.date)
        when (pullAction(local?.dirty, local?.modifiedAt ?: 0L, remote.modifiedAt, SyncRows.deleted(row))) {
            PullAction.NOTHING, PullAction.KEEP_LOCAL -> Unit
            PullAction.DELETE_LOCAL -> {
                dao.deleteBodyLog(remote.date)
                pulled++
            }
            PullAction.UPDATE_LOCAL, PullAction.INSERT_LOCAL -> {
                dao.putBodyLog(remote)
                pulled++
            }
        }
        return true
    }

    /** The one profiles row, read whole every sync (it is tiny). */
    private suspend fun pullProfile() {
        val row = authed { api.select(PROFILES, "select=*&limit=1", it) }.firstOrNull() ?: return
        val local = dao.profile()
        when (pullAction(local?.dirty, local?.modifiedAt ?: 0L, SyncRows.modifiedAt(row), SyncRows.deleted(row))) {
            PullAction.NOTHING, PullAction.KEEP_LOCAL -> Unit
            PullAction.DELETE_LOCAL -> {
                dao.deleteProfile()
                pulled++
            }
            PullAction.UPDATE_LOCAL, PullAction.INSERT_LOCAL -> {
                dao.putProfile(SyncRows.toProfile(row))
                pulled++
            }
        }
    }

    /** First sync: give a matching local exercise or plan the server's id instead of adding a duplicate. */
    private suspend fun adoptMatching(t: SyncTable, row: JsonObject, uid: String): SyncId? {
        val candidates = when (t) {
            SyncTable.EXERCISES, SyncTable.PLANS -> dao.neverSynced(t.local)
            else -> return null
        }
        if (candidates.isEmpty()) return null
        val ids = candidates.associateBy { it.localId }
        val matchId = when (t) {
            SyncTable.EXERCISES -> {
                val remote = SyncRows.toExercise(row, 0) ?: return null
                matchExercise(remote, dao.exercises(ids.keys.toList()))?.id
            }
            else -> {
                val remote = SyncRows.toWorkout(row, 0) ?: return null
                matchWorkout(remote, dao.workouts(ids.keys.toList()))?.id
            }
        } ?: return null
        val adopted = ids.getValue(matchId).copy(uid = uid, remote = true)
        dao.putId(adopted)
        return adopted
    }

    private suspend fun localIdOf(t: SyncTable, uid: String?): Long? =
        uid?.let { dao.byUid(it) }?.takeIf { it.tbl == t.local }?.localId

    private suspend fun writeLocal(t: SyncTable, row: JsonObject, localId: Long?, uid: String, remoteAt: Long): Boolean {
        val id: Long = when (t) {
            SyncTable.EXERCISES -> {
                val e = SyncRows.toExercise(row, localId ?: 0) ?: return true
                if (localId == null) dao.insertExercise(e) else localId.also { dao.updateExercise(e) }
            }
            SyncTable.PLANS -> {
                val w = SyncRows.toWorkout(row, localId ?: 0) ?: return true
                if (localId == null) dao.insertWorkout(w) else localId.also { dao.updateWorkout(w) }
            }
            SyncTable.PLAN_ITEMS -> {
                val plan = localIdOf(SyncTable.PLANS, SyncRows.ref(row, "plan_id")) ?: return false
                val ex = localIdOf(SyncTable.EXERCISES, SyncRows.ref(row, "exercise_id")) ?: return false
                val we = SyncRows.toWorkoutExercise(row, localId ?: 0, plan, ex)
                if (localId == null) dao.insertWorkoutExercise(we) else localId.also { dao.updateWorkoutExercise(we) }
            }
            SyncTable.SESSIONS -> {
                // A plan that is gone just leaves the workout without one, as deleting it here would.
                val plan = localIdOf(SyncTable.PLANS, SyncRows.ref(row, "plan_id"))
                if (localId != null && dao.session(localId)?.status == SessionStatus.IN_PROGRESS) return true
                val s = SyncRows.toSession(row, localId ?: 0, plan) ?: return true
                if (localId == null) dao.insertSession(s) else localId.also { dao.updateSession(s) }
            }
            SyncTable.SETS -> {
                val session = localIdOf(SyncTable.SESSIONS, SyncRows.ref(row, "session_id")) ?: return false
                val ex = localIdOf(SyncTable.EXERCISES, SyncRows.ref(row, "exercise_id")) ?: return false
                if (dao.session(session)?.status == SessionStatus.IN_PROGRESS) return true
                val s = SyncRows.toSet(row, localId ?: 0, session, ex)
                if (localId == null) dao.insertSet(s) else localId.also { dao.updateSet(s) }
            }
            SyncTable.MEALS -> {
                val m = SyncRows.toMeal(row, localId ?: 0) ?: return true
                if (localId == null) dao.insertMeal(m) else localId.also { dao.updateMeal(m) }
            }
            SyncTable.COACH_NOTES -> {
                val n = SyncRows.toCoachNote(row, localId ?: 0) ?: return true
                if (localId == null) dao.insertCoachNote(n) else localId.also { dao.updateCoachNote(n) }
            }
        }
        dao.putId(SyncId(t.local, id, uid, remoteAt, dirty = false, remote = true))
        pulled++
        return true
    }

    private suspend fun deleteLocal(t: SyncTable, localId: Long) = when (t) {
        SyncTable.EXERCISES -> dao.deleteExercise(localId)
        SyncTable.PLANS -> dao.deleteWorkout(localId)
        SyncTable.PLAN_ITEMS -> dao.deleteWorkoutExercise(localId)
        SyncTable.SESSIONS -> {
            // Never pull the rug from under the workout being done right now.
            if (dao.session(localId)?.status != SessionStatus.IN_PROGRESS) dao.deleteSession(localId) else Unit
        }
        SyncTable.SETS -> dao.deleteSet(localId)
        SyncTable.MEALS -> dao.deleteMeal(localId)
        SyncTable.COACH_NOTES -> dao.deleteCoachNote(localId)
    }

    // --- push ---

    /** (pushed, rejected). Rejected rows stay due and are reported; nothing else is blocked by them. */
    private suspend fun push(): Pair<Int, Int> {
        var pushed = 0
        var rejected = 0
        for (t in SyncTable.entries) {
            val due = dao.dirty(t.local)
            if (due.isEmpty()) continue
            val rows = mutableListOf<Pair<SyncId, JsonObject>>()
            for (chunk in due.chunked(CHUNK)) rows += buildRows(t, chunk)
            // The server takes only rows with the same columns in one request.
            for (batch in rows.groupBy { it.second.keys }.values.flatMap { it.chunked(BATCH) }) {
                val (ok, bad) = upload(batch, { authed { token -> api.upsert(t.server, it, token) } }, { it.second }) { (s, _) ->
                    dao.markPushed(s.tbl, s.localId, s.modifiedAt)
                }
                pushed += ok
                rejected += bad
            }
        }
        for ((tbl, list) in dao.tombstones().groupBy { it.tbl }) {
            val server = SyncTable.ofLocal(tbl)?.server ?: continue
            for (chunk in list.chunked(100)) {
                val uids = chunk.map { it.uid }
                authed { api.markDeleted(server, uids, chunk.maxOf { it.deletedAt }, it) }
                dao.clearTombstones(tbl, uids)
                pushed += chunk.size
            }
        }
        return pushed to rejected
    }

    /** Changed days, deletions included (sent as the row with deleted set, as the web page does). */
    private suspend fun pushBodyLogs(userId: String): Pair<Int, Int> {
        var pushed = 0
        var rejected = 0
        for (batch in dao.dirtyBodyLogs().chunked(BATCH)) {
            val (ok, bad) = upload(batch, { authed { token -> api.upsert(BODY_LOGS, it, token, "user_id,date") } },
                { SyncRows.bodyLog(it, userId) }) { b: BodyLog ->
                if (b.deleted) dao.dropPushedBodyLogDeletion(b.date, b.modifiedAt) else dao.markBodyLogPushed(b.date, b.modifiedAt)
            }
            pushed += ok
            rejected += bad
        }
        return pushed to rejected
    }

    private suspend fun pushProfile(userId: String): Pair<Int, Int> {
        val p = dao.profile()?.takeIf { it.dirty } ?: return 0 to 0
        return upload(listOf(p), { authed { token -> api.upsert(PROFILES, it, token, "user_id") } }, { SyncRows.profile(it, userId) }) {
            dao.markProfilePushed(it.modifiedAt)
        }
    }

    /** Parents are pushed first; a row whose parent the server doesn't have yet waits for the next sync. */
    private suspend fun parentUids(t: SyncTable, localIds: Collection<Long>): Map<Long, String> =
        if (localIds.isEmpty()) emptyMap()
        else localIds.distinct().chunked(CHUNK).flatMap { dao.byLocal(t.local, it) }
            .filter { it.remote }.associate { it.localId to it.uid }

    private suspend fun buildRows(t: SyncTable, ids: List<SyncId>): List<Pair<SyncId, JsonObject>> {
        val byLocal = ids.associateBy { it.localId }
        val keys = byLocal.keys.toList()
        val out = mutableListOf<Pair<SyncId, JsonObject>>()
        when (t) {
            SyncTable.EXERCISES -> dao.exercises(keys).forEach { e ->
                val s = byLocal.getValue(e.id)
                out += s to SyncRows.exercise(e, s.uid, s.modifiedAt)
            }
            SyncTable.PLANS -> dao.workouts(keys).forEach { w ->
                val s = byLocal.getValue(w.id)
                out += s to SyncRows.plan(w, s.uid, s.modifiedAt)
            }
            SyncTable.PLAN_ITEMS -> {
                val items = dao.workoutExercises(keys)
                val plans = parentUids(SyncTable.PLANS, items.map { it.workoutId })
                val exercises = parentUids(SyncTable.EXERCISES, items.map { it.exerciseId })
                items.forEach { we ->
                    val s = byLocal.getValue(we.id)
                    val p = plans[we.workoutId] ?: return@forEach
                    val e = exercises[we.exerciseId] ?: return@forEach
                    out += s to SyncRows.planItem(we, s.uid, p, e, s.modifiedAt)
                }
            }
            SyncTable.SESSIONS -> {
                val sessions = dao.sessions(keys)
                val plans = parentUids(SyncTable.PLANS, sessions.mapNotNull { it.workoutId })
                sessions.forEach { ws ->
                    val s = byLocal.getValue(ws.id)
                    // A plan the server doesn't know yet: wait, rather than send the workout without it.
                    val planUid = ws.workoutId?.let { plans[it] ?: return@forEach }
                    SyncRows.session(ws, s.uid, planUid, s.modifiedAt, s.remote)?.let { out += s to it }
                }
            }
            SyncTable.SETS -> {
                val sets = dao.sets(keys)
                val sessions = parentUids(SyncTable.SESSIONS, sets.map { it.sessionId })
                val exercises = parentUids(SyncTable.EXERCISES, sets.map { it.exerciseId })
                sets.forEach { es ->
                    val s = byLocal.getValue(es.id)
                    val sess = sessions[es.sessionId] ?: return@forEach // also: its workout is still in progress
                    val e = exercises[es.exerciseId] ?: return@forEach
                    out += s to SyncRows.set(es, s.uid, sess, e, s.modifiedAt)
                }
            }
            SyncTable.MEALS -> dao.meals(keys).forEach { m ->
                val s = byLocal.getValue(m.id)
                out += s to SyncRows.meal(m, s.uid, s.modifiedAt)
            }
            SyncTable.COACH_NOTES -> dao.coachNotes(keys).forEach { n ->
                val s = byLocal.getValue(n.id)
                out += s to SyncRows.coachNote(n, s.uid, s.modifiedAt)
            }
        }
        return out
    }

    /**
     * Sends [items] in one request; if the server refuses the batch, one by one, so one bad row
     * can't hold up the rest. [done] runs for each item the server took. (sent, refused)
     */
    private suspend fun <T> upload(
        items: List<T>,
        send: (List<JsonObject>) -> Unit,
        row: (T) -> JsonObject,
        done: suspend (T) -> Unit,
    ): Pair<Int, Int> {
        if (items.isEmpty()) return 0 to 0
        try {
            send(items.map(row))
            items.forEach { done(it) }
            return items.size to 0
        } catch (e: SyncError.Server) {
            if (e.code >= 500) throw e
        }
        var ok = 0
        var bad = 0
        for (item in items) {
            try {
                send(listOf(row(item)))
                done(item)
                ok++
            } catch (e: SyncError.Server) {
                if (e.code >= 500) throw e
                bad++
            }
        }
        return ok to bad
    }

    private companion object {
        const val PAGE = 500
        const val CHUNK = 400 // SQLite allows 999 bound parameters
        const val BATCH = 200
        const val EPOCH = "1970-01-01T00:00:00+00:00"

        fun overlap(ts: String): String =
            runCatching { OffsetDateTime.parse(ts).minusMinutes(2).toString() }.getOrDefault(EPOCH)
    }
}
