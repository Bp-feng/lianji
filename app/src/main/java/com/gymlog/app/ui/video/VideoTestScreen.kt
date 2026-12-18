package com.gymlog.app.ui.video

import com.gymlog.app.ui.common.SoftButton
import com.gymlog.app.ui.common.LianjiField
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import com.gymlog.app.ui.common.BarBack
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.AppSettings
import com.gymlog.app.data.tr
import com.gymlog.app.data.video.VideoLinks
import com.gymlog.app.service.playAlertSound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SAMPLE_BILI = "https://www.bilibili.com/video/BV14z42187Vd"
private const val SAMPLE_YOUTUBE = "https://www.youtube.com/watch?v=UBMk30rjy0o"

/**
 * A page for trying any YouTube or B站 link with the player the exercises use, and for the B站
 * account. Kept in Settings to check things when B站 or YouTube change something.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoTestScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = rememberVideoPlayerState()
    var link by rememberSaveable { mutableStateOf(SAMPLE_BILI) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var showLogin by remember { mutableStateOf(false) }

    val barScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(barScroll.nestedScrollConnection),
        topBar = {
            LianjiTopBar(
                scrollBehavior = barScroll,
                title = { Text(tr("跟练视频试验", "Follow-along video test", "Prova dei video guida")) },
                navigationIcon = {
                    BarBack(onNavigateBack)
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LianjiField(
                value = link,
                onValueChange = { link = it },
                label = { Text(tr("YouTube 或 B站 链接", "YouTube or B站 link", "Link di YouTube o B站")) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    linkError = if (player.loadLink(link)) null else tr("认不出这个链接：要 YouTube 或 B站 的视频链接", "Not a YouTube or B站 video link", "Non è un link a un video di YouTube o B站")
                }) { Text(tr("播放", "Play", "Riproduci")) }
                TextButton(onClick = { link = SAMPLE_BILI }) { Text(tr("B站示例", "B站 sample", "Esempio B站")) }
                TextButton(onClick = { link = SAMPLE_YOUTUBE }) { Text(tr("YouTube示例", "YouTube sample", "Esempio YouTube")) }
            }
            linkError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            VideoSurface(player)
            if (player.title.isNotEmpty()) Text(player.title, style = MaterialTheme.typography.titleSmall)
            VideoControlsPanel(player, onSignIn = { showLogin = true }) {
                SoftButton(onClick = { player.current?.let { openLink(context, VideoLinks.webUrl(it)) } }) {
                    Text(tr("在 App 里打开", "Open in its app", "Apri nella sua app"))
                }
                SoftButton(onClick = { playAlertSound(context, AppSettings(context).alertSound, false) }) {
                    Text(tr("试提示音", "Test the alert", "Prova l'avviso"))
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            BiliAccountCard(
                account = player.account,
                onLogin = { showLogin = true },
                onLogout = {
                    scope.launch {
                        try { withContext(Dispatchers.IO) { player.api.signOut() } } catch (_: Exception) {}
                        player.refreshAccount()
                        player.reloadBili()
                    }
                },
            )
        }
    }

    if (showLogin) {
        BiliLoginDialog(
            api = player.api,
            onDone = {
                showLogin = false
                player.refreshAccount()
                player.reloadBili()
            },
            onDismiss = { showLogin = false },
        )
    }
}
