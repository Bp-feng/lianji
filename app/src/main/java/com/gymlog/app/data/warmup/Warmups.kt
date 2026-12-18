package com.gymlog.app.data.warmup

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.WorkoutSession
import com.gymlog.app.data.library.LibraryEntry
import com.gymlog.app.data.tr
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.floor

// Warm-up sets: the lighter sets before an exercise's work sets.
//
// They are kept apart from exercise_sets on purpose: nothing that reads the sets (volume, records,
// progression, the 总览, the coach, sync with 练迹's web page) ever sees them, so they can't count.
// They stay on this phone and in the backup file.
//
// The ramp is ported from openGym's frontend/src/lib/warmup-ramp.js and warmup-snap.js (Copyright (C)
// 2026 Duarte Santos, AGPL-3.0, https://github.com/DuarteSantos8/openGym): a heavy squat gets the bar
// for ten and three climbing sets, a medium press two, a light curl one, a 6 kg raise none. Every rung
// is rounded down to the exercise's step, never under the bar and never as heavy as the work set.

@Entity(
    tableName = "warmup_sets",
    foreignKeys = [
        ForeignKey(entity = WorkoutSession::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Exercise::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("sessionId"), Index("exerciseId")],
)
data class WarmupSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    /** Its place in the block, from 0. */
    val position: Int,
    val weightKg: Double,
    val reps: Int,
    val done: Boolean = false,
    /** Made by the ramp and not changed by hand: it follows the work weight until a warm-up is done. */
    val auto: Boolean = false,
) {
    companion object {
        val migration17to18 = listOf(
            "CREATE TABLE IF NOT EXISTS `warmup_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, " +
                "`exerciseId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `weightKg` REAL NOT NULL, `reps` INTEGER NOT NULL, " +
                "`done` INTEGER NOT NULL, `auto` INTEGER NOT NULL, " +
                "FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_warmup_sets_sessionId` ON `warmup_sets` (`sessionId`)",
            "CREATE INDEX IF NOT EXISTS `index_warmup_sets_exerciseId` ON `warmup_sets` (`exerciseId`)",
        )
    }
}

@Dao
abstract class WarmupDao {
    @Query("SELECT * FROM warmup_sets WHERE sessionId = :sessionId ORDER BY exerciseId, position")
    abstract fun watch(sessionId: Long): Flow<List<WarmupSet>>

    @Query("SELECT * FROM warmup_sets WHERE sessionId = :sessionId ORDER BY exerciseId, position")
    abstract suspend fun forSession(sessionId: Long): List<WarmupSet>

    @Query("SELECT * FROM warmup_sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId ORDER BY position")
    abstract suspend fun forExercise(sessionId: Long, exerciseId: Long): List<WarmupSet>

    @Update
    abstract suspend fun update(row: WarmupSet)

    @Insert
    abstract suspend fun insert(rows: List<WarmupSet>)

    @Query("DELETE FROM warmup_sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId")
    abstract suspend fun clear(sessionId: Long, exerciseId: Long)

    /** The ones not done, once the workout is over: a warm-up skipped is not one to keep. */
    @Query("DELETE FROM warmup_sets WHERE sessionId = :sessionId AND done = 0")
    abstract suspend fun dropUndone(sessionId: Long)

    /** Not done, for an exercise taken out or swapped. */
    @Query("DELETE FROM warmup_sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId AND done = 0")
    abstract suspend fun dropUndoneFor(sessionId: Long, exerciseId: Long)

    /** [exerciseId]'s block in [sessionId] becomes [rows] (numbered here). */
    @Transaction
    open suspend fun replace(sessionId: Long, exerciseId: Long, rows: List<WarmupSet>) {
        clear(sessionId, exerciseId)
        insert(rows.mapIndexed { i, r -> r.copy(id = 0, sessionId = sessionId, exerciseId = exerciseId, position = i) })
    }
}

/** Settings → which exercises get a warm-up block of their own at the start. */
enum class WarmupAuto {
    OFF, COMPOUNDS, ALL;

    val label: String
        get() = when (this) {
            OFF -> tr("不自动加", "Off", "No")
            COMPOUNDS -> tr("复合动作", "Compound lifts", "Multiarticolari")
            ALL -> tr("所有力量动作", "Every lift", "Tutti")
        }

    companion object {
        fun fromStored(name: String?): WarmupAuto = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/** What the ramp needs to know about an exercise. */
data class WarmupKind(
    /** Several joints under load (a squat, a press, a row), as against an isolation lift (a curl, a raise). */
    val compound: Boolean,
    /** The weight logged is added to the body (pull-ups, dips): the body alone is the first warm-up. */
    val bodyweight: Boolean,
    /** The bar's weight, for a barbell lift; 0 without one. */
    val barKg: Double,
    /** The weight logged is help (an assisted pull-up): no ramp. */
    val assisted: Boolean = false,
)

// openGym's, read off the English name, because the library has no such field; the isolation words win,
// so a "leg extension" or a "calf press" is not a squat. Widened for the library's names ("Pull Up" with
// a space, "Farmer's Walk", "Muscle-Up"); a Pallof press or a straight-arm pulldown is not a heavy lift.
private val COMPOUND = Regex(
    "squat|deadlift|\\bpress\\b|\\brow\\b|rowing|pull[- ]?up|chin[- ]?up|muscle[- ]?up|\\bdips?\\b|lunge|clean|snatch|jerk|thrust|" +
        "good ?morning|step[- ]?up|push[- ]?up|leg press|hack|rack pull|pulldown|pull-down|swing|carry|farmer|floor press|landmine",
    RegexOption.IGNORE_CASE,
)
private val ISOLATION = Regex(
    "curl|extension|raise|\\bfly\\b|flye|kickback|shrug|calf|crunch|pullover|pushdown|push-down|face pull|wrist|adduct|abduct|" +
        "lateral|stretch|twist|\\bsit-?up|pallof|straight-arm|leg swing|rotation",
    RegexOption.IGNORE_CASE,
)
// A machine that takes weight off: more on it is easier, so a ramp up to it would go the wrong way.
private val ASSISTED = Regex("assist|辅助", RegexOption.IGNORE_CASE)
// The same for a Chinese name, for exercises added without the library.
private val COMPOUND_ZH = Regex("深蹲|硬拉|卧推|推举|推肩|划船|引体|下拉|臂屈伸|双杠|弓步|箭步|分腿蹲|高翻|抓举|挺举|臀推|早安|登阶|俯卧撑|腿举|哈克|农夫")
private val ISOLATION_ZH = Regex("弯举|屈伸|飞鸟|夹胸|平举|耸肩|提踵|卷腹|下压|后踢|面拉|外旋|内收|外展|侧屈|转体|伸展")
private val BODYWEIGHT_GEAR = setOf("单杠", "双杠", "徒手", "俯卧撑架")
private const val BARBELL_KG = 20.0

fun warmupKind(exercise: Exercise, entry: LibraryEntry?): WarmupKind {
    if (entry != null) {
        // A dip is "臂屈伸" in Chinese and an extension in English, so the library's name decides.
        val compound = COMPOUND.containsMatchIn(entry.nameEn) && !ISOLATION.containsMatchIn(entry.nameEn)
        val bodyweight = entry.equipment.any { it in BODYWEIGHT_GEAR }
        val bar = if ("杠铃" in entry.equipment) BARBELL_KG else 0.0
        return WarmupKind(compound, bodyweight, bar, assisted = ASSISTED.containsMatchIn(entry.nameEn))
    }
    val name = exercise.name
    val dips = name.contains("双杠") || name == "臂屈伸"
    val compound = dips || (COMPOUND_ZH.containsMatchIn(name) && !ISOLATION_ZH.containsMatchIn(name)) ||
        (COMPOUND.containsMatchIn(name) && !ISOLATION.containsMatchIn(name))
    val bodyweight = dips || name.contains("引体") || name.contains("俯卧撑")
    val bar = if (name.contains("杠铃") || name.contains("barbell", ignoreCase = true)) BARBELL_KG else 0.0
    return WarmupKind(compound, bodyweight, bar, assisted = ASSISTED.containsMatchIn(name))
}

/** Whether [setting] gives this exercise a block by itself. */
fun autoWarmups(setting: WarmupAuto, kind: WarmupKind): Boolean = when (setting) {
    WarmupAuto.OFF -> false
    WarmupAuto.COMPOUNDS -> kind.compound
    WarmupAuto.ALL -> true
}

/** One rung of a ramp: [pct] percent of the work weight (0 = the body alone), or the bare bar. */
data class Rung(val pct: Int = 0, val bar: Boolean = false, val reps: Int)

/**
 * The ramp's rungs for a work weight of [workKg], lightest first, before rounding:
 *
 *   compound, 60 kg and up     bar × 10, 40% × 5, 60% × 3, 80% × 1   (no bar: 40% × 8, 60% × 4, 80% × 1)
 *   compound, 30 to 60 kg      bar × 10, 70% × 3                       (no bar: 50% × 8, 75% × 3)
 *   compound, under 30 kg      bar × 10, or 50% × 8
 *   isolation, 40 kg and up    50% × 10, 75% × 4
 *   isolation, 10 to 40 kg     50% × 10
 *   isolation, under 10 kg     nothing
 *   weighted bodyweight        the body alone × 5, then 60% × 3 from 10 kg added
 *   bodyweight, nothing added  nothing
 */
fun autoRungs(workKg: Double, kind: WarmupKind): List<Rung> {
    if (workKg <= 0 || kind.assisted) return emptyList()
    if (kind.bodyweight) return if (workKg >= 10) listOf(Rung(0, reps = 5), Rung(60, reps = 3)) else listOf(Rung(0, reps = 5))
    val hasBar = kind.barKg > 0 && kind.barKg < workKg
    if (kind.compound) {
        return when {
            workKg >= 60 -> if (hasBar) {
                listOf(Rung(bar = true, reps = 10), Rung(40, reps = 5), Rung(60, reps = 3), Rung(80, reps = 1))
            } else {
                listOf(Rung(40, reps = 8), Rung(60, reps = 4), Rung(80, reps = 1))
            }
            workKg >= 30 -> if (hasBar) listOf(Rung(bar = true, reps = 10), Rung(70, reps = 3)) else listOf(Rung(50, reps = 8), Rung(75, reps = 3))
            else -> if (hasBar) listOf(Rung(bar = true, reps = 10)) else listOf(Rung(50, reps = 8))
        }
    }
    return when {
        workKg >= 40 -> listOf(Rung(50, reps = 10), Rung(75, reps = 4))
        workKg >= 10 -> listOf(Rung(50, reps = 10))
        else -> emptyList()
    }
}

private fun tidy(x: Double) = BigDecimal.valueOf(x).setScale(3, RoundingMode.HALF_UP).toDouble()

/** [x] rounded DOWN to the step: a rung a notch light costs nothing, a notch heavy is a plate to strip. */
fun snapDown(x: Double, step: Double): Double {
    if (x <= 0) return 0.0
    val s = if (step > 0) step else 2.5
    return tidy(floor(x / s + 1e-9) * s)
}

/** A rung's weight: never under the bar ([floorKg]) and never above the set it warms you up for. */
fun rungWeight(rung: Rung, workKg: Double, step: Double, floorKg: Double): Double {
    if (workKg <= 0) return 0.0
    if (rung.bar) return minOf(workKg, maxOf(0.0, floorKg))
    if (rung.pct <= 0) return 0.0
    return minOf(workKg, maxOf(0.0, floorKg, snapDown(workKg * rung.pct / 100, step)))
}

/**
 * The rungs as warm-up sets on real weights. A rung that rounds onto the one before it, or up to the
 * work weight, is left out: two identical warm-ups are one, and a warm-up at the work weight is a work set.
 */
fun rungRows(rungs: List<Rung>, workKg: Double, step: Double, floorKg: Double): List<WarmupSet> {
    val out = mutableListOf<WarmupSet>()
    var last = -1.0
    for (rung in rungs) {
        val w = rungWeight(rung, workKg, step, floorKg)
        val body = rung.pct == 0 && !rung.bar
        if (!body && (w <= 0 || w >= workKg)) continue
        if (w <= last) continue
        last = w
        out += WarmupSet(sessionId = 0, exerciseId = 0, position = out.size, weightKg = w, reps = rung.reps, auto = true)
    }
    return out
}

/** The generated block for a work weight of [workKg]. */
fun warmupBlock(workKg: Double, kind: WarmupKind, stepKg: Double): List<WarmupSet> =
    rungRows(autoRungs(workKg, kind), workKg, stepKg, kind.barKg)

/** "空杆×10", "自重×5", "40×5"; on a bodyweight lift the weight is added, "+5×3". */
fun warmupLabel(row: WarmupSet, kind: WarmupKind?): String {
    val kg = BigDecimal.valueOf(row.weightKg).stripTrailingZeros().toPlainString()
    val w = when {
        row.weightKg <= 0 -> tr("自重", "Body", "Corpo")
        kind != null && kind.barKg > 0 && row.weightKg == kind.barKg -> tr("空杆", "Bar", "Bilanciere")
        kind?.bodyweight == true -> "+$kg"
        else -> kg
    }
    return "$w×${row.reps}"
}
