package com.gymlog.app.data

/** Light or dark for the whole app (Settings → 外观): as the phone's dark mode, or always one of them. */
enum class AppLook {
    SYSTEM, LIGHT, DARK;

    val label: String
        get() = when (this) {
            SYSTEM -> tr("跟随手机", "As the phone")
            LIGHT -> tr("浅色", "Light")
            DARK -> tr("深色", "Dark")
        }

    companion object {
        fun fromStored(name: String?): AppLook = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
