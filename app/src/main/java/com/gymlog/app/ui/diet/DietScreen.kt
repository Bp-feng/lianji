package com.gymlog.app.ui.diet

import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.common.Tints
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.LianjiCard
import com.gymlog.app.ui.common.RoundIconButton
import com.gymlog.app.ui.common.PagePadding
import com.gymlog.app.ui.common.PageHeader
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.gymlog.app.R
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
import com.gymlog.app.data.Lang
import com.gymlog.app.data.appLang
import com.gymlog.app.data.inChinese
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// 饮食, native: what the 练迹 web page's 饮食 view shows, with the same rules and words (DietRules).

/** The target range on a meter: the web page's soft green. */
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
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "day") {
                PageHeader(
                    title = stringResource(R.string.nav_diet),
                    subtitle = if (day == today) tr("今天 · ${dayName(day)}", "Today · ${dayName(day)}", "Oggi · ${dayName(day)}") else tr("${day.year}/${dayName(day)}", "${dayName(day)}, ${day.year}", "${dayName(day)} ${day.year}"),
                ) {
                    RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("前一天", "Day before", "Giorno prima"), { vm.showDay(day.minusDays(1)) })
                    RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("后一天", "Day after", "Giorno dopo"), { vm.showDay(day.plusDays(1)) }, enabled = day < today)
                    RoundIconButton(Icons.Outlined.CalendarMonth, tr("选日期", "Pick a day", "Scegli un giorno"), { pickingDate = true })
                    RoundIconButton(Icons.AutoMirrored.Filled.MenuBook, tr("食材库", "Food library", "Libreria alimenti"), { showLibrary = true })
                }
            }
            item(key = "summary") { SummaryCard(summary?.takeIf { it.lang == appLang }, showToday = day != today, onToday = { vm.showDay(today) }) }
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
            title = tr("修改食物", "Edit food", "Modifica alimento"),
            formTitle = term(item.meal) + tr(" · 一份的数值", " · figures for one serving", " · valori per una porzione"),
            initial = item,
            confirm = tr("保存修改", "Save", "Salva"),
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
                }) { Text(tr("好", "OK", "OK")) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(tr("取消", "Cancel", "Annulla")) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun SummaryCard(s: DietSummary?, showToday: Boolean, onToday: () -> Unit) {
    val c = LocalLianjiColors.current
    LianjiCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s == null) {
                Text(tr("正在读取……", "Loading…", "Caricamento…"), color = c.label2)
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.title, color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (showToday) TextButton(onClick = onToday) { Text(tr("回到今天", "Today", "Oggi")) }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(s.kcal, color = c.label, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                Spacer(Modifier.width(6.dp))
                Text(tr("千卡", "kcal", "kcal"), modifier = Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(s.target, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            s.meter?.let { MeterBar(it, Modifier.fillMaxWidth().height(10.dp)) }
            s.energy?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.height(4.dp))
            MacroRow(tr("蛋白质", "Protein", "Proteine"), s.protein, s.proteinMeter, s.proteinTarget)
            MacroRow(tr("碳水", "Carbs", "Carboidrati"), s.carbs, null, s.carbsShare.ifEmpty { null })
            MacroRow(tr("脂肪", "Fat", "Grassi"), s.fat, null, s.fatShare.ifEmpty { null })
            s.adaptive?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MacroRow(label: String, grams: String, meter: Meter?, note: String?) {
    // Wide enough for "Carboidrati" on one line.
    val labelWidth = when (appLang) { Lang.ZH -> 56.dp; Lang.EN -> 72.dp; Lang.IT -> 96.dp }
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
    BoxWithConstraints(modifier.clip(shape).background(LocalLianjiColors.current.fill)) {
        val start = m.bandStart.coerceIn(0f, 1f)
        Box(
            Modifier.offset(x = maxWidth * start)
                .width(maxWidth * m.bandWidth.coerceIn(0f, 1f - start))
                .fillMaxHeight()
                .background(Tints.Green.copy(alpha = if (LocalLianjiColors.current.dark) 0.3f else 0.25f)),
        )
        Box(
            Modifier.width(maxWidth * m.fill.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(shape)
                .background(if (m.over) MaterialTheme.colorScheme.error else LocalLianjiColors.current.accent),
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
    val c = LocalLianjiColors.current
    // A group per meal: its foods as rows, then a row to add one.
    Section(title = term(meal) + " · " + mealHeadline(items)) {
        items.forEachIndexed { i, item -> FoodRow(item, onEdit, onStep, onDelete, divider = i > 0) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (items.isNotEmpty()) Modifier.hairlineTop(c.sep, 16.dp) else Modifier)
                .clickable(onClick = onAdd)
                .padding(horizontal = 16.dp, vertical = 13.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = c.accentInk, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("添加$meal", "Add to ${term(meal).lowercase()}", "Aggiungi a ${term(meal).lowercase()}"), color = c.accentInk, fontSize = 16.sp)
        }
    }
}

@Composable
private fun FoodRow(item: MealItem, onEdit: (MealItem) -> Unit, onStep: (MealItem, Boolean) -> Unit, onDelete: (MealItem) -> Unit, divider: Boolean) {
    val c = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(c.sep, 16.dp) else Modifier)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Column(Modifier.weight(1f).clickable { onEdit(item) }.padding(vertical = 6.dp)) {
            Text(term(item.name), color = c.label, fontSize = 16.sp)
            Text(itemSubline(item), fontSize = 13.sp, color = c.label2)
        }
        IconButton(onClick = { onStep(item, false) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Remove, contentDescription = tr("减少半份", "Half a serving less", "Mezza porzione in meno"), modifier = Modifier.size(18.dp))
        }
        Text(qtyLabel(item), style = MaterialTheme.typography.bodySmall)
        IconButton(onClick = { onStep(item, true) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Add, contentDescription = tr("增加半份", "Half a serving more", "Mezza porzione in più"), modifier = Modifier.size(18.dp))
        }
        Text(itemKcal(item), color = c.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        IconButton(onClick = { onDelete(item) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = tr("删除 ${item.name}", "Delete ${term(item.name)}", "Elimina ${term(item.name)}"), modifier = Modifier.size(18.dp))
        }
    }
}
