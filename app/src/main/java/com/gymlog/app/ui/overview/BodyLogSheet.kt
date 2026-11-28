package com.gymlog.app.ui.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.core.CoreFormat.num
import com.gymlog.app.data.core.weekdayName
import java.time.LocalDate

private fun text(v: Double?) = v?.let { if (it == Math.rint(it)) it.toLong().toString() else it.toString() } ?: ""

/**
 * 记身体数据: weight, body fat, waist and steps for a day, as the web page's 记录 → 身体数据. The day's
 * values so far are filled in; a field left blank keeps its value. The whole day can be removed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyLogSheet(vm: OverviewViewModel, onDismiss: () -> Unit) {
    val today = LocalDate.now()
    var day by remember { mutableStateOf(today) }
    var weight by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var exists by remember { mutableStateOf(false) }
    LaunchedEffect(day) {
        val b = vm.bodyLog(day)
        exists = b != null
        weight = text(b?.weightKg)
        fat = text(b?.bodyFatPct)
        waist = text(b?.waistCm)
        steps = b?.steps?.toString() ?: ""
        notes = b?.notes ?: ""
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.padding(horizontal = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("身体数据", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前一天") }
                Text(
                    (if (day == today) "今天 · " else "") + "${day.monthValue}/${day.dayOfMonth} ${weekdayName(day)}",
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = { day = day.plusDays(1) }, enabled = day < today) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "后一天")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(weight, { weight = it }, "体重 kg", "72.5", Modifier.weight(1f))
                Field(fat, { fat = it }, "体脂率 %", "18", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(waist, { waist = it }, "腰围 cm", "80", Modifier.weight(1f))
                Field(steps, { steps = it }, "当天步数", "8000", Modifier.weight(1f), decimal = false)
            }
            OutlinedTextField(
                notes, { notes = it.take(200) }, label = { Text("备注") }, placeholder = { Text("例如：晨起空腹") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Text("不填的项保留这天原来的数。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                Button(onClick = {
                    vm.saveBody(day, num(weight.trim()), num(fat.trim()), num(waist.trim()), num(steps.trim()), notes, onDismiss)
                }) { Text("保存") }
                if (exists) TextButton(onClick = { vm.deleteBody(day, onDismiss) }) { Text("删除这天", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, hint: String, modifier: Modifier, decimal: Boolean = true) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, placeholder = { Text(hint) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
    )
}
