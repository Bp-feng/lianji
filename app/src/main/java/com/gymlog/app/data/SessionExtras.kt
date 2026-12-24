package com.gymlog.app.data

import android.content.Context
import com.gymlog.app.data.sync.dataSpace
import androidx.core.content.edit
import com.gymlog.app.data.lianji.TimedSet

/**
 * What the user changed about a workout that its sets don't record, kept on this phone:
 * - the order of its exercises, once moved during the workout (otherwise an exercise's place is
 *   its lowest set id, i.e. the order of the plan or of adding);
 * - the rest time of exercises added during the workout, which have no plan entry to hold one;
 * - its supersets (see Supersets.kt), taken from the plan and changed during the workout.
 *
 * Neither is synced or backed up: the web app orders a workout's exercises by when their sets
 * were logged, which follows the new order anyway once it is done that way.
 */
class SessionExtras(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME + context.dataSpace().suffix, Context.MODE_PRIVATE)

    /** The exercise ids in the order the user put them, or null if they never moved any. */
    fun order(sessionId: Long): List<Long>? =
        prefs.getString(orderKey(sessionId), null)?.let(::parseIds)?.takeIf { it.isNotEmpty() }

    fun setOrder(sessionId: Long, exerciseIds: List<Long>) =
        prefs.edit { putString(orderKey(sessionId), exerciseIds.joinToString(",")) }

    /** Rest times given to exercises added during the workout. */
    fun rests(sessionId: Long): Map<Long, Int> =
        prefs.getString(restKey(sessionId), null)?.let(::parseRests) ?: emptyMap()

    fun setRest(sessionId: Long, exerciseId: Long, seconds: Int?) {
        val rests = rests(sessionId).toMutableMap()
        if (seconds != null && seconds > 0) rests[exerciseId] = seconds else rests.remove(exerciseId)
        prefs.edit { putString(restKey(sessionId), rests.entries.joinToString(",") { "${it.key}:${it.value}" }) }
    }

    /** Each exercise's superset; null if none were ever set for this workout. */
    fun groups(sessionId: Long): Map<Long, Int>? = prefs.getString(groupKey(sessionId), null)?.let(::parseRests)

    fun setGroups(sessionId: Long, groupOf: Map<Long, Int>) =
        prefs.edit { putString(groupKey(sessionId), groupsText(groupOf)) }

    /**
     * The last sign of the workout (a set logged or changed, the workout opened, 「继续练」), and of
     * those the last set logged: when to ask whether it still runs, and where it ends if it ends by
     * itself (ForgottenWorkouts.kt). In milliseconds; null before the first.
     */
    fun lastActivity(sessionId: Long): Long? = prefs.getLong(activityKey(sessionId), 0L).takeIf { it > 0 }

    fun lastSet(sessionId: Long): Long? = prefs.getLong(lastSetKey(sessionId), 0L).takeIf { it > 0 }

    fun touch(sessionId: Long, nowMs: Long, setLogged: Boolean) = prefs.edit {
        putLong(activityKey(sessionId), nowMs)
        if (setLogged) putLong(lastSetKey(sessionId), nowMs)
        remove(askedKey(sessionId))
    }

    /** When the phone asked whether the workout still runs; null if it hasn't since the last sign of it. */
    fun askedAt(sessionId: Long): Long? = prefs.getLong(askedKey(sessionId), 0L).takeIf { it > 0 }

    fun setAskedAt(sessionId: Long, nowMs: Long) = prefs.edit { putLong(askedKey(sessionId), nowMs) }

    fun clearAskedAt(sessionId: Long) = prefs.edit { remove(askedKey(sessionId)) }

    /** Workouts started in a deload week: lighter on purpose, so the progression rules skip them (Deload.kt). */
    fun deloadSessions(): Set<Long> = prefs.getString(KEY_DELOAD, null)?.let(::parseIds)?.toSet() ?: emptySet()

    fun isDeload(sessionId: Long): Boolean = sessionId in deloadSessions()

    fun setDeload(sessionId: Long, on: Boolean) {
        val ids = deloadSessions().let { if (on) it + sessionId else it - sessionId }
        prefs.edit { putString(KEY_DELOAD, ids.sorted().joinToString(",")) }
    }

    /** The workout ended: none of that is needed any more. */
    fun clearActivity(sessionId: Long) = prefs.edit {
        remove(activityKey(sessionId))
        remove(lastSetKey(sessionId))
        remove(askedKey(sessionId))
    }

    /** The workout was deleted. */
    fun clear(sessionId: Long) = prefs.edit {
        val ids = deloadSessions()
        if (sessionId in ids) putString(KEY_DELOAD, (ids - sessionId).sorted().joinToString(","))
        remove(orderKey(sessionId))
        remove(restKey(sessionId))
        remove(groupKey(sessionId))
        remove(activityKey(sessionId))
        remove(lastSetKey(sessionId))
        remove(askedKey(sessionId))
    }

    private fun orderKey(sessionId: Long) = "order_$sessionId"
    private fun restKey(sessionId: Long) = "rest_$sessionId"
    private fun groupKey(sessionId: Long) = "group_$sessionId"
    private fun activityKey(sessionId: Long) = "activity_$sessionId"
    private fun lastSetKey(sessionId: Long) = "last_set_$sessionId"
    private fun askedKey(sessionId: Long) = "asked_$sessionId"

    private companion object {
        const val PREFS_NAME = "session_extras"
        const val KEY_DELOAD = "deload_sessions"
    }
}

internal fun parseIds(text: String): List<Long> = text.split(',').mapNotNull { it.trim().toLongOrNull() }

internal fun parseRests(text: String): Map<Long, Int> = text.split(',').mapNotNull { pair ->
    val (id, seconds) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
    val e = id.trim().toLongOrNull() ?: return@mapNotNull null
    val s = seconds.trim().toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
    e to s
}.toMap()

/**
 * [natural] (the order the sets give) rearranged as the user [saved] it. Exercises the saved order
 * doesn't know (added somewhere else since) keep their natural order after the known ones; ids
 * no longer in the workout are ignored.
 */
fun orderedExerciseIds(natural: List<Long>, saved: List<Long>?): List<Long> {
    if (saved == null) return natural
    val known = saved.distinct().filter { it in natural }
    return known + natural.filter { it !in known }
}

/**
 * The exercises of a workout in the order their sets were logged (when each last changed; ties by
 * set number), as the web page lists them (rowsToDocs). Used for workouts logged on the web, whose
 * local ids say nothing about their order.
 */
fun loggedOrder(sets: List<TimedSet>): List<Long> =
    sets.sortedWith(compareBy<TimedSet> { it.changedAt ?: 0L }.thenBy { it.set.setNumber }).map { it.set.exerciseId }.distinct()
