package com.gymlog.app.data.muscles

import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.term

/*
 * The muscles the body map draws (assets/body/body-paths.json, MuscleMap's outlines; see NOTICE.md)
 * and how the exercise library's muscle names land on them. After openGym's lib/muscles.ts
 * (AGPL-3.0): a primary mover counts in full, a supporting one 0.4.
 */

/** A region of the body map: its slug in the outlines and the library's name for it. */
data class MuscleRegion(val slug: String, val name: String, val halfLifeHours: Int)

/**
 * The regions that take a colour, with how fast each recovers (openGym's half-lives: arms and small
 * muscles 24 h, the trunk 30 h, legs and the lower back 48 h). The outlines' other parts (head,
 * hands, knees, hip flexors, serratus…) are drawn as the silhouette: the library has no
 * exercise data for them.
 */
val REGIONS = listOf(
    MuscleRegion("chest", "胸大肌", 30),
    MuscleRegion("deltoids", "三角肌", 24),
    MuscleRegion("trapezius", "斜方肌", 30),
    MuscleRegion("lats", "背阔肌", 30),
    MuscleRegion("upper-back", "背部", 30),
    MuscleRegion("lower-back", "下背", 48),
    MuscleRegion("biceps", "肱二头肌", 24),
    MuscleRegion("triceps", "肱三头肌", 24),
    MuscleRegion("forearm", "前臂", 24),
    MuscleRegion("abs", "腹肌", 24),
    MuscleRegion("obliques", "腹斜肌", 24),
    MuscleRegion("gluteal", "臀肌", 48),
    MuscleRegion("quadriceps", "股四头肌", 48),
    MuscleRegion("adductors", "髋内收肌群", 48),
    MuscleRegion("hamstring", "腘绳肌", 48),
    MuscleRegion("calves", "小腿", 48),
    MuscleRegion("tibialis", "胫骨前肌", 24),
)

private val BY_SLUG = REGIONS.associateBy { it.slug }
private val BY_NAME = REGIONS.associateBy { it.name }

fun regionOf(slug: String): MuscleRegion? = BY_SLUG[musclePart(slug)?.parent ?: slug]

/** The region's name in the app's language: 「股四头肌」, "Quadriceps". */
fun regionName(slug: String): String = musclePart(slug)?.name ?: BY_SLUG[slug]?.let { term(it.name) } ?: slug

/** How much a supporting muscle counts against a primary one. */
const val SECONDARY_SHARE = 0.4

/** An exercise's muscles as region weights: its primary movers 1, the others [SECONDARY_SHARE]. */
fun muscleWeights(entry: LibraryEntry): Map<String, Double> = when (entry.id) {
    "hip-adduction-machine", "butterfly-stretch" -> mapOf("adductors" to 1.0)
    "copenhagen-plank" -> muscleWeights(entry.primaryMuscles, entry.secondaryMuscles) + ("adductors" to 1.0)
    else -> muscleWeights(entry.primaryMuscles, entry.secondaryMuscles)
}

fun muscleWeights(primary: List<String>, secondary: List<String>): Map<String, Double> {
    val out = LinkedHashMap<String, Double>()
    fun add(names: List<String>, w: Double) = names.forEach { n ->
        val slug = BY_NAME[n]?.slug ?: return@forEach
        out[slug] = maxOf(out[slug] ?: 0.0, w)
    }
    add(primary, 1.0)
    add(secondary, SECONDARY_SHARE)
    return out
}

/**
 * The weights for an exercise the library doesn't know, from its muscle group (练迹's 胸部, 背部…):
 * spread over the group's muscles as openGym spreads a body part.
 */
fun groupWeights(group: String?): Map<String, Double> = when (group) {
    "胸部" -> mapOf("chest" to 1.0, "triceps" to 0.4, "deltoids" to 0.4)
    "背部" -> mapOf("lats" to 0.6, "upper-back" to 0.6, "biceps" to 0.4)
    "肩部" -> mapOf("deltoids" to 1.0, "triceps" to 0.4)
    "手臂" -> mapOf("biceps" to 0.5, "triceps" to 0.5, "forearm" to 0.4)
    "腿部" -> mapOf("quadriceps" to 0.6, "hamstring" to 0.5, "gluteal" to 0.4)
    "臀部" -> mapOf("gluteal" to 1.0, "hamstring" to 0.4)
    "核心" -> mapOf("abs" to 1.0, "obliques" to 0.4)
    else -> emptyMap()
}
