package com.gymlog.app.ui.coach

import com.gymlog.app.ui.chatgpt.ManageUsage
import com.gymlog.app.ui.chatgpt.OnChatGptPlan
import com.gymlog.app.ui.common.Chip
import com.gymlog.app.ui.common.PageDialog
import com.gymlog.app.ui.common.Tints
import com.gymlog.app.ui.common.SoftButton
import com.gymlog.app.ui.common.LianjiField
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymlog.app.data.ai.ChatMessage
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.core.PlanDay
import com.gymlog.app.data.exerciseTerm
import com.gymlog.app.data.term
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.MarkdownText
import com.gymlog.app.ui.theme.LocalLianjiColors

// 教练, native: the web page's coach view (chat, quick questions, answer modes, what the coach
// sees) and its App-plan dialog, whose plans now go straight into 计划.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachScreen(
    /** Back to where it was opened from (the overview): it is no longer a tab. */
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPlans: () -> Unit,
    vm: CoachViewModel = viewModel(),
) {
    val chat by vm.chat.collectAsState()
    val busy by vm.busy.collectAsState()
    val tier by vm.tier.collectAsState()
    val plan by vm.plan.collectAsState()
    val aiBlocked by vm.aiBlocked.collectAsState()
    val canAsk = aiBlocked == null
    val onChatGptPlan by vm.onChatGptPlan.collectAsState()
    val sees by vm.sees.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var input by rememberSaveable { mutableStateOf("") }
    var seesOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // A short screen (a phone on its side): the quick questions scroll with the chat instead of
    // sitting above the box, so the chat keeps some room.
    val compact = LocalConfiguration.current.screenHeightDp < 480

    LaunchedEffect(Unit) {
        vm.messages.collect { n ->
            // Long enough to reach 去看看 (a short one is gone in 4 s).
            val r = snackbar.showSnackbar(
                n.text, actionLabel = if (n.toPlans) tr("去看看", "Show", "Mostra") else null,
                duration = if (n.toPlans) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) onOpenPlans()
        }
    }
    // Newest at the bottom (reversed list): the answer being written grows upwards from the box,
    // and reading further up isn't disturbed by it. A new question goes back to the bottom.
    LaunchedEffect(chat.size) { listState.scrollToItem(0) }

    fun ask(q: String) {
        if (vm.send(q)) input = ""
    }

    Scaffold(
        topBar = {
            LianjiTopBar(
                title = { Text(tr("问问教练", "Coach", "Coach")) },
                navigationIcon = {
                    BarBack(onBack)
                },
                actions = {
                    TextButton(onClick = vm::writePlan, enabled = canAsk) { Text(tr("排 7 天计划", "Plan 7 days", "Piano di 7 giorni")) }
                    IconButton(onClick = { seesOpen = true }) { Icon(Icons.Default.Info, contentDescription = tr("教练能看到什么", "What the coach sees", "Cosa vede il coach")) }
                    IconButton(onClick = { confirmClear = true }, enabled = chat.isNotEmpty()) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = tr("清空对话", "Clear the chat", "Cancella la chat"))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                reverseLayout = true,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
            ) {
                if (compact) {
                    item(key = "chips") { QuickChips(enabled = canAsk && !busy, onAsk = ::ask, padding = PaddingValues(0.dp)) }
                }
                if (chat.isEmpty()) {
                    item(key = "hello") { Hello() }
                }
                val newestFirst = chat.asReversed()
                itemsIndexed(newestFirst) { i, m -> Bubble(m, writing = busy && i == 0) }
            }
            aiBlocked?.let { why ->
                Text(
                    why, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (onChatGptPlan) OnChatGptPlan(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp))
            Composer(
                input = input,
                onInput = { input = it },
                busy = busy,
                enabled = canAsk,
                showChips = !compact,
                tier = tier,
                onTier = vm::setTier,
                onAsk = ::ask,
                onSend = { ask(input) },
                onStop = vm::stop,
            )
        }
    }

    if (seesOpen) {
        ModalBottomSheet(onDismissRequest = { seesOpen = false }) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("教练能看到什么", "What the coach sees", "Cosa vede il coach"), style = MaterialTheme.typography.titleLarge)
                sees.forEach { line ->
                    Row {
                        Text("• " + line.text, style = MaterialTheme.typography.bodyMedium)
                        if (line.profileLink) {
                            Text(" · ", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                tr("去完善", "Complete it", "Completalo"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.clickable { seesOpen = false; onOpenProfile() },
                            )
                        }
                    }
                }
                Text(
                    tr(
                        "每次提问都会把这些记录的摘要一起发给 AI，所以它的建议是基于你的真实数据。",
                        "Each question goes to the AI with a summary of these records, so its advice is based on your real data.",
                        "Ogni domanda va all'IA con un riepilogo di questi dati, così i consigli si basano sui tuoi dati reali.",
                    ) + if (onChatGptPlan) tr("AI 用的是你的 ChatGPT 会员额度。", " It runs on your ChatGPT plan.", " Usa il tuo piano ChatGPT.")
                    else tr("用自己的 Key 时，AI 公司按用量向你收费。", " With your own key, the AI company charges you by use.", " Con la tua chiave, l'azienda IA ti fa pagare in base all'uso."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("清空对话？", "Clear the chat?", "Cancellare la chat?")) },
            text = {
                Text(tr("这台手机上和教练的聊天记录会全部删掉，不能恢复。训练和饮食记录不受影响。", "Your chat with the coach on this phone is deleted for good. Your workouts and food stay.", "La chat con il coach su questo telefono viene eliminata per sempre. Allenamenti e alimentazione restano."))
            },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clear() }) { Text(tr("清空", "Clear", "Cancella")) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tr("取消", "Cancel", "Annulla")) } },
        )
    }

    plan?.let { PlanDialog(it, onSave = vm::savePlan, onAgain = vm::writePlan, onClose = vm::closePlan) }
}

@Composable
private fun Hello() {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("你好，我是你的 AI 教练", "Hello, I'm your AI coach", "Ciao, sono il tuo coach IA"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr(
                    "我能看到你在这里记录的训练和身体数据，可以帮你排计划、看进展、调整饮食和恢复。下面有几个常用问题，点一下就能问。",
                    "I can see the workouts and body data you log here, and help you plan, follow your progress, eat and recover. Tap one of the questions below to ask it.",
                    "Vedo gli allenamenti e i dati corporei che registri qui, e ti aiuto a pianificare, seguire i progressi, mangiare e recuperare. Tocca una delle domande qui sotto per farla.",
                ),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Bubble(m: ChatMessage, writing: Boolean) {
    if (m.fromUser) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp)) {
                Text(m.content, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.widthIn(max = 300.dp).padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
        return
    }
    Surface(
        color = if (m.err) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                m.content.isNotEmpty() -> MarkdownText(m.content)
                writing -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(end = 8.dp).size(16.dp), strokeWidth = 2.dp)
                    Text(tr("教练正在思考……", "The coach is thinking…", "Il coach sta pensando…"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            m.note?.let {
                Text(
                    it, style = MaterialTheme.typography.bodySmall,
                    color = if (m.err) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (m.limit) ManageUsage()
        }
    }
}

@Composable
private fun Composer(
    input: String,
    onInput: (String) -> Unit,
    busy: Boolean,
    enabled: Boolean,
    showChips: Boolean,
    tier: String,
    onTier: (String) -> Unit,
    onAsk: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (showChips) QuickChips(enabled = enabled && !busy, onAsk = onAsk, padding = PaddingValues(horizontal = 12.dp))
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.Bottom) {
                LianjiField(
                    value = input,
                    onValueChange = onInput,
                    placeholder = { Text(tr("问点什么，例如：卧推卡在 70kg 三周了怎么办？", "Ask something, such as: my bench has been stuck at 70 kg for three weeks", "Chiedi qualcosa, per esempio: la mia panca è ferma a 70 kg da tre settimane")) },
                    modifier = Modifier.weight(1f),
                    maxLines = 5,
                    enabled = enabled,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TierPicker(tier, onTier)
                    if (busy) {
                        FilledIconButton(onClick = onStop) { Icon(Icons.Default.Stop, contentDescription = tr("停止", "Stop", "Ferma")) }
                    } else {
                        FilledIconButton(onClick = onSend, enabled = enabled && input.isNotBlank()) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = tr("发送", "Send", "Invia"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickChips(enabled: Boolean, onAsk: (String) -> Unit, padding: PaddingValues) {
    LazyRow(contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(quickQuestions()) { (label, q) ->
            Chip(label, selected = false, onClick = { onAsk(q) }, onCard = true, enabled = enabled)
        }
    }
}

@Composable
private fun TierPicker(tier: String, onTier: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clickable { open = true }.padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tiers().first { it.first == tier }.third, style = MaterialTheme.typography.labelMedium)
            Icon(Icons.Default.ArrowDropDown, contentDescription = tr("回答模式", "Kind of answer", "Tipo di risposta"))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            tiers().forEach { (k, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onTier(k); open = false })
            }
        }
    }
}

@Composable
private fun PlanDialog(draft: PlanDraft, onSave: () -> Unit, onAgain: () -> Unit, onClose: () -> Unit) {
    PageDialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 640.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("AI 训练计划", "AI training plan", "Scheda di allenamento IA"), style = MaterialTheme.typography.titleLarge)
                when (draft) {
                    PlanDraft.Writing -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.padding(end = 12.dp))
                            Text(tr("AI 正在按你的记录排接下来 7 天的计划，大约要半分钟……", "The AI is planning your next 7 days from your records. It takes about half a minute…", "L'IA sta pianificando i tuoi prossimi 7 giorni in base ai tuoi dati. Ci vuole circa mezzo minuto…"), style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onClose) { Text(tr("取消", "Cancel", "Annulla")) }
                        }
                    }
                    is PlanDraft.Failed -> {
                        Text(draft.message, color = MaterialTheme.colorScheme.error)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            TextButton(onClick = onClose) { Text(tr("关闭", "Close", "Chiudi")) }
                            if (draft.limit) {
                                SoftButton(onClick = onAgain) { Text(tr("重新生成", "Plan again", "Ripianifica")) }
                                ManageUsage()
                            } else {
                                Button(onClick = onAgain) { Text(tr("重新生成", "Plan again", "Ripianifica")) }
                            }
                        }
                    }
                    is PlanDraft.Ready -> {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            draft.checks.count(draft.days).let { if (it > 0) CheckNote(checkFirst(it)) }
                            draft.days.forEachIndexed { i, d ->
                                if (i > 0) HorizontalDivider()
                                PlanDayView(d, draft.checks)
                            }
                            Text(
                                tr(
                                    "点「放进计划」后，计划马上出现在「计划」页。同名的计划会更新成新内容，训练记录不会变。有氧会按时长建成 App 的有氧动作，速度和坡度会预先填好。",
                                    "“Add to Plans” puts these on the Plans page at once. A plan with the same name is updated; your workouts stay as they are. Cardio becomes an exercise of that length, with speed and incline filled in.",
                                    "“Aggiungi a Schede” le mette subito nella pagina Schede. Una scheda con lo stesso nome viene aggiornata; i tuoi allenamenti restano come sono. Il cardio diventa un esercizio di quella durata, con velocità e pendenza compilate.",
                                ),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            TextButton(onClick = onClose) { Text(tr("关闭", "Close", "Chiudi")) }
                            SoftButton(onClick = onAgain) { Text(tr("重新生成", "Plan again", "Ripianifica")) }
                            Button(onClick = onSave) { Text(tr("放进计划", "Add to Plans", "Aggiungi a Schede")) }
                        }
                    }
                }
            }
        }
    }
}

/** Something to look at before the plan goes in, in orange. */
@Composable
private fun CheckNote(text: String) = Text(
    text, color = Tints.orangeInk(LocalLianjiColors.current.dark), style = MaterialTheme.typography.bodySmall,
    modifier = Modifier.background(Tints.Orange.copy(alpha = 0.16f), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
)

@Composable
private fun PlanDayView(d: PlanDay, checks: PlanChecks) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(d.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (d.exercises.isEmpty()) Text(tr("不练力量", "No strength training", "Nessun allenamento di forza"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        d.exercises.forEach { e ->
            Column {
                Row {
                    Text(exerciseTerm(e.name), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Text("  " + liftLine(e), style = MaterialTheme.typography.bodyMedium)
                }
                if (e.note.isNotEmpty()) Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                checks.lifts[e]?.forEach { CheckNote(it) }
            }
        }
        d.cardio.forEach { c ->
            Row {
                Text(term(c.name), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                Text("  " + cardioLine(c), style = MaterialTheme.typography.bodyMedium)
            }
            checks.cardio[c]?.forEach { CheckNote(it) }
        }
        if (d.cardioNote.isNotEmpty()) {
            Text(d.cardioNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }
}
