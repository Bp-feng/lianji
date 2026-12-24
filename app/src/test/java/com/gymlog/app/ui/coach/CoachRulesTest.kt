package com.gymlog.app.ui.coach

import com.gymlog.app.data.ai.ChatMessage
import com.gymlog.app.data.ai.chatToKeep
import com.gymlog.app.data.ai.chatToSend
import com.gymlog.app.data.core.CoreBody
import com.gymlog.app.data.core.CoreFood
import com.gymlog.app.data.core.CoreMealDay
import com.gymlog.app.data.core.CoreProfile
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.CoreWorkout
import com.gymlog.app.data.core.PlanCardio
import com.gymlog.app.data.core.PlanLift
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The 教练 page's words against the web page's (renderCoachSide, renderFitPlan). */
class CoachRulesTest {
    private val today = LocalDate.of(2026, 11, 30)

    @Test
    fun `what the coach sees is counted like on the web page`() {
        val src = CoreSource(
            workouts = listOf(today, today.minusDays(35), today.minusDays(36), today.plusDays(1)).map { CoreWorkout(date = it) },
            body = listOf(CoreBody(today, weight = 80.0), CoreBody(today.minusDays(1), steps = 8000.0)),
            meals = listOf(CoreMealDay(today, listOf(CoreFood("早餐", "燕麦", kcal = 300.0))), CoreMealDay(today.minusDays(1), emptyList())),
            profile = CoreProfile(sex = "男", age = 0.0, height = 180.0, goal = "", level = "入门（6 个月到 2 年）"),
            today = today,
            zone = ZoneId.of("Europe/Rome"),
        )
        assertEquals(
            listOf(
                SeesLine("个人资料：已填 3/6 项", profileLink = true),
                SeesLine("训练记录：共 4 次，其中最近 5 周的 2 次带明细"),
                SeesLine("身体数据：2 条"),
                SeesLine("饮食记录：1 天"),
                SeesLine("每周汇总、主项预估 1RM 和页面提示"),
            ),
            coachSees(src),
        )
        val empty = CoreSource(emptyList(), emptyList(), emptyList(), CoreProfile(), today, ZoneId.of("Europe/Rome"))
        assertEquals(SeesLine("个人资料：未填写", profileLink = true), coachSees(empty)[0])
        val full = CoreSource(emptyList(), emptyList(), emptyList(), CoreProfile("女", 30.0, 165.0, "增肌", "进阶（2 年以上）", 4.0), today, ZoneId.of("Europe/Rome"))
        assertEquals(SeesLine("个人资料：已填 6/6 项"), coachSees(full)[0])
    }

    @Test
    fun `plan lines read like the web page's preview`() {
        assertEquals("4 × 8 · 72.5 kg · 休息 2.5 分钟", liftLine(PlanLift("卧推", 4, 8, 72.5, null, 150, "")))
        assertEquals("3 × 12 · 自重 · 休息 75 秒", liftLine(PlanLift("引体向上", 3, 12, 0.0, null, 75, "")))
        assertEquals("3 × 10 · 自重", liftLine(PlanLift("俯卧撑", 3, 10, null, null, null, "")))
        assertEquals("3 × 60 秒 · 休息 1 分钟", liftLine(PlanLift("平板支撑", 3, null, null, 60, 60, "")))
        assertEquals("3 × 5 · 100 kg", liftLine(PlanLift("深蹲", 3, 5, 100.0, null, 0, "")))
        assertEquals("30 分钟 · 4.5 km/h · 坡度 13%", cardioLine(PlanCardio("爬坡", 30, 4.5, 13.0)))
        assertEquals("20 分钟 · 坡度 0%", cardioLine(PlanCardio("跑步机", 20, null, 0.0)))
        assertEquals("15 分钟", cardioLine(PlanCardio("登山机", 15, null, null)))
        assertEquals("4 分钟", fmtRest(240))
        assertEquals("1.5 分钟", fmtRest(90))
        assertEquals("75 秒", fmtRest(75))
        assertEquals("45 秒", fmtRest(45))
    }

    @Test
    fun `a question asked again after it got no answer goes once`() {
        fun q(s: String) = ChatMessage("user", s)
        fun a(s: String, note: String? = null, err: Boolean = false) = ChatMessage("assistant", s, note, err)
        fun sent(vararg chat: ChatMessage, q: String) = chatToSend(chat.toList(), q).map { it.content }
        val failed = a("", "网络连不上", err = true)
        assertEquals(listOf("深蹲怎么加重"), sent(q("深蹲怎么加重"), failed, q("深蹲怎么加重"), failed, q = "深蹲怎么加重"))
        // Opened again, the app has kept the questions but not the failures.
        assertEquals(listOf("深蹲怎么加重", "每周加 2.5 kg", "卧推呢"), sent(q("深蹲怎么加重"), q("深蹲怎么加重"), a("每周加 2.5 kg"), q = "卧推呢"))
        // What the failed question said still counts for another one.
        assertEquals(listOf("我膝盖疼", "怎么练腿"), sent(q("我膝盖疼"), failed, q = "怎么练腿"))
        // An answered question may be asked again, and a stopped answer's words go along.
        assertEquals(listOf("今天练什么", "先热身", "今天练什么"), sent(q("今天练什么"), a("先热身", "已停止"), q = "今天练什么"))
    }

    @Test
    fun `the chat keeps its last 20 messages with words`() {
        val chat = (1..25).map { ChatMessage(if (it % 2 == 1) "user" else "assistant", "第 $it 条") } +
            ChatMessage("assistant", "", note = "网络连不上", err = true)
        val kept = chatToKeep(chat)
        assertEquals(20, kept.size)
        assertEquals("第 6 条", kept.first().content)
        assertEquals("第 25 条", kept.last().content)
    }
}
