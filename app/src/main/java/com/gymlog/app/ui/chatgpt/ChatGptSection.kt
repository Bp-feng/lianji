package com.gymlog.app.ui.chatgpt

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymlog.app.data.ai.AiProvider
import com.gymlog.app.data.ai.AiSetup
import com.gymlog.app.data.ai.AiState
import com.gymlog.app.data.ai.ChatGptAccount
import com.gymlog.app.data.ai.ChatGptLogin
import com.gymlog.app.data.ai.CoachApi
import com.gymlog.app.data.ai.CoachApi.CoachError
import com.gymlog.app.data.tr
import com.gymlog.app.ui.common.AccentPill
import com.gymlog.app.ui.common.ListRow
import com.gymlog.app.ui.common.Section
import com.gymlog.app.ui.common.TintedPill
import com.gymlog.app.ui.theme.LocalLianjiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ChatGPT in Settings → AI: signing in and out, whose plan is used and what of it, and the model. */
@Composable
internal fun ChatGptSection(setup: AiSetup, picked: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = LocalLianjiColors.current
    val login by ChatGptLogin.state.collectAsState()
    val me = setup.chatGpt
    val signedIn = AiProvider.CHATGPT in setup.withKey
    // Without the user's consent (withdrawn while signed in) nothing is asked of OpenAI; signing out is all there is to do.
    val agreed = AiProvider.CHATGPT.id in setup.prefs.consented
    val inUse = agreed && signedIn && me.planUse
    // What went wrong with the account, or with telling OpenAI that it is signed out.
    var problem by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }

    // The plan's models change now and then. Asking for them also tells whether the sign-in still holds: if not, that is
    // still to be said when it is no longer in use.
    val ready by rememberUpdatedState(inUse && !login.going)
    LaunchedEffect(Unit) {
        snapshotFlow { ready }.collect { if (it) problem = AiState.check(context, AiProvider.CHATGPT, "")?.let(CoachApi::message) }
    }

    fun signIn(anew: Boolean = false) {
        problem = null
        scope.launch {
            val page = ChatGptLogin.start(context, anew) ?: return@launch
            if (!openInBrowser(context, page)) ChatGptLogin.cancel(CoachError("chatgpt_no_browser", provider = AiProvider.CHATGPT.label))
        }
    }

    if (!agreed && !signedIn && problem == null) return

    Section(
        title = tr("ChatGPT 账号", "ChatGPT account", "Account ChatGPT"),
        footer = tr(
            "需要 ChatGPT 会员，比如 Plus 或 Pro。AI 用的是会员额度，和你平时用 ChatGPT 共用一份，练迹不收费。登录在浏览器里 OpenAI 的页面上进行，练迹看不到你的密码。登录信息加密存在这台手机上：不同步、不进备份。",
            "Needs a ChatGPT plan such as Plus or Pro. The AI uses your plan, from the same allowance as ChatGPT itself, and Lianji charges nothing. You sign in on OpenAI's page in your browser, so Lianji never sees your password. The sign-in is kept encrypted on this phone: never synced or backed up.",
            "Serve un piano ChatGPT, come Plus o Pro. L'IA usa il tuo piano, dalla stessa quota di ChatGPT, e Lianji non fa pagare nulla. L'accesso avviene sulla pagina di OpenAI nel browser, quindi Lianji non vede mai la tua password. I dati d'accesso restano cifrati su questo telefono: mai sincronizzati né nei backup.",
        ),
    ) {
        if (signedIn) {
            ListRow(
                me.email ?: "ChatGPT",
                subtitle = when {
                    !agreed -> tr("已登录，没在用", "Signed in, not in use", "Accesso effettuato, non in uso")
                    me.planUse -> tr("已登录，用会员额度", "Signed in, using your plan", "Accesso effettuato, usa il tuo piano")
                    else -> tr("已登录，没有允许用会员额度", "Signed in, plan use not allowed", "Accesso effettuato, uso del piano non consentito")
                },
                trailing = {
                    TextButton(enabled = !leaving && !login.going, onClick = {
                        leaving = true
                        scope.launch {
                            val told = withContext(Dispatchers.IO) { ChatGptAccount.of(context).signOut() }
                            leaving = false
                            problem = if (told) null else tr(
                                "已经在这台手机上退出了，但没能通知 OpenAI。想彻底断开，可以到 ChatGPT 的设置里，在安全和登录那一页断开练迹。",
                                "You're signed out on this phone, but OpenAI couldn't be told. To cut it off for good, disconnect Lianji in ChatGPT's settings, under security and login.",
                                "Hai effettuato l'uscita su questo telefono, ma non è stato possibile avvisare OpenAI. Per chiudere del tutto, scollega Lianji nelle impostazioni di ChatGPT, alla voce sicurezza e accesso.",
                            )
                        }
                    }) { Text(if (leaving) tr("正在退出…", "Signing out…", "Uscita…") else tr("退出", "Sign out", "Esci")) }
                },
            )
        }
        if (agreed && (login.going || !inUse) || problem != null) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (val now = login) {
                    is ChatGptLogin.State.Waiting -> SignInWaiting(now.url)
                    ChatGptLogin.State.Finishing -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(tr("正在完成登录…", "Finishing the sign-in…", "Completo l'accesso…"), color = c.label, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { ChatGptLogin.cancel() }) { Text(tr("取消", "Cancel", "Annulla")) }
                    }
                    else -> {
                        if (!agreed) {
                            // Only what came of signing out is left to say.
                        } else if (!signedIn) {
                            ContinueWithChatGpt(onClick = { signIn() })
                            if (me.clientId != null) KnownAccount(me.email, onOther = { signIn(anew = true) })
                        } else if (!me.planUse) {
                            Text(
                                tr("要用 AI，还得允许练迹用你的会员额度。", "To use the AI, let Lianji use your plan too.", "Per usare l'IA, consenti a Lianji di usare anche il tuo piano."),
                                color = c.label, fontSize = 15.sp, lineHeight = 21.sp,
                            )
                            AccentPill(tr("允许用会员额度", "Allow plan use", "Consenti l'uso del piano"), onClick = { signIn() })
                        }
                        ((now as? ChatGptLogin.State.Failed)?.error?.let(CoachApi::message) ?: problem)?.let {
                            Text(it, color = Color(0xFFFF3B30), fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }
        }
        if (inUse) {
            ListRow(
                manageUsage(),
                subtitle = tr("在 ChatGPT 里看用了多少，给练迹设每周上限", "See your usage in ChatGPT and set a weekly limit for Lianji", "Vedi il tuo utilizzo in ChatGPT e imposta un limite settimanale per Lianji"),
                divider = true,
                onClick = { openChatGptUsage(context) },
                trailing = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = c.label3, modifier = Modifier.size(18.dp)) },
            )
        }
    }

    if (inUse && me.models.isNotEmpty()) {
        Section(
            title = tr("型号", "Model", "Modello"),
            footer = tr(
                "列的是你的会员现在能用的。没选过就用第一个。",
                "These are the ones your ChatGPT plan has now. Until you pick one, the first is used.",
                "Sono quelli che il tuo piano ChatGPT offre ora. Finché non ne scegli uno, si usa il primo.",
            ),
        ) {
            val used = me.modelFor(setup.prefs.chatGptModel)
            me.models.forEachIndexed { i, m ->
                ListRow(
                    m.name, divider = i > 0,
                    onClick = { AiState.update(context) { it.copy(chatGptModel = m.slug) } },
                    trailing = { if (m == used) picked() },
                )
            }
        }
    }

    if (inUse && !me.told && !login.going) FirstTime(onRead = { scope.launch(Dispatchers.IO) { ChatGptAccount.of(context).told() } })
}

/** While the browser has OpenAI's page: what to do there, and what to do when it isn't there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignInWaiting(url: String) {
    val context = LocalContext.current
    val c = LocalLianjiColors.current
    var copied by remember(url) { mutableStateOf(false) }
    Text(
        tr("在浏览器里登录 ChatGPT，并允许练迹用你的会员额度。完成后会回到这里。", "Sign in to ChatGPT in the browser and let Lianji use your plan. You'll come back here when it's done.", "Accedi a ChatGPT nel browser e consenti a Lianji di usare il tuo piano. Alla fine tornerai qui."),
        color = c.label, fontSize = 15.sp, lineHeight = 21.sp,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TintedPill(tr("重新打开浏览器", "Open the browser again", "Riapri il browser"), onClick = { openInBrowser(context, url) }, modifier = Modifier.align(Alignment.CenterVertically))
        // For a page that doesn't work in the browser it opened in: paste it into another one.
        TintedPill(if (copied) tr("已复制", "Copied", "Copiato") else tr("复制网址", "Copy the address", "Copia l'indirizzo"), onClick = {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("ChatGPT", url))
            copied = true
        }, modifier = Modifier.align(Alignment.CenterVertically))
        TextButton(onClick = { ChatGptLogin.cancel() }, modifier = Modifier.align(Alignment.CenterVertically)) { Text(tr("取消", "Cancel", "Annulla")) }
    }
}

/** Signed out: the button signs in to the account from last time, this one to another. */
@Composable
private fun KnownAccount(email: String?, onOther: () -> Unit) {
    val c = LocalLianjiColors.current
    Text(
        (if (email != null) tr("上次登录的是 $email。", "Last time it was $email. ", "L'ultima volta era $email. ") else "") +
            tr("要换别的账号，或者登录页报错，点下面这个。", "For another account, or if the sign-in page shows an error, tap below.", "Per un altro account, o se la pagina di accesso dà errore, tocca qui sotto."),
        color = c.label2, fontSize = 14.sp, lineHeight = 20.sp,
    )
    TintedPill(tr("换个账号登录", "Use another account", "Usa un altro account"), onClick = onOther)
}

/** Once, after the first sign-in: what the AI runs on from now on, and where that is managed. */
@Composable
private fun FirstTime(onRead: () -> Unit) {
    val context = LocalContext.current
    val c = LocalLianjiColors.current
    AlertDialog(
        onDismissRequest = onRead,
        icon = { ChatGptLogo(c.label, 40) },
        title = { Text(tr("用的是你的 ChatGPT 会员额度", "You're using your ChatGPT plan", "Stai usando il tuo piano ChatGPT")) },
        text = {
            Text(
                tr(
                    "练迹里的 AI（聊天、排计划、周点评、估算食物）会算进你的 ChatGPT 会员额度，和你平时用 ChatGPT 共用。用了多少、给练迹设多少上限，都在 ChatGPT 的用量设置里。",
                    "The AI in Lianji (chat, plans, weekly review, food estimates) counts towards your ChatGPT plan, together with your own use of ChatGPT. See what is used and set a limit for Lianji in ChatGPT's usage settings.",
                    "L'IA in Lianji (chat, piani, analisi settimanale, stime del cibo) conta nel tuo piano ChatGPT, insieme al tuo uso di ChatGPT. Quanto hai usato e il limite per Lianji si vedono e si impostano nelle impostazioni di utilizzo di ChatGPT.",
                ),
            )
        },
        confirmButton = { TextButton(onClick = onRead) { Text(tr("知道了", "Got it", "Ho capito")) } },
        dismissButton = { TextButton(onClick = { openChatGptUsage(context) }) { Text(manageUsage()) } },
    )
}
