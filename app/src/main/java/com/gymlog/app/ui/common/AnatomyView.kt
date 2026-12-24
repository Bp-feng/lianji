package com.gymlog.app.ui.common

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.net.toUri
import com.gymlog.app.data.muscles.musclePart
import org.json.JSONObject
import java.io.IOException
import kotlin.math.abs

private const val ORIGIN = "https://appassets.androidplatform.net"
private const val PAGE = "$ORIGIN/model.html"

/**
 * No JS interface, file/content URLs, external navigation, network fallback or user records.
 * Only the three fixed APK assets can load. The port carries RGB colours, part ids and camera
 * commands. No account information, exercises, timestamps or counts cross into the page.
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class AnatomyView(
    context: Context,
    private val initialBack: Boolean,
    private val onState: (Boolean) -> Unit,
    private val onPick: (String?) -> Unit,
) : WebView(context) {
    private var port: WebMessagePort? = null
    private var lastScene: String? = null
    private var disposed = false
    private var startX = 0f
    private var startY = 0f

    init {
        val assets = context.assets
        settings.apply {
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            javaScriptEnabled = true
            setSupportZoom(false)
        }
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        isSaveEnabled = false
        isLongClickable = false
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                val path = when (request.url.toString()) {
                    PAGE -> "model.html" to "text/html"
                    "$ORIGIN/viewer.js" -> "viewer.js" to "application/javascript"
                    "$ORIGIN/anatomy.bin" -> "anatomy.bin" to "application/octet-stream"
                    else -> return missing()
                }
                return try {
                    val encoding = if (path.first.endsWith(".bin")) null else "UTF-8"
                    WebResourceResponse(path.second, encoding, assets.open("body/" + path.first))
                } catch (_: IOException) {
                    missing()
                }
            }

            private fun missing() = WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), null)

            override fun onPageFinished(view: WebView, url: String) {
                if (url != PAGE || port != null || disposed) return
                val pair = createWebMessageChannel()
                port = pair[0]
                pair[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                    override fun onMessage(port: WebMessagePort, message: WebMessage) {
                        if (disposed) return
                        val value = message.data ?: return
                        when {
                            value == "ready" -> onState(true)
                            value == "error" -> onState(false)
                            value.startsWith("select:") -> onPick(musclePart(value.substringAfter(':'))?.slug)
                        }
                    }
                })
                postWebMessage(WebMessage("connect", arrayOf(pair[1])), ORIGIN.toUri())
                lastScene?.let { send(it) }
                camera(initialBack)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (!disposed) onState(false)
                return true
            }
        }
        loadUrl(PAGE)
    }

    /** Let the surrounding list scroll vertically. A pinch or a horizontal orbit stays here. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
            }
            MotionEvent.ACTION_MOVE -> if (event.pointerCount > 1 ||
                abs(event.x - startX) > maxOf(4 * resources.displayMetrics.density, abs(event.y - startY))) {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return super.dispatchTouchEvent(event)
    }

    private fun send(value: String) {
        if (!disposed) port?.postMessage(WebMessage(value))
    }

    fun scene(value: String) {
        if (value == lastScene) return
        lastScene = value
        send(value)
    }

    fun camera(back: Boolean, focus: String? = null) {
        send(JSONObject().put("angle", if (back) Math.PI else 0.0).put("focus", focus).toString())
    }

    fun zoom(scale: Double) = send(JSONObject().put("scale", scale).toString())

    fun release() {
        disposed = true
        port?.close()
        port = null
        destroy()
    }
}
