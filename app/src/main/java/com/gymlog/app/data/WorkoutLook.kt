package com.gymlog.app.data

/** Light or dark for the workout screen (Settings → 训练中); the rest of the app stays light. */
enum class WorkoutLook {
    SYSTEM, LIGHT, DARK;

    val label: String
        get() = when (this) {
            SYSTEM -> tr("跟随手机", "As the phone")
            LIGHT -> tr("浅色", "Light")
            DARK -> tr("深色", "Dark")
        }

    companion object {
        fun fromStored(name: String?): WorkoutLook = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
