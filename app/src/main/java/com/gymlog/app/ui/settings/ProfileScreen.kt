package com.gymlog.app.ui.settings

import com.gymlog.app.ui.common.LianjiCard
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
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
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// 个人资料与目标, native: the web page's 我的 form, the same fields, choices and words.

/** A choice's value ("" is 不填) and what the list says. */
private typealias Choice = Pair<String, String>

private fun choices(vararg values: String): List<Choice> = listOf("" to tr("不填", "Not set")) + values.map { it to term(it) }

private fun sexes() = choices("男", "女")
private fun days() = choices() + (2..6).map { "$it" to tr("$it 天", "$it days") } + ("7" to tr("7 天（每天）", "7 days (every day)"))
private fun goals() = choices("增肌", "减脂", "提升力量", "体能与健康", "塑形")
private fun levels() = choices("新手（不到 6 个月）", "入门（6 个月到 2 年）", "进阶（2 年以上）", "高水平（多年系统训练）")
private fun activities() = listOf(
    "" to tr("不填（按久坐算）", "Not set (counts as sedentary)"),
    "久坐" to tr("久坐：办公室工作，每天不到 5000 步", "Sedentary: desk work, under 5,000 steps a day"),
    "轻度活动" to tr("轻度：经常走动，每天 5000–8000 步", "Light: often on your feet, 5,000–8,000 steps a day"),
    "中度活动" to tr("中度：站着工作，或每天 8000–12000 步", "Moderate: standing work, or 8,000–12,000 steps a day"),
    "重体力" to tr("重体力：体力劳动，或每天超过 12000 步", "Very active: physical work, or over 12,000 steps a day"),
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

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(tr("个人资料与目标", "Profile and goals")) },
                navigationIcon = {
                    BarBack({ if (dirty) askLeave = true else onNavigateBack() })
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
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                tr("这些信息只用来让提示和 AI 建议更贴合你，不会给别人看。", "Only used to fit the tips and the AI's advice to you. Nobody else sees it."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LianjiCard { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // The short ones three to a row; the choices with long words get the whole width.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceField(tr("性别", "Sex"), sexes(), f.sex, { edit(f.copy(sex = it)) }, Modifier.weight(1.4f))
                NumberField(tr("年龄", "Age"), f.age, "28", { edit(f.copy(age = it)) }, Modifier.weight(0.8f))
                NumberField(tr("身高 cm", "Height cm"), f.height, "175", { edit(f.copy(height = it)) }, Modifier.weight(1f))
            }
            ChoiceField(tr("每周计划训练", "Training days a week"), days(), f.days, { edit(f.copy(days = it)) })
            ChoiceField(tr("训练目标", "Goal"), goals(), f.goal, { edit(f.copy(goal = it)) })
            ChoiceField(tr("训练经验", "Experience"), levels(), f.level, { edit(f.copy(level = it)) })
            ChoiceField(
                tr("日常活动量（不算训练，用来估算每日消耗）", "Daily activity (besides training)"),
                activities(), f.activity, { edit(f.copy(activity = it)) },
            )
            OutlinedTextField(
                value = f.equipment,
                onValueChange = { edit(f.copy(equipment = it.take(ProfileForm.EQUIPMENT_MAX))) },
                label = { Text(tr("可用器械", "Equipment")) },
                placeholder = { Text(tr("例如：商业健身房全套 / 家里只有哑铃和弹力带", "Such as: a full gym / dumbbells and bands at home")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.injuries,
                onValueChange = { edit(f.copy(injuries = it.take(ProfileForm.TEXT_MAX))) },
                label = { Text(tr("伤病或限制", "Injuries and limits")) },
                placeholder = { Text(tr("例如：右膝半月板做过手术，深蹲不能太低", "Such as: meniscus surgery on the right knee, no deep squats")) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.notes,
                onValueChange = { edit(f.copy(notes = it.take(ProfileForm.TEXT_MAX))) },
                label = { Text(tr("其他想让教练知道的", "Anything else for the coach")) },
                placeholder = { Text(tr("作息、饮食习惯、想参加的比赛……", "Sleep, eating habits, a race you want to run…")) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            } }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    vm.save(f) {
                        dirty = false
                        savedNote = true
                        scope.launch { snackbar.showSnackbar(tr("资料已保存", "Profile saved")) }
                    }
                }) { Text(tr("保存资料", "Save")) }
                if (savedNote) Text(tr("已保存", "Saved"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text(tr("还没保存", "Not saved yet")) },
            text = { Text(tr("改动还没保存，要放弃吗？", "Drop your changes?")) },
            confirmButton = {
                TextButton(onClick = { askLeave = false; dirty = false; onNavigateBack() }) { Text(tr("放弃", "Drop them")) }
            },
            dismissButton = { TextButton(onClick = { askLeave = false }) { Text(tr("继续编辑", "Keep editing")) } },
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
            maxLines = 2,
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
