package com.gymlog.app.ui.video

import com.gymlog.app.ui.common.LianjiField
import com.gymlog.app.ui.common.LianjiTopBar
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.GymLogDatabase
import com.gymlog.app.data.displayName
import com.gymlog.app.data.tr
import com.gymlog.app.data.video.BiliApi
import com.gymlog.app.data.video.ExerciseVideo
import com.gymlog.app.data.video.VideoTitles
import com.gymlog.app.ui.theme.GymLogTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The target of B站's and YouTube's share button: reads the video out of the shared text and asks
 * which exercise it is for. A screen of its own, so sharing never disturbs a workout open in the app.
 */
class ShareVideoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = if (intent?.action == Intent.ACTION_SEND) {
            listOfNotNull(intent.getStringExtra(Intent.EXTRA_TEXT), intent.getStringExtra(Intent.EXTRA_SUBJECT)).joinToString(" ")
        } else ""
        setContent {
            GymLogTheme {
                ShareVideoScreen(shared, onDone = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareVideoScreen(shared: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { GymLogDatabase.getDatabase(context) }
    val targets by remember { db.videoDao().targets() }.collectAsState(initial = null)
    var found by remember { mutableStateOf<VideoTitles.Found?>(null) }
    var failed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(shared) {
        val result = try {
            withContext(Dispatchers.IO) { VideoTitles.resolve(shared, BiliApi.shared(context)) }
        } catch (_: Exception) {
            null
        }
        if (result == null) failed = true else found = result
    }

    Scaffold(
        topBar = {
            LianjiTopBar(
                title = { Text(tr("加到哪个动作？", "Add it to which exercise?", "A quale esercizio aggiungerlo?")) },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.Default.Close, contentDescription = tr("关闭", "Close", "Chiudi")) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val video = found
            when {
                failed -> Text(
                    tr("分享的内容里没有 YouTube 或 B站 的视频链接。", "What was shared has no YouTube or B站 video link.", "Ciò che è stato condiviso non contiene link a video di YouTube o B站."),
                    style = MaterialTheme.typography.bodyLarge,
                )
                video == null -> CircularProgressIndicator()
                else -> {
                    Text(
                        video.title.ifEmpty { shared.take(80) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LianjiField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(tr("找动作", "Find an exercise", "Cerca un esercizio")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val list = targets.orEmpty()
                        .map { it to it.exercise.displayName() }
                        .filter { (target, name) -> query.isBlank() || name.contains(query.trim(), ignoreCase = true) || target.exercise.name.contains(query.trim(), ignoreCase = true) }
                        .sortedBy { it.second }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(list, key = { it.first.uid }) { (target, name) ->
                            Text(
                                name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val owner = ExerciseVideo.ownerOf(target.exercise)
                                            val dao = db.videoDao()
                                            val existing = dao.forOwner(owner).first()
                                            val (id, page) = when (val r = video.ref) {
                                                is com.gymlog.app.data.video.VideoRef.YouTube -> r.id to 1
                                                is com.gymlog.app.data.video.VideoRef.Bili -> r.bvid to r.page
                                                else -> "" to 1
                                            }
                                            val already = existing.any { it.videoId == id && it.page == page }
                                            val changed = GymLogDatabase.getDatabase(context) !== db ||
                                                (!already && dao.add(ExerciseVideo.from(owner, video.ref, video.title), target.uid) == null)
                                            Toast.makeText(
                                                context,
                                                if (changed) videoTargetChanged()
                                                else if (already) tr("「$name」已经有这个视频了", "$name already has this video", "$name ha già questo video")
                                                else tr("已加到「$name」", "Added to $name", "Aggiunto a $name"),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            onDone()
                                        }
                                    }
                                    .padding(vertical = 14.dp),
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
