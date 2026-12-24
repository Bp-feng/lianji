package com.gymlog.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.gymlog.app.data.ai.AiMode
import com.gymlog.app.data.ai.AiPrefs
import com.gymlog.app.data.ai.AiProvider
import com.gymlog.app.data.ai.AiSetup
import com.gymlog.app.data.ai.AiState
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.sync.SyncConfig
import com.gymlog.app.data.sync.SyncManager
import com.gymlog.app.data.tr
import com.gymlog.app.ui.chatgpt.ChatGptSection
import com.gymlog.app.ui.common.AccentPill
import com.gymlog.app.ui.common.LianjiField
import com.gymlog.app.ui.common.ListRow
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.TintedPill
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The company's name without the parent in brackets: "Claude", not "Claude (Anthropic)". */
internal val AiProvider.short: String get() = label.substringBefore(" (")

/** Settings' AI row: where the AI runs now. [server]: this build has a server (SyncConfig.enabled). */
internal fun aiSummary(setup: AiSetup?, signedIn: Boolean, server: Boolean = SyncConfig.enabled): String {
    val prefs = setup?.prefs ?: AiPrefs()
    return when (prefs.modeFor(signedIn, server)) {
        AiMode.OFF -> tr("关闭", "Off", "Disattivata")
        AiMode.SERVER -> tr("练迹服务器", "Lianji server", "Server di Lianji")
        AiMode.OWN_KEY -> when {
            prefs.notAgreed() != null -> tr("还没选公司", "No company picked", "Nessuna azienda scelta")
            prefs.provider == AiProvider.CHATGPT -> tr("ChatGPT · 会员额度", "ChatGPT · your plan", "ChatGPT · tuo piano")
            else -> prefs.provider.short + tr(" · 自己的 Key", " · own key", " · tua chiave")
        }
    }
}

private fun AiProvider.where(): String = when (this) {
    AiProvider.DEEPSEEK -> tr("中国公司，数据在中国处理", "A Chinese company; data handled in China", "Azienda cinese; dati trattati in Cina")
    AiProvider.CLAUDE -> tr("美国公司 Anthropic", "Anthropic, a US company", "Anthropic, azienda statunitense")
    AiProvider.OPENROUTER -> tr("美国公司，再转给型号所属的公司", "A US company that passes it on to the model's company", "Azienda statunitense che inoltra all'azienda del modello")
    AiProvider.CHATGPT -> tr("美国公司 OpenAI。登录会员账号，不用 Key", "OpenAI, a US company. Sign in, no key needed", "OpenAI, azienda statunitense. Accedi con il tuo piano, senza chiave")
}

/** Where to make a key (the keys page where the site has one we could check; DeepSeek's platform's front page). ChatGPT has none: it is signed in to. */
private fun AiProvider.keyPage(): String? = when (this) {
    AiProvider.DEEPSEEK -> "https://platform.deepseek.com/"
    AiProvider.CLAUDE -> "https://platform.claude.com/settings/keys"
    AiProvider.OPENROUTER -> "https://openrouter.ai/settings/keys"
    AiProvider.CHATGPT -> null
}

private val CLAUDE_MODELS = listOf(
    "claude-opus-5-5" to "Claude Opus 5.5",
    "claude-sonnet-5-5" to "Claude Sonnet 5.5",
    "claude-haiku-5-5" to "Claude Haiku 5.5",
)

/**
 * Settings → AI: off, the 练迹 server, or the user's own account with an AI company (which one, a key or for ChatGPT a
 * sign-in, model, daily limit, consent). A build without a server (SyncConfig.enabled false, as from the published code)
 * has only off and the user's own.
 */
@Composable
internal fun AiSettingsPage() {
    val context = LocalContext.current
    val setup by AiState.flow(context).collectAsState()
    val sync by SyncManager.status.collectAsState()
    val server = SyncConfig.enabled && !sync.inRestore
    val prefs = setup?.prefs ?: AiPrefs()
    val mode = prefs.modeFor(sync.signedIn, server)
    // The company waiting for the user's consent before it is used.
    var asking by remember { mutableStateOf<AiProvider?>(null) }

    fun pick(p: AiProvider) {
        if (p.id in prefs.consented) AiState.update(context) { it.copy(mode = AiMode.OWN_KEY, provider = p) } else asking = p
    }

    Section(
        title = tr("AI 用哪里", "Where the AI runs", "Dove funziona l'IA"),
        footer = if (server) tr(
            "用自己的 ChatGPT 或 Key 时，手机直接连到你选的 AI 公司，算在你的 ChatGPT 会员额度里，或记在你自己的账户上。不经过练迹的服务器，也不用练迹账号。",
            "With your own ChatGPT or key, the phone talks straight to the AI company you pick, on your ChatGPT plan or at the cost of your own account. Nothing passes through the Lianji server, and no Lianji account is needed.",
            "Con il tuo ChatGPT o la tua chiave, il telefono si collega direttamente all'azienda IA che scegli, usando il tuo piano ChatGPT o a spese del tuo account. Niente passa dal server di Lianji e non serve un account Lianji.",
        ) else tr(
            "手机直接连到你选的 AI 公司，算在你的 ChatGPT 会员额度里，或记在你自己的账户上。",
            "The phone talks straight to the AI company you pick, on your ChatGPT plan or at the cost of your own account.",
            "Il telefono si collega direttamente all'azienda IA che scegli, usando il tuo piano ChatGPT o a spese del tuo account.",
        ),
    ) {
        val rows = listOfNotNull(
            AiMode.OFF to (tr("关闭", "Off", "Disattivata") to tr("不用 AI，其他功能照常", "No AI; everything else works as usual", "Niente IA; tutto il resto funziona come sempre")),
            if (!server) null else AiMode.SERVER to (tr("练迹服务器", "Lianji server", "Server di Lianji") to
                tr("登录后由练迹的服务器替你问 AI", "Signed in, the Lianji server asks the AI for you", "Con l'accesso, il server di Lianji chiede all'IA per te") +
                if (sync.signedIn) "" else tr(" · 现在没登录", " · signed out now", " · ora non hai effettuato l'accesso")),
            AiMode.OWN_KEY to (tr("自己的 ChatGPT 或 Key", "Your own ChatGPT or key", "Il tuo ChatGPT o la tua chiave") to
                tr("用 ChatGPT 会员登录，或填 DeepSeek、Claude、OpenRouter 的 Key", "Sign in with your ChatGPT plan, or add a DeepSeek, Claude or OpenRouter key", "Accedi con il tuo piano ChatGPT, o aggiungi una chiave DeepSeek, Claude o OpenRouter")),
        )
        rows.forEachIndexed { i, (m, text) ->
            ListRow(
                text.first, subtitle = text.second, divider = i > 0,
                onClick = { AiState.update(context) { it.copy(mode = m) } },
                trailing = { if (mode == m) PickedMark() },
            )
        }
    }

    if (mode == AiMode.OWN_KEY) {
        // Nothing is sent to a company before the user has picked it here and agreed.
        val agreed = prefs.provider.id in prefs.consented
        Section(
            title = tr("AI 公司", "AI company", "Azienda IA"),
            footer = if (agreed) null else tr(
                "选一家。用之前会先告诉你发哪些数据，你同意了才发。",
                "Pick one. First you'll see what would be sent, and nothing is sent until you agree.",
                "Scegline una. Prima vedrai quali dati verrebbero inviati, e nulla parte finché non accetti.",
            ),
        ) {
            AiProvider.entries.forEachIndexed { i, p ->
                ListRow(
                    p.label, subtitle = p.where(), divider = i > 0,
                    onClick = { pick(p) },
                    trailing = { if (agreed && prefs.provider == p) PickedMark() },
                )
            }
        }
        val stored = setup?.withKey?.contains(prefs.provider) == true
        if (prefs.provider == AiProvider.CHATGPT) ChatGptSection(setup ?: AiSetup(), picked = { PickedMark() })
        else if (agreed || stored) KeySection(prefs.provider, prefs.model, stored)
        if (agreed) {
            when (prefs.provider) {
                AiProvider.CLAUDE -> Section(
                    title = tr("型号", "Model", "Modello"),
                    footer = tr(
                        "Opus 最强也最贵；Sonnet、Haiku 更便宜、更快。",
                        "Opus is the strongest and the dearest; Sonnet and Haiku cost less and answer faster.",
                        "Opus è il più forte e il più caro; Sonnet e Haiku costano meno e rispondono più in fretta.",
                    ),
                ) {
                    CLAUDE_MODELS.forEachIndexed { i, (id, name) ->
                        ListRow(
                            name, divider = i > 0,
                            onClick = { AiState.update(context) { it.copy(claudeModel = id) } },
                            trailing = { if (prefs.claudeModel == id) PickedMark() },
                        )
                    }
                    if (CLAUDE_MODELS.none { it.first == prefs.claudeModel }) ListRow(prefs.claudeModel, divider = true, trailing = { PickedMark() })
                }
                AiProvider.OPENROUTER -> OpenRouterModel(prefs.openRouterModel)
                AiProvider.DEEPSEEK, AiProvider.CHATGPT -> {}
            }
            DailyLimit(prefs)
        }
    }

    val agreed = AiProvider.entries.filter { it.id in prefs.consented }
    if (agreed.isNotEmpty()) {
        Section(
            title = tr("已同意发送数据的公司", "Companies you agreed to send data to", "Aziende a cui hai accettato di inviare dati"),
            footer = tr(
                "撤回以后，用这家公司前会再问你一次。已经发过去的内容，按那家公司的规定保存。",
                "Once withdrawn, you'll be asked again before that company is used. What was already sent is kept under that company's rules.",
                "Dopo il ritiro, ti verrà chiesto di nuovo prima di usare quell'azienda. Ciò che è già stato inviato resta secondo le sue regole.",
            ),
        ) {
            agreed.forEachIndexed { i, p ->
                ListRow(p.label, divider = i > 0, trailing = {
                    TextButton(onClick = { AiState.withdraw(context, p) }) { Text(tr("撤回", "Withdraw", "Ritira")) }
                })
            }
        }
    }

    asking?.let { p ->
        ConsentDialog(p, onAgree = { AiState.consent(context, p); asking = null }, onCancel = { asking = null })
    }
}

@Composable
private fun PickedMark() {
    Icon(Icons.Default.Check, contentDescription = tr("已选", "Picked", "Selezionato"), tint = LocalLianjiColors.current.accentInk, modifier = Modifier.size(22.dp))
}

/** The key for [p]: the last 4 characters of the one kept, a field for a new one, check, delete, where to get one. */
@Composable
private fun KeySection(p: AiProvider, model: String, stored: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = LocalLianjiColors.current
    var typed by remember(p) { mutableStateOf("") }
    var hint by remember(p) { mutableStateOf<String?>(null) }
    // null: nothing to say; "": checking; otherwise the result.
    var status by remember(p) { mutableStateOf<String?>(null) }
    var statusOk by remember(p) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(p, stored) { hint = if (stored) AiState.hint(context, p) else null }

    fun check() {
        status = ""
        scope.launch {
            val e = AiState.check(context, p, model)
            statusOk = e == null
            status = if (e == null) tr("Key 可以用。", "The key works.", "La chiave funziona.") else CoachApi.message(e)
        }
    }

    Section(
        title = tr("Key", "Key", "Chiave"),
        footer = tr(
            "Key 加密存在这台手机上：不同步、不进备份，只显示最后 4 位。测试连接不调用 AI，不花钱。",
            "The key is kept encrypted on this phone: never synced or backed up, and only its last 4 characters are shown. Testing it asks no AI and costs nothing.",
            "La chiave resta cifrata su questo telefono: mai sincronizzata né nei backup, e se ne vedono solo gli ultimi 4 caratteri. La prova non interpella l'IA e non costa nulla.",
        ),
    ) {
        if (stored) {
            ListRow(tr("已存的 Key", "Saved key", "Chiave salvata"), value = hint ?: "…")
        }
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LianjiField(
                value = typed,
                onValueChange = { typed = it.trim() },
                label = { Text(if (stored) tr("换一个 Key", "Replace the key", "Sostituisci la chiave") else tr("粘贴 ${p.short} 的 Key", "Paste your ${p.short} key", "Incolla la chiave ${p.short}")) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AccentPill(tr("保存", "Save", "Salva"), enabled = typed.isNotEmpty(), onClick = {
                    val key = typed
                    typed = ""
                    scope.launch {
                        AiState.saveKey(context, p, key)
                        hint = AiState.hint(context, p)
                        check()
                    }
                })
                if (stored) {
                    TintedPill(tr("测试连接", "Test", "Prova"), onClick = { check() })
                    TextButton(onClick = { confirmDelete = true }) { Text(tr("删除", "Delete", "Elimina"), color = androidx.compose.ui.graphics.Color(0xFFFF3B30)) }
                }
            }
            status?.let {
                Text(
                    if (it.isEmpty()) tr("正在测试…", "Testing…", "Prova in corso…") else it,
                    color = if (it.isEmpty()) c.label2 else if (statusOk) androidx.compose.ui.graphics.Color(0xFF34C759) else androidx.compose.ui.graphics.Color(0xFFFF3B30),
                    fontSize = 14.sp,
                )
            }
        }
        p.keyPage()?.let { page ->
            ListRow(
                tr("去申请 Key", "Get a key", "Ottieni una chiave"),
                subtitle = page.removePrefix("https://").removeSuffix("/"),
                divider = true,
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, page.toUri()))
                    } catch (_: ActivityNotFoundException) {
                    }
                },
                trailing = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = c.label3, modifier = Modifier.size(18.dp)) },
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("删除 ${p.short} 的 Key？", "Delete the ${p.short} key?", "Eliminare la chiave ${p.short}?")) },
            text = { Text(tr("只从这台手机上删掉；你在 ${p.short} 网站上的 Key 不受影响。", "It goes from this phone only; the key on the ${p.short} website stays as it is.", "Viene tolta solo da questo telefono; la chiave sul sito di ${p.short} resta com'è.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    status = null
                    scope.launch { AiState.deleteKey(context, p) }
                }) { Text(tr("删除", "Delete", "Elimina")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("取消", "Cancel", "Annulla")) } },
        )
    }
}

/** OpenRouter's model name, saved as typed (empty: back to openrouter/auto). */
@Composable
private fun OpenRouterModel(model: String) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(model) }
    Section(
        title = tr("型号", "Model", "Modello"),
        footer = tr(
            "填 OpenRouter 上的型号名（在它的 Models 页面可以复制）。openrouter/auto 是让 OpenRouter 每次自动挑一个。",
            "The model's name on OpenRouter (you can copy it from its Models page). openrouter/auto lets OpenRouter pick one each time.",
            "Il nome del modello su OpenRouter (si copia dalla sua pagina Models). openrouter/auto lascia scegliere a OpenRouter ogni volta.",
        ),
    ) {
        LianjiField(
            value = text,
            onValueChange = { v ->
                text = v.trim()
                AiState.update(context) { it.copy(openRouterModel = text.ifEmpty { AiPrefs.DEFAULT_OPENROUTER_MODEL }) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
    }
}

/** Requests a day with the own key or ChatGPT plan: − n +, in steps of 5; 0 = no limit. */
@Composable
private fun DailyLimit(prefs: AiPrefs) {
    val context = LocalContext.current
    val c = LocalLianjiColors.current
    val used = prefs.usedToday(LocalDate.now())
    fun set(n: Int) = AiState.update(context) { it.copy(dailyLimit = AiPrefs.clampLimit(n)) }
    Section(
        title = tr("每天上限", "Daily limit", "Limite giornaliero"),
        footer = tr(
            "只算用自己的 ChatGPT 或 Key 发出的请求：每次提问、周点评、排计划、估算食物各算一次，发出就算；没连上网不算，格式不对自动重问的那次也算。第二天重新计。0 = 不限，最多 200。今天已用 $used 次。",
            "Only requests with your own ChatGPT or key count: each question, weekly review, plan and food estimate is one, counted when sent. One that found no connection doesn't count; asking again by itself after an answer in the wrong format does. The count starts again each day. 0 = no limit, at most 200. Used today: $used.",
            "Contano solo le richieste con il tuo ChatGPT o la tua chiave: ogni domanda, analisi settimanale, piano e stima del cibo vale una, contata all'invio. Una senza connessione non conta; quella rifatta da sola dopo una risposta nel formato sbagliato sì. Il conto riparte ogni giorno. 0 = nessun limite, massimo 200. Usate oggi: $used.",
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Text(tr("每天最多", "At most a day", "Al massimo al giorno"), color = c.label, fontSize = 17.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { set(prefs.dailyLimit - 5) }, enabled = prefs.dailyLimit > 0) {
                Icon(Icons.Default.Remove, contentDescription = tr("减少", "Fewer", "Meno"))
            }
            Text(
                if (prefs.dailyLimit == 0) tr("不限", "No limit", "Nessun limite") else tr("${prefs.dailyLimit} 次", "${prefs.dailyLimit}", "${prefs.dailyLimit}"),
                color = c.label, fontSize = 17.sp, fontWeight = FontWeight.Medium,
            )
            IconButton(onClick = { set(prefs.dailyLimit + 5) }, enabled = prefs.dailyLimit < AiPrefs.MAX_DAILY_LIMIT) {
                Icon(Icons.Default.Add, contentDescription = tr("增加", "More", "Più"))
            }
        }
    }
}

/** Before a company is first used: who gets what, where, and that it can be withdrawn. */
@Composable
private fun ConsentDialog(p: AiProvider, onAgree: () -> Unit, onCancel: () -> Unit) {
    val c = LocalLianjiColors.current
    val company = when (p) {
        AiProvider.DEEPSEEK -> tr(
            "DeepSeek 是中国公司（杭州深度求索）。按它的隐私政策，数据在中国处理和保存。",
            "DeepSeek is a Chinese company (Hangzhou DeepSeek). Under its privacy policy, data is handled and kept in China.",
            "DeepSeek è un'azienda cinese (Hangzhou DeepSeek). Secondo la sua informativa, i dati sono trattati e conservati in Cina.",
        )
        AiProvider.CLAUDE -> tr(
            "Claude 属于美国公司 Anthropic。按它给 API 用户的商业条款，Anthropic 不拿你发过去的内容训练模型。",
            "Claude belongs to Anthropic, a US company. Under its commercial terms for API users, Anthropic doesn't train models on what you send.",
            "Claude appartiene ad Anthropic, azienda statunitense. Secondo i suoi termini commerciali per l'API, Anthropic non addestra modelli su ciò che invii.",
        )
        AiProvider.OPENROUTER -> tr(
            "OpenRouter 是美国公司，服务器在美国。它会把内容转给你选的型号所属的公司（可能在别的国家）。OpenRouter 自己不拿内容训练模型，但有的型号公司可能会。",
            "OpenRouter is a US company with its servers in the US. It passes what you send to the company of the model you pick (possibly in another country). OpenRouter doesn't train on it, but some model companies may.",
            "OpenRouter è un'azienda statunitense con server negli USA. Inoltra ciò che invii all'azienda del modello scelto (forse in un altro paese). OpenRouter non lo usa per addestrare, ma alcune aziende dei modelli potrebbero.",
        )
        AiProvider.CHATGPT -> tr(
            "ChatGPT 属于美国公司 OpenAI。你用自己的 ChatGPT 账号登录，OpenAI 知道这些内容是你发的；登录时还会带上一个随机编号，代表这台手机上的练迹。练迹只知道你的账号邮箱，看不到你在 ChatGPT 里的聊天。\n\nOpenAI 没有写明，这样发过去的内容会不会用来训练模型，也没写明 ChatGPT「设置 → 数据管理」里「为所有人改进模型」的开关管不管它。介意的话，先把那个开关关掉。",
            "ChatGPT belongs to OpenAI, a US company. You sign in with your own ChatGPT account, so OpenAI knows this comes from you; the sign-in also carries a random number that stands for Lianji on this phone. Lianji only learns your account's e-mail address and can't see your chats in ChatGPT.\n\nOpenAI doesn't say whether what is sent this way is used to train models, nor whether “Improve the model for everyone” in ChatGPT's Settings → Data controls applies to it. If you mind, turn that switch off first.",
            "ChatGPT appartiene a OpenAI, azienda statunitense. Accedi con il tuo account ChatGPT, quindi OpenAI sa che i dati vengono da te; l'accesso porta anche un numero casuale che indica Lianji su questo telefono. Lianji conosce solo l'e-mail del tuo account e non vede le tue chat in ChatGPT.\n\nOpenAI non dice se ciò che viene inviato così serve ad addestrare i modelli, né se vale anche qui l'opzione “Improve the model for everyone” in ChatGPT, Settings → Data controls. Se ti dà fastidio, disattivala prima.",
        )
    }
    val sent = tr(
        "每次用 AI，会把这些发过去：你的资料（身高、年龄、目标、伤病、器材等）、最近 5 周的训练明细和 12 周的每周汇总、主要动作的估算 1RM、最近 15 条身体数据、最近 7 天的饮食和估算的消耗；还有你的提问和最近几轮对话。排计划时加上最近一次 AI 周点评（10 天内的），拍照估算时还有那张照片。",
        "Each time you use the AI, this is sent: your profile (height, age, goals, injuries, equipment and so on), the last 5 weeks of training in detail and 12 weeks of weekly totals, estimated 1RMs of the main lifts, your last 15 body entries, the last 7 days of food and the energy estimates; and your question with the last few turns of the chat. A plan also sends the latest AI weekly review, if it is from the last 10 days; a food photo sends that photo.",
        "Ogni volta che usi l'IA viene inviato: il tuo profilo (altezza, età, obiettivi, infortuni, attrezzatura ecc.), le ultime 5 settimane di allenamento in dettaglio e 12 settimane di totali settimanali, gli 1RM stimati degli esercizi principali, le ultime 15 misure del corpo, gli ultimi 7 giorni di alimentazione con le stime di consumo; e la tua domanda con gli ultimi scambi della chat. Un piano invia anche l'ultima analisi settimanale dell'IA, se è degli ultimi 10 giorni; una foto del cibo invia quella foto.",
    )
    val notSent = if (p == AiProvider.CHATGPT) tr(
        "不会发：你的练迹账号和手机的信息。",
        "Not sent: your Lianji account or anything about your phone.",
        "Non vengono inviati: il tuo account Lianji o dati del telefono.",
    ) else tr(
        "不会发：你的练迹账号、邮箱和手机的信息。",
        "Not sent: your Lianji account, e-mail address or anything about your phone.",
        "Non vengono inviati: il tuo account Lianji, l'indirizzo e-mail o dati del telefono.",
    )
    val kept = tr(
        "同意只记在这台手机上，随时可以在这里撤回。",
        "Your agreement is kept on this phone only, and you can withdraw it here at any time.",
        "Il consenso resta solo su questo telefono e puoi ritirarlo qui in qualsiasi momento.",
    )
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(tr("把数据发给 ${p.short}？", "Send your data to ${p.short}?", "Inviare i tuoi dati a ${p.short}?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (company.split("\n\n") + sent + notSent + kept).forEach { Text(it, color = c.label, fontSize = 15.sp, lineHeight = 21.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onAgree) { Text(tr("同意并使用", "Agree and use it", "Accetta e usa")) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr("取消", "Cancel", "Annulla")) } },
    )
}
