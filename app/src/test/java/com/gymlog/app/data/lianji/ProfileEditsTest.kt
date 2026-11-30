package com.gymlog.app.data.lianji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The 个人资料 form saved as the web page saves it (saveProfile in the page and in cloud.js). */
class ProfileEditsTest {
    @Test
    fun `numbers are read like the page reads them and kept only in its ranges`() {
        val p = profileFormSave(
            null,
            ProfileForm(sex = "男", age = " 28,6 ", height = "175.5", days = "4", goal = "增肌", level = "入门（6 个月到 2 年）", activity = "轻度活动",
                equipment = "  哑铃  ", injuries = "右膝", notes = ""),
            now = 1000,
        )
        assertEquals(Profile(sex = "男", age = 29, heightCm = 175.5, goal = "增肌", level = "入门（6 个月到 2 年）", daysPerWeek = 4,
            activity = "轻度活动", equipment = "哑铃", injuries = "右膝", notes = null, modifiedAt = 1000, dirty = true), p)

        val out = profileFormSave(null, ProfileForm(sex = "其他", age = "9", height = "260", days = "8"), 1000)
        assertNull(out.sex)
        assertNull(out.age)
        assertNull(out.heightCm)
        assertNull(out.daysPerWeek)
        assertEquals(100, profileFormSave(null, ProfileForm(age = "100"), 1000).age)
        assertEquals(1, profileFormSave(null, ProfileForm(days = "1"), 1000).daysPerWeek)
        assertNull(profileFormSave(null, ProfileForm(age = "abc"), 1000).age)
    }

    @Test
    fun `the whole profile is replaced, text is cut to the page's lengths, and the edit is newer than the saved one`() {
        val old = Profile(sex = "女", age = 30, goal = "减脂", notes = "旧的", modifiedAt = 5000, dirty = false)
        val p = profileFormSave(old, ProfileForm(sex = "女", equipment = "x".repeat(130), injuries = "y".repeat(450)), now = 4000)
        assertNull(p.age)
        assertNull(p.goal)
        assertNull(p.notes)
        assertEquals(120, p.equipment!!.length)
        assertEquals(400, p.injuries!!.length)
        assertEquals(5001L, p.modifiedAt)
        assertEquals(true, p.dirty)
    }

    @Test
    fun `the form opens with what is saved`() {
        val f = ProfileForm.of(Profile(sex = "男", age = 28, heightCm = 180.0, daysPerWeek = 5, activity = "久坐", modifiedAt = 1, dirty = false))
        assertEquals(ProfileForm(sex = "男", age = "28", height = "180", days = "5", activity = "久坐"), f)
        assertEquals("172.5", ProfileForm.of(Profile(heightCm = 172.5, modifiedAt = 1, dirty = false)).height)
        assertEquals(ProfileForm(), ProfileForm.of(null))
    }
}
