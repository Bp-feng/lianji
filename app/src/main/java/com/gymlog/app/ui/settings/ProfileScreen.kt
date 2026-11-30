package com.gymlog.app.ui.settings

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.lianji.Profile
import com.gymlog.app.data.lianji.ProfileForm
import com.gymlog.app.data.lianji.profileFormSave
import com.gymlog.app.data.sync.SyncManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// 个人资料与目标, native: the web page's 我的 form, the same fields, choices and words. Only in
// Chinese, like the web app.

/** A choice's value ("" is 不填) and what the list says. */
private typealias Choice = Pair<String, String>

private val SEXES = listOf("" to "不填", "男" to "男", "女" to "女")
private val DAYS = listOf("" to "不填") + (2..6).map { "$it" to "$it 天" } + ("7" to "7 天（每天）")
private val GOALS = listOf("" to "不填") + listOf("增肌", "减脂", "提升力量", "体能与健康", "塑形").map { it to it }
private val LEVELS = listOf("" to "不填") +
    listOf("新手（不到 6 个月）", "入门（6 个月到 2 年）", "进阶（2 年以上）", "高水平（多年系统训练）").map { it to it }
private val ACTIVITIES = listOf(
    "" to "不填（按久坐算）",
    "久坐" to "久坐：办公室工作，每天不到 5000 步",
    "轻度活动" to "轻度：经常走动，每天 5000–8000 步",
    "中度活动" to "中度：站着工作，或每天 8000–12000 步",
    "重体力" to "重体力：体力劳动，或每天超过 12000 步",
)

/** The saved profile, read from the phone (the sync keeps it the same as the web's). */
class ProfileViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = GymLogDatabase.getDatabase(app).lianjiDao()

    /** null until read; then the saved profile, or no profile yet (an all-blank form). */
    val saved: StateFlow<Loaded?> = dao.profileFlow().map { Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    data class Loaded(val profile: Profile?)

    fun save(form: ProfileForm, done: () -> Unit) {
        viewModelScope.launch {
            dao.putProfile(profileFormSave(dao.profile(), form, System.currentTimeMillis()))
            SyncManager.requestSync(2_000)
            done()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(onNavigateBack: () -> Unit, vm: ProfileViewModel = viewModel()) {
    val saved by vm.saved.collectAsState()
    var form by rememberSaveable(stateSaver = profileFormSaver) { mutableStateOf<ProfileForm?>(null) }
    var dirty by rememberSaveable { mutableStateOf(false) }
    var savedNote by remember { mutableStateOf(false) }
    var askLeave by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Filled in from the saved profile, and again when the sync changes it, unless being edited (fillProfile).
    LaunchedEffect(saved) {
        val s = saved ?: return@LaunchedEffect
        if (!dirty) form = ProfileForm.of(s.profile)
    }
    fun edit(f: ProfileForm) {
        form = f
        dirty = true
        savedNote = false
    }

    BackHandler(enabled = dirty) { askLeave = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("个人资料与目标") },
                navigationIcon = {
                    IconButton(onClick = { if (dirty) askLeave = true else onNavigateBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val f = form
        if (f == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "这些信息只用来让提示和 AI 建议更贴合你，不会给别人看。",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChoiceField("性别", SEXES, f.sex, { edit(f.copy(sex = it)) }, Modifier.weight(1f))
                ChoiceField("每周计划训练", DAYS, f.days, { edit(f.copy(days = it)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("年龄", f.age, "28", { edit(f.copy(age = it)) }, Modifier.weight(1f))
                NumberField("身高 cm", f.height, "175", { edit(f.copy(height = it)) }, Modifier.weight(1f))
            }
            ChoiceField("训练目标", GOALS, f.goal, { edit(f.copy(goal = it)) })
            ChoiceField("训练经验", LEVELS, f.level, { edit(f.copy(level = it)) })
            ChoiceField("日常活动量（不算训练，用来估算每日消耗）", ACTIVITIES, f.activity, { edit(f.copy(activity = it)) })
            OutlinedTextField(
                value = f.equipment,
                onValueChange = { edit(f.copy(equipment = it.take(ProfileForm.EQUIPMENT_MAX))) },
                label = { Text("可用器械") },
                placeholder = { Text("例如：商业健身房全套 / 家里只有哑铃和弹力带") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.injuries,
                onValueChange = { edit(f.copy(injuries = it.take(ProfileForm.TEXT_MAX))) },
                label = { Text("伤病或限制") },
                placeholder = { Text("例如：右膝半月板做过手术，深蹲不能太低") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.notes,
                onValueChange = { edit(f.copy(notes = it.take(ProfileForm.TEXT_MAX))) },
                label = { Text("其他想让教练知道的") },
                placeholder = { Text("作息、饮食习惯、想参加的比赛……") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    vm.save(f) {
                        dirty = false
                        savedNote = true
                        scope.launch { snackbar.showSnackbar("资料已保存") }
                    }
                }) { Text("保存资料") }
                if (savedNote) Text("已保存", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text("还没保存") },
            text = { Text("改动还没保存，要放弃吗？") },
            confirmButton = {
                TextButton(onClick = { askLeave = false; dirty = false; onNavigateBack() }) { Text("放弃") }
            },
            dismissButton = { TextButton(onClick = { askLeave = false }) { Text("继续编辑") } },
        )
    }
}

@Composable
private fun NumberField(label: String, value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> onChange(s.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) },
        label = { Text(label) },
        placeholder = { Text(hint) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

/**
 * A choice like the web page's select. A saved value that isn't one of [choices] (written somewhere
 * else) is still shown, and kept unless another is picked.
 */
@Composable
private fun ChoiceField(label: String, choices: List<Choice>, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    var open by remember { mutableStateOf(false) }
    val all = if (choices.any { it.first == value }) choices else choices + (value to value)
    Box(modifier) {
        OutlinedTextField(
            value = all.first { it.first == value }.second,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // Over the field, so a tap anywhere on it opens the list.
        Box(Modifier.matchParentSize().clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            all.forEach { (v, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onChange(v); open = false })
            }
        }
    }
}

/** Keeps the form through a rotation or the app being put away. */
private val profileFormSaver = androidx.compose.runtime.saveable.listSaver<ProfileForm?, String>(
    save = { f -> f?.let { listOf(it.sex, it.age, it.height, it.days, it.goal, it.level, it.activity, it.equipment, it.injuries, it.notes) } ?: emptyList() },
    restore = { l -> if (l.size < 10) null else ProfileForm(l[0], l[1], l[2], l[3], l[4], l[5], l[6], l[7], l[8], l[9]) },
)
