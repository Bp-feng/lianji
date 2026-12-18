package com.gymlog.app.ui.video

import com.gymlog.app.ui.common.Chip
import com.gymlog.app.ui.common.SoftButton
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.ui.PlayerView
import com.gymlog.app.data.tr
import kotlinx.coroutines.delay

/** The picture, 16:9 on black. Also keeps the position current, runs the A–B loop, and pauses when the app goes to the background. */
@Composable
fun VideoSurface(state: VideoPlayerState, modifier: Modifier = Modifier) {
    val controls = state.controls
    val status = controls?.status

    LaunchedEffect(controls) {
        while (controls != null) {
            state.tick()
            delay(200)
        }
    }
    // Speed and volume carry over to each new video once its player is ready.
    LaunchedEffect(controls, status?.ready) {
        if (status?.ready == true) {
            controls.setSpeed(state.speed)
            controls.setVolume(state.volume.toInt())
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, controls) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) controls?.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val activity = LocalContext.current.findActivity()
    val full = state.fullscreen && controls != null
    LaunchedEffect(full) {
        if (state.resumeAfterMove) {
            state.resumeAfterMove = false
            delay(800)
            controls?.play()
        }
    }
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
        if (full) {
            Text(tr("全屏播放中", "Playing full screen", "Riproduzione a schermo intero"), color = Color.White)
        } else if (controls != null) {
            Picture(controls, Modifier.fillMaxSize())
            IconButton(onClick = { state.showFullscreen(true) }, modifier = Modifier.align(Alignment.BottomEnd)) {
                Icon(Icons.Default.Fullscreen, contentDescription = tr("全屏", "Full screen", "Schermo intero"), tint = Color.White)
            }
        }
        if (state.message != null && controls == null) {
            if (state.message == tr("载入中…", "Loading…", "Caricamento…")) {
                CircularProgressIndicator()
            } else {
                Text(state.message.orEmpty(), color = Color.White, modifier = Modifier.padding(16.dp))
            }
        }
    }
    if (full && controls != null) FullscreenVideo(state, controls, activity)
}

/** The player's own view: one per B站 video, or the WebView that is the YouTube player. */
@Composable
private fun Picture(controls: VideoControls, modifier: Modifier) {
    when (controls) {
        is BiliPlayback -> key(controls) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { useController = false; player = controls.player } },
                update = { it.keepScreenOn = controls.status.playing },
                onRelease = { it.player = null },
                modifier = modifier,
            )
        }
        is YouTubePlayback -> key(controls) {
            AndroidView(
                // The same WebView moves between the page and full screen, so the video plays on.
                factory = { controls.webView.also { (it.parent as? ViewGroup)?.removeView(it) } },
                update = { it.keepScreenOn = controls.status.playing },
                modifier = modifier,
            )
        }
    }
}

/**
 * Full screen over everything, sideways unless the video is tall. A tap shows or hides the
 * controls, which also hide themselves after 3 s of playing; back leaves full screen.
 */
@Composable
private fun FullscreenVideo(state: VideoPlayerState, controls: VideoControls, activity: Activity?) {
    DisposableEffect(activity) {
        val before = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation =
            if (state.tallVideo) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = before }
    }
    Dialog(
        onDismissRequest = { state.showFullscreen(false) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                w.attributes = w.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                WindowCompat.getInsetsController(w, w.decorView).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose {}
        }
        val status = controls.status
        var shown by remember { mutableStateOf(true) }
        var touched by remember { mutableIntStateOf(0) }
        LaunchedEffect(shown, touched, status.playing) {
            if (shown && status.playing) {
                delay(3000)
                shown = false
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Picture(controls, Modifier.fillMaxSize())
            // Above the picture, so taps come here rather than to the player.
            Box(
                Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    shown = !shown
                    touched++
                },
            )
            if (shown) {
                FullscreenControls(state, controls, onTouch = { touched++ }, onExit = { state.showFullscreen(false) })
            }
        }
    }
}

@Composable
private fun FullscreenControls(state: VideoPlayerState, c: VideoControls, onTouch: () -> Unit, onExit: () -> Unit) {
    val status = c.status
    var seeking by remember { mutableStateOf<Float?>(null) }
    val shade = Color.Black.copy(alpha = 0.55f)
    Column(Modifier.fillMaxSize().displayCutoutPadding(), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth().background(shade).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onExit) { Icon(Icons.Default.FullscreenExit, contentDescription = tr("退出全屏", "Exit full screen", "Esci dallo schermo intero"), tint = Color.White) }
            Text(state.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        }
        Column(Modifier.fillMaxWidth().background(shade).padding(horizontal = 16.dp)) {
            val dur = status.durationMs.coerceAtLeast(1)
            Slider(
                value = seeking ?: (status.positionMs.toFloat() / dur).coerceIn(0f, 1f),
                onValueChange = { seeking = it; onTouch() },
                onValueChangeFinished = { seeking?.let { c.seekTo((it * dur).toLong()) }; seeking = null },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { c.seekTo(status.positionMs - 10_000); onTouch() }) {
                    Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = Color.White)
                }
                IconButton(onClick = { if (status.playing) c.pause() else c.play(); onTouch() }) {
                    Icon(
                        if (status.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (status.playing) tr("暂停", "Pause", "Pausa") else tr("播放", "Play", "Riproduci"),
                        tint = Color.White,
                    )
                }
                IconButton(onClick = { c.seekTo(status.positionMs + 10_000); onTouch() }) {
                    Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = Color.White)
                }
                Text("${clock(status.positionMs)} / ${clock(status.durationMs)}", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                if (state.looping && state.loopA != null && state.loopB != null) {
                    Text(
                        tr("循环 ", "Loop ", "Loop ") + clock(state.loopA!!) + "–" + clock(state.loopB!!),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(onClick = {
                    val i = SPEEDS.indexOf(state.speed)
                    state.changeSpeed(SPEEDS[(i + 1).mod(SPEEDS.size)])
                    onTouch()
                }) { Text("${state.speed}×", color = Color.White) }
                IconButton(onClick = onExit) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = tr("退出全屏", "Exit full screen", "Esci dallo schermo intero"), tint = Color.White)
                }
            }
        }
    }
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The app's own controls under the picture: seek bar, ±10 s, speed, volume, B站 quality and the
 * A–B loop. [actions] adds buttons to the last row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoControlsPanel(
    state: VideoPlayerState,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = state.controls ?: return
    val status = c.status
    var seeking by remember { mutableStateOf<Float?>(null) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        status.error?.let { Text(tr("播放出错：", "Playback error: ", "Errore di riproduzione: ") + it, color = MaterialTheme.colorScheme.error) }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        val dur = status.durationMs.coerceAtLeast(1)
        Slider(
            value = seeking ?: (status.positionMs.toFloat() / dur).coerceIn(0f, 1f),
            onValueChange = { seeking = it },
            onValueChangeFinished = { seeking?.let { c.seekTo((it * dur).toLong()) }; seeking = null },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { c.seekTo(status.positionMs - 10_000) }) { Icon(Icons.Default.Replay10, contentDescription = "-10s") }
            IconButton(onClick = { if (status.playing) c.pause() else c.play() }) {
                Icon(
                    if (status.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (status.playing) tr("暂停", "Pause", "Pausa") else tr("播放", "Play", "Riproduci"),
                )
            }
            IconButton(onClick = { c.seekTo(status.positionMs + 10_000) }) { Icon(Icons.Default.Forward10, contentDescription = "+10s") }
            Text("${clock(status.positionMs)} / ${clock(status.durationMs)}", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { state.showFullscreen(true) }) { Icon(Icons.Default.Fullscreen, contentDescription = tr("全屏", "Full screen", "Schermo intero")) }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
            SPEEDS.forEach { s ->
                Chip("${s}×", selected = state.speed == s, onClick = { state.changeSpeed(s) }, onCard = true)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.changeVolume(if (state.volume > 0f) 0f else 100f) }) {
                Icon(
                    if (state.volume > 0f) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = tr("静音", "Mute", "Silenzia"),
                )
            }
            Slider(value = state.volume, onValueChange = { state.changeVolume(it) }, valueRange = 0f..100f, modifier = Modifier.weight(1f))
            Text("${state.volume.toInt()}", modifier = Modifier.padding(start = 8.dp))
        }

        val s = state.streams
        if (s != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                s.qualities.forEach { q ->
                    val why = when {
                        q.available -> ""
                        state.account?.loggedIn != true -> tr("（需登录）", " (sign in)", " (accedi)")
                        else -> tr("（需大会员）", " (大会员)", " (大会员)")
                    }
                    Chip(q.label + why, selected = state.qn == q.qn, onClick = { state.selectQuality(q.qn) }, onCard = true, enabled = q.available)
                }
            }
            if (state.account?.loggedIn == false) {
                TextButton(onClick = onSignIn) { Text(tr("登录 B站 看 720P 以上", "Sign in to B站 for 720P and up", "Accedi a B站 per 720P e oltre")) }
            }
        }
        if (status.detail.isNotEmpty()) {
            Text(status.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("循环", "Loop", "Loop"), style = MaterialTheme.typography.labelLarge)
            SoftButton(onClick = { state.loopA = status.positionMs }) { Text("A " + (state.loopA?.let(::clock) ?: "--:--")) }
            SoftButton(onClick = { state.loopB = status.positionMs }) { Text("B " + (state.loopB?.let(::clock) ?: "--:--")) }
            Switch(checked = state.looping, onCheckedChange = { on ->
                state.looping = on
                if (on) state.loopA?.let(c::seekTo)
            })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
