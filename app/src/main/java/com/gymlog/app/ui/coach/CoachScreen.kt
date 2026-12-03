package com.gymlog.app.ui.coach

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.gymlog.app.data.core.PlanDay
import com.gymlog.app.ui.common.MarkdownText

// 教练, native: the web page's coach view (chat, quick questions, answer modes, what the coach
// sees) and its App-plan dialog, whose plans now go straight into 计划. Only in Chinese, like the web app.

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
    val signedIn by vm.signedIn.collectAsState()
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
                n.text, actionLabel = if (n.toPlans) "去看看" else null,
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
            TopAppBar(
                title = { Text("问问教练") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = vm::writePlan, enabled = signedIn) { Text("排 7 天计划") }
                    IconButton(onClick = { seesOpen = true }) { Icon(Icons.Default.Info, contentDescription = "教练能看到什么") }
                    IconButton(onClick = { confirmClear = true }, enabled = chat.isNotEmpty()) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "清空对话")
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
                    item(key = "chips") { QuickChips(enabled = signedIn && !busy, onAsk = ::ask, padding = PaddingValues(0.dp)) }
                }
                if (chat.isEmpty()) {
                    item(key = "hello") { Hello() }
                }
                val newestFirst = chat.asReversed()
                itemsIndexed(newestFirst) { i, m -> Bubble(m, writing = busy && i == 0) }
            }
            if (!signedIn) {
                Text(
                    "登录后才能用 AI：在设置里登录账号。", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            Composer(
                input = input,
                onInput = { input = it },
                busy = busy,
                enabled = signedIn,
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
                Text("教练能看到什么", style = MaterialTheme.typography.titleLarge)
                sees.forEach { line ->
                    Row {
                        Text("• " + line.text, style = MaterialTheme.typography.bodyMedium)
                        if (line.profileLink) {
                            Text(" · ", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "去完善", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.clickable { seesOpen = false; onOpenProfile() },
                            )
                        }
                    }
                }
                Text(SEES_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空对话？") },
            text = { Text("这台手机上和教练的聊天记录会全部删掉，不能恢复。训练和饮食记录不受影响。") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clear() }) { Text("清空") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }

    plan?.let { PlanDialog(it, onSave = vm::savePlan, onAgain = vm::writePlan, onClose = vm::closePlan) }
}

@Composable
private fun Hello() {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(CHAT_HELLO, style = MaterialTheme.typography.titleMedium)
            Text(CHAT_HELLO_NOTE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Text("$CHAT_THINKING……", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            m.note?.let {
                Text(
                    it, style = MaterialTheme.typography.bodySmall,
                    color = if (m.err) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
                OutlinedTextField(
                    value = input,
                    onValueChange = onInput,
                    placeholder = { Text(CHAT_PLACEHOLDER) },
                    modifier = Modifier.weight(1f),
                    maxLines = 5,
                    enabled = enabled,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TierPicker(tier, onTier)
                    if (busy) {
                        FilledIconButton(onClick = onStop) { Icon(Icons.Default.Stop, contentDescription = "停止") }
                    } else {
                        FilledIconButton(onClick = onSend, enabled = enabled && input.isNotBlank()) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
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
        items(QUICK_QUESTIONS) { (label, q) ->
            AssistChip(onClick = { onAsk(q) }, label = { Text(label) }, enabled = enabled)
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
            Text(TIERS.first { it.first == tier }.second.removeSuffix("回答"), style = MaterialTheme.typography.labelMedium)
            Icon(Icons.Default.ArrowDropDown, contentDescription = "回答模式")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            TIERS.forEach { (k, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onTier(k); open = false })
            }
        }
    }
}

@Composable
private fun PlanDialog(draft: PlanDraft, onSave: () -> Unit, onAgain: () -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 640.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("AI 训练计划", style = MaterialTheme.typography.titleLarge)
                when (draft) {
                    PlanDraft.Writing -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.padding(end = 12.dp))
                            Text(PLAN_BUSY, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onClose) { Text("取消") }
                        }
                    }
                    is PlanDraft.Failed -> {
                        Text(draft.message, color = MaterialTheme.colorScheme.error)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            TextButton(onClick = onClose) { Text("关闭") }
                            Button(onClick = onAgain) { Text("重新生成") }
                        }
                    }
                    is PlanDraft.Ready -> {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            draft.days.forEachIndexed { i, d ->
                                if (i > 0) HorizontalDivider()
                                PlanDayView(d)
                            }
                            Text(PLAN_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            TextButton(onClick = onClose) { Text("关闭") }
                            OutlinedButton(onClick = onAgain) { Text("重新生成") }
                            Button(onClick = onSave) { Text("放进计划") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanDayView(d: PlanDay) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(d.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (d.exercises.isEmpty()) Text("不练力量", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        d.exercises.forEach { e ->
            Column {
                Row {
                    Text(e.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Text("  " + liftLine(e), style = MaterialTheme.typography.bodyMedium)
                }
                if (e.note.isNotEmpty()) Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        d.cardio.forEach { c ->
            Row {
                Text(c.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                Text("  " + cardioLine(c), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (d.cardioNote.isNotEmpty()) {
            Text(d.cardioNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }
}
