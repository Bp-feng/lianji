package com.gymlog.app.ui.web

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import com.gymlog.app.data.sync.AuthSession
import com.gymlog.app.data.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/** The 练迹 web app, which the 总览 / 饮食 / 教练 tabs and the profile page show. */
object LianjiWeb {
    const val SITE = "https://lianji.example.workers.dev"
    private const val HOST = "lianji.example.workers.dev"

    /**
     * Debug builds only, to try a local copy of the site:
     * `adb shell am start -n io.github.fengbaipin.fit/com.gymlog.app.MainActivity --es lianji_web_url http://localhost:8766/`
     * (with `adb reverse tcp:8766 tcp:8766`). An empty value goes back to the real site.
     */
    const val EXTRA_DEBUG_URL = "lianji_web_url"
    private const val PREFS = "lianji_web"
    private const val K_DEBUG_URL = "debug_url"

    fun debuggable(context: Context) = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun base(context: Context): String {
        if (!debuggable(context)) return SITE
        return prefs(context).getString(K_DEBUG_URL, null)?.takeIf { it.isNotBlank() } ?: SITE
    }

    fun handleDebugIntent(context: Context, intent: Intent?) {
        if (intent == null || !debuggable(context) || !intent.hasExtra(EXTRA_DEBUG_URL)) return
        prefs(context).edit { putString(K_DEBUG_URL, intent.getStringExtra(EXTRA_DEBUG_URL)) }
    }

    fun pageUrl(context: Context, view: String) = base(context).trimEnd('/') + "/?embed=app#" + view

    /** The pages the bridge answers and the WebView stays on; every other link opens in the browser. */
    fun isOwnPage(context: Context, url: String?): Boolean {
        val uri = url?.toUri() ?: return false
        if (uri.scheme == "https" && uri.host == HOST) return true
        if (!debuggable(context)) return false
        val local = base(context).toUri()
        return local.host != HOST && uri.scheme == local.scheme && uri.host == local.host && uri.port == local.port
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Where a page asked to go in the app. */
class LianjiWebActions(
    val openSettings: () -> Unit,
    /** "log" (record a workout) or "history": the page's own versions are hidden in the app. */
    val openNative: (String) -> Unit,
)

/** A file the page asked for (an `<input type=file>`), waiting for the camera or a picker. */
class FileRequest(val callback: ValueCallback<Array<Uri>>, val params: WebChromeClient.FileChooserParams) {
    val images: Boolean = params.acceptTypes.orEmpty()
        .flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }
        .let { types -> types.isNotEmpty() && types.all { it.startsWith("image/") } }
    val multiple: Boolean = params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
}

/**
 * One WebView for all the web tabs, made the first time one opens and kept while the app runs:
 * switching tabs only changes the page's #view, so it is instant and an AI chat survives it.
 *
 * Sign-in stays with the app (a Supabase refresh token works only once, so two owners would sign
 * each other out): the page asks the bridge for an access token and never sees the refresh token.
 */
@Stable
class LianjiWebController(private val context: Context, private val scope: CoroutineScope) {
    var actions = LianjiWebActions({}, {})

    var started by mutableStateOf(false)
        private set
    var progress by mutableIntStateOf(0)
        private set
    /** The page couldn't load (offline, or the site is down). */
    var failed by mutableStateOf(false)
        private set
    var fileRequest by mutableStateOf<FileRequest?>(null)
        private set

    private var webView: WebView? = null
    private var view = "overview"
    /** Who was signed in when the page loaded; signing in or out reloads it. */
    private var account: Pair<Boolean, String?>? = null
    private var lastSyncAsk = 0L

    fun requireWebView(): WebView = webView ?: create()

    /** Shows [target] ("overview", "diet", "coach", "me"), or hides the page when it's null. */
    fun show(target: String?) {
        if (target == null) {
            webView?.visibility = View.GONE
            return
        }
        view = target
        val wv = requireWebView()
        wv.visibility = View.VISIBLE
        if (wv.url == null) load(wv) else wv.evaluateJavascript("window.lianjiTab&&lianjiTab('$target')", null)
        // Fresh numbers for the page: a workout just finished in the app may not be uploaded yet.
        val now = System.currentTimeMillis()
        if (now - lastSyncAsk > 15_000) {
            lastSyncAsk = now
            SyncManager.requestSync()
        }
    }

    fun retry() {
        val wv = webView ?: return
        failed = false
        if (wv.url == null) load(wv) else wv.reload()
    }

    /** The back key: the page closes its top layer if it has one, otherwise [fallback] runs. */
    fun back(fallback: () -> Unit) {
        val wv = webView
        if (wv == null || failed) {
            fallback()
            return
        }
        wv.evaluateJavascript("window.lianjiBack?lianjiBack():false") { result -> if (result != "true") fallback() }
    }

    fun finishFile(uris: Array<Uri>?) {
        fileRequest?.callback?.onReceiveValue(uris)
        fileRequest = null
    }

    /** Somewhere for the camera to write a photo; photos older than a day are cleared out. */
    fun newPhotoUri(): Uri {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        val dayAgo = System.currentTimeMillis() - 86_400_000
        dir.listFiles()?.filter { it.lastModified() < dayAgo }?.forEach { it.delete() }
        val file = File.createTempFile("photo-", ".jpg", dir)
        return FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }

    fun destroy() {
        finishFile(null)
        webView?.apply {
            (parent as? ViewGroup)?.removeView(this)
            destroy()
        }
        webView = null
    }

    private fun load(wv: WebView) {
        account = SyncManager.status.value.let { it.signedIn to it.email }
        failed = false
        wv.loadUrl(LianjiWeb.pageUrl(context, view))
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(): WebView {
        if (LianjiWeb.debuggable(context)) WebView.setWebContentsDebuggingEnabled(true)
        val wv = WebView(context).apply {
            // Without this AndroidView leaves it at WRAP_CONTENT, and the WebView then makes 100vh = 0
            // (the page's dialogs size themselves in vh and came out a few pixels tall).
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(PAGE_BACKGROUND)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.setSupportZoom(false)
            addJavascriptInterface(Bridge(), "LianjiApp")
            webViewClient = Client()
            webChromeClient = Chrome()
        }
        webView = wv
        started = true
        scope.launch {
            SyncManager.synced.collect { webView?.evaluateJavascript("dispatchEvent(new Event('lianji:synced'))", null) }
        }
        scope.launch {
            SyncManager.status.map { it.signedIn to it.email }.distinctUntilChanged().collect { now ->
                val wv2 = webView
                if (wv2 != null && account != null && now != account) load(wv2)
            }
        }
        return wv
    }

    /** What the page sees as `window.LianjiApp`. Called on a background thread; answers only our own pages. */
    private inner class Bridge {
        private val main = Handler(Looper.getMainLooper())

        private fun onOwnPage(block: (WebView) -> Unit) {
            main.post {
                val wv = webView ?: return@post
                if (LianjiWeb.isOwnPage(context, wv.url)) block(wv)
            }
        }

        /** Replies through `lianjiAppReply(id, json)`, so only the page itself (no frame in it) gets the token. */
        @JavascriptInterface
        fun session(id: Int) = onOwnPage {
            scope.launch {
                val json = SyncManager.freshSession()?.let(::sessionJson)
                val wv = webView ?: return@launch
                if (!LianjiWeb.isOwnPage(context, wv.url)) return@launch
                wv.evaluateJavascript("window.lianjiAppReply&&lianjiAppReply($id,${json?.let(JSONObject::quote) ?: "null"})", null)
            }
        }

        @JavascriptInterface
        fun syncNow() = onOwnPage { SyncManager.requestSync() }

        @JavascriptInterface
        fun openSettings() = onOwnPage { actions.openSettings() }

        @JavascriptInterface
        fun openNative(view: String?) = onOwnPage { actions.openNative(view.orEmpty()) }
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (LianjiWeb.isOwnPage(context, request.url.toString())) return false
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
            } catch (_: ActivityNotFoundException) {
            }
            return true
        }

        override fun onPageFinished(view: WebView, url: String?) {
            // The tab may have changed while the page was loading.
            if (LianjiWeb.isOwnPage(context, url)) view.evaluateJavascript("window.lianjiTab&&lianjiTab('${this@LianjiWebController.view}')", null)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) failed = true
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            if (request.isForMainFrame && errorResponse.statusCode >= 500) failed = true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress = newProgress
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean {
            finishFile(null) // one left open: the page gets "nothing picked" for it
            fileRequest = FileRequest(filePathCallback, fileChooserParams)
            return true
        }
    }

    companion object {
        /** The page's own background (--bg), so nothing flashes white while it loads. */
        const val PAGE_BACKGROUND = 0xFFEDF0F4.toInt()

        private fun sessionJson(s: AuthSession): String = JSONObject()
            .put("access_token", s.accessToken)
            .put("expires_at", s.expiresAt)
            .put("user", JSONObject().put("id", s.userId).put("email", s.email))
            .toString()
    }
}

@Composable
fun rememberLianjiWebController(): LianjiWebController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { LianjiWebController(context, scope) }
    DisposableEffect(controller) { onDispose { controller.destroy() } }
    return controller
}
