package com.gymlog.app.data.lianji

import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.num

/**
 * The 个人资料 form as typed: the numbers still as text, the choices as their values ("" for 不填).
 * The same ten fields as the web page's 我的 form.
 */
data class ProfileForm(
    val sex: String = "",
    val age: String = "",
    val height: String = "",
    val days: String = "",
    val goal: String = "",
    val level: String = "",
    val activity: String = "",
    val equipment: String = "",
    val injuries: String = "",
    val notes: String = "",
) {
    companion object {
        const val EQUIPMENT_MAX = 120
        const val TEXT_MAX = 400

        /** The form filled in from the saved profile (nothing saved: all blank). */
        fun of(p: Profile?): ProfileForm = ProfileForm(
            sex = p?.sex.orEmpty(),
            age = p?.age?.toString().orEmpty(),
            height = p?.heightCm?.let { if (it == Math.rint(it)) it.toLong().toString() else it.toString() }.orEmpty(),
            days = p?.daysPerWeek?.toString().orEmpty(),
            goal = p?.goal.orEmpty(),
            level = p?.level.orEmpty(),
            activity = p?.activity.orEmpty(),
            equipment = p?.equipment.orEmpty(),
            injuries = p?.injuries.orEmpty(),
            notes = p?.notes.orEmpty(),
        )
    }
}

private fun within(v: Double?, lo: Double, hi: Double): Double? = v?.takeIf { it.isFinite() && it >= lo && it <= hi }
private fun int(v: Double?, lo: Int, hi: Int): Int? = within(v, lo.toDouble(), hi.toDouble())?.let { jsRound(it).toInt() }
private fun text(s: String, max: Int = Int.MAX_VALUE): String? = s.trim().take(max).ifEmpty { null }

/**
 * The profile as saved from [f], the way the web page saves it (its saveProfile and cloud.js): the
 * whole profile is replaced; sex only 男 or 女; age 10–100 and days 1–7 rounded, height 100–250 cm,
 * anything else left empty; text trimmed and as long as the page's fields allow. Newer than the
 * saved one, so it wins over the server's, and due for upload.
 */
fun profileFormSave(old: Profile?, f: ProfileForm, now: Long): Profile = Profile(
    sex = f.sex.trim().takeIf { it == "男" || it == "女" },
    age = int(num(f.age.trim()), 10, 100),
    heightCm = within(num(f.height.trim()), 100.0, 250.0),
    goal = text(f.goal),
    level = text(f.level),
    daysPerWeek = int(num(f.days.trim()), 1, 7),
    activity = text(f.activity),
    equipment = text(f.equipment, ProfileForm.EQUIPMENT_MAX),
    injuries = text(f.injuries, ProfileForm.TEXT_MAX),
    notes = text(f.notes, ProfileForm.TEXT_MAX),
    modifiedAt = if (old == null) now else maxOf(now, old.modifiedAt + 1),
    dirty = true,
)
