package com.gymlog.app.ui.video

import android.widget.Toast
import com.gymlog.app.ui.common.PageDialog
import com.gymlog.app.ui.common.SoftButton
import com.gymlog.app.ui.common.LianjiField
import com.gymlog.app.ui.common.LianjiTopBar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.tr
import com.gymlog.app.data.video.BiliApi
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.data.video.VideoLinks
import com.gymlog.app.data.video.VideoTitles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun videoTargetChanged() = tr(
    "动作已变更，视频未添加。请重新选择动作。",
    "The exercise changed. Choose it again to add the video.",
    "L’esercizio è cambiato. Selezionalo di nuovo per aggiungere il video.",
)

/**
 * An exercise's follow-along videos over the current screen (mid-workout too, so the workout keeps
 * its state): the list, the player with the app's controls, and adding by link. The first video
 * starts playing when it opens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseVideosDialog(owner: String, exerciseName: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { GymLogDatabase.getDatabase(context) }
    val dao = db.videoDao()
    val uid by produceState<String?>(null, owner) {
        value = if (owner.startsWith("ex:")) dao.customUid(owner) else null
    }
    val videos by dao.forOwner(owner).collectAsState(initial = null)
    val player = rememberVideoPlayerState()
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ExerciseVideo?>(null) }
    var showLogin by remember { mutableStateOf(false) }

    fun play(v: ExerciseVideo) {
        selectedId = v.id
        val loop = if (v.loopStartSec != null && v.loopEndSec != null) v.loopStartSec to v.loopEndSec else null
        player.load(v.ref(), v.title.ifEmpty { null }, loop)
    }

    // Open on the first video.
    LaunchedEffect(videos == null) {
        val first = videos?.firstOrNull()
        if (selectedId == null && first != null) play(first)
    }
    val selected = videos?.firstOrNull { it.id == selectedId }

    PageDialog(onDismissRequest = onDismiss) {
        Scaffold(
            topBar = {
                LianjiTopBar(
                    title = {
                        Column {
                            Text(tr("跟练视频", "Follow-along videos", "Video guida"))
                            Text(exerciseName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = tr("关闭", "Close", "Chiudi")) }
                    },
                    actions = {
                        IconButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, contentDescription = tr("添加视频", "Add a video", "Aggiungi un video")) }
                    },
                )
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (selected != null) {
                    VideoSurface(player)
                    if (player.title.isNotEmpty()) Text(player.title, style = MaterialTheme.typography.titleSmall)
                    VideoControlsPanel(player, onSignIn = { showLogin = true }) {
                        val pos = player.controls?.status?.positionMs ?: 0L
                        SoftButton(onClick = {
                            scope.launch { dao.update(selected.copy(startSec = (pos / 1000).toInt())) }
                        }) { Text(tr("以后从 ${clock(pos)} 开始", "Start at ${clock(pos)} from now on", "D'ora in poi parti da ${clock(pos)}")) }
                        val a = player.loopA?.let { (it / 1000).toInt() }
                        val b = player.loopB?.let { (it / 1000).toInt() }
                        if (a != null && b != null && a >= 0 && b > a &&
                            (a != selected.loopStartSec || b != selected.loopEndSec)
                        ) {
                            SoftButton(onClick = {
                                scope.launch { dao.update(selected.copy(loopStartSec = a, loopEndSec = b)) }
                            }) { Text(tr("记住这段循环", "Keep this loop", "Memorizza questo loop")) }
                        }
                        if (selected.loopStartSec != null) {
                            TextButton(onClick = {
                                scope.launch { dao.update(selected.copy(loopStartSec = null, loopEndSec = null)) }
                                player.looping = false
                            }) { Text(tr("不再循环", "Stop looping it", "Togli il loop")) }
                        }
                        TextButton(onClick = { player.current?.let { openLink(context, VideoLinks.webUrl(it)) } }) {
                            Text(tr("在 App 里打开", "Open in its app", "Apri nella sua app"))
                        }
                    }
                }

                val list = videos
                when {
                    list == null -> {}
                    list.isEmpty() -> Text(
                        tr(
                            "还没有视频。在 B站 或 YouTube 里点「分享」选练迹，或者点右上角的 +，粘贴视频链接。",
                            "No videos yet. Share one from B站 or YouTube to 练迹, or tap + at the top and paste its link.",
                            "Ancora nessun video. Condividine uno da B站 o YouTube con 练迹, o tocca + in alto e incolla il link.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                    else -> list.forEach { v ->
                        VideoRow(v, selected = v.id == selectedId, onPlay = { play(v) }, onDelete = { deleting = v })
                    }
                }
                SoftButton(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("添加视频", "Add a video", "Aggiungi un video")) }
            }
        }

        if (showAdd) {
            AddVideoDialog(
                bili = player.api,
                onDismiss = { showAdd = false },
                onAdd = { found ->
                    showAdd = false
                    scope.launch {
                        val video = ExerciseVideo.from(owner, found.ref, found.title)
                        val id = if (GymLogDatabase.getDatabase(context) === db) dao.add(video, uid) else null
                        if (id == null) Toast.makeText(context, videoTargetChanged(), Toast.LENGTH_SHORT).show()
                        else play(video.copy(id = id))
                    }
                },
            )
        }
        deleting?.let { v ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text(tr("删掉这个视频？", "Remove this video?", "Togliere questo video?")) },
                text = { Text(v.title.ifEmpty { v.videoId }) },
                confirmButton = {
                    TextButton(onClick = {
                        deleting = null
                        if (v.id == selectedId) { player.release(); selectedId = null }
                        scope.launch { dao.delete(v) }
                    }) { Text(tr("删除", "Remove", "Togli")) }
                },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("取消", "Cancel", "Annulla")) } },
            )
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
}

@Composable
private fun VideoRow(v: ExerciseVideo, selected: Boolean, onPlay: () -> Unit, onDelete: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onPlay)) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    v.title.ifEmpty { v.videoId },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val parts = listOfNotNull(
                    if (v.platform == ExerciseVideo.YOUTUBE) "YouTube" else "B站",
                    if (v.startSec > 0) tr("从 ${clock(v.startSec * 1000L)} 开始", "from ${clock(v.startSec * 1000L)}", "da ${clock(v.startSec * 1000L)}") else null,
                    if (v.loopStartSec != null && v.loopEndSec != null) {
                        tr("循环 ", "loop ", "loop ") + clock(v.loopStartSec * 1000L) + "–" + clock(v.loopEndSec * 1000L)
                    } else null,
                )
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = tr("删除", "Remove", "Togli")) }
        }
    }
}

/** Paste a link; it is checked (B站 short links followed, a title found) before it is added. */
@Composable
private fun AddVideoDialog(bili: BiliApi, onDismiss: () -> Unit, onAdd: (VideoTitles.Found) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("添加视频", "Add a video", "Aggiungi un video")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LianjiField(
                    value = link,
                    onValueChange = { link = it; error = null },
                    label = { Text(tr("YouTube 或 B站 链接", "YouTube or B站 link", "Link di YouTube o B站")) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { clipboard.getText()?.text?.let { link = it; error = null } }) { Text(tr("粘贴", "Paste", "Incolla")) }
                Text(
                    tr("B站、YouTube 的分享文字整段粘进来也行。", "The whole share text from B站 or YouTube works too.", "Va bene anche tutto il testo condiviso da B站 o YouTube."),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (busy) CircularProgressIndicator()
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && link.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    val found = try { withContext(Dispatchers.IO) { VideoTitles.resolve(link, bili) } } catch (_: Exception) { null }
                    busy = false
                    if (found == null) {
                        error = tr("认不出这个链接：要 YouTube 或 B站 的视频链接", "Not a YouTube or B站 video link", "Non è un link a un video di YouTube o B站")
                    } else {
                        onAdd(found)
                    }
                }
            }) { Text(tr("添加", "Add", "Aggiungi")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel", "Annulla")) } },
    )
}
