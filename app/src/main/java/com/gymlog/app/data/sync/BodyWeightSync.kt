package com.gymlog.app.data.sync

/**
 * The phone's body weight (Settings → 有氧, used for cardio kcal) as the sync sees it. The cloud
 * side is 练迹's body log (body_logs): the phone takes the weight of the latest day that has one,
 * and a weight typed on the phone becomes that day's entry in the log.
 */
interface BodyWeightStore {
    val bodyWeightKg: Double?

    /** When the weight was last set, by the user or by a pull; epoch ms, 0 if never. */
    val bodyWeightModifiedAt: Long

    /** The [bodyWeightModifiedAt] the server already has. */
    val bodyWeightSyncedAt: Long

    fun applyCloudBodyWeight(kg: Double, modifiedAt: Long)
    fun markBodyWeightSynced(modifiedAt: Long)
}

/** The latest weight in the body log. */
data class CloudWeight(val kg: Double, val date: String, val modifiedAt: Long)

enum class WeightAction { PUSH, PULL, NOTHING }

/** Newer wins. A weight set on the phone goes up once; a newer one in the log comes down. */
fun bodyWeightAction(localKg: Double?, localAt: Long, syncedAt: Long, remote: CloudWeight?): WeightAction = when {
    localKg != null && localAt > syncedAt && (remote == null || localAt > remote.modifiedAt) -> WeightAction.PUSH
    remote != null && remote.modifiedAt > localAt -> WeightAction.PULL
    else -> WeightAction.NOTHING
}
