package com.gymlog.app.ui.video

import com.gymlog.app.ui.common.SoftButton
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.gymlog.app.data.tr
import com.gymlog.app.data.video.BiliApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URLEncoder

@Composable
fun BiliAccountCard(account: BiliApi.Account?, onLogin: () -> Unit, onLogout: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("B站 账号", "B站 account", "Account B站"), style = MaterialTheme.typography.titleSmall)
            when {
                account == null -> Text(tr("查询中…", "Checking…", "Verifica…"))
                !account.loggedIn -> {
                    Text(tr("未登录：B站 最高给 480P。", "Not signed in: B站 gives 480P at most.", "Accesso non effettuato: B站 dà al massimo 480P."))
                    Button(onClick = onLogin) { Text(tr("扫码登录", "Sign in with QR code", "Accedi con codice QR")) }
                }
                else -> {
                    Text(tr("已登录：", "Signed in: ", "Accesso effettuato: ") + account.name + if (account.vip) " · 大会员" else "")
                    SoftButton(onClick = onLogout) { Text(tr("退出登录", "Sign out", "Esci")) }
                }
            }
            Text(
                tr(
                    "B站 用的是它网页版的非官方接口，B站 改接口后可能要跟着改。登录信息只加密存在这台手机上，不同步、不导出；退出登录会让这次登录在 B站 那边也失效。",
                    "B站 plays through its web site's unofficial API, which may change. The sign-in stays encrypted on this phone only, never synced or exported; signing out also ends it at B站.",
                    "B站 si riproduce tramite l'API non ufficiale del suo sito, che può cambiare. L'accesso resta cifrato solo su questo telefono, mai sincronizzato o esportato; uscendo termina anche la sessione su B站.",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** QR sign-in: scan with B站 on another device, or confirm in this phone's B站 app. Polls every 2 s. */
@Composable
fun BiliLoginDialog(api: BiliApi, onDone: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var code by remember { mutableStateOf<BiliApi.QrCode?>(null) }
    var state by remember { mutableStateOf<BiliApi.QrState>(BiliApi.QrState.Waiting) }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(attempt) {
        code = null
        state = BiliApi.QrState.Waiting
        error = null
        val qr = try {
            withContext(Dispatchers.IO) { api.qrCode() }
        } catch (e: Exception) {
            error = e.message
            return@LaunchedEffect
        }
        code = qr
        while (true) {
            delay(2000)
            state = try { withContext(Dispatchers.IO) { api.pollQr(qr.key) } } catch (e: Exception) { BiliApi.QrState.Failed(e.message.orEmpty()) }
            when (state) {
                BiliApi.QrState.Done -> { onDone(); return@LaunchedEffect }
                BiliApi.QrState.Expired, is BiliApi.QrState.Failed -> return@LaunchedEffect
                else -> {}
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("B站 扫码登录", "Sign in to B站", "Accedi a B站")) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val qr = code
                if (qr != null) {
                    val bitmap = remember(qr.url) { qrBitmap(qr.url, 512) }
                    Image(bitmap, contentDescription = null, modifier = Modifier.size(220.dp))
                }
                Text(
                    when (val s = state) {
                        BiliApi.QrState.Waiting -> if (qr == null) tr("正在取二维码…", "Getting a code…", "Richiesta del codice…")
                        else tr("用另一台设备上的 B站 App 扫码；或者点下面的按钮，在这台手机的 B站 App 里确认。", "Scan it with the B站 app on another device, or confirm in this phone's B站 app below.", "Scansionalo con l'app B站 su un altro dispositivo, o conferma qui sotto nell'app B站 di questo telefono.")
                        BiliApi.QrState.Scanned -> tr("已扫码，请在 B站 App 里点确认。", "Scanned. Confirm in the B站 app.", "Scansionato. Conferma nell'app B站.")
                        BiliApi.QrState.Expired -> tr("二维码过期了。", "The code expired.", "Il codice è scaduto.")
                        BiliApi.QrState.Done -> tr("登录成功。", "Signed in.", "Accesso effettuato.")
                        is BiliApi.QrState.Failed -> tr("登录失败：", "Sign-in failed: ", "Accesso non riuscito: ") + s.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (qr != null && state == BiliApi.QrState.Waiting) {
                    SoftButton(onClick = {
                        // B站's app opens bilibili://browser links in its own browser, signed in, where the page asks to confirm.
                        val inApp = "bilibili://browser?url=" + URLEncoder.encode(qr.url, "UTF-8")
                        if (!openLink(context, inApp)) error = tr("没找到 B站 App", "The B站 app is not installed", "L'app B站 non è installata")
                    }) { Text(tr("在这台手机的 B站 App 里确认", "Confirm in this phone's B站 app", "Conferma nell'app B站 di questo telefono")) }
                }
            }
        },
        confirmButton = {
            if (state == BiliApi.QrState.Expired || state is BiliApi.QrState.Failed || error != null) {
                TextButton(onClick = { attempt++ }) { Text(tr("换一个二维码", "New code", "Nuovo codice")) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel", "Annulla")) } },
    )
}

private fun qrBitmap(text: String, size: Int): ImageBitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(size * size) { i -> if (matrix[i % size, i / size]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Opens [url] in whatever app takes it (YouTube, B站, a browser); false if none does. */
internal fun openLink(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    true
} catch (_: ActivityNotFoundException) {
    false
}
