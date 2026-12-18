package com.gymlog.app.data.progression

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.gymlog.app.data.Exercise
import com.gymlog.app.data.tr
import kotlinx.coroutines.flow.Flow

/** How an exercise's next weight is worked out from its last sessions (Progression.kt). */
enum class ProgressionRule {
    /** The rule 练迹 always had: a little more after easy sets, less after failed ones, by feel and RPE. */
    FEEL,
    /** Every set done: the weight goes up a step. Three misses in a row: a deload. */
    LINEAR,
    /** Reps climb through a range at one weight; every set at the top: the weight goes up, reps back to the bottom. */
    DOUBLE,
    /** No suggestion: the weight stays where it is set. */
    OFF;

    val label: String
        get() = when (this) {
            FEEL -> tr("按感觉", "By feel", "A sensazione")
            LINEAR -> tr("线性加重", "Linear", "Lineare")
            DOUBLE -> tr("双重进阶", "Double progression", "Doppia progressione")
            OFF -> tr("不建议", "No suggestion", "Nessun suggerimento")
        }

    val description: String
        get() = when (this) {
            FEEL -> tr(
                "原来的规则：上次都轻松就加约 5%，多组吃力就保持，有失败组就减；隔了 10 天以上会先减一点。",
                "The rule the app always had: about 5% more after easy sets, the same after hard ones, less after a failed set; a little less after 10 days off.",
                "La regola di sempre dell'app: circa il 5% in più dopo serie facili, lo stesso dopo serie dure, meno dopo una serie fallita; un po' meno dopo 10 giorni di pausa.",
            )
            LINEAR -> tr(
                "每组都做完就加一个步长；连续 3 次没做完就减重（减到约 90% 的力量水平）重新往上练。",
                "Every set done: up one step. Three sessions in a row with a set not done: a deload to about 90% and build back up.",
                "Tutte le serie fatte: si sale di un passo. Tre sedute di fila con una serie non completata: scarico a circa il 90% e si risale.",
            )
            DOUBLE -> tr(
                "同一个重量下，次数在区间里一次次往上加；每组都做到区间上限就加重，次数回到下限。卡住 3 次就减重。",
                "At one weight, reps climb through a range; every set at the top: more weight and back to the bottom. Stuck three times: a deload.",
                "Con lo stesso peso le ripetizioni salgono lungo un intervallo; tutte le serie in cima: più peso e si riparte dal basso. Bloccato tre volte: scarico.",
            )
            OFF -> tr("不给建议，重量按计划或你自己调。", "No suggestion; the weight stays as planned or as you set it.", "Nessun suggerimento; il peso resta quello della scheda o quello che imposti tu.")
        }

    companion object {
        fun fromStored(name: String?): ProgressionRule? = entries.firstOrNull { it.name == name }
    }
}

/** An exercise's own rule; without a row it follows the default in Settings. On this phone and in the backup file. */
@Entity(
    tableName = "exercise_progression",
    foreignKeys = [
        ForeignKey(entity = Exercise::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.CASCADE)
    ],
)
data class ExerciseProgression(
    @PrimaryKey val exerciseId: Long,
    /** A [ProgressionRule]'s name. */
    val rule: String,
    /** Double progression: the bottom and top of the rep range; null for the default (see [repRange]). */
    val repsMin: Int? = null,
    val repsMax: Int? = null,
) {
    companion object {
        val migration16to17 = listOf(
            "CREATE TABLE IF NOT EXISTS `exercise_progression` (`exerciseId` INTEGER NOT NULL, `rule` TEXT NOT NULL, " +
                "`repsMin` INTEGER, `repsMax` INTEGER, PRIMARY KEY(`exerciseId`), " +
                "FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}

@Dao
interface ExerciseProgressionDao {
    @Query("SELECT * FROM exercise_progression")
    fun watchAll(): Flow<List<ExerciseProgression>>

    @Query("SELECT * FROM exercise_progression WHERE exerciseId = :exerciseId")
    suspend fun get(exerciseId: Long): ExerciseProgression?

    @Upsert
    suspend fun save(row: ExerciseProgression)

    /** Back to the default rule. */
    @Query("DELETE FROM exercise_progression WHERE exerciseId = :exerciseId")
    suspend fun clear(exerciseId: Long)
}
