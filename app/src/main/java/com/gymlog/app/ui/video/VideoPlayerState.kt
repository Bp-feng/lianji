package com.gymlog.app.ui.video

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gymlog.app.data.tr
import com.gymlog.app.data.video.BiliApi
import com.gymlog.app.data.video.VideoLinks
import com.gymlog.app.data.video.VideoRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One video on screen, YouTube or B站, and everything its controls change: speed, volume, B站
 * quality, the A–B loop. [VideoSurface] shows it and [VideoControlsPanel] drives it.
 */
@Stable
class VideoPlayerState(private val context: Context, private val scope: CoroutineScope) {
    val api: BiliApi = BiliApi.shared(context)

    var controls by mutableStateOf<VideoControls?>(null)
        private set
    /** The video playing, with B站 short links resolved. */
    var current by mutableStateOf<VideoRef?>(null)
        private set
    var title by mutableStateOf("")
    /** Loading, or why it failed. */
    var message by mutableStateOf<String?>(null)
    var streams by mutableStateOf<BiliApi.Streams?>(null)
        private set
    var qn by mutableStateOf<Int?>(null)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var volume by mutableFloatStateOf(100f)
        private set
    var loopA by mutableStateOf<Long?>(null)
    var loopB by mutableStateOf<Long?>(null)
    var looping by mutableStateOf(false)
    /** The picture fills the screen ([VideoSurface] shows it). */
    var fullscreen by mutableStateOf(false)
        private set
    /**
     * Whether it was playing when the picture last moved in or out of full screen: YouTube's page
     * pauses when its WebView changes windows, so [VideoSurface] starts it again.
     */
    internal var resumeAfterMove = false

    fun showFullscreen(on: Boolean) {
        if (on == fullscreen) return
        resumeAfterMove = controls?.status?.playing == true
        fullscreen = on
    }
    /** A B站 video taller than wide, kept upright when full screen. YouTube doesn't tell, so it counts as wide. */
    val tallVideo: Boolean get() = qn?.let { streams?.videoFor(it) }?.let { it.height > it.width } == true
    var account by mutableStateOf<BiliApi.Account?>(null)
        private set

    private var biliCid: Long? = null
    private var loading: Job? = null

    fun refreshAccount() {
        scope.launch {
            account = try { withContext(Dispatchers.IO) { api.account() } } catch (_: Exception) { BiliApi.Account(false) }
        }
    }

    /** Plays [ref]; [loopSec] turns on looping over that part from the start. */
    fun load(ref: VideoRef, knownTitle: String? = null, loopSec: Pair<Int, Int>? = null) {
        loading?.cancel()
        replace(null)
        streams = null; qn = null; biliCid = null; current = null
        title = knownTitle.orEmpty()
        loopA = loopSec?.first?.times(1000L)
        loopB = loopSec?.second?.times(1000L)
        looping = loopSec != null
        message = tr("载入中…", "Loading…", "Caricamento…")
        loading = scope.launch {
            try {
                when (ref) {
                    is VideoRef.YouTube -> {
                        replace(YouTubePlayback(context, ref.id, loopSec?.first ?: ref.startSec))
                        current = ref
                        if (title.isEmpty()) title = "YouTube · ${ref.id}"
                    }
                    is VideoRef.Bili, is VideoRef.BiliShort -> {
                        val bili = if (ref is VideoRef.BiliShort) withContext(Dispatchers.IO) { api.resolveShort(ref.url) } else ref
                        if (bili !is VideoRef.Bili) {
                            message = tr("短链接没有指向视频", "The short link is not a video", "Il link breve non è un video")
                            return@launch
                        }
                        val info = withContext(Dispatchers.IO) { api.info(bili.bvid) }
                        val page = info.pages.getOrNull(bili.page - 1) ?: info.pages.firstOrNull()
                            ?: throw BiliApi.BiliError(-1, "no pages")
                        val s = withContext(Dispatchers.IO) { api.streams(info.bvid, page.cid) }
                        val playback = BiliPlayback(context)
                        playback.onAllUrlsFailed = { reloadBili() }
                        replace(playback)
                        streams = s
                        biliCid = page.cid
                        current = bili
                        val start = (loopSec?.first ?: bili.startSec) * 1000L
                        play(s, s.defaultQn() ?: throw BiliApi.BiliError(-1, "no video streams"), start)
                        if (title.isEmpty()) {
                            title = info.title + (if (info.pages.size > 1) " · P${bili.page} ${page.title}" else "") + " — " + info.owner
                        }
                    }
                }
                message = null
            } catch (e: BiliApi.BiliError) {
                message = "B站：${e.message}（${e.code}）"
            }
        }
    }

    /** Parses [link] and plays it; false if it isn't a YouTube or B站 video. */
    fun loadLink(link: String): Boolean {
        val ref = VideoLinks.parse(link) ?: return false
        load(ref)
        return true
    }

    fun selectQuality(quality: Int) {
        val s = streams ?: return
        play(s, quality, controls?.status?.positionMs ?: 0L)
    }

    fun changeSpeed(value: Float) {
        speed = value
        controls?.setSpeed(value)
    }

    fun changeVolume(value: Float) {
        volume = value
        controls?.setVolume(value.toInt())
    }

    /** After signing in or out, or when the stream URLs ran out: the same video again, from where it was. */
    fun reloadBili() {
        val bili = current as? VideoRef.Bili ?: return
        val cid = biliCid ?: return
        val playback = controls as? BiliPlayback ?: return
        val at = playback.player.currentPosition
        scope.launch {
            try {
                val s = withContext(Dispatchers.IO) { api.streams(bili.bvid, cid) }
                streams = s
                val keep = qn?.takeIf { q -> s.video.any { it.id == q } }
                play(s, keep ?: s.defaultQn() ?: return@launch, at)
            } catch (e: BiliApi.BiliError) {
                message = "B站：${e.message}（${e.code}）"
            }
        }
    }

    /** Called by [VideoSurface] about five times a second. */
    fun tick() {
        val c = controls ?: return
        c.tick()
        val a = loopA
        val b = loopB
        if (looping && a != null && b != null && b > a && c.status.positionMs >= b) c.seekTo(a)
    }

    fun release() {
        fullscreen = false
        loading?.cancel()
        replace(null)
    }

    private fun play(s: BiliApi.Streams, quality: Int, startMs: Long) {
        val playback = controls as? BiliPlayback ?: return
        val track = s.videoFor(quality) ?: return
        val label = s.qualities.firstOrNull { it.qn == quality }?.label ?: quality.toString()
        playback.play(track, s.bestAudio(), label, startMs)
        qn = quality
    }

    private fun replace(next: VideoControls?) {
        controls?.release()
        controls = next
    }
}

/** A player state that lives as long as the calling screen or dialog and stops the video when it goes. */
@Composable
fun rememberVideoPlayerState(): VideoPlayerState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { VideoPlayerState(context, scope) }
    DisposableEffect(state) {
        state.refreshAccount()
        onDispose { state.release() }
    }
    return state
}
