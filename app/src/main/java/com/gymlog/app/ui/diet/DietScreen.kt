package com.gymlog.app.ui.diet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymlog.app.data.core.dayName
import com.gymlog.app.data.inEnglish
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// 饮食, native: what the 练迹 web page's 饮食 view shows, with the same rules and words (DietRules).

/** The target range on a meter: the web page's soft green. */
private val BAND = Color(0xFFCDEBD3)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DietScreen(vm: DietViewModel = viewModel()) {
    val day by vm.day.collectAsState()
    val items by vm.items.collectAsState()
    val summary by vm.summary.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var pickerMeal by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<MealItem?>(null) }
    var pickingDate by remember { mutableStateOf(false) }
    var showLibrary by rememberSaveable { mutableStateOf(false) }
    // The library page shows its own messages while it is open.
    val libraryOpen by rememberUpdatedState(showLibrary)

    LaunchedEffect(Unit) { vm.onShown() }
    LaunchedEffect(Unit) { vm.messages.collect { if (!libraryOpen) snackbar.showSnackbar(it) } }

    val today = LocalDate.now()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("饮食记录", "Food")) },
                actions = {
                    IconButton(onClick = { showLibrary = true }) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = tr("食材库", "Food library"))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "day") {
                DayBar(day, today, onDay = vm::showDay, onPick = { pickingDate = true })
            }
            item(key = "summary") { SummaryCard(summary?.takeIf { it.english == inEnglish }, showToday = day != today, onToday = { vm.showDay(today) }) }
            item(key = "ai") { AiEstimateCard(vm) }
            items(MEALS, key = { it }) { meal ->
                MealCard(
                    meal = meal,
                    items = items.filter { mealCard(it.meal) == meal },
                    onAdd = { pickerMeal = meal },
                    onEdit = { editing = it },
                    onStep = vm::stepQty,
                    onDelete = vm::delete,
                )
            }
        }
    }

    pickerMeal?.let { meal ->
        FoodPickerSheet(vm, meal, onDismiss = { pickerMeal = null })
    }
    if (showLibrary) FoodLibraryDialog(vm, onDismiss = { showLibrary = false })
    editing?.let { item ->
        FoodEditDialog(
            title = tr("修改食物", "Edit food"),
            formTitle = term(item.meal) + tr(" · 一份的数值", " · figures for one serving"),
            initial = item,
            confirm = tr("保存修改", "Save"),
            db = vm.foods,
            onSave = { name, unit, kcal, p, c, f ->
                vm.saveForm(item, item.meal, name, unit, kcal, p, c, f)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    if (pickingDate) {
        // The picker works in UTC midnights; food can't be logged for a day still to come.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= today
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingDate = false
                    state.selectedDateMillis?.let { vm.showDay(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                }) { Text(tr("好", "OK")) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(tr("取消", "Cancel")) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DayBar(day: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit, onPick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = { onDay(day.minusDays(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("前一天", "Day before"))
        }
        OutlinedButton(onClick = onPick, modifier = Modifier.weight(1f)) {
            Text(tr("${day.year}/${dayName(day)}", "${dayName(day)}, ${day.year}"))
        }
        IconButton(onClick = { onDay(day.plusDays(1)) }, enabled = day < today) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("后一天", "Day after"))
        }
    }
}

@Composable
private fun SummaryCard(s: DietSummary?, showToday: Boolean, onToday: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s == null) {
                Text(tr("正在读取……", "Loading…"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (showToday) TextButton(onClick = onToday) { Text(tr("回到今天", "Today")) }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(s.kcal, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(tr("千卡", "kcal"), modifier = Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(s.target, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            s.meter?.let { MeterBar(it, Modifier.fillMaxWidth().height(10.dp)) }
            s.energy?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.height(4.dp))
            MacroRow(tr("蛋白质", "Protein"), s.protein, s.proteinMeter, s.proteinTarget)
            MacroRow(tr("碳水", "Carbs"), s.carbs, null, s.carbsShare.ifEmpty { null })
            MacroRow(tr("脂肪", "Fat"), s.fat, null, s.fatShare.ifEmpty { null })
            s.adaptive?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MacroRow(label: String, grams: String, meter: Meter?, note: String?) {
    val labelWidth = if (inEnglish) 72.dp else 56.dp
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.width(labelWidth))
            Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                meter?.let { MeterBar(it, Modifier.fillMaxWidth().height(8.dp)) }
            }
            Text(grams, fontWeight = FontWeight.Bold)
        }
        note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = labelWidth),
            )
        }
    }
}

/** The web's meter: a track, the target band on it, and the day's fill (red once over the top). */
@Composable
private fun MeterBar(m: Meter, modifier: Modifier) {
    val shape = RoundedCornerShape(50)
    BoxWithConstraints(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        val start = m.bandStart.coerceIn(0f, 1f)
        Box(
            Modifier.offset(x = maxWidth * start)
                .width(maxWidth * m.bandWidth.coerceIn(0f, 1f - start))
                .fillMaxHeight()
                .background(BAND),
        )
        Box(
            Modifier.width(maxWidth * m.fill.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(shape)
                .background(if (m.over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun MealCard(
    meal: String,
    items: List<MealItem>,
    onAdd: () -> Unit,
    onEdit: (MealItem) -> Unit,
    onStep: (MealItem, Boolean) -> Unit,
    onDelete: (MealItem) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(term(meal), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(mealHeadline(items), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items.forEach { FoodRow(it, onEdit, onStep, onDelete) }
            TextButton(onClick = onAdd) { Text(tr("+ 添加$meal", "+ Add to ${term(meal).lowercase()}")) }
        }
    }
}

@Composable
private fun FoodRow(item: MealItem, onEdit: (MealItem) -> Unit, onStep: (MealItem, Boolean) -> Unit, onDelete: (MealItem) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).clickable { onEdit(item) }.padding(vertical = 4.dp)) {
            Text(term(item.name), fontWeight = FontWeight.Bold)
            Text(itemSubline(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { onStep(item, false) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Remove, contentDescription = tr("减少半份", "Half a serving less"), modifier = Modifier.size(18.dp))
        }
        Text(qtyLabel(item), style = MaterialTheme.typography.bodySmall)
        IconButton(onClick = { onStep(item, true) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Add, contentDescription = tr("增加半份", "Half a serving more"), modifier = Modifier.size(18.dp))
        }
        Text(itemKcal(item), fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        IconButton(onClick = { onDelete(item) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = tr("删除 ${item.name}", "Delete ${term(item.name)}"), modifier = Modifier.size(18.dp))
        }
    }
}
