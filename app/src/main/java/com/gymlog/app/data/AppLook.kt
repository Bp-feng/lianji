package com.gymlog.app.data

/** Light or dark for the whole app (Settings → 外观): as the phone's dark mode, or always one of them. */
enum class AppLook {
    SYSTEM, LIGHT, DARK;

    val label: String
        get() = when (this) {
            SYSTEM -> tr("跟随手机", "As the phone", "Come il telefono")
            LIGHT -> tr("浅色", "Light", "Chiaro")
            DARK -> tr("深色", "Dark", "Scuro")
        }

    companion object {
        fun fromStored(name: String?): AppLook = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
