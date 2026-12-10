package com.gymlog.app.ui.video

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.gymlog.app.data.video.BiliApi

/** What the controls show, the same for both players. */
class PlayerStatus {
    var ready by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    /** Quality, size and codec as the player reports them. */
    var detail by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
}

interface VideoControls {
    val status: PlayerStatus
    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun setSpeed(speed: Float)
    /** 0–100. */
    fun setVolume(percent: Int)
    /** Called often by the screen, so [PlayerStatus.positionMs] stays current. */
    fun tick()
    fun release()
}

/**
 * B站 videos in Media3: the DASH video and audio files play side by side, fetched with B站's
 * Referer (its CDN answers 403 without). Changing quality swaps the video file and keeps the place.
 */
@OptIn(UnstableApi::class)
class BiliPlayback(context: Context) : VideoControls {
    override val status = PlayerStatus()

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ true,
        )
        .build()

    private val sources = ProgressiveMediaSource.Factory(
        DefaultHttpDataSource.Factory()
            .setUserAgent(BiliApi.USER_AGENT)
            // B站's CDN answers 567 to a request without Range, which Media3 leaves out when reading from the
            // start; a seek's own Range replaces this one.
            .setDefaultRequestProperties(mapOf("Referer" to BiliApi.REFERER, "Range" to "bytes=0-"))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000),
    )

    private var video: BiliApi.Track? = null
    private var audio: BiliApi.Track? = null
    private var urlIndex = 0
    private var label = ""

    /** Called when every URL failed; the screen fetches fresh ones (they expire after a while). */
    var onAllUrlsFailed: (() -> Unit)? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                status.playing = isPlaying
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    status.ready = true
                    status.durationMs = player.duration.coerceAtLeast(0)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) = describe()

            override fun onPlayerError(error: PlaybackException) {
                val v = video ?: return
                if (urlIndex + 1 < v.urls.size) {
                    urlIndex++
                    load(player.currentPosition)
                } else {
                    status.error = error.errorCodeName
                    onAllUrlsFailed?.invoke()
                }
            }
        })
    }

    fun play(video: BiliApi.Track, audio: BiliApi.Track?, label: String, startMs: Long) {
        this.video = video
        this.audio = audio
        this.label = label
        urlIndex = 0
        status.error = null
        load(startMs)
    }

    private fun load(startMs: Long) {
        val v = video ?: return
        val videoSource = sources.createMediaSource(MediaItem.fromUri(v.urls[urlIndex]))
        val source = audio?.let { a ->
            val audioSource = sources.createMediaSource(MediaItem.fromUri(a.urls[urlIndex.coerceAtMost(a.urls.lastIndex)]))
            MergingMediaSource(/* adjustPeriodTimeOffsets = */ true, /* clipDurations = */ true, videoSource, audioSource)
        } ?: videoSource
        player.setMediaSource(source, startMs)
        player.prepare()
        player.playWhenReady = true
        describe()
    }

    private fun describe() {
        val v = video ?: return
        val size = player.videoSize.takeIf { it.width > 0 }?.let { "${it.width}×${it.height}" } ?: "${v.width}×${v.height}"
        val host = Uri.parse(v.urls[urlIndex]).host.orEmpty()
        status.detail = "$label · ${BiliApi.codecName(v.codecId)} · $size · ${v.bandwidth / 1000} kbps · $host"
    }

    override fun play() { player.play() }
    override fun pause() { player.pause() }
    override fun seekTo(ms: Long) { player.seekTo(ms.coerceAtLeast(0)) }
    override fun setSpeed(speed: Float) { player.setPlaybackSpeed(speed) }
    override fun setVolume(percent: Int) { player.volume = percent.coerceIn(0, 100) / 100f }
    override fun tick() {
        status.positionMs = player.currentPosition
        if (player.duration > 0) status.durationMs = player.duration
    }
    override fun release() { player.release() }
}

/**
 * YouTube videos in YouTube's own embedded player (IFrame API) inside a WebView. The page is loaded
 * with an https base URL named after the app, which YouTube asks of WebView apps (it shows error 153
 * otherwise). Quality is YouTube's choice: the API's quality setting has done nothing since 2019.
 */
class YouTubePlayback(context: Context, videoId: String, startSec: Int) : VideoControls {
    override val status = PlayerStatus()
    private val main = Handler(Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    val webView: WebView = WebView(context).apply {
        // Compose gives an AndroidView wrap-content layout params; a wrap-content WebView lays the page out
        // with a height of 0, so the page's 100% heights (the player's among them) came out 0.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        webChromeClient = WebChromeClient()
        webViewClient = object : WebViewClient() {
            // A tap on the YouTube logo or title would load youtube.com in here; open it outside instead.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
                return true
            }
        }
        addJavascriptInterface(Bridge(), "Fit")
        loadDataWithBaseURL("$ORIGIN/", page(videoId, startSec), "text/html", "utf-8", null)
    }

    private inner class Bridge {
        @JavascriptInterface fun ready(durationSec: Double) = main.post {
            status.ready = true
            status.durationMs = (durationSec * 1000).toLong()
        }

        @JavascriptInterface fun state(s: Int) = main.post { status.playing = s == 1 }

        @JavascriptInterface fun time(posSec: Double, durSec: Double, quality: String) = main.post {
            status.positionMs = (posSec * 1000).toLong()
            if (durSec > 0) status.durationMs = (durSec * 1000).toLong()
            status.detail = "YouTube · ${quality.ifEmpty { "?" }}"
        }

        @JavascriptInterface fun error(code: Int) = main.post {
            status.error = when (code) {
                2 -> "2: bad video id"
                5 -> "5: HTML5 player error"
                100 -> "100: video not found or private"
                101, 150 -> "$code: the owner does not allow embedding"
                153 -> "153: player configuration (referrer) error"
                else -> code.toString()
            }
        }
    }

    private fun js(code: String) = webView.evaluateJavascript("if(window.player&&player.playVideo){$code}", null)

    override fun play() = js("player.playVideo();")
    override fun pause() = js("player.pauseVideo();")
    override fun seekTo(ms: Long) = js("player.seekTo(${ms.coerceAtLeast(0) / 1000.0}, true);")
    override fun setSpeed(speed: Float) = js("player.setPlaybackRate($speed);")
    override fun setVolume(percent: Int) {
        val p = percent.coerceIn(0, 100)
        js(if (p == 0) "player.mute();" else "player.unMute();player.setVolume($p);")
    }
    override fun tick() {}
    override fun release() {
        webView.loadUrl("about:blank")
        webView.destroy()
    }

    companion object {
        const val ORIGIN = "https://io.github.fengbaipin.fit"

        private fun page(id: String, start: Int) = """
            <!DOCTYPE html><html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:fixed;left:0;top:0;width:100vw;height:100vh;border:0}</style>
            </head><body><div id="p"></div>
            <script>
            var player;
            function onYouTubeIframeAPIReady(){
              player = new YT.Player('p', {
                videoId: '$id',
                playerVars: { start: $start, playsinline: 1, rel: 0, fs: 0, autoplay: 1,
                              origin: '$ORIGIN', widget_referrer: '$ORIGIN/' },
                events: {
                  onReady: function(){ Fit.ready(player.getDuration()); },
                  onStateChange: function(e){ Fit.state(e.data); },
                  onError: function(e){ Fit.error(e.data); }
                }
              });
              setInterval(function(){
                if (player && player.getCurrentTime) {
                  var q = player.getPlaybackQuality ? player.getPlaybackQuality() : '';
                  Fit.time(player.getCurrentTime(), player.getDuration(), q || '');
                }
              }, 250);
            }
            </script>
            <script src="https://www.youtube.com/iframe_api"></script>
            </body></html>
        """.trimIndent()
    }
}
