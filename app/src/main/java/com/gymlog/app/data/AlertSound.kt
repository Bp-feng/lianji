package com.gymlog.app.data

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import com.gymlog.app.R

/**
 * What plays when a countdown ends. Stored by name in the settings, so never rename an entry.
 * The built-in sounds come from tools/make_alert_sounds.py.
 */
enum class AlertSound(@param:StringRes val label: Int, @param:RawRes val raw: Int?) {
    BELL(R.string.sound_bell, R.raw.alert_bell),
    BOXING(R.string.sound_boxing, R.raw.alert_boxing),
    BEEP(R.string.sound_beep, R.raw.alert_beep),
    WHISTLE(R.string.sound_whistle, R.raw.alert_whistle),
    CHIME(R.string.sound_chime, R.raw.alert_chime),

    /** Whatever the phone's own notification sound is. */
    PHONE(R.string.sound_phone, null);

    companion object {
        val DEFAULT = BELL

        fun fromStored(name: String?): AlertSound = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
