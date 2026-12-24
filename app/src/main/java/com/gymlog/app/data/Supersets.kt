package com.gymlog.app.data

import android.content.Context
import com.gymlog.app.data.sync.dataSpace
import androidx.core.content.edit

// Supersets and circuits: exercises done in turn, one set each, with the rest after a whole round.
// An exercise's group is just a number shared by the ones done together, so moving or swapping an
// exercise needs nothing more than keeping its number. A number only one exercise has means nothing.

/** The groups among [order] (two exercises or more), each in the order its exercises are done. */
fun supersets(order: List<Long>, groupOf: Map<Long, Int>): List<List<Long>> =
    order.distinct().filter { it in groupOf }.groupBy { groupOf.getValue(it) }.values.filter { it.size > 1 }

private fun nextOf(order: List<Long>, id: Long): Long? = order.indexOf(id).takeIf { it >= 0 }?.let { order.getOrNull(it + 1) }

private fun freshGroup(groupOf: Map<Long, Int>): Int = (groupOf.values.maxOrNull() ?: 0) + 1

/** Whether [id] is done in turn with the exercise right after it. */
fun isJoinedToNext(order: List<Long>, groupOf: Map<Long, Int>, id: Long): Boolean {
    val next = nextOf(order, id) ?: return false
    return groupOf[id] != null && groupOf[id] == groupOf[next]
}

/** [id] and the exercise after it in one group, with whatever either was already grouped with. */
fun joinNext(order: List<Long>, groupOf: Map<Long, Int>, id: Long): Map<Long, Int> {
    val next = nextOf(order, id) ?: return groupOf
    val group = groupOf[id] ?: groupOf[next] ?: freshGroup(groupOf)
    val merged = groupOf[next]
    return groupOf.mapValues { (_, g) -> if (g == merged) group else g } + (id to group) + (next to group)
}

/** [id]'s group cut in two after it: what comes later goes on as a group of its own. */
fun splitAfter(order: List<Long>, groupOf: Map<Long, Int>, id: Long): Map<Long, Int> {
    val group = groupOf[id] ?: return groupOf
    val later = order.drop(order.indexOf(id) + 1).toSet()
    val fresh = freshGroup(groupOf)
    return groupOf.mapValues { (e, g) -> if (g == group && e in later) fresh else g }
}

/** How far one exercise of a group is: sets done and sets still to do. */
data class SupersetProgress(val exerciseId: Long, val done: Int, val pending: Int)

/** The exercise whose turn it is: the first of those with sets left that has done the fewest. */
fun nextInSuperset(group: List<SupersetProgress>): Long? =
    group.filter { it.pending > 0 }.minByOrNull { it.done }?.exerciseId

/** Whether the set of [exerciseId] just done ends a round: nobody with sets left is behind it. */
fun roundFinished(group: List<SupersetProgress>, exerciseId: Long): Boolean {
    val done = group.firstOrNull { it.exerciseId == exerciseId }?.done ?: return true
    return group.none { it.pending > 0 && it.done < done }
}

internal fun groupsText(groupOf: Map<Long, Int>): String = groupOf.entries.joinToString(",") { "${it.key}:${it.value}" }

/**
 * The supersets of each plan, kept on this phone: the cloud's plan rows have no place for them, and
 * they only matter while training. A workout takes its plan's when it starts (SessionExtras).
 */
class PlanSupersets(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("plan_supersets" + context.dataSpace().suffix, Context.MODE_PRIVATE)

    fun groups(workoutId: Long): Map<Long, Int> = prefs.getString("plan_$workoutId", null)?.let(::parseRests) ?: emptyMap()

    fun setGroups(workoutId: Long, groupOf: Map<Long, Int>) = prefs.edit {
        if (groupOf.isEmpty()) remove("plan_$workoutId") else putString("plan_$workoutId", groupsText(groupOf))
    }
}
