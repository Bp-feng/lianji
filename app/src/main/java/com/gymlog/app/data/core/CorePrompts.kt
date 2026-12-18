package com.gymlog.app.data.core

import com.gymlog.app.data.Lang
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.r10
import com.gymlog.app.data.inLanguage
import com.gymlog.app.data.lianji.MEALS

// The AI's prompts, ported from the CORE block (coachRules, buildContext, reviewAsk, fitPlanAsk,
// foodPrompt, taskInput) for the own-key mode, where the phone asks the AI itself. The coach function
// builds the same words on the server; CorePromptsTest checks every task word for word against what
// the page's own code wrote for the fixtures. Always Chinese, as on the server: the app asks for the
// answer in its own language at the end of the question (CoachTasks).

/** One turn of what the AI reads: "user" or "assistant". */
data class AiTurn(val role: String, val content: String)

/** What a task sends: the turns (the last one a question), whether a JSON answer is wanted, and 快速 / 标准 / 深入 (null: 标准). */
data class AiInput(val turns: List<AiTurn>, val json: Boolean, val tier: String? = null)

/** 快速 / 标准 / 深入 (AI_TIERS). */
val AI_TIERS = listOf("quick", "default", "complex")

private const val COACH_RULES = """你是一位专业、务实的私人力量与体能教练，也懂运动营养。下面是用户在健身记录网页「练迹」里的资料和训练数据。回答时请遵守：
1. 用简体中文，语气直接、友好，像教练当面说话，不说空话。
2. 建议要基于数据：引用具体日期、重量、次数和组数；给计划时写清动作、组数×次数、重量或 RPE、组间休息。
3. 用简短小标题和要点组织；排课表可以用 Markdown 表格。一般控制在 400 字以内，用户要详细计划时可以更长。
4. 数据不够时直接说缺什么，并在现有信息下给一个合理的默认建议。
5. 安全第一：涉及疼痛、伤病、心血管症状或极端节食时，建议先咨询医生或康复师，不做诊断。
6. 不编造用户没有记录的数据。标记为示例的数据不是用户本人的真实记录。"""

private const val COACH_ADV = """
【用户是高水平训练者】用户有多年系统训练经验，请按教练对教练、同行交流的标准回答：
7. 不要把大众指南当硬性规则复述，例如“每肌群每周 10–20 组”“每周休息 1–2 天”“单次训练别超过 1 小时”。用户选择每天训练，就在这个前提下管理疲劳：轮换重日和轻日、调整单次课容量和动作选择，而不是劝他休息；只有数据显示表现在下滑时才建议减量或减载。
8. 用高阶指标分析：主项预估 1RM 的趋势（有 RPE 时按 RPE 折算）、有效组（离力竭 3 次以内）而不是总组数、单次课同一肌群的组数、同类动作的重复、刺激和疲劳的比值、主项频率和专项性、有氧对力量的干扰（方式、跑量、和力量课的间隔）、减脂速度（每周体重变化占体重的 %）、能量可用性、训练日和休息日的碳水分配、每餐蛋白质分配。
9. 处方要能直接执行：主项写顶组的 RPE 或 %1RM，加回退组（例如顶组 1×3 @RPE8，回退组 −8–10% 做 3×3），并写递进规则；辅助动作写 RIR 目标和加重条件。简短说明为什么这样安排。
10. 判断热量缺口时，公式估算对高训练量的人误差大（±400–500 千卡很常见），优先看体重的 7 天平均趋势和力量表现。数据不够就明说不确定，不要据此下强结论。
11. 语气直接，指出问题就够了，不需要鼓励性的客套话，也不需要新手式的安全提醒（伤病、疼痛相关的除外）。
12. 用户记录里组数很多、每组重量和次数完全一样、又没有 RPE 时，指出这些组可能不全是有效组，并让用户补记 RPE，而不是只说“训练量太大”。"""

/** JavaScript's truthiness for a number: not missing, not 0, not NaN. */
private fun given(d: Double?) = d != null && d != 0.0 && !d.isNaN()

/** Math.round(x) as JavaScript writes it. */
private fun rounded(x: Double) = jsRound(x).toLong().toString()

/** The rules the coach answers by, with more for a 高水平 user (coachRules). */
fun CoreSource.coachRules(): String = COACH_RULES + if (isAdv(profile)) COACH_ADV else ""

/** What the weekly review asks for (reviewAsk). */
fun CoreSource.reviewAsk(): String {
    val adv = isAdv(profile)
    val d = profile.days?.takeIf { !it.isNaN() } ?: 0.0
    return "请写一份「本周训练点评」，分三部分：\n### 做得好的\n### 需要注意\n### 接下来 7 天怎么练\n" +
        "最后一部分按天列出（例如「周四：……」），写清主要动作、组数×次数、目标重量或 RPE。" +
        (if (d != 0.0) "用户计划每周训练 ${jsNum(d)} 天，按这个天数排。" else "") +
        (if (adv) "主项写顶组 RPE 和回退组，辅助动作写 RIR；需要注意的部分要按严重程度排序，并说明依据。全文 500 字左右。" else "全文 350 字左右。") +
        "如果记录很少，直接说明，并给一个适合起步的一周安排。"
}

/** The user's data as the AI reads it (buildContext). The page's 示例数据 notes are left out: the phone has none. */
fun CoreSource.buildContext(): String {
    val p = profile
    val l = mutableListOf<String>()
    val t = today
    val ws = workouts
    val pf = listOf(
        "性别" to p.sex,
        "年龄" to p.age?.takeIf(::given)?.let { "${jsNum(it)} 岁" },
        "身高" to p.height?.takeIf(::given)?.let { "${jsNum(it)} cm" },
        "训练目标" to p.goal,
        "训练经验" to p.level,
        "计划每周训练" to p.days?.takeIf(::given)?.let { "${jsNum(it)} 天" },
        "可用器械" to p.equipment,
        "伤病或限制" to p.injuries,
        "其他" to p.notes,
    ).filter { !it.second.isNullOrEmpty() }
    l += "【用户资料】"
    l += if (pf.isNotEmpty()) pf.joinToString("；") { "${it.first}：${it.second}" } else "（用户还没填写个人资料）"
    l += "【今天】$t ${weekdayName(t)}"
    l += "【训练记录】共 ${ws.size} 次" + if (ws.isNotEmpty()) "，最早 ${ws.last().date}，最近 ${ws.first().date}" else ""
    val recent = ws.filter { daysBetween(it.date, t) in 0L..35L }.take(30)
    if (recent.isNotEmpty()) {
        l += "【最近 5 周训练明细】（格式：动作(肌群) 重量×次数[@RPE]，逗号分隔的每一项是一组；没写 RPE 表示用户没记）"
        recent.forEach { l += workoutLine(it) }
    }
    if (ws.isNotEmpty()) {
        l += "【近 12 周每周汇总】（周一开始）"
        weekly(12).filter { it.sessions > 0 }.forEach { k ->
            l += "- ${md2(k.start)} 这周：${k.sessions} 次，训练量 ${fmtInt(k.vol)} kg" +
                (if (given(k.cardio)) "，有氧 ${jsNum(k.cardio)} 分钟" else "") +
                "；组数 " + k.sets.entries.joinToString(" ") { "${it.key}${it.value}" }.ifEmpty { "无" } +
                if (k.current) "（本周进行中）" else ""
        }
    }
    val lifts = liftData().take(8)
    if (lifts.isNotEmpty()) {
        l += "【主要动作预估 1RM（Epley；有 RPE 时把剩余次数也算进去）】"
        lifts.forEach { lift ->
            val sm = liftSummary(lift)
            l += "- ${lift.name}：近 4 周最好 ${fmt(sm.cur.e1)} kg（${fmt(sm.cur.set.w)}kg×${jsNum(sm.cur.set.r)}" +
                (setRpe(sm.cur.set)?.let { "@RPE" + fmt(it) } ?: "") + "，${sm.cur.date}）" +
                (sm.prev?.let { "；4–8 周前最好 ${fmt(it)} kg" } ?: "")
        }
    }
    val bs = body.takeLast(15)
    if (bs.isNotEmpty()) {
        l += "【身体数据（最近 15 条）】"
        bs.forEach { b ->
            l += "- ${b.date}" +
                (if (given(b.weight)) " 体重 ${jsNum(b.weight)}kg" else "") +
                (if (given(b.bodyFat)) " 体脂 ${jsNum(b.bodyFat)}%" else "") +
                (if (given(b.waist)) " 腰围 ${jsNum(b.waist)}cm" else "") +
                (if (given(b.steps)) " 步数 ${jsNum(b.steps)}" else "") +
                (if (!b.notes.isNullOrEmpty()) " 备注：${b.notes}" else "")
        }
    }
    val ew = energyWeek().filter { it.e.missing.isEmpty() }
    if (ew.isNotEmpty()) {
        val avg = ew.fold(0.0) { a, x -> a + x.e.total } / ew.size
        val last = ew.last()
        val te = last.e
        l += "【每日消耗估算】近 ${ew.size} 天平均约 ${fmtInt(r10(avg))} 千卡/天。${last.ds}：基础代谢约 ${fmtInt(r10(te.bmr))}（${te.method}），" +
            "日常活动与消化约 ${fmtInt(r10(te.neat))}（${te.neatNote}），训练约 ${fmtInt(r10(te.ex.kcal))}，合计约 ${fmtInt(r10(te.total))}。这些是估算，误差约 ±10–15%。"
    }
    // A food whose meal isn't one of the four counts as 加餐.
    fun mealOf(x: CoreFood) = x.meal?.takeIf { it in MEALS } ?: "加餐"
    val dl = mutableListOf<String>()
    for (i in 0L until 7L) {
        val ds = t.minusDays(i)
        val s = dayIntake(ds)
        if (s.kcal <= 0) continue
        val its = dayItems(ds)
        val pm = MEALS.mapNotNull { m -> its.filter { mealOf(it) == m }.takeIf { it.isNotEmpty() }?.let { "$m ${rounded(sumItems(it).p)} g" } }
        dl += "- $ds" + (if (i == 0L) "（今天，可能还没吃完）" else "") +
            "：${fmtInt(s.kcal)} 千卡，蛋白质 ${rounded(s.p)} g，碳水 ${rounded(s.c)} g，脂肪 ${rounded(s.f)} g" +
            if (pm.size > 1) "（各餐蛋白质：${pm.joinToString("、")}）" else ""
    }
    if (dl.isNotEmpty()) {
        l += "【饮食记录（近 7 天）】"
        l += dl
        val ti = dayItems(t)
        if (ti.isNotEmpty()) {
            l += "今天吃了：" + MEALS.mapNotNull { m ->
                ti.filter { mealOf(it) == m }.takeIf { it.isNotEmpty() }?.let { its ->
                    "$m：" + its.joinToString("、") { x ->
                        val q = x.qty?.takeIf(::given) ?: 1.0
                        x.name.orEmpty() + (if (!x.unit.isNullOrEmpty()) "（${x.unit}）" else "") +
                            (if (q != 1.0) " ×${jsNum(x.qty)}" else "") + " ${rounded((x.kcal?.takeIf(::given) ?: 0.0) * q)} 千卡"
                    }
                }
            }.joinToString("；")
        }
    } else {
        l += "【饮食记录】用户还没有记录饮食。"
    }
    adaptiveTDEE()?.let { ad ->
        l += "【按饮食和体重反推的实际消耗】约 ${fmtInt(r10(ad.tdee))} 千卡/天（${ad.n} 天饮食记录，体重每周 ${sign(ad.slopeWk, 2)} kg）。"
    }
    val tips = computeTips()
    if (tips.isNotEmpty()) {
        l += "【页面规则检测到的提示】"
        tips.forEach { l += "- ${it.t}：${it.d}" }
    }
    return l.joinToString("\n")
}

/** The food estimate's question, for [text] and/or a photo (foodPrompt). */
fun CoreSource.foodPrompt(text: String, hasImg: Boolean): String =
    "你是营养师助手。估算用户吃的食物的热量和三大营养素" + (if (hasImg) "（结合图片，根据餐具和食物体积判断份量）" else "") + "。\n" +
        "今天是 $today（${weekdayName(today)}）。\n" +
        """只回复一个 JSON 对象，不要其他文字。格式示例：
{"items":[{"name":"牛肉面","unit":"1 大碗（约 600 g）","kcal":550,"p":25,"c":80,"f":14,"meal":"午餐"},{"name":"卤蛋","unit":"1 个","kcal":80,"p":7,"c":1,"f":5,"meal":"午餐"}],"meal":"午餐","date":null,"note":""}
规则：
- 每种食物或饮料单独一项。kcal 是这一份的总热量（千卡），p、c、f 分别是这一份的蛋白质、碳水、脂肪克数。
- 份量没说清时，按中国常见的一人份估计，并在 unit 里写明你的假设，例如“1 碗，约 150 g 熟米饭”。
- 炒菜和外卖要把烹饪用油、酱料算进去；饮料、酒、零食也要算。
- 每一项都写 meal，只能是 早餐、午餐、晚餐、加餐（夜宵、下午茶算加餐）。用户一次说了好几餐（例如“早餐……午餐……晚餐……”）时，把每项分到它所在的那一餐；描述里完全没提餐次就写 null。
- 外层的 meal：所有食物都属于同一餐时写这一餐，否则写 null。
- name 只写食物本身，不要把“早餐”“午餐”之类的餐次写进 name。
- date：用户说了“昨天”之类才换算成具体日期，否则写 null。
- note：份量或做法很不确定时，用一句话说明；否则留空。
用户描述：
""" + "\"\"\"\n" + text.ifEmpty { "（只有图片）" } + "\n\"\"\""

/** The 7-day plan's question: tomorrow and the six days after, as JSON the app can import (fitPlanAsk). */
fun CoreSource.fitPlanAsk(): String {
    val dates = (1L..7L).map { today.plusDays(it) }.joinToString("、") { "${weekdayName(it)} ${md2(it)}" }
    val lib = names.lib.joinToString("、")
    return "请按上面的数据，为用户排从明天开始 7 天的训练计划（$dates），要导入到用户手机上的练迹 App（安卓力量训练记录 App，带组间休息计时）。只回复一个 JSON 对象，不要其他文字。格式示例：\n" +
        """{"plans":[{"name":"周四 腿（重）","exercises":[{"name":"深蹲","sets":4,"reps":3,"weightKg":130,"restSeconds":240,"note":"第 1 组顶组 142.5 kg @RPE8"},{"name":"罗马尼亚硬拉","sets":3,"reps":8,"weightKg":90,"restSeconds":150,"note":"RIR 2"},{"name":"平板支撑","sets":3,"durationSec":60,"restSeconds":60}],"cardio":[{"name":"爬坡","min":30,"speed":4.5,"incline":13}],"cardioNote":"力量后接着做；今天不跑步"}]}
规则：
- 7 天每天一项，name 以星期开头，例如“周四 腿（重）”“周日 休息”，不超过 12 个字，各项 name 不能重复。
- 休息日或只有有氧的日子，exercises 写空数组。
- 动作名只用这些标准叫法：""" + lib + """。
- 同一天里同一个动作只能出现一次（App 每个动作一天只开一次）。顶组和回退组重量不同时，weightKg 写回退组重量，sets 写总组数，在 note 里写清顶组。
- weightKg：用户记录里有这个动作，就按记录、RPE 和进步规则给出具体重量（按 2.5 kg 取整，哑铃写单只重量）；自重动作写 0，负重引体之类写附加重量。
- 计时动作（平板支撑、侧平板支撑、空心支撑、靠墙静蹲、L 字支撑、哥本哈根侧桥、单杠悬垂、靠墙倒立、捏杠铃片）写 durationSec，不写 reps。
- restSeconds：主项 180–300，复合辅助动作 90–150，孤立动作 60–90。
- 有氧不要放进 exercises，写在 cardio 数组里（会一起导入 App）：name 只用这些叫法：""" + names.cardio.joinToString("、") + """；min 是分钟；跑步机或爬坡写 speed（km/h）和 incline（坡度 %），其他写 null。cardioNote 用一句话补充时间安排（比如“傍晚 5 点跑，和力量隔开 4 小时以上”），可以不写。遵守力量和跑步隔开、重腿日前一天不跑长距离的原则。
- note 不超过 20 个字，可以不写。"""
}

/** The chat as sent: user and assistant turns with words, the last 12, starting with a question (chatTurns). */
private fun cleanTurns(history: List<AiTurn>): List<AiTurn> {
    val t = history.filter { (it.role == "user" || it.role == "assistant") && it.content.isNotEmpty() }.takeLast(12).toMutableList()
    while (t.isNotEmpty() && t[0].role != "user") t.removeAt(0)
    return t
}

/**
 * What [task] sends, as the coach function builds it (taskInput): "chat" with [history] (ending with the
 * question) and [tier]; "review" and "plan" with nothing ([advice] is the last weekly review, for the plan);
 * "food" with [text] and/or a photo ([hasImg]). Null for any other task. Built in Chinese whatever the
 * app's language.
 */
fun CoreSource.taskInput(
    task: String,
    text: String = "",
    history: List<AiTurn> = emptyList(),
    tier: String? = null,
    hasImg: Boolean = false,
    advice: String? = null,
): AiInput? = inLanguage(Lang.ZH) {
    fun ask(content: String) = listOf(AiTurn("user", content))
    when (task) {
        "chat" -> AiInput(
            ask(coachRules() + "\n\n" + buildContext() + "\n\n以上是我的资料和记录，下面是我的问题。") + cleanTurns(history),
            json = false,
            tier = if (tier in AI_TIERS) tier else "default",
        )
        "review" -> AiInput(ask(coachRules() + "\n\n" + buildContext() + "\n\n" + reviewAsk()), json = false)
        "plan" -> {
            val adv = if (!advice.isNullOrEmpty()) "\n\n【最近一次 AI 周点评】\n$advice" else ""
            AiInput(ask(coachRules() + "\n\n" + buildContext() + adv + "\n\n" + fitPlanAsk()), json = true)
        }
        "food" -> AiInput(ask(foodPrompt(text, hasImg)), json = true)
        else -> null
    }
}
