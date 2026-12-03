package com.deehem.browser.core

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.print.PrintDocumentAdapter
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.deehem.browser.model.PageError
import java.io.ByteArrayInputStream
import java.util.UUID

/**
 * System WebView implementation of an engine session. All callbacks are marshalled onto the
 * main thread by WebView itself; nothing here blocks the UI thread.
 */
@SuppressLint("SetJavaScriptEnabled")
class WebViewSession(
    override val tabId: String,
    context: Context,
    private val callbacks: EngineCallbacks,
    private val mobileUserAgent: String,
    private val desktopUserAgent: String,
    private val blocker: ContentBlocker,
    private val isPrivate: Boolean,
    initialDesktopMode: Boolean,
    private val settingsProvider: EngineSettingsProvider
) : EngineSession {

    private val token: String = UUID.randomUUID().toString()
    private var desktopMode = initialDesktopMode
    private var muted = false
    private var blockedCount = 0
    private var pageHost: String? = null
    private var readerBootstrapped = false

    private val readabilitySource: String by lazy {
        try {
            val stream = context.assets.open("readability.js")
            stream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            ""
        }
    }

    override val view: WebView = createWebView(context)

    private fun createWebView(context: Context): WebView {
        val webView = try {
            WebView(context)
        } catch (t: Throwable) {
            throw IllegalStateException("WebView is not available on this device", t)
        }
        if (isPrivate) {
            try {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    WebViewCompat.setProfile(webView, "dee_private_$tabId")
                }
            } catch (_: Throwable) {
            }
        }
        return webView
    }

    init {
        try {
            configure(view)
        } catch (_: Throwable) {
        }
    }

    private fun configure(webView: WebView) {
        val s = webView.settings
        s.javaScriptEnabled = settingsProvider.siteJavaScript(tabId) ?: true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.javaScriptCanOpenWindowsAutomatically = false
        s.setSupportMultipleWindows(true)
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.cacheMode = if (isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.saveFormData = !isPrivate
        s.userAgentString = if (desktopMode) desktopUserAgent else mobileUserAgent
        s.textZoom = settingsProvider.textZoom()
        s.mediaPlaybackRequiresUserGesture = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            s.safeBrowsingEnabled = true
        }

        webView.isVerticalScrollBarEnabled = true
        webView.setBackgroundColor(android.graphics.Color.WHITE)
        webView.addJavascriptInterface(PageBridge(token, bridgeEvents), "Dee")
        webView.webViewClient = client
        webView.webChromeClient = chromeClient
        webView.setDownloadListener { url, ua, contentDisposition, mime, length ->
            callbacks.onDownload(this, url, ua, contentDisposition, mime, length)
        }
        webView.setFindListener { active, total, _ -> callbacks.onFindResult(this, active, total) }

        try {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, !settingsProvider.blockThirdPartyCookies())
        } catch (_: Throwable) {
        }
        applyForceDark()
    }

    private val bridgeEvents = object : PageEvents {
        override fun onContextMenu(info: com.deehem.browser.model.ContextInfo) {
            callbacks.onContext(this@WebViewSession, info)
        }

        override fun onBlob(name: String, mime: String, bytes: ByteArray) {
            callbacks.onBlob(this@WebViewSession, name, mime, bytes)
        }

        override fun onScroll(dy: Float) {
            callbacks.onScroll(this@WebViewSession, dy)
        }

        override fun onGoogleBlocked() {
            callbacks.onGoogleBlocked(this@WebViewSession)
        }

        override fun onBlobError() {
            callbacks.onBlobError(this@WebViewSession)
        }
    }

    private fun applyForceDark() {
        try {
            val wanted = settingsProvider.forceDark(pageHost)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, wanted)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(
                    view.settings,
                    if (wanted) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }
        } catch (_: Throwable) {
        }
    }

    override fun load(url: String) {
        try {
            pageHost = Urls.host(url)
            val headers = HashMap<String, String>()
            if (settingsProvider.doNotTrack()) {
                headers["DNT"] = "1"
                headers["Sec-GPC"] = "1"
            }
            blockedCount = 0
            applyForceDark()
            view.loadUrl(url, headers)
        } catch (t: Throwable) {
            callbacks.onPageError(
                this,
                PageError("Could not open page", t.message ?: "Unknown error", -1, url)
            )
        }
    }

    override fun restoreState(state: Bundle) {
        try {
            view.restoreState(state)
            if (view.url != null) pageHost = Urls.host(view.url ?: "")
            applyForceDark()
        } catch (_: Throwable) {
        }
    }

    override fun reload() = try {
        view.reload()
    } catch (_: Throwable) {
    }

    override fun stopLoading() = try {
        view.stopLoading()
    } catch (_: Throwable) {
    }

    override fun goBack() = try {
        view.goBack()
    } catch (_: Throwable) {
    }

    override fun goForward() = try {
        view.goForward()
    } catch (_: Throwable) {
    }

    override fun canGoBack(): Boolean = try {
        view.canGoBack()
    } catch (_: Throwable) {
        false
    }

    override fun canGoForward(): Boolean = try {
        view.canGoForward()
    } catch (_: Throwable) {
        false
    }

    override fun saveState(out: Bundle) {
        try {
            view.saveState(out)
        } catch (_: Throwable) {
        }
    }

    override fun destroy() {
        try {
            if (isPrivate) wipePrivateData()
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.loadUrl("about:blank")
            view.clearHistory()
            view.removeJavascriptInterface("Dee")
            view.setFindListener(null)
            view.webViewClient = WebViewClient()
            view.webChromeClient = null
            view.destroy()
            if (isPrivate) {
                try {
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                        androidx.webkit.ProfileStore.getInstance()
                            .deleteProfile("dee_private_$tabId")
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    override fun wipePrivateData() {
        try {
            if (isPrivate) {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    WebViewCompat.getProfile(view).getCookieManager().removeAllCookies(null)
                }
            } else {
                CookieManager.getInstance().removeAllCookies(null)
            }
            CookieManager.getInstance().flush()
            view.clearCache(true)
            view.clearFormData()
            view.clearHistory()
        } catch (_: Throwable) {
        }
    }

    override fun setDesktopMode(enabled: Boolean) {
        desktopMode = enabled
        try {
            view.settings.userAgentString = if (enabled) desktopUserAgent else mobileUserAgent
        } catch (_: Throwable) {
        }
    }

    override fun reloadWithDesktopMode() {
        try {
            view.reload()
        } catch (_: Throwable) {
        }
    }

    override fun setTextZoom(percent: Int) {
        try {
            view.settings.textZoom = percent
        } catch (_: Throwable) {
        }
    }

    override fun setMuted(value: Boolean) {
        muted = value
        evaluate(PageJs.mute(value))
    }

    override fun setForceDark(enabled: Boolean) {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, enabled)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(
                    view.settings,
                    if (enabled) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }
        } catch (_: Throwable) {
        }
    }

    override fun evaluate(js: String) {
        try {
            view.evaluateJavascript(js, null)
        } catch (_: Throwable) {
        }
    }

    override fun evaluate(js: String, callback: (String?) -> Unit) {
        try {
            view.evaluateJavascript(js) { value -> callback(value) }
        } catch (_: Throwable) {
            callback(null)
        }
    }

    override fun findAll(query: String) {
        try {
            if (query.isBlank()) view.clearMatches() else view.findAllAsync(query)
        } catch (_: Throwable) {
        }
    }

    override fun findNext(forward: Boolean) {
        try {
            view.findNext(forward)
        } catch (_: Throwable) {
        }
    }

    override fun clearFind() {
        try {
            view.clearMatches()
            view.setFindListener(null)
            view.setFindListener { active, total, _ -> callbacks.onFindResult(this, active, total) }
        } catch (_: Throwable) {
        }
    }

    override fun backHistory(): List<HistoryLink> = historyLinks(back = true)

    override fun forwardHistory(): List<HistoryLink> = historyLinks(back = false)

    private fun historyLinks(back: Boolean): List<HistoryLink> = try {
        val list = view.copyBackForwardList()
        val current = list.currentIndex
        val result = ArrayList<HistoryLink>()
        for (index in 0 until list.size) {
            if (index == current) continue
            if (back && index > current) continue
            if (!back && index < current) continue
            val item = list.getItemAtIndex(index) ?: continue
            result.add(
                HistoryLink(
                    title = item.title ?: item.url ?: "",
                    url = item.url ?: "",
                    offset = index - current
                )
            )
        }
        if (back) result.asReversed() else result
    } catch (_: Throwable) {
        emptyList()
    }

    override fun goToHistoryOffset(offset: Int) {
        try {
            if (offset != 0) view.goBackOrForward(offset)
        } catch (_: Throwable) {
        }
    }

    override fun fetchBlobDownload(url: String) {
        evaluate(PageJs.blobFetch(token, url))
    }

    override fun loadHtml(baseUrl: String, html: String) {
        try {
            view.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", null)
        } catch (_: Throwable) {
        }
    }

    override fun printAdapter(name: String): PrintDocumentAdapter? = try {
        view.createPrintDocumentAdapter(name)
    } catch (_: Throwable) {
        null
    }

    override fun thumbnail(): Bitmap? = try {
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0) null else {
            val targetWidth = 360
            val targetHeight = (h.toFloat() / w * targetWidth).toInt().coerceIn(200, 640)
            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(targetWidth.toFloat() / w, targetHeight.toFloat() / h)
            view.draw(canvas)
            bitmap
        }
    } catch (_: Throwable) {
        null
    }

    override fun onHidden() {
        try {
            view.onPause()
            view.settings.javaScriptEnabled = false
        } catch (_: Throwable) {
        }
    }

    override fun onShown() {
        try {
            view.settings.javaScriptEnabled = settingsProvider.siteJavaScript(tabId) ?: true
            view.onResume()
            if (muted) evaluate(PageJs.mute(true))
        } catch (_: Throwable) {
        }
    }

    override fun pause() = try {
        view.onPause()
    } catch (_: Throwable) {
    }

    override fun resume() = try {
        view.onResume()
    } catch (_: Throwable) {
    }

    override fun currentUrl(): String? = try {
        view.url
    } catch (_: Throwable) {
        null
    }

    private fun injectHelpers() {
        try {
            view.evaluateJavascript(PageJs.install(token), null)
            if (settingsProvider.blockAds(pageHost)) {
                view.evaluateJavascript(
                    "(function(){var s=document.createElement('style');s.textContent=${jsonString(blocker.cosmeticCss)};document.documentElement.appendChild(s);})();",
                    null
                )
            }
            if (!readerBootstrapped && readabilitySource.isNotEmpty()) {
                readerBootstrapped = true
                view.evaluateJavascript(PageJs.readabilityBootstrap(readabilitySource), null)
            }
            if (muted) evaluate(PageJs.mute(true))
        } catch (_: Throwable) {
        }
    }

    private fun jsonString(value: String): String {
        return org.json.JSONObject.quote(value)
    }

    private val client = object : WebViewClient() {

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest
        ): Boolean {
            val url = try {
                request.url.toString()
            } catch (_: Throwable) {
                return false
            }
            return handleUrl(url)
        }

        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            handleUrl(url)

        private fun handleUrl(url: String): Boolean {
            if (url.startsWith("blob:", true) || url.startsWith("about:blank", true)) return false
            val external = Urls.parseExternal(url)
            if (external != null) {
                callbacks.onExternal(this@WebViewSession, external.uri, external.fallbackUrl, external.label)
                return true
            }
            if (url.startsWith("http://", true)) {
                if (settingsProvider.httpsOnly()) {
                    load(Urls.upgradeToHttps(url))
                    return true
                }
            }
            val lower = url.lowercase()
            if (lower.contains(".pdf") || lower.endsWith(".zip") || lower.endsWith(".apk") ||
                lower.endsWith(".docx") || lower.endsWith(".xlsx") || lower.endsWith(".pptx")
            ) {
                val path = try {
                    Uri.parse(url).path ?: ""
                } catch (_: Throwable) {
                    ""
                }
                if (path.lowercase().endsWith(".pdf")) {
                    callbacks.onDownload(
                        this@WebViewSession, url, view.settings.userAgentString,
                        null, "application/pdf", -1
                    )
                    return true
                }
            }
            return false
        }

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest
        ): WebResourceResponse? {
            val url = try {
                request.url.toString()
            } catch (_: Throwable) {
                return null
            }
            return try {
                if (settingsProvider.blockAds(pageHost) &&
                    blocker.shouldBlock(url, pageHost, true)
                ) {
                    blockedCount++
                    callbacks.onBlocked(this@WebViewSession, blockedCount)
                    WebResourceResponse(
                        "text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))
                    )
                } else {
                    null
                }
            } catch (_: Throwable) {
                null
            }
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            val safeUrl = url ?: ""
            pageHost = Urls.host(safeUrl)
            applyForceDark()
            callbacks.onPageStarted(this@WebViewSession, safeUrl)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            super.onPageFinished(view, url)
            pageHost = Urls.host(url ?: "")
            injectHelpers()
            callbacks.onPageFinished(this@WebViewSession, url ?: "")
            callbacks.onNavigationState(this@WebViewSession)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            callbacks.onNavigationState(this@WebViewSession)
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError
        ) {
            if (!request.isForMainFrame) return
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) error.errorCode else -1
            val description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                error.description?.toString() ?: "Page load failed"
            } else {
                "Page load failed"
            }
            callbacks.onPageError(this@WebViewSession, pageErrorFor(code, description, request.url.toString()))
        }

        override fun onReceivedSslError(
            view: WebView,
            handler: SslErrorHandler,
            error: android.net.http.SslError
        ) {
            callbacks.onSslError(
                this@WebViewSession,
                handler,
                error.url ?: "",
                error.toString()
            )
        }

        override fun onReceivedHttpAuthRequest(
            view: WebView,
            handler: HttpAuthHandler,
            host: String,
            realm: String
        ) {
            callbacks.onHttpAuth(this@WebViewSession, handler, host, realm)
        }

        override fun onReceivedClientCertRequest(
            view: WebView,
            request: android.webkit.ClientCertRequest
        ) {
            request.cancel()
        }

        override fun onSafeBrowsingHit(
            view: WebView,
            request: WebResourceRequest,
            threatType: Int,
            callback: SafeBrowsingResponse
        ) {
            val threat = when (threatType) {
                SAFE_BROWSING_THREAT_MALWARE -> "Malware"
                SAFE_BROWSING_THREAT_PHISHING -> "Phishing"
                SAFE_BROWSING_THREAT_UNWANTED_SOFTWARE -> "Unwanted software"
                SAFE_BROWSING_THREAT_BILLING -> "Billing"
                else -> "Unsafe content"
            }
            callbacks.onSafeBrowsing(this@WebViewSession, request.url.toString(), threat, callback)
        }

        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
            callbacks.onRenderGone(this@WebViewSession, detail?.didCrash() ?: false)
            return true
        }
    }

    private fun pageErrorFor(code: Int, description: String, url: String): PageError {
        val title = when (code) {
            WebViewClient.ERROR_HOST_LOOKUP -> "Server not found"
            WebViewClient.ERROR_CONNECT -> "Cannot connect to server"
            WebViewClient.ERROR_TIMEOUT -> "Connection timed out"
            WebViewClient.ERROR_IO -> "Connection error"
            WebViewClient.ERROR_UNSUPPORTED_SCHEME -> "Unsupported address"
            WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "Secure connection failed"
            WebViewClient.ERROR_BAD_URL -> "Invalid address"
            else -> "Page could not load"
        }
        return PageError(title, description, code, url)
    }

    private val chromeClient = object : WebChromeClient() {

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            callbacks.onProgress(this@WebViewSession, newProgress)
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            callbacks.onTitle(this@WebViewSession, title ?: "")
        }

        override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
            callbacks.onFavicon(this@WebViewSession, icon)
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams
        ): Boolean {
            callbacks.onFileChooser(this@WebViewSession, filePathCallback)
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            callbacks.onPermissionRequest(this@WebViewSession, request)
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: GeolocationPermissions.Callback
        ) {
            callbacks.onGeolocationPrompt(this@WebViewSession, origin, callback)
        }

        override fun onJsAlert(
            view: WebView,
            url: String,
            message: String,
            result: JsResult
        ): Boolean {
            callbacks.onJsDialog(this@WebViewSession, 0, message, "", result)
            return true
        }

        override fun onJsConfirm(
            view: WebView,
            url: String,
            message: String,
            result: JsResult
        ): Boolean {
            callbacks.onJsDialog(this@WebViewSession, 1, message, "", result)
            return true
        }

        override fun onJsPrompt(
            view: WebView?,
            url: String?,
            message: String?,
            defaultValue: String?,
            result: android.webkit.JsPromptResult?
        ): Boolean {
            if (result == null) return false
            callbacks.onJsDialog(this@WebViewSession, 2, message ?: "", defaultValue ?: "", result)
            return true
        }

        override fun onJsBeforeUnload(
            view: WebView,
            url: String,
            message: String,
            result: JsResult
        ): Boolean {
            callbacks.onJsDialog(this@WebViewSession, 1, message, "", result)
            return true
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message
        ): Boolean {
            val target = callbacks.onNewWindow(this@WebViewSession, isUserGesture, isDialog)
            if (target == null) {
                // Popup blocked: never send the message, the window is simply not created.
                return true
            }
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            transport.webView = target
            resultMsg.sendToTarget()
            return true
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            callbacks.onFullscreen(this@WebViewSession, view, callback)
        }

        override fun onHideCustomView() {
            callbacks.onFullscreen(this@WebViewSession, null, null)
        }

        override fun onCloseWindow(window: WebView?) {
            // A script opened window asking to close itself; ignore, the user closes tabs.
        }
    }
}

interface EngineSettingsProvider {
    fun blockAds(pageHost: String?): Boolean
    fun httpsOnly(): Boolean
    fun doNotTrack(): Boolean
    fun blockThirdPartyCookies(): Boolean
    fun forceDark(pageHost: String?): Boolean
    fun siteJavaScript(tabId: String): Boolean?
    fun textZoom(): Int
}
