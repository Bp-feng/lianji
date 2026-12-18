package com.gymlog.app.ui.diet

import com.gymlog.app.data.core.italianSource
import com.gymlog.app.ui.common.PageDialog
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.gymlog.app.ui.common.FieldRow
import com.gymlog.app.ui.common.GroupTitle
import com.gymlog.app.ui.common.ListRow
import com.gymlog.app.ui.common.NoteField
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.Segmented
import com.gymlog.app.ui.common.Tag
import com.gymlog.app.ui.common.groupedRow
import com.gymlog.app.ui.common.hairlineTop
import com.gymlog.app.ui.theme.LocalLianjiColors
import com.gymlog.app.ui.common.Chip
import com.gymlog.app.ui.common.SoftButton
import com.gymlog.app.ui.common.LianjiField
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymlog.app.data.core.CoreFormat.fmt
import com.gymlog.app.data.core.CoreFormat.fmtInt
import com.gymlog.app.data.core.CoreFormat.num
import com.gymlog.app.data.core.DbFood
import com.gymlog.app.data.core.FoodDb
import com.gymlog.app.data.core.Portion
import com.gymlog.app.data.core.gramText
import com.gymlog.app.data.food.MyFood
import com.gymlog.app.data.food.isMine
import com.gymlog.app.data.inChinese
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import kotlin.math.abs
import kotlin.math.roundToLong

/** What the food editor starts from: nothing, one of the user's foods, or a library food to copy. */
private sealed interface EditStart {
    data object New : EditStart
    data class Mine(val food: MyFood) : EditStart
    data class Copy(val food: DbFood) : EditStart
}

/**
 * The food library over the 饮食 page: search it, look through a group, or 我的 (the user's own
 * foods). A food opens its figures, and from there it can be logged by the grams, copied into 我的,
 * or (one of the user's) changed or deleted. + adds a food of one's own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodLibraryDialog(vm: DietViewModel, onDismiss: () -> Unit) {
    val db by vm.foodsFlow.collectAsState()
    val mineCount = remember(db) { db.mine().size }
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var viewing by remember { mutableStateOf<DbFood?>(null) }
    var editing by remember { mutableStateOf<EditStart?>(null) }
    var logging by remember { mutableStateOf<DbFood?>(null) }
    var logMeal by remember { mutableStateOf(vm.aiMeal.value) }
    var deleting by remember { mutableStateOf<DbFood?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    // 我的 first when there are some; otherwise the first group.
    val shown = group ?: if (mineCount > 0) FoodDb.MINE_GROUP else db.groups.first()
    val list = remember(db, query, shown) {
        if (query.isNotBlank()) db.search(query, limit = 300) else db.inGroup(shown)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, shown) { listState.scrollToItem(0) }

    PageDialog(onDismissRequest = onDismiss) {
        val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
            topBar = {
                LianjiTopBar(
                    scrollBehavior = barScroll,
                    title = { Text(tr("食材库", "Food library", "Libreria alimenti")) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = tr("关闭", "Close", "Chiudi")) } },
                    actions = {
                        IconButton(onClick = { editing = EditStart.New }) { Icon(Icons.Default.Add, contentDescription = tr("新建食物", "New food", "Nuovo alimento")) }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.gymlog.app.ui.common.SearchField(
                    query, { query = it },
                    placeholder = tr("搜食物，例如：牛肉、鸡蛋、fesa", "Search, such as beef or egg", "Cerca, per esempio manzo o uovo"),
                )
                if (query.isBlank()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.gymlog.app.ui.common.Chip(
                            tr("我的", "Mine", "Miei") + if (mineCount > 0) " $mineCount" else "",
                            selected = shown == FoodDb.MINE_GROUP, onClick = { group = FoodDb.MINE_GROUP },
                        )
                        db.groups.forEach { g -> com.gymlog.app.ui.common.Chip(term(g), selected = shown == g, onClick = { group = g }) }
                    }
                }
                LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(top = 4.dp)) {
                    if (list.isEmpty()) {
                        item(key = "empty") {
                            Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (query.isNotBlank()) tr("没找到“${query.trim()}”。可以把它加进食材库。", "Nothing found for “${query.trim()}”. You can add it.", "Nessun risultato per “${query.trim()}”. Puoi aggiungerlo.")
                                    else tr(
                                        "还没有自己的食物。超市买的某个牌子、自己常做的菜，都可以照着包装上的营养表或自己的估计加进来，以后搜索和一句话记录都认得。",
                                        "No foods of your own yet. Add a brand you buy or a dish you often make, from the label or your own figures; search and one-line logging will know it.",
                                        "Non hai ancora alimenti tuoi. Aggiungi una marca che compri o un piatto che prepari spesso, dall'etichetta o con i tuoi valori; la ricerca e la registrazione in una riga lo riconosceranno.",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(onClick = { editing = EditStart.New }) { Text(tr("新建食物", "New food", "Nuovo alimento")) }
                            }
                        }
                    }
                    itemsIndexed(list, key = { _, it -> it.id }) { i, food ->
                        LibraryRow(food, showGroup = query.isNotBlank(), Modifier.groupedRow(i, list.size)) { viewing = food }
                    }
                    item(key = "sources") {
                        Text(
                            tr("食材数据：", "Food data: ", "Fonti dei dati: ") + db.sources.filter { it.id != "dish" }.joinToString(tr("；", "; ", "; ")) { tr(it.zh, it.en, italianSource(it)) },
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
            }
        }

        viewing?.let { food ->
            FoodDetailDialog(
                food,
                onLog = { viewing = null; logging = food },
                onEdit = {
                    viewing = null
                    MyFood.rowId(food)?.let { id -> vm.myFoods.value.firstOrNull { it.id == id }?.let { editing = EditStart.Mine(it) } }
                },
                onCopy = { viewing = null; editing = EditStart.Copy(food) },
                onDelete = { viewing = null; deleting = food },
                onDismiss = { viewing = null },
            )
        }
        editing?.let { start ->
            MyFoodEditor(
                start = start,
                db = db,
                mine = vm.myFoods.value,
                onSave = { food ->
                    vm.saveMyFood(food)
                    editing = null
                    if (food.id == 0L) {
                        query = ""
                        group = FoodDb.MINE_GROUP
                    }
                },
                onDismiss = { editing = null },
            )
        }
        logging?.let { food ->
            GramDialog(
                food, logMeal,
                onAdd = { pick -> vm.addPick(pick, logMeal); logging = null },
                onDismiss = { logging = null },
                onMealChange = { logMeal = it },
            )
        }
        deleting?.let { food ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text(tr("从食材库删除「${food.name}」？", "Delete ${food.name} from the library?", "Eliminare ${food.name} dalla libreria?")) },
                text = { Text(tr("已经记下的饮食不受影响。", "Food already logged keeps its figures.", "Gli alimenti già registrati mantengono i loro valori.")) },
                confirmButton = {
                    TextButton(onClick = {
                        MyFood.rowId(food)?.let(vm::deleteMyFood)
                        deleting = null
                    }) { Text(tr("删除", "Delete", "Elimina"), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("取消", "Cancel", "Annulla")) } },
            )
        }
    }
}

@Composable
private fun LibraryRow(food: DbFood, showGroup: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val lc = LocalLianjiColors.current
    Column(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(term(food.name), color = lc.label, fontSize = 17.sp, modifier = Modifier.weight(1f, fill = false))
            if (food.isMine) Tag(tr("我的", "Mine", "Miei"), accent = true)
            if (showGroup && food.group.isNotBlank()) Tag(term(food.group))
        }
        val portions = food.portions.take(2).joinToString(" · ") { term(it.label) + " " + gramText(it.g) + " g" }
        Text(
            per100(food) + if (portions.isNotEmpty()) " · $portions" else "",
            color = lc.label2, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 1.dp),
        )
    }
}

/** A food's figures per 100 g, its servings and other names; log it, copy it, or change one's own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoodDetailDialog(
    food: DbFood,
    onLog: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(term(food.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                val about = listOfNotNull(
                    if (food.isMine) tr("你自己加的", "Added by you", "Aggiunto da te") else null,
                    food.group.takeIf { it.isNotBlank() }?.let(::term),
                    // The other language's name, for the library's foods.
                    if (!food.isMine && food.en.isNotBlank() && inChinese) food.en else null,
                    if (!food.isMine && !inChinese) food.name else null,
                )
                if (about.isNotEmpty()) Text(about.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tr("每 100 g", "Per 100 g", "Per 100 g"), color = LocalLianjiColors.current.label2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                Figure(tr("热量", "Energy", "Energia"), fmtInt(food.kcal) + " " + tr("千卡", "kcal", "kcal"))
                Figure(tr("蛋白质", "Protein", "Proteine"), fmt(food.p) + " g")
                Figure(tr("碳水", "Carbs", "Carboidrati"), fmt(food.c) + " g")
                Figure(tr("脂肪", "Fat", "Grassi"), fmt(food.f) + " g")
                food.fiber?.let { Figure(tr("纤维", "Fibre", "Fibre"), fmt(it) + " g") }
                food.sugar?.let { Figure(tr("糖", "Sugar", "Zuccheri"), fmt(it) + " g") }
                food.na?.let { Figure(tr("钠", "Sodium", "Sodio"), fmtInt(it) + " mg") }
                if (food.portions.isNotEmpty()) {
                    Text(tr("常用份量", "Servings", "Porzioni"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                    Text(
                        food.portions.joinToString(tr("；", "; ", "; ")) { term(it.label) + " = " + gramText(it.g) + " g" },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (food.aka.isNotEmpty()) {
                    Text(
                        tr("也叫：", "Also called: ", "Detto anche: ") + food.aka.joinToString(tr("、", ", ", ", ")),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    if (food.isMine) {
                        SoftButton(onClick = onEdit) { Text(tr("修改", "Edit", "Modifica")) }
                        TextButton(onClick = onDelete) { Text(tr("删除", "Delete", "Elimina"), color = MaterialTheme.colorScheme.error) }
                    } else {
                        SoftButton(onClick = onCopy) { Text(tr("复制成我的，再改", "Copy to mine and change it", "Copia tra i miei e modifica")) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onLog) { Text(tr("记一笔", "Log it", "Registralo")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("关闭", "Close", "Chiudi")) } },
    )
}

@Composable
private fun Figure(label: String, value: String) {
    val lc = LocalLianjiColors.current
    Row(Modifier.fillMaxWidth().hairlineTop(lc.sep).padding(top = 7.dp)) {
        Text(label, color = lc.label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(value, color = lc.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A serving row in the editor, as typed. */
/** One serving of an own food: its name typed on the left, its grams on the right. */
@Composable
private fun PortionLine(row: PortionRow, divider: Boolean, onRemove: () -> Unit) {
    val lc = LocalLianjiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.hairlineTop(lc.sep, 16.dp) else Modifier)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 4.dp),
    ) {
        Box(Modifier.weight(1f)) {
            if (row.label.isEmpty()) Text(term("1 个"), color = lc.label3, fontSize = 17.sp)
            BasicTextField(
                row.label, { row.label = it }, singleLine = true,
                textStyle = TextStyle(color = lc.label, fontSize = 17.sp), cursorBrush = SolidColor(lc.accent),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = tr("份量", "Serving", "Porzione") },
            )
        }
        Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
            if (row.grams.isEmpty()) Text("0", color = lc.label3, fontSize = 17.sp)
            BasicTextField(
                row.grams, { row.grams = it }, singleLine = true,
                textStyle = TextStyle(color = lc.label, fontSize = 17.sp, textAlign = TextAlign.End), cursorBrush = SolidColor(lc.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = tr("克数", "Grams", "Grammi") },
            )
        }
        Text(" g", color = lc.label2, fontSize = 17.sp)
        IconButton(onClick = onRemove) { Icon(Icons.Default.Close, contentDescription = tr("去掉这个份量", "Remove this serving", "Togli questa porzione"), tint = lc.label3) }
    }
}

private class PortionRow(label: String = "", grams: String = "") {
    var label by mutableStateOf(label)
    var grams by mutableStateOf(grams)
}

/** One decimal, as the figures are stored. */
private fun r1(v: Double): Double = (v * 10).roundToLong() / 10.0

/**
 * Adding or changing one of the user's foods. The figures can be typed per 100 g, as on most
 * labels, or for one serving of so many grams (then that serving is kept as well); they are stored
 * per 100 g. A kcal far from 4 × protein + 4 × carbs + 9 × fat is pointed out, not refused.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MyFoodEditor(start: EditStart, db: FoodDb, mine: List<MyFood>, onSave: (MyFood) -> Unit, onDismiss: () -> Unit) {
    val initial: MyFood? = (start as? EditStart.Mine)?.food
    val copy: DbFood? = (start as? EditStart.Copy)?.food
    val src: DbFood? = initial?.toDbFood() ?: copy

    var name by remember { mutableStateOf(src?.let { if (copy != null) term(it.name) else it.name } ?: "") }
    var aka by remember { mutableStateOf(src?.aka?.joinToString(tr("，", ", ", ", ")) ?: "") }
    var group by remember { mutableStateOf(src?.group ?: "") }
    var perServing by remember { mutableStateOf(false) }
    var servingLabel by remember { mutableStateOf("") }
    var servingGrams by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf(numText(src?.kcal)) }
    var p by remember { mutableStateOf(numText(src?.p)) }
    var c by remember { mutableStateOf(numText(src?.c)) }
    var f by remember { mutableStateOf(numText(src?.f)) }
    var fiber by remember { mutableStateOf(numText(src?.fiber)) }
    var sugar by remember { mutableStateOf(numText(src?.sugar)) }
    var na by remember { mutableStateOf(numText(src?.na)) }
    val portions = remember { mutableStateListOf<PortionRow>().apply { src?.portions?.forEach { add(PortionRow(it.label, gramText(it.g))) } } }
    var error by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    // A refused save shows why at the top of the form, wherever Save was tapped.
    LaunchedEffect(error) { if (error != null) scroll.animateScrollTo(0) }

    fun save() {
        val n = name.trim()
        if (n.isEmpty()) { error = tr("请填写名称", "Enter a name", "Inserisci un nome"); return }
        val taken = mine.any { it.id != initial?.id && FoodDb.norm(it.name) == FoodDb.norm(n) }
        if (taken) { error = tr("我的食物里已经有「$n」了", "You already have a food called $n", "Hai già un alimento chiamato $n"); return }
        val k = num(kcal.trim())?.takeIf { it >= 0 } ?: run { error = tr("请填写千卡", "Enter the kcal", "Inserisci le kcal"); return }
        val g = if (perServing) num(servingGrams.trim())?.takeIf { it > 0 } else 100.0
        if (g == null) { error = tr("按每份填时，要写这一份有多少克，才能换算成每 100 g", "For figures per serving, enter how many grams the serving is", "Per i valori a porzione, inserisci quanti grammi è la porzione"); return }
        fun p100(v: Double) = r1(MyFood.per100(v, g))
        val list = portions.mapNotNull { r ->
            val grams = num(r.grams.trim())?.takeIf { it > 0 }
            if (r.label.isBlank() || grams == null) null else Portion(r.label.trim(), grams)
        }.toMutableList()
        if (perServing && servingLabel.isNotBlank() && list.none { it.label == servingLabel.trim() }) list.add(0, Portion(servingLabel.trim(), g))
        val now = System.currentTimeMillis()
        onSave(
            MyFood(
                id = initial?.id ?: 0, name = n, foodGroup = group, aka = MyFood.splitAka(aka).joinToString(", "),
                kcal = p100(k),
                p = p100(num(p.trim()) ?: 0.0), c = p100(num(c.trim()) ?: 0.0), f = p100(num(f.trim()) ?: 0.0),
                fiber = num(fiber.trim())?.let(::p100), sugar = num(sugar.trim())?.let(::p100), na = num(na.trim())?.let(::p100),
                portions = MyFood.portionsText(list), createdAt = initial?.createdAt ?: now, updatedAt = now,
            ),
        )
    }

    PageDialog(onDismissRequest = onDismiss) {
        Scaffold(
            topBar = {
                LianjiTopBar(
                    title = { Text(if (initial != null) tr("修改食物", "Edit food", "Modifica alimento") else tr("新建食物", "New food", "Nuovo alimento")) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = tr("取消", "Cancel", "Annulla")) } },
                    actions = { TextButton(onClick = ::save) { Text(tr("保存", "Save", "Salva")) } },
                )
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(scroll).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp)) }
                val inLibrary = db.find(name.trim())?.takeIf { !it.isMine }
                Section(
                    title = tr("名称", "Name", "Nome"),
                    footer = if (name.isNotBlank() && inLibrary != null) {
                        tr("食材库里已经有「${inLibrary.name}」。存下后，搜索和一句话记录会先用你的这份。", "The library has ${term(inLibrary.name)} too. Once saved, search and one-line logging use yours first.", "Anche la libreria ha ${term(inLibrary.name)}. Una volta salvato, la ricerca e la registrazione in una riga useranno prima il tuo.")
                    } else null,
                ) {
                    NoteField(name, { name = it; error = null }, placeholder = tr("比如：某牌子希腊酸奶", "Such as: a brand of Greek yogurt", "Per esempio: una marca di yogurt greco"), singleLine = true)
                }
                Section(
                    title = tr("别的叫法（可不填）", "Other names (optional)", "Altri nomi (facoltativo)"),
                    footer = tr("用逗号分开，比如包装上的意大利语名字；搜索和一句话记录都认。", "Separated by commas, such as the name on the label; search and one-line logging know them.", "Separati da virgole, per esempio il nome sull'etichetta; la ricerca e la registrazione in una riga li riconoscono."),
                ) {
                    NoteField(aka, { aka = it }, placeholder = tr("比如：yogurt greco", "Such as: yogurt greco", "Per esempio: greek yogurt"), singleLine = true)
                }
                GroupTitle(tr("类别（可不选）", "Group (optional)", "Gruppo (facoltativo)"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FoodDb.GROUP_ORDER.forEach { g -> Chip(term(g), selected = group == g, onClick = { group = if (group == g) "" else g }) }
                }

                GroupTitle(tr("营养数据", "Nutrition", "Valori nutrizionali"))
                Segmented(
                    listOf(tr("每 100 g", "Per 100 g", "Per 100 g"), tr("每份", "Per serving", "Per porzione")),
                    selected = if (perServing) 1 else 0,
                    onSelect = { perServing = it == 1 },
                )
                val k = num(kcal.trim())
                val macros = listOf(p, c, f).map { num(it.trim()) }
                val est = 4 * (macros[0] ?: 0.0) + 4 * (macros[1] ?: 0.0) + 9 * (macros[2] ?: 0.0)
                val notes = listOfNotNull(
                    if (k != null && macros.any { it != null } && abs(k - est) > maxOf(15.0, k * 0.2)) {
                        tr(
                            "按蛋白质、碳水、脂肪算约 ${fmtInt(est)} 千卡，和填的差得有点多，看看有没有填错。",
                            "Protein, carbs and fat come to about ${fmtInt(est)} kcal, quite far from the kcal entered: worth a check.",
                            "Proteine, carboidrati e grassi fanno circa ${fmtInt(est)} kcal, abbastanza lontano dalle kcal inserite: meglio controllare.",
                        )
                    } else null,
                    if (perServing) num(servingGrams.trim())?.takeIf { it > 0 }?.let { g ->
                        k?.let { tr("换算成每 100 g：${fmtInt(MyFood.per100(it, g))} 千卡", "Per 100 g that is ${fmtInt(MyFood.per100(it, g))} kcal", "Per 100 g sono ${fmtInt(MyFood.per100(it, g))} kcal") }
                    } else null,
                )
                Section(footer = notes.joinToString("\n").ifEmpty { null }) {
                    if (perServing) {
                        FieldRow(tr("一份", "One serving", "Una porzione"), servingLabel, { servingLabel = it }, placeholder = term("1 个"))
                        FieldRow(tr("这一份多少克", "Its grams", "I suoi grammi"), servingGrams, { servingGrams = it; error = null }, placeholder = "0", suffix = "g", keyboardType = KeyboardType.Decimal, divider = true, fieldWidth = 80.dp)
                    }
                    FieldRow(tr("热量", "Energy", "Energia"), kcal, { kcal = it; error = null }, placeholder = "0", suffix = tr("千卡", "kcal", "kcal"), keyboardType = KeyboardType.Decimal, divider = perServing, fieldWidth = 80.dp)
                    FieldRow(tr("蛋白质", "Protein", "Proteine"), p, { p = it }, placeholder = "0", suffix = "g", keyboardType = KeyboardType.Decimal, divider = true, fieldWidth = 80.dp)
                    FieldRow(tr("碳水", "Carbs", "Carboidrati"), c, { c = it }, placeholder = "0", suffix = "g", keyboardType = KeyboardType.Decimal, divider = true, fieldWidth = 80.dp)
                    FieldRow(tr("脂肪", "Fat", "Grassi"), f, { f = it }, placeholder = "0", suffix = "g", keyboardType = KeyboardType.Decimal, divider = true, fieldWidth = 80.dp)
                    FieldRow(tr("纤维", "Fibre", "Fibre"), fiber, { fiber = it }, placeholder = tr("可不填", "optional", "facoltativo"), suffix = "g", keyboardType = KeyboardType.Decimal, divider = true, fieldWidth = 80.dp)
                    FieldRow(tr("糖", "Sugar", "Zuccheri"), sugar, { sugar = it }, placeholder = tr("可不填", "optional", "facoltativo"), suffix = "g", keyboardType = KeyboardType.Decimal, divider = true, fieldWidth = 80.dp)
                    FieldRow(tr("钠", "Sodium", "Sodio"), na, { na = it }, placeholder = tr("可不填", "optional", "facoltativo"), suffix = "mg", keyboardType = KeyboardType.Decimal, divider = true, fieldWidth = 80.dp)
                }

                Section(
                    title = tr("常用份量（可不填）", "Servings (optional)", "Porzioni (facoltativo)"),
                    footer = tr("比如「1 个 = 60 g」「1 盒 = 400 g」，记的时候点一下就行。", "Such as 1 piece = 60 g or 1 pack = 400 g, to tap when logging.", "Per esempio 1 pezzo = 60 g o 1 confezione = 400 g, da toccare quando registri."),
                ) {
                    portions.forEachIndexed { i, row ->
                        PortionLine(row, divider = i > 0, onRemove = { portions.removeAt(i) })
                    }
                    ListRow(
                        tr("添加份量", "Add a serving", "Aggiungi una porzione"),
                        divider = portions.isNotEmpty(),
                        onClick = { portions.add(PortionRow()) },
                        trailing = { Icon(Icons.Default.Add, contentDescription = null, tint = LocalLianjiColors.current.accentInk) },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
