package com.gymlog.app.data.lianji

import com.gymlog.app.data.sync.PullAction
import com.gymlog.app.data.sync.SupabaseApi
import com.gymlog.app.data.sync.SyncRows
import com.gymlog.app.data.sync.pullAction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** 练迹's tables on the wire (rows as the web page's cloud.js writes them) and the rules for their own sync state. */
class LianjiSyncTest {
    private fun row(json: String) = Json.parseToJsonElement(json).jsonObject
    private val day = LocalDate.parse("2026-11-27")

    @Test
    fun `food sent to the server keeps within its checks`() {
        val m = MealItem(id = 3, date = day, meal = "夜宵", name = "  ", unit = " ", qty = 0.0, kcal = 30000.0, proteinG = -1.0, carbsG = 12.5, src = "a".repeat(30))
        val r = SyncRows.meal(m, "u-m", 42)
        assertEquals(JsonPrimitive("u-m"), r["id"])
        assertEquals(JsonPrimitive("2026-11-27"), r["date"])
        assertEquals(JsonPrimitive("加餐"), r["meal"]) // only the four meals
        assertEquals(JsonPrimitive("食物"), r["name"])
        assertEquals(JsonNull, r["unit"])
        assertEquals(JsonPrimitive(1.0), r["qty"])
        assertEquals(JsonPrimitive(0.0), r["kcal"])
        assertEquals(JsonNull, r["protein_g"])
        assertEquals(JsonPrimitive(12.5), r["carbs_g"])
        assertEquals(20, (r["src"] as JsonPrimitive).content.length)
        assertEquals(JsonPrimitive(42L), r["client_modified_at"])
        assertEquals(JsonPrimitive(false), r["deleted"])
    }

    @Test
    fun `food read from the server`() {
        val m = SyncRows.toMeal(
            row("""{"id":"u","date":"2026-11-27","meal":"午餐","name":"牛肉面","unit":"1 大碗","qty":1.5,"kcal":550,"protein_g":25,"carbs_g":80,"fat_g":14,"src":"ai"}"""),
            7,
        )!!
        assertEquals(MealItem(7, day, "午餐", "牛肉面", "1 大碗", 1.5, 550.0, 25.0, 80.0, 14.0, "ai"), m)
        assertEquals("加餐", SyncRows.toMeal(row("""{"date":"2026-11-27","meal":"下午茶","name":"蛋糕"}"""), 0)!!.meal)
        assertEquals(1.0, SyncRows.toMeal(row("""{"date":"2026-11-27","meal":"早餐","name":"粥","qty":null,"kcal":null}"""), 0)!!.qty, 0.0)
        assertNull(SyncRows.toMeal(row("""{"date":"2026-11-27","meal":"早餐","name":" "}"""), 0))
        assertNull(SyncRows.toMeal(row("""{"date":"昨天","meal":"早餐","name":"粥"}"""), 0))
    }

    @Test
    fun `weekly reviews both ways`() {
        val n = CoachNote(2, "多练背。", Instant.parse("2026-11-24T08:00:00Z"))
        val r = SyncRows.coachNote(n, "u-n", 9)
        assertEquals(JsonPrimitive("2026-11-24T08:00:00Z"), r["created_at"])
        assertEquals(n, SyncRows.toCoachNote(row("""{"id":"u-n","text":"多练背。","created_at":"2026-11-24T08:00:00+00:00"}"""), 2))
        // No time from the server: its modified time stands in.
        assertEquals(Instant.ofEpochMilli(5), SyncRows.toCoachNote(row("""{"text":"x","client_modified_at":5}"""), 0)!!.createdAt)
    }

    @Test
    fun `a day of the body log both ways, deletion included`() {
        val b = BodyLog(day, weightKg = 81.2, bodyFatPct = 90.0, waistCm = 80.0, steps = 300_000, notes = "早上空腹", modifiedAt = 77, dirty = true)
        val r = SyncRows.bodyLog(b, "user-1")
        assertEquals(JsonPrimitive("user-1"), r["user_id"])
        assertEquals(JsonPrimitive(81.2), r["weight_kg"])
        assertEquals(JsonNull, r["body_fat_pct"]) // outside 1..75
        assertEquals(JsonNull, r["steps"])
        assertEquals(JsonPrimitive(77L), r["client_modified_at"])
        assertEquals(JsonPrimitive(true), SyncRows.bodyLog(b.copy(deleted = true), "user-1")["deleted"])

        val down = SyncRows.toBodyLog(row("""{"date":"2026-11-27","weight_kg":81.2,"waist_cm":80,"steps":9000,"notes":"","client_modified_at":77,"deleted":false}"""))
        assertEquals(BodyLog(day, weightKg = 81.2, waistCm = 80.0, steps = 9000, modifiedAt = 77, dirty = false), down)
    }

    @Test
    fun `the profile both ways`() {
        val p = Profile(sex = "其他", age = 27, heightCm = 172.0, goal = "增肌", level = "高水平（多年系统训练）", daysPerWeek = 9, modifiedAt = 3, dirty = true)
        val r = SyncRows.profile(p, "user-1")
        assertEquals(JsonNull, r["sex"]) // only 男 or 女
        assertEquals(JsonPrimitive(27), r["age"])
        assertEquals(JsonNull, r["days_per_week"])
        assertEquals(JsonPrimitive("高水平（多年系统训练）"), r["level"])
        assertEquals(
            Profile(sex = "男", age = 27, heightCm = 172.0, goal = "增肌", daysPerWeek = 5, modifiedAt = 8, dirty = false),
            SyncRows.toProfile(row("""{"user_id":"u","sex":"男","age":27,"height_cm":172,"goal":"增肌","days_per_week":5,"client_modified_at":8}""")),
        )
    }

    @Test
    fun `rows with their own state follow the same newer-wins rule`() {
        assertEquals(PullAction.INSERT_LOCAL, pullAction(null, 0, 5, false))
        assertEquals(PullAction.NOTHING, pullAction(null, 0, 5, true))
        assertEquals(PullAction.KEEP_LOCAL, pullAction(true, 9, 5, false)) // a newer phone edit waits for the push
        assertEquals(PullAction.UPDATE_LOCAL, pullAction(true, 4, 5, false)) // an older one loses
        assertEquals(PullAction.NOTHING, pullAction(false, 5, 5, false)) // already have it
        assertEquals(PullAction.DELETE_LOCAL, pullAction(false, 5, 6, true))
        assertEquals(PullAction.UPDATE_LOCAL, pullAction(false, 5, 6, false))
    }

    @Test
    fun `a row deleted here and not sent yet doesn't come back`() {
        val none: com.gymlog.app.data.sync.SyncId? = null
        // Sent at 5, deleted here at 7, the pull (before the push) brings back the copy from 5: stays deleted.
        assertEquals(PullAction.NOTHING, pullAction(none, 5L, false, deletedHereAt = 7L))
        assertEquals(PullAction.NOTHING, pullAction(none, 5L, true, deletedHereAt = 7L))
        // Changed elsewhere after the deletion: that change wins.
        assertEquals(PullAction.INSERT_LOCAL, pullAction(none, 9L, false, deletedHereAt = 7L))
        // Never deleted here: a new row from elsewhere, as before.
        assertEquals(PullAction.INSERT_LOCAL, pullAction(none, 5L, false))
    }

    @Test
    fun `the body log pages on server time and date`() {
        assertEquals(
            "select=*&or=%28server_updated_at.gt.%222026-11-25T16%3A57%3A01%2B00%3A00%22%2Cand%28server_updated_at.eq." +
                "%222026-11-25T16%3A57%3A01%2B00%3A00%22%2Cdate.gt.2026-11-20%29%29&order=server_updated_at.asc,date.asc&limit=500",
            SupabaseApi.changedSinceQuery("2026-11-25T16:57:01+00:00", "2026-11-20", 500, key = "date"),
        )
    }

    @Test
    fun `typing a weight edits that day and wins over earlier versions`() {
        val now = 1_000L
        assertEquals(BodyLog(day, weightKg = 81.0, modifiedAt = now, dirty = true), weightEdit(null, day, 81.0, now))
        assertNull(weightEdit(null, day, null, now)) // clearing a day that has nothing
        val synced = BodyLog(day, weightKg = 80.0, waistCm = 79.0, modifiedAt = 5_000, dirty = false)
        // Keeps the waist; newer than the version it replaces even if this clock is behind.
        assertEquals(synced.copy(weightKg = 81.0, modifiedAt = 5_001, dirty = true), weightEdit(synced, day, 81.0, now))
        assertNull(weightEdit(synced, day, 80.0, now)) // the same weight: nothing to send
        assertEquals(synced.copy(weightKg = null, modifiedAt = 5_001, dirty = true), weightEdit(synced, day, null, now))
        // A day deleted here but not sent yet comes back with just the weight.
        val gone = synced.copy(deleted = true, dirty = true)
        assertEquals(BodyLog(day, weightKg = 82.0, modifiedAt = 5_001, dirty = true), weightEdit(gone, day, 82.0, now))
    }

    @Test
    fun `the old settings weight fills a day only if it has none`() {
        assertEquals(BodyLog(day, weightKg = 80.5, modifiedAt = 7, dirty = true), weightIfMissing(null, day, 80.5, 7))
        val withWeight = BodyLog(day, weightKg = 81.0, modifiedAt = 3, dirty = false)
        assertNull(weightIfMissing(withWeight, day, 80.5, 7))
        val stepsOnly = BodyLog(day, steps = 9000, modifiedAt = 30, dirty = false)
        assertEquals(stepsOnly.copy(weightKg = 80.5, modifiedAt = 31, dirty = true), weightIfMissing(stepsOnly, day, 80.5, 7))
    }
}
