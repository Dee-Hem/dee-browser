package com.deehem.browser.core

import android.graphics.Bitmap
import android.net.Uri
import android.print.PrintDocumentAdapter
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import com.deehem.browser.model.ContextInfo
import com.deehem.browser.model.PageError
import android.os.Message

data class HistoryLink(val title: String, val url: String, val offset: Int)

interface EngineSession {
    val tabId: String
    val view: WebView

    fun load(url: String)
    fun restoreState(state: android.os.Bundle)
    fun reload()
    fun stopLoading()
    fun goBack()
    fun goForward()
    fun canGoBack(): Boolean
    fun canGoForward(): Boolean
    fun saveState(out: android.os.Bundle)
    fun destroy()

    fun setDesktopMode(enabled: Boolean)
    fun setTextZoom(percent: Int)
    fun setMuted(muted: Boolean)
    fun setForceDark(enabled: Boolean)
    fun evaluate(js: String)
    fun evaluate(js: String, callback: (String?) -> Unit)

    fun findAll(query: String)
    fun findNext(forward: Boolean)
    fun clearFind()
    fun fetchBlobDownload(url: String)
    fun loadHtml(baseUrl: String, html: String)
    fun backHistory(): List<HistoryLink>
    fun forwardHistory(): List<HistoryLink>
    fun goToHistoryOffset(offset: Int)

    fun printAdapter(name: String): PrintDocumentAdapter?
    fun thumbnail(): Bitmap?

    fun onHidden()
    fun onShown()
    fun pause()
    fun resume()

    fun currentUrl(): String?
    fun reloadWithDesktopMode()
    fun wipePrivateData()
}

interface EngineCallbacks {
    fun onPageStarted(session: EngineSession, url: String)
    fun onPageFinished(session: EngineSession, url: String)
    fun onProgress(session: EngineSession, progress: Int)
    fun onTitle(session: EngineSession, title: String)
    fun onFavicon(session: EngineSession, icon: Bitmap?)
    fun onNavigationState(session: EngineSession)

    fun onDownload(
        session: EngineSession,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    )

    fun onSslError(session: EngineSession, handler: SslErrorHandler, host: String, error: String)
    fun onPermissionRequest(session: EngineSession, request: PermissionRequest)
    fun onGeolocationPrompt(
        session: EngineSession,
        origin: String,
        callback: GeolocationPermissions.Callback
    )

    fun onJsDialog(
        session: EngineSession,
        type: Int,
        message: String,
        defaultValue: String,
        result: JsResult
    )

    fun onNewWindow(session: EngineSession, isUserGesture: Boolean, isDialog: Boolean): WebView?
    fun onFileChooser(session: EngineSession, params: ValueCallback<Array<Uri>>)
    fun onFullscreen(session: EngineSession, view: View?, callback: WebChromeClient.CustomViewCallback?)
    fun onExternal(session: EngineSession, uri: String, fallback: String?, label: String)
    fun onHttpAuth(session: EngineSession, handler: HttpAuthHandler, host: String, realm: String)
    fun onFindResult(session: EngineSession, active: Int, total: Int)
    fun onBlocked(session: EngineSession, count: Int)
    fun onRenderGone(session: EngineSession, crashed: Boolean)
    fun onBlob(session: EngineSession, name: String, mime: String, bytes: ByteArray)
    fun onBlobError(session: EngineSession)
    fun onContext(session: EngineSession, info: ContextInfo)
    fun onScroll(session: EngineSession, dy: Float)
    fun onGoogleBlocked(session: EngineSession)
    fun onSafeBrowsing(
        session: EngineSession,
        url: String,
        threat: String,
        response: SafeBrowsingResponse
    )

    fun onPageError(session: EngineSession, error: PageError)
}
