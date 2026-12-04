package com.gymlog.app.ui.diet

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.ai.ImagePrep
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.num
import com.gymlog.app.data.core.FoodLibrary
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.CompactField
import androidx.compose.ui.text.style.TextOverflow

/** A number as a form shows it: 12 rather than 12.0. */
private fun numText(v: Double?): String = when {
    v == null -> ""
    v == Math.rint(v) -> v.toLong().toString()
    else -> v.toString()
}

/** The custom-food fields, shared by the picker's 自定义 form and the edit dialog. */
private class FoodFields(private val item: MealItem?) {
    var name by mutableStateOf(term(item?.name ?: ""))
    var unit by mutableStateOf(term(item?.unit ?: ""))
    var kcal by mutableStateOf(numText(item?.kcal))
    var p by mutableStateOf(numText(item?.proteinG))
    var c by mutableStateOf(numText(item?.carbsG))
    var f by mutableStateOf(numText(item?.fatG))
    var error by mutableStateOf(false)

    fun clear() {
        name = ""; unit = ""; kcal = ""; p = ""; c = ""; f = ""; error = false
    }

    /** Saves through [onSave] when there is a name and a kcal; otherwise flags the form. */
    fun submit(onSave: (String, String, Double, Double?, Double?, Double?) -> Unit): Boolean {
        val k = formKcal(name, kcal)
        if (k == null) {
            error = true
            return false
        }
        onSave(kept(name, item?.name), kept(unit, item?.unit), k, num(p.trim()), num(c.trim()), num(f.trim()))
        return true
    }

    /** Words left as they were are kept as [stored], whatever language they were shown in. */
    private fun kept(typed: String, stored: String?) = if (stored != null && typed == term(stored)) stored else typed
}

@Composable
private fun FoodForm(fields: FoodFields) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(fields.name, { fields.name = it; fields.error = false }, label = { Text(tr("名称", "Name")) },
                singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(fields.unit, { fields.unit = it }, label = { Text(tr("一份", "One serving")) }, placeholder = { Text(term("1 碗")) },
                singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(fields.kcal, { fields.kcal = it; fields.error = false }, tr("千卡", "kcal"), Modifier.weight(1f))
            NumField(fields.p, { fields.p = it }, tr("蛋白质 g", "Protein (g)"), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(fields.c, { fields.c = it }, tr("碳水 g", "Carbs (g)"), Modifier.weight(1f))
            NumField(fields.f, { fields.f = it }, tr("脂肪 g", "Fat (g)"), Modifier.weight(1f))
        }
        if (fields.error) Text(tr("请填写名称和千卡", "Enter a name and the kcal"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun NumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** Changing one item: its name, serving and the numbers for one serving. */
@Composable
fun FoodEditDialog(
    title: String,
    formTitle: String,
    initial: MealItem,
    confirm: String,
    onSave: (String, String, Double, Double?, Double?, Double?) -> Unit,
    onDismiss: () -> Unit,
) {
    val fields = remember(initial.id) { FoodFields(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FoodForm(fields)
            }
        },
        confirmButton = { TextButton(onClick = { fields.submit(onSave) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

/**
 * Adding to [meal]: 常吃 first, then the food list, filtered by the search; a tap adds one serving
 * at once (the sheet stays open for the next). Below, a form for anything not on the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodPickerSheet(vm: DietViewModel, meal: String, onDismiss: () -> Unit) {
    val frequent by vm.frequent.collectAsState()
    var query by remember { mutableStateOf("") }
    var added by remember { mutableStateOf(setOf<String>()) }
    val custom = remember { FoodFields(null) }
    val list = remember(frequent, query) { FoodLibrary.pickerList(frequent, vm.library, query) }
    // Nothing found: start the custom form with what was searched for.
    LaunchedEffect(list.isEmpty(), query) {
        if (query.isNotBlank() && list.isEmpty() && custom.name.isEmpty()) custom.name = query.trim()
    }
    // A new list starts at its top. (Otherwise the list keeps the first row it showed in place: 常吃,
    // which arrive a moment after the sheet opens, would end up above it, out of sight.)
    val listState = rememberLazyListState()
    LaunchedEffect(list) { listState.scrollToItem(0) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.padding(horizontal = 16.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(tr("添加到$meal", "Add to ${term(meal).lowercase()}"), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(query, { query = it }, placeholder = { Text(tr("搜索食物，例如：米饭", "Search, such as rice")) }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            if (list.isEmpty()) {
                Text(
                    tr("没找到“${query.trim()}”。可以在下面自定义，或者用 AI 估算。", "Nothing found for “${query.trim()}”. Add it yourself below, or let the AI estimate it."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.heightIn(max = 360.dp), state = listState) {
                items(list, key = { (f, mine) -> f.name + "|" + f.unit + "|" + mine }) { (food, mine) ->
                    val k = food.name + "|" + food.unit
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            vm.addFromLibrary(food, meal)
                            added = added + k
                        }.padding(vertical = 8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(term(food.name), fontWeight = FontWeight.Bold)
                                if (mine) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr("常吃", "Often"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(term(food.unit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            if (k in added) tr("已添加", "Added") else fmtInt(food.kcal),
                            fontWeight = FontWeight.Bold,
                            color = if (k in added) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    HorizontalDivider()
                }
            }
            Text(tr("自定义食物", "Not on the list"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            FoodForm(custom)
            Button(
                onClick = {
                    if (custom.submit { name, unit, kcal, p, c, f -> vm.saveForm(null, meal, name, unit, kcal, p, c, f) }) custom.clear()
                },
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            ) { Text(tr("添加", "Add")) }
        }
    }
}

/**
 * Say or photograph what was eaten; the AI estimates it, the preview can be corrected, and only
 * then is it saved. The photo goes to the AI scaled down (ImagePrep), as on the web.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiEstimateCard(vm: DietViewModel) {
    val context = LocalContext.current
    val estimate by vm.estimate.collectAsState()
    val meal by vm.aiMeal.collectAsState()
    var text by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingPhoto by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) photo = pendingPhoto
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = uri
    }
    val running = estimate is Estimate.Running

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("AI 估算热量", "AI estimate"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        "AI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                tr(
                    "说说吃了什么，或者拍一张饭菜的照片，AI 会估算热量和蛋白质、碳水、脂肪。你确认之后才会记下来。",
                    "Say what you ate or take a photo of it, and the AI estimates the calories, protein, carbs and fat. Nothing is logged until you confirm it.",
                ),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                text, { text = it }, minLines = 2, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(tr("午饭：一碗牛肉面，加一个卤蛋，一瓶无糖可乐", "Lunch: a bowl of beef noodle soup with an egg, and a diet cola")) },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The photo buttons and chip take what the 估算 button leaves; the chip shrinks first.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = {
                        val uri = ImagePrep.newPhotoUri(context)
                        pendingPhoto = uri
                        runCatching { camera.launch(uri) }
                    }) { Icon(Icons.Default.PhotoCamera, contentDescription = tr("拍饭菜照片", "Take a photo")) }
                    IconButton(onClick = {
                        runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    }) { Icon(Icons.Default.PhotoLibrary, contentDescription = tr("从相册选照片", "Choose a photo")) }
                    if (photo != null) {
                        AssistChip(
                            onClick = { photo = null },
                            label = { Text(tr("已选照片", "Photo"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = tr("不用这张照片", "Leave the photo out"), modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Button(onClick = { vm.estimate(text, photo) }, enabled = !running) { Text(tr("估算", "Estimate"), maxLines = 1, softWrap = false) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MEALS.forEach { m -> FilterChip(selected = m == meal, onClick = { vm.pickAiMeal(m) }, label = { Text(term(m)) }) }
            }
            when (val e = estimate) {
                is Estimate.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(if (e.withPhoto) tr("正在看照片，估算份量和热量……", "Looking at the photo…") else tr("正在估算……", "Estimating…"), style = MaterialTheme.typography.bodySmall)
                }
                is Estimate.Failed -> Text(e.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                is Estimate.Preview -> EstimatePreview(e, meal, vm) {
                    text = ""
                    photo = null
                }
                Estimate.Idle -> Unit
            }
        }
    }
}

@Composable
private fun EstimatePreview(p: Estimate.Preview, meal: String, vm: DietViewModel, onAdded: () -> Unit) {
    val multi = p.items.any { it.food.meal != null && it.food.meal != meal }
    val total = p.items.sumOf { it.kcal }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        p.items.forEachIndexed { i, d ->
            key(d.id) {
                var kcalText by remember { mutableStateOf(numText(d.kcal)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (multi) "[${term(d.food.meal ?: meal)}] " else "") + d.food.name, fontWeight = FontWeight.Bold)
                        Text(
                            d.food.unit + (if (d.food.unit.isNotEmpty()) " · " else "") +
                                tr("蛋白质 ${fmt(d.p)} g · 碳水 ${fmt(d.c)} g · 脂肪 ${fmt(d.f)} g", "protein ${fmt(d.p)} g · carbs ${fmt(d.c)} g · fat ${fmt(d.f)} g"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CompactField(
                        kcalText,
                        { kcalText = it; vm.editDraftKcal(i, num(it.trim())?.coerceAtLeast(0.0) ?: 0.0) },
                        modifier = Modifier.width(96.dp),
                        suffix = tr("千卡", "kcal"),
                        textAlign = TextAlign.End,
                    )
                    IconButton(onClick = { vm.removeDraft(i) }) { Icon(Icons.Default.Close, contentDescription = tr("去掉 ${d.food.name}", "Leave out ${d.food.name}")) }
                }
            }
        }
        if (p.note.isNotEmpty()) Text(p.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            tr("这些是 AI 的估算。千卡可以直接改，蛋白质、碳水、脂肪会按比例跟着变。", "The AI's estimates. Change the kcal if you like; protein, carbs and fat change with it."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.addDraft(onAdded) }) {
                Text(
                    (if (multi) tr("按餐次添加", "Add to each meal") else tr("添加到$meal", "Add to ${term(meal).lowercase()}")) +
                        " · ${fmtInt(total)} " + tr("千卡", "kcal"),
                )
            }
            TextButton(onClick = vm::cancelEstimate) { Text(tr("取消", "Cancel")) }
        }
    }
}
