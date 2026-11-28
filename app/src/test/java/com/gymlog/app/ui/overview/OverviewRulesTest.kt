package com.gymlog.app.ui.overview

import com.gymlog.app.data.core.CoreBody
import com.gymlog.app.data.core.CoreCardio
import com.gymlog.app.data.core.CoreExercise
import com.gymlog.app.data.core.CoreProfile
import com.gymlog.app.data.core.CoreSet
import com.gymlog.app.data.core.CoreSource
import com.gymlog.app.data.core.CoreWorkout
import com.gymlog.app.data.core.LianjiNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** The 总览's sections around the rules, worded as the web page's renderOverview. */
class OverviewRulesTest {
    private val names = LianjiNames.parse(File("src/main/assets/lianji-names.json").readText())
    private val today = LocalDate.parse("2026-11-28") // a Saturday
    private fun d(s: String) = LocalDate.parse(s)
    private fun sets(n: Int, w: Double, r: Double) = List(n) { CoreSet(w, r) }

    private val bench = CoreWorkout(d("2026-11-24"), "", listOf(CoreExercise("杠铃卧推", sets = sets(3, 100.0, 5.0))), duration = 60.0, rpe = 8.0, sessionId = 1)
    private val squat = CoreWorkout(
        d("2026-11-26"), "", listOf(CoreExercise("杠铃深蹲", sets = sets(4, 120.0, 5.0))),
        cardio = listOf(CoreCardio("跑步机", min = 30.0, kcal = 300.0)), duration = 90.0, src = "fit", sessionId = 2,
    )
    private val lastWeek = CoreWorkout(d("2026-11-17"), "胸", listOf(CoreExercise("杠铃卧推", sets = sets(3, 90.0, 5.0))), duration = 60.0)

    private fun source(body: List<CoreBody> = listOf(CoreBody(d("2026-11-18"), weight = 81.25), CoreBody(d("2026-11-25"), weight = 80.75))) =
        CoreSource(
            workouts = listOf(bench, squat, lastWeek),
            body = body,
            meals = emptyList(),
            profile = CoreProfile(sex = "男", age = 30.0, height = 180.0, goal = "减脂", days = 4.0, activity = "久坐"),
            today = today,
            zone = ZoneId.of("Europe/Rome"),
            names = names,
        )

    @Test
    fun `the four cards compare this week with last week up to the same day`() {
        val s = stats(source())
        assertEquals(Stat("本周训练", "2", "/ 4 次", "还差 2 次", pips = 2 to 4), s[0])
        // 3900 kg against 1350 kg on 11/16–11/21.
        assertEquals(Stat("本周训练量", "3,900", "kg", "+189% 比上周同期", Trend.UP), s[1])
        assertEquals(Stat("本周有氧", "30", "分钟", "上周同期为 0"), s[2])
        // As the web shows it: against the first weigh-in a week or more before.
        assertEquals(Stat("体重", "80.8", "kg", "−0.5 kg 较 11/18"), s[3]) // one decimal, as fmt shows it
        assertEquals(Stat("体重", "—", null, "还没有体重记录"), stats(source(body = emptyList()))[3])
        assertEquals("2026 年 11 月 28 日 · 周六", headerDate(today))
    }

    @Test
    fun `the energy card says what is missing, or gives the day`() {
        val missing = energyCard(source(body = emptyList()), today) as EnergyCard.Missing
        assertEquals("估算每天消耗多少千卡，需要知道你的体重。", missing.text)
        assertTrue(missing.needWeight)
        val shown = energyCard(source(), today) as EnergyCard.Shown
        assertEquals("今天 · 11/28 周六", shown.dayLabel)
        assertEquals("今天还没记录饮食", shown.intake)
        assertEquals("去记录", shown.dietLink)
        assertEquals(7, shown.bars.size)
        assertEquals("今天", shown.bars.last().label)
        assertEquals("日", shown.bars[0].label) // Sunday 11/22
        val thu = energyCard(source(), d("2026-11-26")) as EnergyCard.Shown
        assertEquals("11/26 周四", thu.dayLabel)
        assertTrue(thu.exNote, thu.exNote.startsWith("跑步机 30 分钟 "))
        assertTrue(thu.exNote.endsWith(" · 只算比静坐多出的部分"))
    }

    @Test
    fun `charts get the page's axes`() {
        assertEquals(listOf(0.0, 1000.0, 2000.0, 3000.0, 4000.0), niceTicks(3900.0, 4))
        assertEquals(listOf(0.0, 250.0, 500.0, 750.0, 1000.0), niceTicks(1000.0, 4))
        val vol = volumeChart(source())!!
        assertEquals(8, vol.size) // at least 8 weeks, though the history has two
        assertEquals("本周", vol.last().label)
        assertEquals(3900.0, vol.last().vol, 0.0)
        assertEquals("11/16–11/22\n训练量 1,350 kg\n1 次训练", vol[6].tip)

        val wt = weightChart(source())!!
        assertEquals(listOf(0.5f, 1f), wt.points.map { it.x }) // two weeks wide at least
        assertEquals(listOf("11/11", "11/15", "11/20", "11/25"), wt.xLabels)
        assertEquals(80.0, wt.ymin, 1e-9)
        assertEquals(82.0, wt.ymax, 1e-9)
        assertEquals(0.5, wt.step, 1e-9)
        assertEquals("11/25 周三\n体重 80.8 kg\n7 日均值 80.75 kg", wt.points.last().tip)
        assertNull(weightChart(source(body = emptyList())))
    }

    @Test
    fun `lifts list the main lifts first, with the plates of the heaviest set`() {
        val lifts = liftRows(source())!!
        assertEquals(listOf("杠铃深蹲", "杠铃卧推"), lifts.map { it.name })
        val b = lifts[1]
        assertEquals("最佳一组 100 kg × 5 · 11/24", b.best)
        assertEquals("116.7", b.e1)
        assertEquals("近 4 周新动作", b.delta)
        assertEquals(2, b.spark.size)
        assertEquals("上次最重 100 kg = 20 kg 杆 + 每侧 25 + 15", b.plates!!.label)
        assertEquals("上次最重 102.5 kg = 20 kg 杆 + 每侧 25 + 15 + 1.25", plateLoad(102.5)!!.label)
        assertEquals("上次最重 空杆 20 kg", plateLoad(20.0)!!.label)
        assertNull(plateLoad(19.0))
    }

    @Test
    fun `groups and recent workouts read as on the web`() {
        val (bars, scale) = groupBars(source())!!
        assertEquals(24, scale)
        assertEquals(listOf("胸部", "背部", "肩部", "手臂", "腿部", "臀部", "核心"), bars.map { it.group })
        assertEquals(3, bars[0].sets)
        assertEquals(4, bars[4].sets)
        val recent = recentRows(source())
        assertEquals(3, recent.size)
        val r = recent[0]
        assertEquals("26", r.day)
        assertEquals("11月 周四", r.monthDay)
        assertEquals("腿部 + 有氧", r.title)
        assertTrue(r.fromApp)
        assertEquals("杠铃深蹲 120 kg · 4×5；跑步机 30 分钟 · 300 千卡", r.summary)
        assertEquals("2,400 kg", r.vol)
        assertNull(r.rpe)
        assertEquals(2L, r.sessionId)
        assertEquals("胸", recent[2].title)
        assertEquals("RPE 8", recent[1].rpe)
    }
}
