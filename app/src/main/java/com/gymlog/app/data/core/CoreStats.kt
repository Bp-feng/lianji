package com.gymlog.app.data.core

import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.pluralIt
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.r10
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.plural
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

// The 总览's numbers and tips, ported from the CORE block (analytics: sumVol, groupSets, weekly,
// liftData, liftSummary, computeTips, and the helpers they use). Checked by CoreGoldenTest against
// what the page's own code computed for the fixtures.

private fun pos(v: Double?) = v?.takeIf { it.isFinite() } ?: 0.0

/** A number as JavaScript prints it in a template: 5, 7.5. */
internal fun jsNum(d: Double?): String = when {
    d == null -> ""
    d == Math.rint(d) && abs(d) < 1e15 -> d.toLong().toString()
    appLang == Lang.IT -> d.toString().replace('.', ',')
    else -> d.toString()
}

/** "+1.5", "−0.3" (a real minus sign), "±0" (sign). */
fun sign(n: Double, d: Int = 1): String = (if (n > 0) "+" else if (n < 0) "−" else "±") + fmt(abs(n), d)

/** 1.2k for thousands, otherwise a whole number (fmtK). */
fun fmtK(n: Double): String = if (n >= 1000) fmt(n / 1000, 1) + "k" else jsRound(n).toLong().toString()

/** "M/D" (md2); in English "Dec 4", as M/D could be read the other way round. */
fun md2(d: LocalDate) = tr("${d.monthValue}/${d.dayOfMonth}", ENGLISH_DAY.format(d), ITALIAN_DAY.format(d))

private val ENGLISH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val ITALIAN_DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

/** The Monday of [d]'s week (mondayOf). */
fun mondayOf(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - 1).toLong())

/** kg lifted: weight × reps over the sets with reps (wVol). */
fun wVol(w: CoreWorkout): Double = w.exercises.sumOf { e -> validSets(e).sumOf { pos(it.w) * pos(it.r) } }

fun cardioMin(w: CoreWorkout): Double = w.cardio.sumOf { pos(it.min) }

/** Estimated 1RM (Epley); nothing above 12 reps. */
fun e1rm(w: Double?, r: Double?): Double {
    val ww = w ?: Double.NaN
    val rr = r ?: Double.NaN
    if (!(ww > 0) || !(rr > 0) || rr > 12) return 0.0
    return if (rr == 1.0) ww else ww * (1 + rr / 30)
}

/** A set's RPE when it is one (5–10). */
fun setRpe(s: CoreSet): Double? = s.rpe?.takeIf { it in 5.0..10.0 }

/** 1RM counting the reps left in reserve (RIR = 10 − RPE). */
fun setE1(s: CoreSet): Double = e1rm(s.w, pos(s.r) + (setRpe(s)?.let { 10 - it } ?: 0.0))

/** Hard enough to count: RPE 7 or more, or no RPE at all. */
fun isHard(s: CoreSet): Boolean = setRpe(s)?.let { it >= 7 } ?: true

/** Advanced trainee, by the profile's level (isAdv). */
fun isAdv(p: CoreProfile): Boolean = Regex("进阶|高水平").containsMatchIn(p.level ?: "")

/** "100 kg · 5×5", "60×10, 80×8", "自重 · 12/10", with RPE when the sets have it (fmtSets). */
fun fmtSets(sets: List<CoreSet>): String {
    val ss = sets.filter { pos(it.r) > 0 }
    if (ss.isEmpty()) return ""
    fun wv(s: CoreSet) = if (pos(s.w) > 0) fmt(s.w) else tr("自重", "Bodyweight", "Corpo libero")
    val first = ss[0]
    val kg = if (pos(first.w) > 0) " kg" else ""
    val sameW = ss.all { pos(it.w) == pos(first.w) }
    val sameR = ss.all { it.r == first.r }
    if (ss.any { setRpe(it) != null }) {
        if (sameW && sameR) {
            return "${wv(first)}$kg · ${ss.size}×${jsNum(first.r)} · RPE ${ss.joinToString("/") { s -> setRpe(s)?.let { fmt(it) } ?: "–" }}"
        }
        return ss.joinToString(", ") { s -> "${wv(s)}×${jsNum(s.r)}" + (setRpe(s)?.let { "@" + fmt(it) } ?: "") }
    }
    if (sameW && sameR) return "${wv(first)}$kg · ${ss.size}×${jsNum(first.r)}"
    if (sameW) return "${wv(first)}$kg · ${ss.joinToString("/") { jsNum(it.r) }}"
    return ss.joinToString(", ") { "${wv(it)}×${jsNum(it.r)}" }
}

/** Volume of the workouts from [from] to [to] days ago (sumVol). */
fun CoreSource.sumVol(from: Int, to: Int): Double =
    workouts.filter { daysBetween(it.date, today) in from.toLong()..to.toLong() }.sumOf { wVol(it) }

/** Sets per muscle group over the last [days] days, groups in the order first met (groupSets). */
fun CoreSource.groupSets(days: Int): LinkedHashMap<String, Int> {
    val g = LinkedHashMap<String, Int>()
    for (w in workouts) {
        val a = daysBetween(w.date, today)
        if (a < 0 || a >= days) continue
        for (e in w.exercises) {
            val k = names.group(e)
            g[k] = (g[k] ?: 0) + validSets(e).size
        }
    }
    return g
}

data class WeekStats(
    val start: LocalDate,
    val vol: Double,
    val sessions: Int,
    val cardio: Double,
    val sets: LinkedHashMap<String, Int>,
    val current: Boolean,
)

/** The last [n] weeks, Monday to Sunday, oldest first; the last is this week (weekly). */
fun CoreSource.weekly(n: Int): List<WeekStats> {
    val thisMon = mondayOf(today)
    val starts = (n - 1 downTo 0).map { thisMon.minusWeeks(it.toLong()) }
    val vol = DoubleArray(n)
    val sessions = IntArray(n)
    val cardio = DoubleArray(n)
    val sets = List(n) { LinkedHashMap<String, Int>() }
    val idx = starts.withIndex().associate { (i, s) -> s to i }
    for (w in workouts) {
        val i = idx[mondayOf(w.date)] ?: continue
        vol[i] += wVol(w)
        sessions[i]++
        cardio[i] += cardioMin(w)
        for (e in w.exercises) {
            val g = names.group(e)
            sets[i][g] = (sets[i][g] ?: 0) + validSets(e).size
        }
    }
    return starts.indices.map { i -> WeekStats(starts[i], vol[i], sessions[i], cardio[i], sets[i], i == n - 1) }
}

/** One workout's best set of a lift: its estimated 1RM, that set and the heaviest weight that day. */
data class LiftPoint(val date: LocalDate, val age: Long, val e1: Double, val set: CoreSet, val topW: Double)

/** One lift over the last 12 weeks, oldest workout first. */
data class Lift(val name: String, val ss: List<LiftPoint>)

data class LiftSummary(val cur: LiftPoint, val prev: Double?, val delta: Double?, val last: LiftPoint)

/** Every lift with a 1RM in the last 84 days: the main lifts first, then by how often (liftData). */
fun CoreSource.liftData(): List<Lift> {
    val map = LinkedHashMap<String, MutableList<LiftPoint>>()
    for (w in workouts) {
        val age = daysBetween(w.date, today)
        if (age < 0 || age > 84) continue
        for (e in w.exercises) {
            var best = 0.0
            var bs: CoreSet? = null
            var topW = 0.0
            for (s in validSets(e)) {
                val v = setE1(s)
                if (v > best) {
                    best = v
                    bs = s
                }
                val sw = s.w
                if (sw != null && sw > topW) topW = sw
            }
            val nm = names.canon(e.name)
            if (best > 0) map.getOrPut(nm) { mutableListOf() } += LiftPoint(w.date, age, best, bs!!, topW)
        }
    }
    val main = names.main
    return map.entries.map { (name, ss) -> Lift(name, ss.reversed()) }.sortedWith { a, b ->
        val ma = main.indexOf(a.name)
        val mb = main.indexOf(b.name)
        if (ma >= 0 || mb >= 0) (if (ma < 0) 99 else ma) - (if (mb < 0) 99 else mb) else b.ss.size - a.ss.size
    }
}

/** The best of the last 4 weeks against the best of the 4 before (liftSummary). */
fun liftSummary(l: Lift): LiftSummary {
    val recent = l.ss.filter { it.age <= 28 }
    val older = l.ss.filter { it.age in 29L..56L }
    val pool = recent.ifEmpty { listOf(l.ss.last()) }
    val cur = pool.fold(pool[0]) { a, s -> if (s.e1 > a.e1) s else a }
    val prev = older.maxOfOrNull { it.e1 }
    return LiftSummary(cur, prev, prev?.let { cur.e1 - it }, l.ss.last())
}

/** One tip: [lv] good, warn, bad or info; [href] where to fix it ("#me": the profile). */
data class Tip(val lv: String, val t: String, val d: String, val href: String? = null)

/** What the 总览 points out, most urgent first: at most 6, or 8 for an advanced trainee (computeTips). */
fun CoreSource.computeTips(): List<Tip> {
    val tips = mutableListOf<Tip>()
    val ws = workouts
    val t = today
    val p = profile
    val adv = isAdv(p)
    fun inDays(w: CoreWorkout, a0: Int, a1: Int) = daysBetween(w.date, t) in a0.toLong()..a1.toLong()

    if (ws.isEmpty()) {
        tips += Tip(
            "info", tr("先记录第一次训练", "Log your first workout", "Registra il tuo primo allenamento"),
            tr("记下几次训练后，这里会根据你的数据提示训练量、恢复和进步情况。", "After a few workouts, this is where you'll see notes on your volume, recovery and progress.", "Dopo qualche allenamento, qui troverai note su volume, recupero e progressi."),
        )
    } else {
        val gap = daysBetween(ws[0].date, t)
        if (gap >= 5) {
            tips += Tip(
                "warn", tr("已经 $gap 天没练了", "No workout for $gap days", "Nessun allenamento da $gap giorni"),
                tr(
                    "中断一周以上力量会开始回落。今天哪怕练 30 分钟全身也好，重量比上次轻 10% 左右。",
                    "After more than a week off, strength starts to slip. Even 30 minutes of full-body work today helps, about 10% lighter than last time.",
                    "Dopo più di una settimana di pausa la forza inizia a calare. Anche 30 minuti di total body oggi aiutano, con circa il 10% di peso in meno dell'ultima volta.",
                ),
            )
        }
        val mon = mondayOf(t)
        val n = ws.count { it.date >= mon && it.date <= t }
        val target = p.days?.takeIf { it != 0.0 }?.toInt() ?: 3
        val left = 7 - (t.dayOfWeek.value - 1)
        if (n >= target) {
            tips += Tip(
                "good", tr("本周已完成 $n 次训练", "${plural(n, "workout")} done this week", "${pluralIt(n, "allenamento fatto", "allenamenti fatti")} questa settimana"),
                tr(
                    "达到每周 $target 次的目标。剩下几天把睡眠和蛋白质照顾好，让身体恢复。",
                    "That meets your goal of $target a week. Sleep well and eat enough protein for the rest of it, so your body recovers.",
                    "Hai raggiunto il tuo obiettivo di $target a settimana. Per il resto della settimana dormi bene e mangia abbastanza proteine, così il corpo recupera.",
                ),
            )
        } else if (target - n > left) {
            tips += Tip(
                "warn", tr("本周还差 ${target - n} 次", "${plural(target - n, "workout")} to go this week", "${pluralIt(target - n, "allenamento mancante", "allenamenti mancanti")} questa settimana"),
                tr(
                    "这周只剩 $left 天（含今天），可以合并成一次全身训练，别硬塞导致恢复不足。",
                    "Only ${plural(left, "day")} left, today included. One full-body workout does it better than cramming them in and not recovering.",
                    "${if (left == 1) "Resta solo 1 giorno" else "Restano solo $left giorni"}, oggi compreso. Un allenamento total body funziona meglio che concentrarli tutti senza recuperare.",
                ),
            )
        }
        val v7 = sumVol(0, 6)
        val prev = (1..4).map { k -> sumVol(7 * k, 7 * k + 6) }.filter { it > 0 }
        if (prev.size >= 2) {
            val r = v7 / (prev.sum() / prev.size)
            if (r > 1.3) {
                val up = jsRound((r - 1) * 100).toLong()
                tips += Tip(
                    "warn", tr("近 7 天训练量比之前高 $up%", "Volume up $up% over the last 7 days", "Volume in aumento del $up% negli ultimi 7 giorni"),
                    tr(
                        "单周训练量增幅最好控制在 10–20%。如果关节酸痛或睡不好，下周先回到平均水平。",
                        "An increase of 10–20% a week is best. If your joints ache or you sleep badly, go back to your average next week.",
                        "Un aumento del 10–20% a settimana è l'ideale. Se le articolazioni fanno male o dormi male, la prossima settimana torna alla tua media.",
                    ),
                )
            } else if (r < 0.5 && gap < 5) {
                tips += Tip(
                    "info", tr("近 7 天训练量明显偏低", "Volume well below usual over the last 7 days", "Volume molto sotto il solito negli ultimi 7 giorni"),
                    tr("如果是计划内的减载周没问题；否则看看是不是每个动作的组数太少。", "Fine for a planned deload week. Otherwise, check whether you do enough sets of each exercise.", "Va bene se è una settimana di scarico programmata. Altrimenti controlla di fare abbastanza serie per ogni esercizio."),
                )
            }
        }
        val g = groupSets(7)
        val tot = g.values.sum()
        if (tot >= 12) {
            val miss = listOf("胸部", "背部", "腿部").filter { (g[it] ?: 0) <= 0 }
            if (miss.isNotEmpty()) {
                tips += Tip(
                    "warn", tr("最近 7 天没有练${miss.joinToString("、")}", "Not trained in the last 7 days: ${miss.joinToString(", ") { term(it).lowercase() }}", "Non allenati negli ultimi 7 giorni: ${miss.joinToString(", ") { term(it).lowercase() }}"),
                    tr("大肌群每周至少练 1–2 次，下次训练优先安排。", "Train the big muscle groups at least once or twice a week; put these first next time.", "Allena i grandi gruppi muscolari almeno una o due volte a settimana; la prossima volta mettili per primi."),
                )
            }
            val chest = g["胸部"] ?: 0
            val back = g["背部"] ?: 0
            if (chest >= 6 && chest >= 1.6 * back) {
                tips += Tip(
                    "warn", tr("推多拉少", "More pushing than pulling", "Più spinta che trazione"),
                    tr(
                        "胸部 $chest 组、背部 $back 组。长期推多拉少容易圆肩，加几组划船、引体或面拉。",
                        "${plural(chest, "set")} for the chest, ${plural(back, "set")} for the back. In the long run that rounds the shoulders; add some rows, pull-ups or face pulls.",
                        "${pluralIt(chest, "serie", "serie")} per il petto, ${pluralIt(back, "serie", "serie")} per la schiena. Alla lunga le spalle si incurvano; aggiungi qualche rematore, trazioni o face pull.",
                    ),
                )
            }
            if (!adv) {
                val over = g.filter { (k, v) -> k != "其他" && v > 22 }.keys
                if (over.isNotEmpty()) {
                    tips += Tip(
                        "info", tr("${over.joinToString("、")}一周超过 22 组", "Over 22 sets in a week: ${over.joinToString(", ") { term(it).lowercase() }}", "Oltre 22 serie in una settimana: ${over.joinToString(", ") { term(it).lowercase() }}"),
                        tr("每个肌群每周 10–20 组对大多数人足够，再多收益变小、恢复变差。", "10–20 sets a week for each muscle group are enough for most people. More brings less and recovers worse.", "Per la maggior parte delle persone bastano 10–20 serie a settimana per gruppo muscolare. Di più rende meno e si recupera peggio."),
                    )
                }
            }
        }
        if (adv) {
            // A ceiling per session instead of a weekly cap.
            var worst: Triple<String, Int, CoreWorkout>? = null
            ws.filter { inDays(it, 0, 6) }.forEach { w ->
                val gs = LinkedHashMap<String, Int>()
                w.exercises.forEach { e ->
                    val k = names.group(e)
                    if (k == "核心" || k == "其他" || k == "全身") return@forEach
                    gs[k] = (gs[k] ?: 0) + validSets(e).count(::isHard)
                }
                gs.forEach { (k, c) -> if (c > 12 && (worst == null || c > worst!!.second)) worst = Triple(k, c, w) }
            }
            worst?.let { (k, c, w) ->
                tips += Tip(
                    "warn", tr("${md2(w.date)} 一次课练$k $c 组", "${md2(w.date)}: $c sets for the ${term(k).lowercase()} in one workout", "${md2(w.date)}: $c serie in un solo allenamento (${term(k).lowercase()})"),
                    tr(
                        "同一肌群一次课做到 10–12 个接近力竭的组以后，再加组带来的刺激很少，疲劳和恢复成本却照样涨，减脂期更明显。保留刺激最好的 2–3 个动作，多出来的组挪到这周另一次课，或者直接砍掉同类的重复动作。",
                        "After 10–12 hard sets for a muscle group in one workout, more sets add little stimulus but as much fatigue as ever, even more so while cutting. Keep the 2–3 exercises that work best; move the rest to another day this week, or drop the ones that do the same job.",
                        "Dopo 10–12 serie impegnative per un gruppo muscolare nello stesso allenamento, altre serie danno poco stimolo in più ma la stessa fatica di prima, ancora di più in definizione. Tieni i 2–3 esercizi che funzionano meglio; sposta gli altri in un altro giorno della settimana, o togli quelli che fanno lo stesso lavoro.",
                    ),
                )
            }
            // Flat sets with no RPE: no telling which sets counted.
            val ex14 = mutableListOf<List<CoreSet>>()
            ws.filter { inDays(it, 0, 13) }.forEach { w -> w.exercises.forEach { e -> validSets(e).takeIf { it.size >= 3 }?.let { ex14 += it } } }
            val flat = ex14.count { ss ->
                ss.all { setRpe(it) == null && it.fs.isNullOrEmpty() } && ss.all { pos(it.w) == pos(ss[0].w) && pos(it.r) == pos(ss[0].r) }
            }
            if (ex14.size >= 6 && flat.toDouble() / ex14.size >= 0.6) {
                tips += Tip(
                    "info",
                    jsRound(flat.toDouble() / ex14.size * 100).toLong().let { tr("$it% 的动作每组重量和次数都一样", "$it% of your exercises have the same weight and reps in every set", "Il $it% dei tuoi esercizi ha lo stesso peso e le stesse ripetizioni in ogni serie") },
                    tr(
                        "而且没记 RPE，看不出每组离力竭还剩几次。如果第一组就留了 3 次以上，这些组大多不算有效组。每个动作至少给最后一组填 RPE（剩 2 次就填 8），页面和 AI 才能判断该加重量还是该减量。",
                        "And no RPE, so there is no telling how many reps each set had left. If the first one left 3 or more, most of these sets hardly count. Log the RPE of at least the last set of each exercise (8 for 2 reps left), and the app and the AI can tell whether to add weight or back off.",
                        "E senza RPE, quindi non si sa quante ripetizioni restavano in ogni serie. Se nella prima ne restavano 3 o più, gran parte di queste serie conta poco. Registra l'RPE almeno dell'ultima serie di ogni esercizio (8 se ne restavano 2), così l'app e l'IA possono dire se aumentare il peso o ridurlo.",
                    ),
                )
            }
            // The posterior chain.
            val w14 = ws.filter { inDays(it, 0, 13) }
            if (w14.size >= 5 && w14.any { w -> w.exercises.any { names.group(it) == "腿部" } }) {
                val nm = w14.flatMap { w -> w.exercises.map { it.name } }
                if (nm.none { n -> names.hinge.any { n.contains(it) } }) {
                    tips += Tip(
                        "warn", tr("近两周没有硬拉类动作", "No kind of deadlift in two weeks", "Nessun tipo di stacco da due settimane"),
                        tr(
                            "后链（腘绳肌、臀、竖脊肌）只靠${if (nm.any { it.contains("腿弯举") }) "几组腿弯举" else "臀桥之类的孤立动作"}。想保住整体力量，每周至少安排一次硬拉或罗马尼亚硬拉，减脂期 3–5 组、RPE 7–8 就够，和重深蹲隔开 48 小时以上。",
                            "The back of your body (hamstrings, glutes, lower back) only gets ${if (nm.any { it.contains("腿弯举") }) "a few sets of leg curls" else "isolation work such as glute bridges"}. To keep your overall strength, do deadlifts or Romanian deadlifts at least once a week; while cutting, 3–5 sets at RPE 7–8 are enough, 48 hours or more away from heavy squats.",
                            "La parte posteriore del corpo (femorali, glutei, zona lombare) riceve solo ${if (nm.any { it.contains("腿弯举") }) "qualche serie di leg curl" else "lavoro di isolamento come il ponte glutei"}. Per mantenere la forza generale, fai stacchi o stacchi rumeni almeno una volta a settimana; in definizione bastano 3–5 serie a RPE 7–8, ad almeno 48 ore dagli squat pesanti.",
                        ),
                    )
                }
            }
            // Running and leg strength.
            var km = 0.0
            ws.filter { inDays(it, 0, 6) }.forEach { w ->
                w.cardio.forEach { c -> if (c.type in EnergyTables.RUN) km += pos(c.km).takeIf { it != 0.0 } ?: (pos(c.min) / 6) }
            }
            if (km >= 15 && (g["腿部"] ?: 0) > 0) {
                tips += Tip(
                    "info", tr("近 7 天跑了约 ${fmt(km, 1)} km", "About ${fmt(km, 1)} km of running in the last 7 days", "Circa ${fmt(km, 1)} km di corsa negli ultimi 7 giorni"),
                    tr(
                        "跑步的冲击和离心负荷对下肢力量和肌肉的干扰，比单车和坡度走大得多。想保住深蹲，把一部分跑量换成单车或爬坡；跑步别排在重腿日前 24 小时内，同一天练就先力量后有氧，最好隔开几个小时。",
                        "The impact of running gets in the way of leg strength and muscle much more than cycling or incline walking does. To protect your squat, swap some of the running for those. Don't run in the 24 hours before a heavy leg day; on the same day, lift first and run later, a few hours apart if you can.",
                        "L'impatto della corsa ostacola forza e massa delle gambe molto più della bici o della camminata in salita. Per proteggere lo squat, sostituisci parte della corsa con queste. Non correre nelle 24 ore prima di un allenamento gambe pesante; nello stesso giorno, prima i pesi e poi la corsa, a qualche ora di distanza se puoi.",
                    ),
                )
            }
        }
        val rp = ws.take(3).mapNotNull { it.rpe }.filter { it > 0 }
        if (rp.size == 3 && rp.all { it >= 8.5 }) {
            tips += Tip(
                "warn", tr("最近 3 次训练都很吃力", "The last 3 workouts were all very hard", "Gli ultimi 3 allenamenti sono stati tutti molto duri"),
                tr(
                    "RPE 连续 ≥ 8.5。高强度练了 4–6 周后安排一周减载（重量或组数减 40%），之后更容易继续进步。",
                    "RPE 8.5 or more each time. After 4–6 hard weeks, take a deload week (40% less weight or fewer sets); progress comes easier afterwards.",
                    "RPE 8,5 o più ogni volta. Dopo 4–6 settimane dure, fai una settimana di scarico (40% di peso in meno o meno serie); dopo si progredisce più facilmente.",
                ),
            )
        }
        var pc = 0
        for (l in liftData()) {
            if (pc >= 2) break
            val sm = liftSummary(l)
            val delta = sm.delta ?: continue
            val n21 = l.ss.count { it.age <= 21 }
            val cut = adv && p.goal == "减脂"
            val pctD = if (sm.prev != null && sm.prev != 0.0) delta / sm.prev * 100 else 0.0
            if (cut && pctD <= -5 && n21 >= 2) {
                tips += Tip(
                    "warn", tr("${l.name}预估 1RM 掉了 ${fmt(-pctD, 1)}%", "${exerciseTerm(l.name)}: estimated 1RM down ${fmt(-pctD, 1)}%", "${exerciseTerm(l.name)}: 1RM stimato in calo del ${fmt(-pctD, 1)}%"),
                    tr(
                        "近 4 周最好 ${fmt(sm.cur.e1)} kg，4–8 周前 ${fmt(sm.prev)} kg。减脂期掉超过 5% 通常是恢复或能量跟不上：先把训练日碳水加上去、砍掉辅助动作的低效组，主项保留 85% 以上的顶组；还在掉就把热量缺口收小。",
                        "Best of the last 4 weeks: ${fmt(sm.cur.e1)} kg; 4–8 weeks ago: ${fmt(sm.prev)} kg. Losing over 5% while cutting usually means too little recovery or energy. First eat more carbs on training days, cut the accessory sets that do least, and keep top sets of 85% or more on the main lifts. If it still drops, make the deficit smaller.",
                        "Migliore delle ultime 4 settimane: ${fmt(sm.cur.e1)} kg; 4–8 settimane fa: ${fmt(sm.prev)} kg. Perdere oltre il 5% in definizione di solito significa poco recupero o poca energia. Prima mangia più carboidrati nei giorni di allenamento, togli le serie accessorie che rendono meno e mantieni le serie top all'85% o più sui fondamentali. Se cala ancora, riduci il deficit.",
                    ),
                )
                pc++
            } else if (delta >= 2.5) {
                tips += Tip(
                    "good", tr("${l.name}预估 1RM 涨了 ${fmt(delta)} kg", "${exerciseTerm(l.name)}: estimated 1RM up ${fmt(delta)} kg", "${exerciseTerm(l.name)}: 1RM stimato in aumento di ${fmt(delta)} kg"),
                    "${fmt(sm.cur.set.w)} kg × ${jsNum(sm.cur.set.r)}".let { tr("近 4 周最好的一组是 $it，保持现在的节奏。", "Your best set of the last 4 weeks is $it. Keep it up.", "La tua serie migliore delle ultime 4 settimane è $it. Continua così.") },
                )
                pc++
            } else if (cut && n21 >= 2) {
                tips += Tip(
                    "good", tr("减脂期${l.name}力量保住了", "${exerciseTerm(l.name)}: strength kept while cutting", "${exerciseTerm(l.name)}: forza mantenuta in definizione"),
                    tr(
                        "预估 1RM ${fmt(sm.cur.e1)} kg，和 4–8 周前的 ${fmt(sm.prev)} kg 基本持平。减脂期这就是目标：主项继续保持高强度，容量可以再低一点。",
                        "Estimated 1RM ${fmt(sm.cur.e1)} kg, about the same as the ${fmt(sm.prev)} kg of 4–8 weeks ago. That is the aim while cutting: keep the main lifts heavy; the volume can go down a little more.",
                        "1RM stimato ${fmt(sm.cur.e1)} kg, circa come i ${fmt(sm.prev)} kg di 4–8 settimane fa. È questo l'obiettivo in definizione: mantenere pesanti i fondamentali; il volume può scendere ancora un po'.",
                    ),
                )
                pc++
            } else if (delta <= 0 && n21 >= 2) {
                tips += Tip(
                    "info", tr("${l.name}最近没有进步", "${exerciseTerm(l.name)}: no progress lately", "${exerciseTerm(l.name)}: nessun progresso di recente"),
                    tr(
                        "可以换个次数区间（比如 5 次组换成 8 次组）、多加一组，或者检查睡眠和热量够不够。",
                        "Try another rep range (sets of 8 instead of 5, say), add a set, or check that you sleep and eat enough.",
                        "Prova un altro intervallo di ripetizioni (serie da 8 invece che da 5, per esempio), aggiungi una serie, o controlla di dormire e mangiare abbastanza.",
                    ),
                )
                pc++
            }
        }
    }

    val bs = body.filter { pos(it.weight) > 0 && daysBetween(it.date, t) <= 28 }.map { it.date to it.weight!! }
    if (bs.size >= 4 && dayFraction(bs.first().first, bs.last().first) >= 10) {
        val sl = weightSlope(bs)
        val pct = sl / bs.last().second * 100
        val goal = p.goal ?: ""
        val s = tr("近 4 周平均每周 ${sign(sl, 2)} kg（${sign(pct, 1)}%）。", "${sign(sl, 2)} kg (${sign(pct, 1)}%) a week on average over the last 4 weeks. ", "${sign(sl, 2)} kg (${sign(pct, 1)}%) a settimana in media nelle ultime 4 settimane. ")
        when (goal) {
            "减脂" -> tips += when {
                pct > 0.1 -> Tip(
                    "warn", tr("减脂期体重在上升", "Weight going up while cutting", "Peso in aumento durante la definizione"),
                    s + tr("每天少吃 200–300 千卡，或多走 3000–5000 步。", "Eat 200–300 kcal less a day, or walk 3,000–5,000 steps more.", "Mangia 200–300 kcal in meno al giorno, o cammina 3.000–5.000 passi in più."),
                )
                pct < -1.2 -> Tip(
                    "warn", tr("体重掉得有点快", "Losing weight a little fast", "Stai perdendo peso un po' in fretta"),
                    s + tr("太快容易掉肌肉，适当多吃点碳水，蛋白质保持每公斤体重 1.6–2.2 g。", "Too fast costs muscle. Eat a few more carbs, and keep protein at 1.6–2.2 g per kg of body weight.", "Troppo in fretta costa muscolo. Mangia qualche carboidrato in più e tieni le proteine a 1,6–2,2 g per kg di peso corporeo."),
                )
                pct <= -0.3 -> Tip("good", tr("减脂节奏合适", "Good pace of fat loss", "Buon ritmo di perdita di grasso"), s + tr("在推荐的每周 0.5–1% 附近。", "Close to the recommended 0.5–1% a week.", "Vicino allo 0,5–1% a settimana consigliato."))
                else -> Tip("info", tr("体重基本持平", "Weight about the same", "Peso più o meno stabile"), s + tr("想继续减脂，可以每天少吃 200–300 千卡。", "To go on losing fat, eat 200–300 kcal less a day.", "Per continuare a perdere grasso, mangia 200–300 kcal in meno al giorno."))
            }
            "增肌" -> tips += when {
                pct > 0.6 -> Tip(
                    "warn", tr("增重偏快", "Gaining weight a little fast", "Stai prendendo peso un po' in fretta"),
                    s + tr("每周超过体重的 0.5%，多出来的大多是脂肪，热量可以少一点。", "Above 0.5% of your weight a week, the extra is mostly fat; eat a little less.", "Oltre lo 0,5% del peso a settimana, l'eccesso è soprattutto grasso; mangia un po' meno."),
                )
                pct >= 0.1 -> Tip("good", tr("增肌节奏合适", "Good pace of muscle gain", "Buon ritmo di aumento muscolare"), s + tr("继续保持热量和蛋白质。", "Keep your calories and protein as they are.", "Mantieni calorie e proteine come sono."))
                else -> Tip(
                    "info", tr("增肌期体重没涨", "No weight gained while bulking", "Nessun aumento di peso in fase di massa"),
                    s + tr("每周涨 0.25–0.5% 比较理想，每天多吃 200–300 千卡试试。", "0.25–0.5% a week is best; try eating 200–300 kcal more a day.", "Lo 0,25–0,5% a settimana è l'ideale; prova a mangiare 200–300 kcal in più al giorno."),
                )
            }
            else -> tips += Tip(
                "info", tr("体重每周 ${sign(sl, 2)} kg", "Weight: ${sign(sl, 2)} kg a week", "Peso: ${sign(sl, 2)} kg a settimana"),
                tr("在「我的」里设置训练目标后，会判断这个速度合不合适。", "With a training goal in your profile, you'll see here whether that pace suits it.", "Con un obiettivo di allenamento nel profilo, qui vedrai se questo ritmo è adatto."),
            )
        }
    } else if (ws.isNotEmpty() && body.none { pos(it.weight) > 0 }) {
        tips += Tip(
            "info", tr("还没有记录体重", "No body weight logged yet", "Nessun peso corporeo registrato"),
            tr("在「记录 → 身体数据」里每周称几次，就能看到体重趋势。", "Weigh yourself a few times a week and log it with “+ Body data” to see the trend.", "Pesati qualche volta a settimana e registralo con “+ Dati corporei” per vedere l'andamento."),
        )
    } else if (bs.isNotEmpty() && (p.goal == "减脂" || p.goal == "增肌")) {
        tips += Tip(
            "info", tr("近 4 周只有 ${bs.size} 次体重记录", "Only ${plural(bs.size, "weigh-in")} in the last 4 weeks", "Solo ${pluralIt(bs.size, "pesata", "pesate")} nelle ultime 4 settimane"),
            if (adv) tr(
                "公式估算在你这种训练量下误差可能有 ±400–500 千卡，判断真实缺口要看体重趋势。每天早上空腹称一次、看 7 天平均；连续记 2–3 周后，页面会用饮食和体重反推出你的真实消耗。",
                "With as much training as yours, the formulas can be 400–500 kcal off, so your weight trend shows the real deficit. Weigh yourself every morning before eating and look at the 7-day mean. After 2–3 weeks, the app works out from your food and weight what you really burn.",
                "Con un allenamento come il tuo, le formule possono sbagliare di 400–500 kcal, quindi l'andamento del peso mostra il deficit reale. Pesati ogni mattina prima di mangiare e guarda la media di 7 giorni. Dopo 2–3 settimane, l'app calcola dal cibo e dal peso quanto consumi davvero.",
            ) else tr(
                "每天或隔天早上空腹称一次，2 周后就能看出体重趋势，判断吃得合不合适。",
                "Weigh yourself every morning or every other morning before eating. In 2 weeks you'll see the trend, and whether you eat the right amount.",
                "Pesati ogni mattina o a giorni alterni prima di mangiare. In 2 settimane vedrai l'andamento e se mangi la quantità giusta.",
            ),
        )
    }

    val dDays = (1..7).map { t.minusDays(it.toLong()) }.map { it to dayIntake(it) }.filter { it.second.kcal >= 500 }
    if (dDays.size >= 3) {
        val kgR = body.lastOrNull { pos(it.weight) > 0 }
        val avgP = dDays.sumOf { it.second.p } / dDays.size
        val avgIn = dDays.sumOf { it.second.kcal } / dDays.size
        if (adv && kgR != null) {
            val avgC = dDays.sumOf { it.second.c } / dDays.size
            val avgF = dDays.sumOf { it.second.f } / dDays.size
            val kg = kgR.weight!!
            val n7 = ws.count { inDays(it, 1, 7) && wSetN(it) > 0 }
            val cpk = avgC / kg
            val fpct = if (avgIn > 0) avgF * 9 / avgIn * 100 else 0.0
            if (n7 >= 4 && cpk < 3) {
                tips += Tip(
                    "warn", tr("碳水只有每公斤 ${fmt(cpk, 1)} g", "Only ${fmt(cpk, 1)} g of carbs per kg", "Solo ${fmt(cpk, 1)} g di carboidrati per kg"),
                    tr(
                        "最近 ${dDays.size} 天平均碳水 ${jsRound(avgC).toLong()} g、脂肪 ${jsRound(avgF).toLong()} g（占热量 ${jsRound(fpct).toLong()}%），而这 7 天练了 $n7 次力量。大重量和高容量训练主要靠糖原供能，碳水太低时顶组和后半段的组质量会先掉。热量不变也能调：脂肪降到每公斤 0.7–0.8 g（约 ${jsRound(kg * 0.75).toLong()} g），省下的热量换成碳水，集中放在训练前 2–3 小时和训练后。",
                        "Over the last ${dDays.size} days you ate ${jsRound(avgC).toLong()} g of carbs and ${jsRound(avgF).toLong()} g of fat a day (${jsRound(fpct).toLong()}% of the calories), and lifted $n7 times in those 7 days. Heavy and long workouts run mostly on glycogen; with too few carbs, top sets and later sets suffer first. You can fix it without eating more: bring fat down to 0.7–0.8 g per kg (about ${jsRound(kg * 0.75).toLong()} g) and eat those calories as carbs, mostly 2–3 hours before training and after it.",
                        "Negli ultimi ${dDays.size} giorni hai mangiato ${jsRound(avgC).toLong()} g di carboidrati e ${jsRound(avgF).toLong()} g di grassi al giorno (il ${jsRound(fpct).toLong()}% delle calorie), con $n7 allenamenti di forza in quei 7 giorni. Gli allenamenti pesanti e lunghi vanno soprattutto a glicogeno; con pochi carboidrati ne risentono prima le serie top e le ultime serie. Puoi rimediare senza mangiare di più: porta i grassi a 0,7–0,8 g per kg (circa ${jsRound(kg * 0.75).toLong()} g) e mangia quelle calorie come carboidrati, soprattutto 2–3 ore prima dell'allenamento e dopo.",
                    ),
                )
            }
            val bp = dDays.map { (ds, _) -> dayItems(ds).filter { it.meal == "早餐" } }.filter { it.isNotEmpty() }.map { sumItems(it).p }
            if (bp.size >= 3) {
                val avgB = bp.sum() / bp.size
                val per = jsRound(kg * 0.4)
                if (avgB < per * 0.7) {
                    tips += Tip(
                        "info", tr("早餐蛋白质平均只有 ${jsRound(avgB).toLong()} g", "Only ${jsRound(avgB).toLong()} g of protein at breakfast", "Solo ${jsRound(avgB).toLong()} g di proteine a colazione"),
                        tr(
                            "全天总量够，但分配不均。每餐约每公斤 0.4 g（你大约 ${per.toLong()} g）、一天 4 餐，比集中在两顿大餐更有利于全天的肌肉蛋白合成。早餐加 3 个鸡蛋，或者一份希腊酸奶加一勺蛋白粉。",
                            "The day's total is enough but unevenly spread. About 0.4 g per kg a meal (${per.toLong()} g for you), 4 meals a day, builds more muscle than two big meals do. Add 3 eggs to breakfast, or Greek yogurt with a scoop of protein powder.",
                            "Il totale del giorno basta, ma è distribuito male. Circa 0,4 g per kg a pasto (${per.toLong()} g per te), 4 pasti al giorno, costruiscono più muscolo di due pasti abbondanti. Aggiungi 3 uova alla colazione, o yogurt greco con un misurino di proteine in polvere.",
                        ),
                    )
                }
            }
        }
        if (kgR != null && avgP > 0 && avgP < 1.4 * kgR.weight!!) {
            tips += Tip(
                "warn", tr("蛋白质吃得偏少", "Not enough protein", "Proteine insufficienti"),
                tr(
                    "最近 ${dDays.size} 天平均每天 ${jsRound(avgP).toLong()} g，约每公斤体重 ${fmt(avgP / kgR.weight, 1)} g。训练的人建议 1.6–2.2 g，每餐加一份蛋、肉、鱼、豆腐或奶就够了。",
                    "${jsRound(avgP).toLong()} g a day over the last ${dDays.size} days, about ${fmt(avgP / kgR.weight, 1)} g per kg of body weight. If you train, 1.6–2.2 g is best; a portion of eggs, meat, fish, tofu or dairy with each meal is enough.",
                    "${jsRound(avgP).toLong()} g al giorno negli ultimi ${dDays.size} giorni, circa ${fmt(avgP / kgR.weight, 1)} g per kg di peso corporeo. Se ti alleni, 1,6–2,2 g è l'ideale; basta una porzione di uova, carne, pesce, tofu o latticini a ogni pasto.",
                ),
            )
        }
        val es = dDays.map { dayEnergy(it.first) }.filter { it.missing.isEmpty() }
        if (es.isNotEmpty()) {
            val fo = es.sumOf { it.total } / es.size
            val ad = adaptiveTDEE()
            val avgOut = if (ad != null && abs(ad.tdee - fo) / fo <= 0.3) ad.tdee else fo
            if (p.goal == "减脂" && avgIn > avgOut - 150) {
                tips += Tip(
                    "warn", tr("减脂期热量缺口不够", "Not enough of a deficit to lose fat", "Deficit insufficiente per perdere grasso"),
                    tr(
                        "最近平均每天吃 ${fmtInt(r10(avgIn))} 千卡，消耗估算约 ${fmtInt(r10(avgOut))}。每天再少吃 300 千卡左右，比如减半碗米饭、换掉含糖饮料。",
                        "Lately you eat ${fmtInt(r10(avgIn))} kcal a day and burn about ${fmtInt(r10(avgOut))}. Eat some 300 kcal less a day: half a bowl of rice less, say, or no sugary drinks.",
                        "Ultimamente mangi ${fmtInt(r10(avgIn))} kcal al giorno e ne consumi circa ${fmtInt(r10(avgOut))}. Mangia circa 300 kcal in meno al giorno: per esempio mezza ciotola di riso in meno, o niente bevande zuccherate.",
                    ),
                )
            } else if (p.goal == "增肌" && avgIn < avgOut) {
                tips += Tip(
                    "warn", tr("增肌期吃得不够", "Not eating enough to gain muscle", "Non mangi abbastanza per aumentare la massa"),
                    tr(
                        "最近平均每天吃 ${fmtInt(r10(avgIn))} 千卡，比消耗估算 ${fmtInt(r10(avgOut))} 还少，肌肉很难长起来。每天加 300 千卡左右，比如一杯牛奶加一根香蕉。",
                        "Lately you eat ${fmtInt(r10(avgIn))} kcal a day, less than the ${fmtInt(r10(avgOut))} or so you burn, so muscle can hardly grow. Add some 300 kcal a day: a glass of milk and a banana, say.",
                        "Ultimamente mangi ${fmtInt(r10(avgIn))} kcal al giorno, meno delle circa ${fmtInt(r10(avgOut))} che consumi, quindi il muscolo fatica a crescere. Aggiungi circa 300 kcal al giorno: per esempio un bicchiere di latte e una banana.",
                    ),
                )
            }
        }
    }
    if (p.goal.isNullOrEmpty()) {
        tips += Tip(
            "info", tr("完善个人资料", "Complete your profile", "Completa il tuo profilo"),
            tr("填写目标、经验和每周训练天数后，提示和 AI 建议会更有针对性。", "With your goal, experience and training days a week, the tips and the AI's advice fit you better.", "Con obiettivo, esperienza e giorni di allenamento a settimana, i consigli e le indicazioni dell'IA si adattano meglio a te."),
            href = "#me",
        )
    }
    val order = mapOf("bad" to 0, "warn" to 1, "good" to 2, "info" to 3)
    return tips.sortedBy { order.getValue(it.lv) }.take(if (adv) 8 else 6)
}


/** 周一 … 周日 (the page's WD, by day of the week), or Mon … Sun. */
fun weekdayName(d: LocalDate): String {
    val i = d.dayOfWeek.value - 1
    return tr(listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[i], listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[i], listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")[i])
}

/** "12/4 周五", "Fri, Dec 4" */
fun dayName(d: LocalDate): String = tr("${md2(d)} ${weekdayName(d)}", "${weekdayName(d)}, ${md2(d)}", "${weekdayName(d)} ${md2(d)}")

private val FS_LABEL = mapOf("EASY" to "轻松", "HARD" to "吃力", "PARTIAL" to "没做完", "FAILED" to "失败")

/**
 * "跑步机 30 分钟 · 9 km/h · 约 330 千卡": a cardio item in words, the kcal estimated for [ds]'s
 * weight when none was typed (fmtCardio).
 */
fun CoreSource.fmtCardio(c: CoreCardio, withType: Boolean = true, ds: LocalDate? = null): String {
    val p = mutableListOf<String>()
    if (pos(c.min) > 0) p += fmt(c.min) + tr(" 分钟", " min", " min")
    if (pos(c.speed) > 0) p += "${fmt(c.speed, 1)} km/h"
    if (pos(c.km) > 0) p += "${fmt(c.km, 2)} km"
    if (pos(c.incline) > 0) p += tr("坡度 ${fmt(c.incline)}%", "${fmt(c.incline)}% incline", "${fmt(c.incline)}% di pendenza")
    if (pos(c.hr) > 0) p += tr("心率", "HR", "FC") + " ${jsRound(c.hr!!).toLong()}"
    if (pos(c.kcal) > 0) {
        p += "${jsRound(c.kcal!!).toLong()} " + tr("千卡", "kcal", "kcal")
    } else if (ds != null) {
        cardioKcal(c, weightOn(ds))?.let { p += tr("约 ${fmtInt(CoreFormat.r5(it.gross))} 千卡", "about ${fmtInt(CoreFormat.r5(it.gross))} kcal", "circa ${fmtInt(CoreFormat.r5(it.gross))} kcal") }
    }
    return ((if (withType) term(c.type ?: "") + " " else "") + p.joinToString(" · ")).trim()
}

/** One workout as a line, the way the AI reads it (workoutLine). */
fun CoreSource.workoutLine(w: CoreWorkout): String {
    val ex = w.exercises.joinToString("；") { e ->
        "${e.name}(${names.group(e)}) " + validSets(e).joinToString(", ") { s ->
            (if (pos(s.w) > 0) fmt(s.w) + "kg" else "自重") + "×" + jsNum(s.r) +
                (setRpe(s)?.let { "@RPE" + fmt(it) } ?: "") + (FS_LABEL[s.fs]?.let { "（$it）" } ?: "")
        }
    }
    val ca = w.cardio.joinToString("；") { fmtCardio(it, true, w.date) }
    return "- ${w.date} ${weekdayName(w.date)}" + (if (!w.title.isNullOrEmpty()) " 「${w.title}」" else "") + "：" +
        ex.ifEmpty { "无力量训练" } +
        (if (ca.isNotEmpty()) " ｜有氧：$ca" else "") +
        (if (pos(w.duration) > 0) " ｜时长 ${jsNum(w.duration)} 分钟" else "") +
        (if (pos(w.rpe) > 0) " ｜RPE ${jsNum(w.rpe)}" else "") +
        (if (!w.notes.isNullOrEmpty()) " ｜备注：${w.notes}" else "")
}
