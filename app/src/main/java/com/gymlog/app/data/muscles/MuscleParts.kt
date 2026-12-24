package com.gymlog.app.data.muscles

import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.tr

/** Only these leaves enter the 3D statistics. The parent is for the exercise library and 2D fallback. */
data class MusclePart(
    val slug: String,
    val parent: String,
    val back: Boolean,
    private val zh: String,
    private val en: String,
    private val it: String,
) {
    val name: String get() = tr(zh, en, it)
    val keywords: String get() = "$zh $en $it " + when (slug) {
        "chest-upper" -> "胸大肌上束 上胸肌 锁骨头"
        "chest-middle" -> "胸大肌中束 中胸肌"
        "chest-lower" -> "胸大肌下束 下胸肌"
        "delt-front" -> "前肩 前三角 肩前束 anterior delt"
        "delt-side" -> "侧肩 侧三角 肩中束 lateral delt"
        "delt-rear" -> "后肩 后三角 肩后束 posterior delt"
        "cuff-external" -> "肩袖 冈下肌 小圆肌"
        "cuff-internal" -> "肩袖 内旋"
        "trap-upper" -> "斜方肌上束"
        "trap-middle" -> "斜方肌中束"
        "trap-lower" -> "斜方肌下束"
        "abs" -> "腹直肌"
        "obliques" -> "侧腹 腹内斜肌 腹外斜肌"
        "adductors" -> "大腿内侧 内收肌"
        "lower-back" -> "竖脊肌 腰背"
        "ham-long", "ham-short", "ham-semi-t", "ham-semi-m" -> "大腿后侧 腿后侧"
        "quad-rectus", "quad-lateral", "quad-medial", "quad-deep" -> "大腿前侧 腿前侧"
        else -> ""
    }
}

val MUSCLE_PARTS = listOf(
    MusclePart("chest-upper", "chest", false, "上胸 · 锁骨部", "Upper chest", "Pettorale superiore"),
    MusclePart("chest-middle", "chest", false, "中胸 · 胸肋部", "Mid chest", "Pettorale medio"),
    MusclePart("chest-lower", "chest", false, "下胸 · 腹部", "Lower chest", "Pettorale inferiore"),
    MusclePart("delt-front", "deltoids", false, "三角肌前束", "Front deltoid", "Deltoide anteriore"),
    MusclePart("delt-side", "deltoids", false, "三角肌中束", "Side deltoid", "Deltoide laterale"),
    MusclePart("delt-rear", "deltoids", true, "三角肌后束", "Rear deltoid", "Deltoide posteriore"),
    MusclePart("cuff-external", "deltoids", true, "肩袖外旋肌群", "External rotators", "Extrarotatori della spalla"),
    MusclePart("cuff-internal", "deltoids", false, "肩胛下肌", "Subscapularis", "Sottoscapolare"),
    MusclePart("trap-upper", "trapezius", true, "上斜方肌", "Upper traps", "Trapezio superiore"),
    MusclePart("trap-middle", "trapezius", true, "中斜方肌", "Mid traps", "Trapezio medio"),
    MusclePart("trap-lower", "trapezius", true, "下斜方肌", "Lower traps", "Trapezio inferiore"),
    MusclePart("lats", "lats", true, "背阔肌", "Lats", "Gran dorsale"),
    MusclePart("upper-back", "upper-back", true, "菱形肌群", "Rhomboids", "Romboidi"),
    MusclePart("lower-back", "lower-back", true, "下背肌群", "Lower back", "Lombari"),
    MusclePart("biceps-long", "biceps", false, "肱二头肌长头", "Biceps · long head", "Bicipite · capo lungo"),
    MusclePart("biceps-short", "biceps", false, "肱二头肌短头", "Biceps · short head", "Bicipite · capo breve"),
    MusclePart("triceps-long", "triceps", true, "肱三头肌长头", "Triceps · long head", "Tricipite · capo lungo"),
    MusclePart("triceps-lateral", "triceps", true, "肱三头肌外侧头", "Triceps · lateral head", "Tricipite · capo laterale"),
    MusclePart("triceps-medial", "triceps", true, "肱三头肌内侧头", "Triceps · medial head", "Tricipite · capo mediale"),
    MusclePart("forearm-flex", "forearm", false, "前臂屈肌群", "Forearm flexors", "Flessori dell’avambraccio"),
    MusclePart("forearm-extend", "forearm", true, "前臂伸肌群", "Forearm extensors", "Estensori dell’avambraccio"),
    MusclePart("brachioradialis", "forearm", false, "肱桡肌", "Brachioradialis", "Brachioradiale"),
    MusclePart("abs", "abs", false, "腹肌", "Abdominals", "Addominali"),
    MusclePart("obliques", "obliques", false, "腹斜肌", "Obliques", "Obliqui"),
    MusclePart("glute-max", "gluteal", true, "臀大肌", "Gluteus maximus", "Grande gluteo"),
    MusclePart("glute-med", "gluteal", true, "臀中肌", "Gluteus medius", "Medio gluteo"),
    MusclePart("glute-min", "gluteal", true, "臀小肌", "Gluteus minimus", "Piccolo gluteo"),
    MusclePart("quad-rectus", "quadriceps", false, "股直肌", "Rectus femoris", "Retto femorale"),
    MusclePart("quad-lateral", "quadriceps", false, "股外侧肌", "Vastus lateralis", "Vasto laterale"),
    MusclePart("quad-medial", "quadriceps", false, "股内侧肌", "Vastus medialis", "Vasto mediale"),
    MusclePart("quad-deep", "quadriceps", false, "股中间肌", "Vastus intermedius", "Vasto intermedio"),
    MusclePart("adductors", "adductors", false, "髋内收肌群", "Hip adductors", "Adduttori dell’anca"),
    MusclePart("ham-long", "hamstring", true, "股二头肌长头", "Biceps femoris · long head", "Bicipite femorale · capo lungo"),
    MusclePart("ham-short", "hamstring", true, "股二头肌短头", "Biceps femoris · short head", "Bicipite femorale · capo breve"),
    MusclePart("ham-semi-t", "hamstring", true, "半腱肌", "Semitendinosus", "Semitendinoso"),
    MusclePart("ham-semi-m", "hamstring", true, "半膜肌", "Semimembranosus", "Semimembranoso"),
    MusclePart("gastrocnemius", "calves", true, "腓肠肌", "Gastrocnemius", "Gastrocnemio"),
    MusclePart("soleus", "calves", true, "比目鱼肌", "Soleus", "Soleo"),
    MusclePart("tibialis", "tibialis", false, "胫骨前肌", "Tibialis anterior", "Tibiale anteriore"),
)

private val bySlug = MUSCLE_PARTS.associateBy { it.slug }
private val byParent = MUSCLE_PARTS.groupBy { it.parent }

fun musclePart(slug: String): MusclePart? = bySlug[slug]

/**
 * Relative emphasis within one muscle group, in the order above. Heuristics for display, not
 * physiological measurements. Unknown exercises split evenly, without guessing a movement.
 * The shoulder cuff is targeted explicitly rather than inferred from a generic shoulder label.
 */
private fun emphasis(group: String, id: String?, category: String?): List<Int> {
    if (id == null) return if (group == "deltoids") listOf(1, 1, 1, 0, 0) else List(byParent.getValue(group).size) { 1 }
    return when (group) {
        "chest" -> when {
            category == "shoulders" -> listOf(1, 0, 0)
            id == "decline-push-up" || id == "cable-fly-low-to-high" ||
                ("incline" in id && id != "incline-push-up") -> listOf(6, 3, 1)
            id == "incline-push-up" || "decline" in id || "dip" in id || id == "cable-fly-high-to-low" -> listOf(1, 3, 6)
            else -> listOf(2, 6, 2)
        }
        "deltoids" -> when {
            "external-rotation" in id -> listOf(0, 0, 0, 1, 0)
            "internal-rotation" in id -> listOf(0, 0, 0, 0, 1)
            "lateral-raise" in id || "upright-row" in id || id == "jumping-jacks" -> listOf(0, 1, 0, 0, 0)
            "rear-delt" in id || id in setOf("prone-t-raise", "prone-w-raise", "reverse-snow-angels") -> listOf(0, 0, 1, 0, 0)
            id in listOf("rear-delt-fly", "reverse-pec-deck", "band-pull-apart", "cross-body-shoulder-stretch") ||
                category == "back" -> listOf(0, 0, 1, 0, 0)
            "face-pulls" in id -> listOf(0, 0, 3, 1, 0)
            "y-raise" in id || id == "dumbbell-scaption" -> listOf(1, 2, 0, 0, 0)
            "front-raise" in id || category == "chest" || category == "arms" || category == "core" -> listOf(1, 0, 0, 0, 0)
            "press" in id || "handstand" in id || "thruster" in id || id == "pike-push-up" -> listOf(2, 1, 0, 0, 0)
            else -> listOf(1, 1, 1, 0, 0)
        }
        "trapezius" -> when {
            "y-raise" in id -> listOf(1, 2, 7)
            "upright-row" in id || "shrug" in id -> listOf(1, 0, 0)
            "row" in id || category == "shoulders" -> listOf(1, 6, 3)
            else -> listOf(6, 3, 1)
        }
        "biceps" -> when {
            "incline" in id || id == "bayesian-curl" -> listOf(2, 1)
            "preacher" in id || id == "concentration-curl" || id == "spider-curl" -> listOf(1, 2)
            else -> listOf(1, 1)
        }
        "triceps" -> when {
            "overhead-triceps" in id || "skull-crusher" in id || "pullover" in id -> listOf(6, 2, 2)
            "pushdown" in id || "kickback" in id -> listOf(2, 5, 3)
            else -> listOf(3, 4, 3)
        }
        "forearm" -> when {
            id == "wrist-extensor-stretch" -> listOf(0, 1, 0)
            id == "wrist-flexor-stretch" -> listOf(1, 0, 0)
            "reverse-wrist-curl" in id -> listOf(0, 1, 0)
            "wrist-curl" in id -> listOf(1, 0, 0)
            "hammer" in id || "reverse-curl" in id -> listOf(1, 2, 7)
            "curl" in id -> listOf(3, 1, 6)
            else -> listOf(6, 3, 1)
        }
        "gluteal" -> when {
            id in setOf("side-lying-leg-raise", "standing-hip-abduction", "band-hip-abduction", "side-plank-leg-raise") -> listOf(1, 6, 4)
            "abduction" in id || "clamshell" in id || id in listOf("fire-hydrants", "clamshells", "band-lateral-walk") -> listOf(1, 6, 3)
            "single-leg" in id || "lunge" in id || "split-squat" in id -> listOf(6, 3, 1)
            else -> listOf(8, 1, 1)
        }
        "quadriceps" -> when (id) {
            "reverse-nordic", "sissy-squat" -> listOf(4, 2, 2, 2)
            "leg-extension", "single-leg-extension", "band-leg-extension", "seated-knee-extension" -> listOf(1, 1, 1, 1)
            else -> listOf(1, 3, 3, 3)
        }
        "hamstring" -> if ("deadlift" in id || "good-morning" in id || "hip-thrust" in id) listOf(1, 0, 1, 1) else listOf(1, 1, 1, 1)
        "calves" -> when {
            "seated-calf" in id -> listOf(1, 4)
            "leg-curl" in id || "hamstring-curl" in id -> listOf(1, 0)
            else -> listOf(2, 1)
        }
        else -> listOf(1)
    }
}

/** Volume conserves each group's total. For recovery the most involved part receives the full
 * stimulus even when several heads work together. Never add parent and child values together. */
data class PartWeights(val volume: Map<String, Double>, val stimulus: Map<String, Double>)

fun partWeights(entry: LibraryEntry): PartWeights = splitWeights(muscleWeights(entry), entry)

fun splitWeights(groups: Map<String, Double>, entry: LibraryEntry? = null): PartWeights {
    val volume = linkedMapOf<String, Double>()
    val stimulus = linkedMapOf<String, Double>()
    for ((group, weight) in groups) {
        val parts = byParent[group] ?: continue
        val ratio = emphasis(group, entry?.id, entry?.category)
        val total = ratio.sum()
        val peak = ratio.max()
        parts.forEachIndexed { index, part ->
            if (ratio[index] > 0) {
                volume[part.slug] = weight * ratio[index] / total
                stimulus[part.slug] = weight * ratio[index] / peak
            }
        }
    }
    return PartWeights(volume, stimulus)
}
