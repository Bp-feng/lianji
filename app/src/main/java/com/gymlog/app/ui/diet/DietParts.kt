package com.gymlog.app.ui.diet

import androidx.compose.ui.unit.sp
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.ai.ImagePrep
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.jsRound
import com.gymlog.app.data.core.CoreFormat.num
import com.gymlog.app.data.core.CoreFormat.r1
import com.gymlog.app.data.core.DbFood
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.data.core.FoodPick
import com.gymlog.app.data.core.PickerRow
import com.gymlog.app.data.core.Portion
import com.gymlog.app.data.core.gramText
import com.gymlog.app.data.core.gramUnit
import com.gymlog.app.data.core.gramsIn
import com.gymlog.app.data.core.per
import com.gymlog.app.data.core.pickerRows
import com.gymlog.app.data.core.servingText
import com.gymlog.app.data.core.splitServing
import com.gymlog.app.data.core.withGrams
import com.gymlog.app.data.food.isMine
import com.gymlog.app.data.lianji.MEALS
import com.gymlog.app.data.lianji.MealItem
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.CompactField

/** A number as a form shows it: 12 rather than 12.0. */
internal fun numText(v: Double?): String = when {
    v == null -> ""
    v == Math.rint(v) -> v.toLong().toString()
    else -> v.toString()
}

/**
 * The custom-food fields, shared by the picker's 自定义 form and the edit dialog. An item whose
 * serving names its grams ("150 g") also gets a grams field: changing it works the numbers out
 * again, from the library when the item is one of its foods, else in proportion.
 */
private class FoodFields(private val item: MealItem?, db: FoodDb? = null) {
    var name by mutableStateOf(term(item?.name ?: ""))
    var unit by mutableStateOf(term(item?.unit ?: ""))
    var kcal by mutableStateOf(numText(item?.kcal))
    var p by mutableStateOf(numText(item?.proteinG))
    var c by mutableStateOf(numText(item?.carbsG))
    var f by mutableStateOf(numText(item?.fatG))
    var error by mutableStateOf(false)

    /** The serving as it will be stored, while the field shows it in the app's language. */
    private var unitStored = item?.unit
    val grams0: Double? = gramsIn(item?.unit)
    val lib: DbFood? = item?.let { db?.byName(it.name) }
    var grams by mutableStateOf(grams0?.let(::gramText) ?: "")

    fun changeGrams(text: String) {
        grams = text
        val g = num(text.trim())?.takeIf { it > 0 } ?: return
        val old = item ?: return
        val g0 = grams0 ?: return
        val stored: String
        if (lib != null) {
            val n = lib.per(g)
            kcal = numText(jsRound(n.kcal)); p = numText(r1(n.p)); c = numText(r1(n.c)); f = numText(r1(n.f))
            stored = gramUnit(g)
        } else {
            val k = g / g0
            kcal = numText(jsRound(old.kcal * k))
            p = old.proteinG?.let { numText(r1(it * k)) } ?: p
            c = old.carbsG?.let { numText(r1(it * k)) } ?: c
            f = old.fatG?.let { numText(r1(it * k)) } ?: f
            stored = withGrams(old.unit.orEmpty(), g)
        }
        unitStored = stored
        unit = term(stored)
        error = false
    }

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
        onSave(kept(name, item?.name), kept(unit, unitStored), k, num(p.trim()), num(c.trim()), num(f.trim()))
        return true
    }

    /** Words left as they were are kept as [stored], whatever language they were shown in. */
    private fun kept(typed: String, stored: String?) = if (stored != null && typed == term(stored)) stored else typed
}

@Composable
private fun FoodForm(fields: FoodFields) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (fields.grams0 != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                NumField(fields.grams, fields::changeGrams, tr("克数 g", "Grams"), Modifier.weight(1f))
                Text(
                    if (fields.lib != null) tr("改克数，按食材库重算", "Change the grams to work it out again from the library")
                    else tr("改克数，按比例重算", "Change the grams to scale the figures"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
            }
        }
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
internal fun NumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** Changing one item: its name, serving and the numbers for one serving (or its grams). */
@Composable
fun FoodEditDialog(
    title: String,
    formTitle: String,
    initial: MealItem,
    confirm: String,
    db: FoodDb?,
    onSave: (String, String, Double, Double?, Double?, Double?) -> Unit,
    onDismiss: () -> Unit,
) {
    val fields = remember(initial.id) { FoodFields(initial, db) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(formTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FoodForm(fields)
            }
        },
        confirmButton = { TextButton(onClick = { fields.submit(onSave) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

/** "每 100 g：122 千卡 · 蛋白质 19.4 g". */
internal fun per100(food: DbFood): String =
    tr("每 100 g：${fmtInt(food.kcal)} 千卡 · 蛋白质 ${fmt(food.p)} g", "Per 100 g: ${fmtInt(food.kcal)} kcal · protein ${fmt(food.p)} g")

/**
 * Adding to [meal]. Searching finds the user's 常吃 foods and the food library; with no search,
 * 常吃 or a group of the library. A 常吃 food is added at once (the sheet stays open for the next);
 * a library food asks for the grams. Below, a form for anything not on the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodPickerSheet(vm: DietViewModel, meal: String, onDismiss: () -> Unit) {
    val frequent by vm.frequent.collectAsState()
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    var added by remember { mutableStateOf(setOf<String>()) }
    var picking by remember { mutableStateOf<DbFood?>(null) }
    val custom = remember { FoodFields(null) }
    val db by vm.foodsFlow.collectAsState()
    val rows = remember(frequent, db, query, group) { pickerRows(frequent, db, query, group) }
    // Nothing found: start the custom form with what was searched for.
    LaunchedEffect(rows.isEmpty(), query) {
        if (query.isNotBlank() && rows.isEmpty() && custom.name.isEmpty()) custom.name = query.trim()
    }
    // A new list starts at its top. (Otherwise the list keeps the first row it showed in place: 常吃,
    // which arrive a moment after the sheet opens, would end up above it, out of sight.)
    val listState = rememberLazyListState()
    LaunchedEffect(rows) { listState.scrollToItem(0) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.padding(horizontal = 16.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(tr("添加到$meal", "Add to ${term(meal).lowercase()}"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            com.gymlog.app.ui.common.SearchField(query, { query = it }, placeholder = tr("搜食物，例如：牛肉、鸡蛋、fesa", "Search, such as beef or egg"))
            if (query.isBlank()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.gymlog.app.ui.common.Chip(tr("常吃", "Often"), selected = group == null, onClick = { group = null }, onCard = true)
                    if (db.mine().isNotEmpty()) {
                        com.gymlog.app.ui.common.Chip(tr("我的", "Mine"), selected = group == FoodDb.MINE_GROUP, onClick = { group = FoodDb.MINE_GROUP }, onCard = true)
                    }
                    db.groups.forEach { g -> com.gymlog.app.ui.common.Chip(term(g), selected = group == g, onClick = { group = g }, onCard = true) }
                }
            }
            if (rows.isEmpty()) {
                Text(
                    if (query.isNotBlank()) tr("没找到“${query.trim()}”。可以在下面自定义，或者用 AI 估算。", "Nothing found for “${query.trim()}”. Add it yourself below, or let the AI estimate it.")
                    else tr("还没有常吃的食物。搜一下，或者按类别找。", "Nothing logged often yet. Search, or look through a group."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.heightIn(max = 360.dp), state = listState) {
                items(rows, key = { r -> if (r is PickerRow.Mine) "mine|${r.food.name}|${r.food.unit}" else "lib|${(r as PickerRow.Lib).food.id}" }) { row ->
                    when (row) {
                        is PickerRow.Mine -> {
                            val k = "mine|${row.food.name}|${row.food.unit}"
                            PickRow(term(row.food.name), term(row.food.unit), tag = if (query.isNotBlank()) tr("常吃", "Often") else null, right = if (k in added) null else fmtInt(row.food.kcal)) {
                                vm.addFrequent(row.food, meal)
                                added = added + k
                            }
                        }
                        is PickerRow.Lib -> PickRow(term(row.food.name), per100(row.food), tag = if (row.food.isMine) tr("我的", "Mine") else null, right = if ("lib|${row.food.id}" in added) null else "") {
                            picking = row.food
                        }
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
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("添加", "Add")) }
            Text(
                tr("食材数据：", "Food data: ") + db.sources.filter { it.id != "dish" }.joinToString(tr("；", "; ")) { tr(it.zh, it.en) },
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
    picking?.let { food ->
        GramDialog(food, meal, onAdd = { pick ->
            vm.addPick(pick, meal)
            added = added + "lib|${food.id}"
            picking = null
        }, onDismiss = { picking = null })
    }
}

/** A row of the add-food list; [tag] marks 常吃 or 我的, [right] is the kcal, or null once added. */
@Composable
private fun PickRow(name: String, line: String, tag: String?, right: String?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                if (tag != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(tag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            right ?: tr("已添加", "Added"),
            fontWeight = FontWeight.Bold,
            color = if (right == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * How much of a library food: grams typed, or a common serving (tapped again for two). ½ and ⅓
 * divide what is there, for a pack eaten over several meals. The figures follow as it changes.
 * With [onMealChange] (from the library page) the meal is picked here as well.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GramDialog(
    food: DbFood,
    meal: String,
    onAdd: (FoodPick) -> Unit,
    onDismiss: () -> Unit,
    onMealChange: ((String) -> Unit)? = null,
) {
    val first = food.portions.firstOrNull()
    var gramsText by remember(food.id) { mutableStateOf(gramText(first?.g ?: 100.0)) }
    var portion by remember(food.id) { mutableStateOf<Portion?>(first) }
    var count by remember(food.id) { mutableDoubleStateOf(1.0) }
    val grams = num(gramsText.trim())?.takeIf { it > 0 }
    val serving = portion?.let { p -> splitServing(p.label)?.let { (n, m) -> servingText(n * count, m) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(term(food.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(per100(food), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (onMealChange != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MEALS.forEach { m -> FilterChip(selected = m == meal, onClick = { onMealChange(m) }, label = { Text(term(m)) }) }
                    }
                }
                OutlinedTextField(
                    gramsText, { gramsText = it; portion = null }, label = { Text(tr("克数", "Grams")) }, suffix = { Text("g") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    food.portions.forEach { p ->
                        AssistChip(onClick = {
                            if (portion == p) count += 1 else { portion = p; count = 1.0 }
                            gramsText = gramText(p.g * count)
                        }, label = { Text(term(p.label) + " · " + gramText(p.g) + " g") })
                    }
                    listOf(2, 3).forEach { d ->
                        AssistChip(onClick = {
                            grams?.let { gramsText = gramText(it / d) }
                            count /= d
                        }, label = { Text(if (d == 2) "½" else "⅓") })
                    }
                }
                if (food.group == "肉" || food.group == "鱼虾") {
                    Text(
                        tr("盒装的：填标签上的净重，一盒分几顿吃，就点 ½ 或 ⅓。", "From a pack: enter the net weight on the label, then ½ or ⅓ for part of it."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                grams?.let { g ->
                    val n = food.per(g)
                    Text(term(gramUnit(g, serving)) + tr("：", ": ") + fmtInt(n.kcal) + " " + tr("千卡", "kcal"), style = MaterialTheme.typography.titleMedium)
                    Text(
                        tr("蛋白质 ${fmt(n.p)} g · 碳水 ${fmt(n.c)} g · 脂肪 ${fmt(n.f)} g", "protein ${fmt(n.p)} g · carbs ${fmt(n.c)} g · fat ${fmt(n.f)} g"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val extra = listOfNotNull(
                        n.fiber?.let { tr("纤维 ${fmt(it)} g", "fibre ${fmt(it)} g") },
                        n.sugar?.let { tr("糖 ${fmt(it)} g", "sugar ${fmt(it)} g") },
                        n.na?.let { tr("钠 ${fmtInt(it)} mg", "sodium ${fmtInt(it)} mg") },
                    )
                    if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = grams != null, onClick = { grams?.let { onAdd(FoodPick(food, it, serving)) } }) {
                Text(tr("添加到$meal", "Add to ${term(meal).lowercase()}"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

/**
 * Say or photograph what was eaten. Words are read on the phone first: the library's foods are
 * worked out at once, by their grams; the rest, and photos, go to the AI. The preview can be
 * corrected, and only then is it saved. The photo goes to the AI scaled down (ImagePrep), as on the web.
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

    com.gymlog.app.ui.common.LianjiCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                tr("说说吃了什么", "What did you eat?"),
                color = com.gymlog.app.ui.theme.LocalLianjiColors.current.label,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                tr(
                    "写上吃了什么、吃了多少，比如“牛肉 150g，西兰花 200g，法棍半根”：食材库里有的当场算好，不联网；认不出的再问 AI。也可以拍照让 AI 估。你确认之后才会记下来。",
                    "Write what you ate and how much, such as “egg 2, banana, rolled oats 40 g”: foods in the library are worked out on the phone, and the AI can be asked about the rest. Or take a photo for the AI. Nothing is logged until you confirm.",
                ),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                text, { text = it }, minLines = 2, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(tr("午饭：牛肉 150g，西兰花 200g，法棍半根", "Breakfast: egg 2, rolled oats 40 g, whole milk 250 ml")) },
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
                MEALS.forEach { m -> com.gymlog.app.ui.common.Chip(term(m), selected = m == meal, onClick = { vm.pickAiMeal(m) }, onCard = true) }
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
    val fromLib = p.items.any { it.pick != null }
    val fromAi = p.items.any { it.pick == null }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        p.items.forEachIndexed { i, d ->
            key(d.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (multi) "[${term(d.food.meal ?: meal)}] " else "") + term(d.food.name), fontWeight = FontWeight.Bold)
                        Text(
                            (if (d.pick == null && d.food.unit.isNotEmpty()) d.food.unit + " · " else "") +
                                tr("蛋白质 ${fmt(d.p)} g · 碳水 ${fmt(d.c)} g · 脂肪 ${fmt(d.f)} g", "protein ${fmt(d.p)} g · carbs ${fmt(d.c)} g · fat ${fmt(d.f)} g"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (d.guessed) {
                            Text(tr("没写多少，先按这个算，请改成实际克数", "No amount given: put in the real grams"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    val pick = d.pick
                    if (pick != null) {
                        var gramsText by remember { mutableStateOf(gramText(pick.grams)) }
                        CompactField(
                            gramsText,
                            { gramsText = it; num(it.trim())?.takeIf { g -> g > 0 }?.let { g -> vm.editDraftGrams(i, g) } },
                            modifier = Modifier.width(80.dp), suffix = "g", decimal = true, textAlign = TextAlign.End,
                        )
                        Text(fmtInt(d.kcal), fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
                    } else {
                        var kcalText by remember { mutableStateOf(numText(d.kcal)) }
                        CompactField(
                            kcalText,
                            { kcalText = it; vm.editDraftKcal(i, num(it.trim())?.coerceAtLeast(0.0) ?: 0.0) },
                            modifier = Modifier.width(96.dp),
                            suffix = tr("千卡", "kcal"),
                            textAlign = TextAlign.End,
                        )
                    }
                    IconButton(onClick = { vm.removeDraft(i) }) { Icon(Icons.Default.Close, contentDescription = tr("去掉 ${d.food.name}", "Leave out ${term(d.food.name)}")) }
                }
            }
        }
        if (p.unknown.isNotEmpty()) {
            Text(tr("食材库里没有：", "Not in the library: ") + p.unknown.joinToString(tr("、", ", ")), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = vm::estimateUnknown, enabled = !p.asking) { Text(tr("让 AI 估这几样", "Ask the AI about these")) }
                if (p.asking) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }
        }
        p.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (p.note.isNotEmpty()) Text(p.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (fromLib) {
            Text(
                tr("食材库里的按克数算，克数可以直接改。", "Library foods are worked out from their grams; change them if you like."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (fromAi) {
            Text(
                tr("AI 估的千卡可以直接改，蛋白质、碳水、脂肪会按比例跟着变。", "The AI's kcal can be changed; protein, carbs and fat change with it."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.addDraft(onAdded) }, enabled = p.items.isNotEmpty()) {
                Text(
                    (if (multi) tr("按餐次添加", "Add to each meal") else tr("添加到$meal", "Add to ${term(meal).lowercase()}")) +
                        " · ${fmtInt(total)} " + tr("千卡", "kcal"),
                )
            }
            TextButton(onClick = vm::cancelEstimate) { Text(tr("取消", "Cancel")) }
        }
        if (fromLib && p.text.isNotBlank()) {
            TextButton(onClick = vm::estimateAllWithAi) { Text(tr("都不对？全部交给 AI 估", "Not right? Let the AI estimate it all")) }
        }
    }
}
