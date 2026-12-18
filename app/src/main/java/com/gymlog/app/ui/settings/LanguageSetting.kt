package com.gymlog.app.ui.settings

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gymlog.app.ui.common.Segmented
import com.gymlog.app.R

/** Settings → 外观 · 语言. Android keeps the choice and reopens the page in that language. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun LanguageSetting() {
    val locales = LocalContext.current.getSystemService(LocaleManager::class.java)
    val picked = locales.applicationLocales.takeUnless { it.isEmpty }?.get(0)?.language
    // Each language in its own words, for whoever can't read the other.
    val choices = listOf(null to stringResource(R.string.language_phone), "zh-CN" to "中文", "en-GB" to "English", "it-IT" to "Italiano")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.bodyLarge)
        Segmented(
            options = choices.map { it.second },
            selected = choices.indexOfFirst { it.first?.substringBefore('-') == picked }.coerceAtLeast(0),
            onSelect = { i -> locales.applicationLocales = LocaleList.forLanguageTags(choices[i].first) },
        )
    }
}

/** The language picked for the app, in its own words; 跟随手机 when none is. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun currentLanguageLabel(): String {
    val locales = LocalContext.current.getSystemService(LocaleManager::class.java)
    return when (locales.applicationLocales.takeUnless { it.isEmpty }?.get(0)?.language) {
        "zh" -> "中文"
        "en" -> "English"
        "it" -> "Italiano"
        else -> stringResource(R.string.language_phone)
    }
}
