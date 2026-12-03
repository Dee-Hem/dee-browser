package com.deehem.browser.ui

import android.app.Application
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Html
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deehem.browser.DeeApp
import com.deehem.browser.core.ContentBlocker
import com.deehem.browser.core.DownloadsHelper
import com.deehem.browser.core.EngineCallbacks
import com.deehem.browser.core.EngineSession
import com.deehem.browser.core.EngineSettingsProvider
import com.deehem.browser.core.PageJs
import com.deehem.browser.core.PermissionStore
import com.deehem.browser.core.SettingsStore
import com.deehem.browser.core.Urls
import com.deehem.browser.core.WebViewSession
import com.deehem.browser.data.AppDatabase
import com.deehem.browser.data.BookmarkEntity
import com.deehem.browser.data.DownloadRow
import com.deehem.browser.data.FolderEntity
import com.deehem.browser.data.HistoryEntry
import com.deehem.browser.data.PersistedPane
import com.deehem.browser.data.PersistedSession
import com.deehem.browser.data.PersistedTab
import com.deehem.browser.data.SessionStore
import com.deehem.browser.data.TabGroupEntity
import com.deehem.browser.data.VisitedUrl
import com.deehem.browser.model.ClosedTab
import com.deehem.browser.model.ContextInfo
import com.deehem.browser.model.DialogState
import com.deehem.browser.model.DownloadRequestInfo
import com.deehem.browser.model.PageError
import com.deehem.browser.model.PaneUi
import com.deehem.browser.model.ReaderArticle
import com.deehem.browser.model.Screen
import com.deehem.browser.model.Security
import com.deehem.browser.model.Suggestion
import com.deehem.browser.model.TabUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    val settings: SettingsStore = (app as DeeApp).settings
    private val db: AppDatabase = (app as DeeApp).database
    private val appScope = (app as DeeApp).appScope
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val permissions = PermissionStore(app)
    private val blocker = ContentBlocker(app)
    private val downloads = DownloadsHelper(app)
    private val sessionStore = SessionStore(File(app.filesDir, "sessions"))

    private val mobileUserAgent = Urls.mobileUserAgent(app)
    private val desktopUserAgent = Urls.desktopUserAgent(app)

    lateinit var host: ActivityHost
        private set

    private var initialized = false

    // ---------------------------------------------------------------- runtime

    private class Runtime(val id: String, val isPrivate: Boolean) {
        var session: WebViewSession? = null
        var savedState: Bundle? = null
        var preview: Bitmap? = null
        var lastUsed: Long = 0
    }

    private val runtimes = mutableMapOf<String, Runtime>()

    // ------------------------------------------------------------------ state

    var panes by mutableStateOf(listOf(PaneUi(0)))
        private set
    var activePane by mutableStateOf(0)
        private set
    var split by mutableStateOf(false)
        private set
    val tabs = mutableStateMapOf<String, TabUi>()

    var screen by mutableStateOf(Screen.BROWSER)
        private set
    var dialog by mutableStateOf<DialogState?>(null)
        private set

    var omnibox by mutableStateOf("")
        private set
    var suggestions by mutableStateOf<List<Suggestion>>(emptyList())
        private set

    var switcherOpen by mutableStateOf(false)
        private set
    var tabSearch by mutableStateOf("")
        private set

    var findOpen by mutableStateOf(false)
        private set
    var findQuery by mutableStateOf("")
        private set
    var findActive by mutableStateOf(0)
        private set
    var findTotal by mutableStateOf(0)
        private set

    var toolbarHidden by mutableStateOf(false)
        private set
    var attachVersion by mutableStateOf(0)
        private set
    var previewVersion by mutableStateOf(0)
        private set

    var menuOpen by mutableStateOf(false)
        private set
    var siteInfoOpen by mutableStateOf(false)
        private set

    var closedTabs by mutableStateOf<List<ClosedTab>>(emptyList())
        private set
    private var lastClosedBatch: List<ClosedTab> = emptyList()

    var groups by mutableStateOf<List<TabGroupEntity>>(emptyList())
        private set
    var history by mutableStateOf<List<HistoryEntry>>(emptyList())
        private set
    var historyQuery by mutableStateOf("")
        private set
    var bookmarks by mutableStateOf<List<BookmarkEntity>>(emptyList())
        private set
    var folders by mutableStateOf<List<FolderEntity>>(emptyList())
        private set
    var downloadRows by mutableStateOf<List<DownloadRow>>(emptyList())
        private set
    var mostVisited by mutableStateOf<List<VisitedUrl>>(emptyList())
        private set
    var bookmarkUrls by mutableStateOf<Set<String>>(emptySet())
        private set

    val downloadProgress = mutableStateMapOf<Long, Float>()

    var qrUrl by mutableStateOf<String?>(null)
        private set
    var readerArticle by mutableStateOf<ReaderArticle?>(null)
        private set
    var readerTab by mutableStateOf<String?>(null)
        private set
    var speaking by mutableStateOf(false)
        private set
    var privateVisible by mutableStateOf(false)
        private set
    var siteOrigin by mutableStateOf("")
        private set
    var siteSettingsVersion by mutableStateOf(0)
        private set
    var snackbar by mutableStateOf<String?>(null)
        private set

    var voiceQuery by mutableStateOf<String?>(null)
        private set
    var canUndoAll by mutableStateOf(false)
        private set
    var groupDialogTab by mutableStateOf<String?>(null)
        private set

    // ------------------------------------------------------------ pending bits

    private var pendingSslHandler: SslErrorHandler? = null
    private var pendingAuthHandler: HttpAuthHandler? = null
    private var pendingJsResult: JsResult? = null
    private var pendingWebRequest: PermissionRequest? = null
    private var pendingNeededPermissions: List<String> = emptyList()
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String = ""
    private var pendingSafeResponse: SafeBrowsingResponse? = null
    private var suggestionJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val syncGuard = AtomicBoolean(false)

    private val blockedTabs = mutableMapOf<String, Int>()

    // ------------------------------------------------------------------- init

    init {
        uiScope.launch {
            db.history().recent(400).collect { history = it }
        }
        uiScope.launch {
            db.bookmarks().all().collect {
                bookmarks = it
                bookmarkUrls = it.map { bookmark -> bookmark.url }.toSet()
            }
        }
        uiScope.launch { db.folders().all().collect { folders = it } }
        uiScope.launch { db.groups().all().collect { groups = it } }
        uiScope.launch { db.downloads().all().collect { downloadRows = it } }
        uiScope.launch {
            while (isActive) {
                pollDownloads()
                delay(1500)
            }
        }
        uiScope.launch { refreshMostVisited() }
    }

    // ------------------------------------------------------------------ setup

    fun attachHost(host: ActivityHost) {
        this.host = host
        if (!initialized) {
            initialized = true
            restoreOrCreateSession()
        }
    }

    private fun restoreOrCreateSession() {
        val saved = if (settings.rememberTabs) sessionStore.loadSession() else null
        if (saved != null && saved.panes.any { it.tabs.isNotEmpty() }) {
            val restoredPanes = ArrayList<PaneUi>()
            saved.panes.forEachIndexed { index, persisted ->
                val ids = ArrayList<String>()
                persisted.tabs.forEach { tab ->
                    val runtime = Runtime(tab.id, false)
                    runtime.savedState = sessionStore.loadWebState(tab.id)
                    runtimes[tab.id] = runtime
                    tabs[tab.id] = TabUi(
                        id = tab.id,
                        url = tab.url,
                        title = tab.title,
                        desktopMode = tab.desktop,
                        zoom = tab.zoom,
                        muted = tab.muted,
                        pinned = tab.pinned,
                        groupId = tab.groupId,
                        security = Urls.securityOf(tab.url)
                    )
                    ids.add(tab.id)
                }
                val active = ids.getOrNull(persisted.activeIndex) ?: ids.firstOrNull()
                restoredPanes.add(PaneUi(index, ids, active))
            }
            panes = restoredPanes
            activePane = 0
            closedTabs = saved.closed
            split = restoredPanes.size > 1
            refreshOmnibox()
            selectTab(panes.firstOrNull()?.activeTab ?: "")
            panes.forEach { pane ->
                pane.tabs.forEach { id ->
                    if (tabs[id]?.url?.isNotBlank() == true) {
                        val before = tabs[id]
                        tabs[id] = before!!.copy(
                            security = Urls.securityOf(before.url)
                        )
                    }
                }
            }
        } else {
            newTab("", isPrivate = false, pane = 0)
        }
    }

    // ------------------------------------------------------------- runtime map

    private fun runtimeOf(tabId: String): Runtime? = runtimes[tabId]

    private fun ensureSession(tabId: String): WebViewSession? {
        val runtime = runtimes[tabId] ?: return null
        runtime.session?.let { return it }
        val tab = tabs[tabId] ?: return null
        val session = try {
            WebViewSession(
                tabId = tabId,
                context = getApplication(),
                callbacks = engineCallbacks,
                mobileUserAgent = mobileUserAgent,
                desktopUserAgent = desktopUserAgent,
                blocker = blocker,
                isPrivate = runtime.isPrivate,
                initialDesktopMode = tab.desktopMode,
                settingsProvider = settingsProvider
            )
        } catch (t: Throwable) {
            toast("WebView is unavailable on this device")
            return null
        }
        runtime.session = session
        session.setTextZoom(tab.zoom)
        if (tab.muted) session.setMuted(true)
        val state = runtime.savedState
        runtime.savedState = null
        if (state != null) {
            session.restoreState(state)
            sessionStore.deleteWebState(tabId)
            if (session.currentUrl().isNullOrBlank() && tab.url.isNotBlank()) {
                session.load(tab.url)
            }
        } else if (tab.url.isNotBlank()) {
            session.load(tab.url)
        }
        return session
    }

    private fun sessionOf(tabId: String): WebViewSession? = runtimes[tabId]?.session

    private fun activeSession(): WebViewSession? {
        val id = activeTabId() ?: return null
        return ensureSession(id)
    }

    fun activeTabId(): String? =
        panes.firstOrNull { it.id == activePane }?.activeTab

    fun tab(id: String?): TabUi? = id?.let { tabs[it] }

    fun activeTab(): TabUi? = tab(activeTabId())

    fun activeSessionView(): WebView? = activeTabId()?.let { sessionOf(it)?.view }

    fun tabsForPane(paneId: Int): List<TabUi> {
        val pane = panes.firstOrNull { it.id == paneId } ?: return emptyList()
        val mapped = pane.tabs.mapNotNull { tabs[it] }
        return mapped.sortedByDescending { it.pinned }
    }

    fun allTabs(): List<TabUi> = panes.flatMap { pane -> pane.tabs }.mapNotNull { tabs[it] }

    fun tabCount(): Int = tabs.size

    fun thumbnail(tabId: String): Bitmap? = runtimes[tabId]?.preview

    fun capturePreviews() {
        runtimes.forEach { (id, runtime) ->
            try {
                val tab = tabs[id] ?: return@forEach
                if (tab.isPrivate) return@forEach
                runtime.session?.thumbnail()?.let { runtime.preview = it }
            } catch (_: Throwable) {
            }
        }
        previewVersion++
    }

    // ------------------------------------------------------------------ engine

    private val settingsProvider = object : EngineSettingsProvider {
        override fun blockAds(pageHost: String?): Boolean {
            val origin = pageHost?.takeIf { it.isNotBlank() }?.let { "https://$it" }
            val override = origin?.let { permissions.siteBlockAds(it) }
            return override ?: settings.blockAds
        }

        override fun httpsOnly(): Boolean = settings.httpsOnly

        override fun doNotTrack(): Boolean = settings.doNotTrack

        override fun blockThirdPartyCookies(): Boolean = settings.blockThirdPartyCookies

        override fun forceDark(pageHost: String?): Boolean {
            val origin = pageHost?.takeIf { it.isNotBlank() }?.let { "https://$it" }
            val override = origin?.let { permissions.siteDark(it) }
            return override ?: settings.forceDarkPages
        }

        override fun siteJavaScript(tabId: String): Boolean? {
            val tab = tabs[tabId] ?: return null
            val host = Urls.host(tab.url).ifBlank { return null }
            return permissions.siteJs("https://$host")
        }

        override fun textZoom(): Int = settings.textZoom
    }

    private val engineCallbacks = object : EngineCallbacks {

        override fun onPageStarted(session: EngineSession, url: String) {
            blockedTabs[session.tabId] = 0
            updateTab(session.tabId) {
                it.copy(
                    url = url,
                    loading = true,
                    progress = it.progress.coerceAtLeast(5),
                    error = null,
                    security = Urls.securityOf(url),
                    readerActive = false,
                    googleBlocked = false,
                    blockedCount = 0
                )
            }
            if (session.tabId == activeTabId()) {
                omnibox = url
                toolbarHidden = false
            }
        }

        override fun onPageFinished(session: EngineSession, url: String) {
            val tab = tabs[session.tabId]
            updateTab(session.tabId) {
                it.copy(
                    url = url.ifBlank { it.url },
                    loading = false,
                    progress = 100,
                    error = null,
                    canGoBack = session.canGoBack(),
                    canGoForward = session.canGoForward(),
                    security = Urls.securityOf(url.ifBlank { it.url })
                )
            }
            if (session.tabId == activeTabId()) {
                omnibox = tab?.url ?: omnibox
            }
            val current = tabs[session.tabId]
            if (current != null && !current.isPrivate && Urls.isHttp(url)) {
                uiScope.launch {
                    db.history().insert(
                        HistoryEntry(
                            url = url,
                            title = current.title.ifBlank { Urls.displayHost(url) },
                            visitedAt = System.currentTimeMillis()
                        )
                    )
                    refreshMostVisited()
                }
            }
        }

        override fun onProgress(session: EngineSession, progress: Int) {
            updateTab(session.tabId) {
                it.copy(progress = progress, loading = progress < 100)
            }
        }

        override fun onTitle(session: EngineSession, title: String) {
            if (title.isBlank()) return
            updateTab(session.tabId) { it.copy(title = title) }
        }

        override fun onFavicon(session: EngineSession, icon: Bitmap?) {
            if (icon == null) return
            updateTab(session.tabId) { it.copy(favicon = icon) }
        }

        override fun onNavigationState(session: EngineSession) {
            val url = session.currentUrl() ?: return
            updateTab(session.tabId) {
                it.copy(
                    url = it.url.ifBlank { url },
                    canGoBack = session.canGoBack(),
                    canGoForward = session.canGoForward(),
                    security = Urls.securityOf(it.url)
                )
            }
        }

        override fun onDownload(
            session: EngineSession,
            url: String,
            userAgent: String?,
            contentDisposition: String?,
            mimeType: String?,
            contentLength: Long
        ) {
            if (url.startsWith("blob:", true) || url.startsWith("data:", true)) {
                session.fetchBlobDownload(url)
                return
            }
            dialog = DialogState.Download(
                session.tabId,
                DownloadRequestInfo(url, userAgent, contentDisposition, mimeType, contentLength)
            )
        }

        override fun onSslError(
            session: EngineSession,
            handler: SslErrorHandler,
            host: String,
            error: String
        ) {
            pendingSslHandler = handler
            dialog = DialogState.Ssl(session.tabId, Urls.displayHost(host), error)
        }

        override fun onPermissionRequest(session: EngineSession, request: PermissionRequest) {
            val needed = request.resources.mapNotNull { resource ->
                when (resource) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> android.Manifest.permission.CAMERA
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> android.Manifest.permission.RECORD_AUDIO
                    else -> null
                }
            }.distinct()
            dialog = DialogState.Permission(
                session.tabId,
                Urls.displayHost(session.currentUrl() ?: ""),
                request.resources.toList()
            )
            pendingWebRequest = request
            pendingNeededPermissions = needed
        }

        override fun onGeolocationPrompt(
            session: EngineSession,
            origin: String,
            callback: GeolocationPermissions.Callback
        ) {
            pendingGeoCallback = callback
            pendingGeoOrigin = origin
            dialog = DialogState.Geolocation(session.tabId, Urls.displayHost(origin))
        }

        override fun onJsDialog(
            session: EngineSession,
            type: Int,
            message: String,
            defaultValue: String,
            result: JsResult
        ) {
            pendingJsResult = result
            dialog = when (type) {
                1 -> DialogState.Confirm(session.tabId, message)
                2 -> DialogState.Prompt(session.tabId, message, defaultValue)
                else -> DialogState.Alert(session.tabId, message)
            }
        }

        override fun onNewWindow(
            session: EngineSession,
            isUserGesture: Boolean,
            isDialog: Boolean
        ): WebView? {
            if (settings.blockPopups && !isUserGesture) return null
            val id = newTab("", isPrivate = tabs[session.tabId]?.isPrivate ?: false, pane = activePane)
            return sessionOf(id)?.view
        }

        override fun onFileChooser(session: EngineSession, params: ValueCallback<Array<Uri>>) {
            if (::host.isInitialized) host.openFileChooser(params)
        }

        override fun onFullscreen(
            session: EngineSession,
            view: android.view.View?,
            callback: WebChromeClient.CustomViewCallback?
        ) {
            if (::host.isInitialized) host.showFullscreen(view, callback)
        }

        override fun onExternal(
            session: EngineSession,
            uri: String,
            fallback: String?,
            label: String
        ) {
            dialog = DialogState.External(session.tabId, uri, fallback, label)
        }

        override fun onHttpAuth(
            session: EngineSession,
            handler: HttpAuthHandler,
            host: String,
            realm: String
        ) {
            pendingAuthHandler = handler
            dialog = DialogState.HttpAuth(session.tabId, host, realm)
        }

        override fun onFindResult(session: EngineSession, active: Int, total: Int) {
            if (session.tabId != activeTabId()) return
            findActive = active
            findTotal = total
        }

        override fun onBlocked(session: EngineSession, count: Int) {
            blockedTabs[session.tabId] = count
            uiScope.launch {
                updateTab(session.tabId) { it.copy(blockedCount = count) }
            }
        }

        override fun onRenderGone(session: EngineSession, crashed: Boolean) {
            val id = session.tabId
            val tab = tabs[id] ?: return
            uiScope.launch {
                toast("The page stopped responding, reloading")
                val runtime = runtimes[id] ?: return@launch
                try {
                    session.destroy()
                } catch (_: Throwable) {
                }
                runtime.session = null
                updateTab(id) { it.copy(error = null, loading = false) }
                if (tab.url.isNotBlank()) {
                    runtimes[id]?.let { ensureSession(id) }
                    attachVersion++
                }
            }
        }

        override fun onBlob(session: EngineSession, name: String, mime: String, bytes: ByteArray) {
            uiScope.launch {
                val fileName = Urls.fileNameFrom(null, name, mime)
                val saved = withContext(Dispatchers.IO) { downloads.saveBlob(fileName, mime, bytes) }
                if (saved == null) {
                    toast("Could not save the download")
                    return@launch
                }
                db.downloads().insert(
                    DownloadRow(
                        url = "blob:",
                        fileName = fileName,
                        mime = mime,
                        size = bytes.size.toLong(),
                        status = "completed",
                        dmId = null,
                        localPath = saved
                    )
                )
                toast("Saved $fileName")
            }
        }

        override fun onBlobError(session: EngineSession) {
            toast("This download could not be saved")
        }

        override fun onContext(session: EngineSession, info: ContextInfo) {
            uiScope.launch {
                updateTab(session.tabId) { it.copy(contextInfo = info) }
            }
        }

        override fun onScroll(session: EngineSession, dy: Float) {
            if (session.tabId != activeTabId()) return
            toolbarHidden = dy > 0 && !findOpen
            if (settings.syncScroll && split && syncGuard.compareAndSet(false, true)) {
                try {
                    val otherPane = panes.firstOrNull { it.id != paneOf(session.tabId) }
                    val otherId = otherPane?.activeTab
                    val other = otherId?.let { sessionOf(it) }
                    other?.evaluate(PageJs.scrollBy(dy))
                } catch (_: Throwable) {
                } finally {
                    uiScope.launch {
                        delay(60)
                        syncGuard.set(false)
                    }
                }
            }
        }

        override fun onGoogleBlocked(session: EngineSession) {
            updateTab(session.tabId) { it.copy(googleBlocked = true) }
            if (dialog == null) {
                dialog = DialogState.GoogleSignIn(session.tabId)
            }
        }

        override fun onSafeBrowsing(
            session: EngineSession,
            url: String,
            threat: String,
            response: SafeBrowsingResponse
        ) {
            pendingSafeResponse = response
            dialog = DialogState.SafeBrowsing(session.tabId, url, threat)
        }

        override fun onPageError(session: EngineSession, error: PageError) {
            updateTab(session.tabId) {
                it.copy(error = error, loading = false, progress = 100)
            }
            if (session.tabId == activeTabId()) toolbarHidden = false
        }
    }

    private fun paneOf(tabId: String): Int =
        panes.firstOrNull { it.tabs.contains(tabId) }?.id ?: 0

    private fun updateTab(tabId: String, transform: (TabUi) -> TabUi) {
        val existing = tabs[tabId] ?: return
        tabs[tabId] = transform(existing)
    }

    // ------------------------------------------------------------------- tabs

    fun newTab(
        url: String = "",
        isPrivate: Boolean = false,
        pane: Int = activePane,
        background: Boolean = false,
        desktop: Boolean = settings.desktopByDefault
    ): String {
        val id = UUID.randomUUID().toString()
        val runtime = Runtime(id, isPrivate)
        runtimes[id] = runtime
        tabs[id] = TabUi(
            id = id,
            isPrivate = isPrivate,
            url = url,
            title = "",
            desktopMode = desktop,
            zoom = settings.textZoom,
            security = Urls.securityOf(url)
        )
        val targetPane = if (panes.any { it.id == pane }) pane else panes.firstOrNull()?.id ?: 0
        panes = panes.map { current ->
            if (current.id != targetPane) current
            else current.copy(
                tabs = current.tabs + id,
                activeTab = if (background && current.activeTab != null) current.activeTab else id
            )
        }
        if (!background) {
            selectTab(id)
        } else if (panes.firstOrNull { it.id == targetPane }?.activeTab == id) {
            attachVersion++
        }
        persistSoon()
        return id
    }

    fun openNewPrivateTab() {
        val id = newTab("", isPrivate = true)
        selectTab(id)
    }

    fun activatePane(paneId: Int) {
        if (activePane == paneId) return
        val pane = panes.firstOrNull { it.id == paneId } ?: return
        val target = pane.activeTab ?: return
        selectTab(target)
    }

    fun selectTab(tabId: String) {
        val pane = panes.firstOrNull { it.tabs.contains(tabId) } ?: return
        if (pane.activeTab != null && pane.activeTab != tabId && pane.id == activePane) {
            sessionOf(pane.activeTab!!)?.onHidden()
        }
        panes = panes.map {
            if (it.id == pane.id) it.copy(activeTab = tabId) else it
        }
        activePane = pane.id
        val tab = tabs[tabId] ?: return
        if (tab.isPrivate) privateVisible = true else privateVisible = false
        omnibox = tab.url
        toolbarHidden = false
        findOpen = false
        ensureSession(tabId)
        runtimes[tabId]?.lastUsed = System.currentTimeMillis()
        attachVersion++
        if (settings.privateScreenProtection) {
            privateVisible = tab.isPrivate
        }
        if (split && !settings.playBothPanesAudio) {
            pauseOtherPaneAudio(pane.id)
        }
        persistSoon()
    }

    private fun pauseOtherPaneAudio(paneId: Int) {
        panes.filter { it.id != paneId }.forEach { other ->
            val id = other.activeTab ?: return@forEach
            sessionOf(id)?.evaluate(
                "try{document.querySelectorAll('audio,video').forEach(function(m){m.pause();});}catch(e){}"
            )
        }
    }

    fun closeTab(tabId: String) {
        val pane = panes.firstOrNull { it.tabs.contains(tabId) }
        val tab = tabs[tabId]
        if (tab != null) {
            closedTabs = (listOf(ClosedTab(tab.url, tab.title)) + closedTabs).take(25)
        }
        runtimes[tabId]?.let { runtime ->
            if (!runtime.isPrivate) {
                try {
                    val bundle = Bundle()
                    runtime.session?.saveState(bundle)
                    if (runtime.session != null) sessionStore.saveWebState(tabId, bundle)
                } catch (_: Throwable) {
                }
            }
            runtime.session?.destroy()
        }
        runtimes.remove(tabId)
        tabs.remove(tabId)
        blockedTabs.remove(tabId)
        if (pane != null) {
            val remaining = pane.tabs.filter { it != tabId }
            val nextActive = if (pane.activeTab == tabId) remaining.lastOrNull() else pane.activeTab
            panes = panes.map {
                if (it.id == pane.id) it.copy(tabs = remaining, activeTab = nextActive) else it
            }
            if (remaining.isEmpty()) {
                if (panes.size > 1) {
                    closePane(pane.id)
                } else {
                    newTab("", pane = pane.id)
                }
            } else if (nextActive != null) {
                selectTab(nextActive)
            }
        } else if (tabs.isEmpty()) {
            newTab("")
        }
        attachVersion++
        privateVisible = activeTab()?.isPrivate == true
        persistSoon()
    }

    fun closeOthers(tabId: String) {
        val pane = panes.firstOrNull { it.tabs.contains(tabId) } ?: return
        pane.tabs.filter { it != tabId }.forEach { closeTab(it) }
    }

    fun closeAllTabs(paneId: Int = activePane) {
        val pane = panes.firstOrNull { it.id == paneId } ?: return
        lastClosedBatch = pane.tabs.mapNotNull { tabs[it] }.map { ClosedTab(it.url, it.title) }
        if (lastClosedBatch.isNotEmpty()) {
            closedTabs = (lastClosedBatch + closedTabs).take(40)
            canUndoAll = true
        }
        pane.tabs.forEach { id ->
            runtimes[id]?.session?.destroy()
            runtimes.remove(id)
            tabs.remove(id)
        }
        panes = panes.map { if (it.id == paneId) it.copy(tabs = emptyList(), activeTab = null) else it }
        newTab("", pane = paneId)
        snackbar = "All tabs closed"
    }

    fun undoCloseAll() {
        if (lastClosedBatch.isEmpty()) return
        val batch = lastClosedBatch
        lastClosedBatch = emptyList()
        canUndoAll = false
        val pane = activePane
        batch.asReversed().forEach { closed ->
            if (closed.url.isNotBlank()) newTab(closed.url, pane = pane, background = true)
        }
        panes.firstOrNull { it.id == pane }?.activeTab?.let { selectTab(it) }
    }

    fun reopenClosed() {
        val last = closedTabs.firstOrNull() ?: return
        closedTabs = closedTabs.drop(1)
        if (last.url.isBlank()) newTab("", pane = activePane)
        else newTab(last.url, pane = activePane)
    }

    fun clearClosedTabs() {
        closedTabs = emptyList()
    }

    fun duplicateTab(tabId: String) {
        val tab = tabs[tabId] ?: return
        newTab(tab.url, isPrivate = tab.isPrivate, pane = paneOf(tabId), background = true, desktop = tab.desktopMode)
        toast("Tab duplicated")
    }

    fun togglePin(tabId: String) {
        updateTab(tabId) { it.copy(pinned = !it.pinned) }
        persistSoon()
    }

    fun toggleMute(tabId: String) {
        val tab = tabs[tabId] ?: return
        val muted = !tab.muted
        updateTab(tabId) { it.copy(muted = muted) }
        sessionOf(tabId)?.setMuted(muted)
    }

    fun togglePaneMute(paneId: Int = activePane) {
        val pane = panes.firstOrNull { it.id == paneId } ?: return
        val paneTabs = pane.tabs.mapNotNull { tabs[it] }
        if (paneTabs.isEmpty()) return
        val mute = !paneTabs.all { it.muted }
        paneTabs.forEach { tab ->
            updateTab(tab.id) { it.copy(muted = mute) }
            sessionOf(tab.id)?.setMuted(mute)
        }
        toast(if (mute) "Pane muted" else "Pane unmuted")
    }

    fun setGroup(tabId: String, groupId: Long?) {
        updateTab(tabId) { it.copy(groupId = groupId) }
        persistSoon()
    }

    fun createGroup(name: String, color: Int, tabId: String? = null) {
        uiScope.launch {
            val id = db.groups().insert(TabGroupEntity(name = name, color = color))
            if (tabId != null) setGroup(tabId, id)
        }
    }

    fun deleteGroup(groupId: Long) {
        uiScope.launch {
            tabs.keys.filter { tabs[it]?.groupId == groupId }.forEach { setGroup(it, null) }
            db.groups().delete(groupId)
        }
    }

    fun searchTabs(query: String) {
        tabSearch = query
    }

    fun updateTabSearch(value: String) {
        tabSearch = value
    }

    fun openSwitcher() {
        capturePreviews()
        switcherOpen = true
        menuOpen = false
    }

    fun closeSwitcher() {
        switcherOpen = false
        tabSearch = ""
    }

    tailrec fun reopenTab(tabId: String) {
        selectTab(tabId)
        closeSwitcher()
    }

    // ------------------------------------------------------------------ panes

    fun toggleSplit() {
        if (split) {
            collapseSplit()
            return
        }
        if (panes.size < 2) {
            panes = panes + PaneUi(1)
            newTab("", pane = 1, background = true)
        }
        split = true
        activePane = 0
        attachVersion++
        toast("Split screen on")
    }

    private fun collapseSplit() {
        val extra = panes.drop(1)
        extra.forEach { pane ->
            pane.tabs.forEach { id ->
                runtimes[id]?.session?.destroy()
                runtimes.remove(id)
                tabs.remove(id)
            }
        }
        panes = listOf(panes.first().let { it.copy(id = 0) })
        activePane = 0
        split = false
        attachVersion++
    }

    fun closePane(paneId: Int) {
        if (panes.size <= 1) return
        val pane = panes.firstOrNull { it.id == paneId } ?: return
        pane.tabs.forEach { id ->
            runtimes[id]?.session?.destroy()
            runtimes.remove(id)
            tabs.remove(id)
        }
        panes = panes.filter { it.id != paneId }.mapIndexed { index, p -> p.copy(id = index) }
        activePane = 0
        split = panes.size > 1
        panes.firstOrNull()?.activeTab?.let { selectTab(it) }
        attachVersion++
        persistSoon()
    }

    fun swapPanes() {
        if (panes.size < 2) return
        val first = panes[0]
        val second = panes[1]
        panes = listOf(
            second.copy(id = 0),
            first.copy(id = 1)
        ) + panes.drop(2)
        activePane = if (activePane == 0) 1 else 0
        panes.firstOrNull { it.id == activePane }?.activeTab?.let { selectTab(it) }
        attachVersion++
    }

    fun moveTabToOtherPane(tabId: String) {
        val current = panes.firstOrNull { it.tabs.contains(tabId) } ?: return
        if (!split) toggleSplit()
        val target = panes.firstOrNull { it.id != current.id } ?: return
        val tab = tabs[tabId] ?: return
        panes = panes.map {
            when (it.id) {
                current.id -> {
                    val remaining = it.tabs.filter { id -> id != tabId }
                    it.copy(tabs = remaining, activeTab = if (it.activeTab == tabId) remaining.lastOrNull() else it.activeTab)
                }
                target.id -> it.copy(tabs = it.tabs + tabId, activeTab = tabId)
                else -> it
            }
        }
        if (current.tabs.size <= 1) {
            newTab("", pane = current.id, background = true)
        }
        activePane = target.id
        attachVersion++
        toast("Moved to the other pane")
        persistSoon()
    }

    fun openInOtherPane(url: String) {
        if (!split) toggleSplit()
        val other = panes.firstOrNull { it.id != activePane } ?: return
        newTab(url, pane = other.id)
        toast("Opened in the other pane")
    }

    fun attachPane(paneId: Int, container: android.widget.FrameLayout) {
        val pane = panes.firstOrNull { it.id == paneId } ?: return
        val tabId = pane.activeTab ?: return
        val session = ensureSession(tabId) ?: return
        try {
            if (container.childCount == 1 && container.getChildAt(0) === session.view) {
                session.onShown()
                return
            }
            container.removeAllViews()
            (session.view.parent as? android.view.ViewGroup)?.removeView(session.view)
            container.addView(
                session.view,
                android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            session.onShown()
        } catch (_: Throwable) {
        }
    }

    // ------------------------------------------------------------- navigation

    fun navigate(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val target = Urls.toUrlOrSearch(text, settings.searchEngine, settings.customEngineTemplate)
        val external = Urls.parseExternal(target)
        if (external != null) {
            dialog = DialogState.External(activeTabId() ?: "", external.uri, external.fallbackUrl, external.label)
            return
        }
        val tabId = activeTabId() ?: newTab("")
        val session = ensureSession(tabId)
        if (session == null) {
            toast("Cannot open the page")
            return
        }
        if (Urls.isHttp(target) && settings.httpsOnly) {
            session.load(Urls.upgradeToHttps(target))
        } else {
            session.load(target)
        }
        updateTab(tabId) {
            it.copy(url = target, title = "", error = null, loading = true, security = Urls.securityOf(target))
        }
        omnibox = target
        suggestions = emptyList()
        toolbarHidden = false
        findOpen = false
        readerArticle = null
        readerTab = null
        if (::host.isInitialized) host.hideKeyboard()
    }

    fun navigateTo(url: String, newTab: Boolean = false, background: Boolean = false, isPrivate: Boolean = false) {
        if (newTab) {
            newTab(url, isPrivate = isPrivate, background = background)
        } else {
            navigate(url)
        }
    }

    fun openSuggestion(suggestion: Suggestion) {
        suggestions = emptyList()
        navigate(suggestion.url ?: suggestion.text)
    }

    fun refreshOmnibox() {
        omnibox = activeTab()?.url ?: ""
    }

    fun back() {
        activeSession()?.let { session ->
            if (session.canGoBack()) session.goBack()
        }
    }

    fun backHistory(): List<com.deehem.browser.core.HistoryLink> =
        activeSession()?.backHistory() ?: emptyList()

    fun forwardHistory(): List<com.deehem.browser.core.HistoryLink> =
        activeSession()?.forwardHistory() ?: emptyList()

    fun goToHistoryOffset(offset: Int) {
        activeSession()?.goToHistoryOffset(offset)
    }

    fun forward() {
        activeSession()?.let { session ->
            if (session.canGoForward()) session.goForward()
        }
    }

    fun reloadOrStop() {
        val tab = activeTab() ?: return
        val session = activeSession() ?: return
        if (tab.loading) session.stopLoading() else session.reload()
    }

    fun home() {
        val tabId = activeTabId() ?: return
        updateTab(tabId) { it.copy(url = "", title = "", error = null) }
        sessionOf(tabId)?.load("about:blank")
        omnibox = ""
        toolbarHidden = false
    }

    fun toggleDesktopMode(tabId: String) {
        val tab = tabs[tabId] ?: return
        val enabled = !tab.desktopMode
        updateTab(tabId) { it.copy(desktopMode = enabled) }
        sessionOf(tabId)?.setDesktopMode(enabled)
        if (tab.url.isNotBlank()) sessionOf(tabId)?.reload()
        toast(if (enabled) "Desktop site on" else "Desktop site off")
        persistSoon()
    }

    fun zoomBy(delta: Int) {
        val tabId = activeTabId() ?: return
        val tab = tabs[tabId] ?: return
        val zoom = (tab.zoom + delta).coerceIn(50, 200)
        updateTab(tabId) { it.copy(zoom = zoom) }
        sessionOf(tabId)?.setTextZoom(zoom)
        toast("Text size $zoom%")
    }

    fun setZoom(zoom: Int) {
        val tabId = activeTabId() ?: return
        val clamped = zoom.coerceIn(50, 200)
        updateTab(tabId) { it.copy(zoom = clamped) }
        sessionOf(tabId)?.setTextZoom(clamped)
    }

    // ---------------------------------------------------------------- dialogs

    fun dismissDialog() {
        val current = dialog
        dialog = null
        when (current) {
            is DialogState.Ssl -> {
                pendingSslHandler?.cancel()
                pendingSslHandler = null
            }
            is DialogState.HttpAuth -> {
                pendingAuthHandler?.cancel()
                pendingAuthHandler = null
            }
            is DialogState.Permission -> {
                pendingWebRequest?.deny()
                pendingWebRequest = null
            }
            is DialogState.Geolocation -> {
                pendingGeoCallback?.invoke(pendingGeoOrigin, false, false)
                pendingGeoCallback = null
            }
            is DialogState.Alert, is DialogState.Confirm -> {
                pendingJsResult?.cancel()
                pendingJsResult = null
            }
            is DialogState.Prompt -> {
                pendingJsResult?.cancel()
                pendingJsResult = null
            }
            is DialogState.SafeBrowsing -> {
                pendingSafeResponse?.backToSafety(true)
                pendingSafeResponse = null
            }
            else -> {
            }
        }
    }

    fun sslProceed() {
        pendingSslHandler?.proceed()
        pendingSslHandler = null
        dialog = null
    }

    fun sslCancel() {
        pendingSslHandler?.cancel()
        pendingSslHandler = null
        dialog = null
        back()
    }

    fun submitHttpAuth(username: String, password: String) {
        pendingAuthHandler?.proceed(username, password)
        pendingAuthHandler = null
        dialog = null
    }

    fun allowWebPermission() {
        val request = pendingWebRequest
        if (request == null) {
            dialog = null
            return
        }
        val missing = pendingNeededPermissions.filter {
            ContextCompat.checkSelfPermission(getApplication(), it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            request.grant(request.resources)
            pendingWebRequest = null
            dialog = null
        } else if (::host.isInitialized) {
            host.requestRuntimePermissions(missing.toTypedArray())
        } else {
            request.deny()
            pendingWebRequest = null
            dialog = null
        }
    }

    fun denyWebPermission() {
        pendingWebRequest?.deny()
        pendingWebRequest = null
        dialog = null
    }

    fun allowGeolocation() {
        val callback = pendingGeoCallback
        if (callback == null) {
            dialog = null
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            getApplication(), android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            callback.invoke(pendingGeoOrigin, true, false)
            pendingGeoCallback = null
            dialog = null
        } else if (::host.isInitialized) {
            host.requestRuntimePermissions(
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            callback.invoke(pendingGeoOrigin, false, false)
            pendingGeoCallback = null
            dialog = null
        }
    }

    fun onPermissionResult(granted: Boolean) {
        pendingWebRequest?.let { request ->
            if (granted) request.grant(request.resources) else request.deny()
            pendingWebRequest = null
            if (dialog is DialogState.Permission) dialog = null
        }
        pendingGeoCallback?.let { callback ->
            callback.invoke(pendingGeoOrigin, granted, false)
            pendingGeoCallback = null
            if (dialog is DialogState.Geolocation) dialog = null
        }
    }

    fun jsAlertOk() {
        pendingJsResult?.confirm()
        pendingJsResult = null
        dialog = null
    }

    fun jsConfirm(ok: Boolean) {
        if (ok) pendingJsResult?.confirm() else pendingJsResult?.cancel()
        pendingJsResult = null
        dialog = null
    }

    fun jsPromptSubmit(value: String) {
        (pendingJsResult as? JsPromptResult)?.confirm(value)
        pendingJsResult = null
        dialog = null
    }

    fun externalOpen() {
        val state = dialog as? DialogState.External ?: return
        dialog = null
        val handled = if (::host.isInitialized) {
            host.openExternalIntent(state.uri, state.fallback)
        } else {
            false
        }
        if (!handled) {
            if (!state.fallback.isNullOrBlank()) {
                navigate(state.fallback)
            } else {
                openSearchFor(state.uri)
            }
        }
    }

    fun externalSearch() {
        val state = dialog as? DialogState.External ?: return
        dialog = null
        openSearchFor(state.uri)
    }

    private fun openSearchFor(text: String) {
        navigate(Urls.searchUrl(text, settings.searchEngine, settings.customEngineTemplate))
    }

    fun safeBrowsingBack() {
        pendingSafeResponse?.backToSafety(true)
        pendingSafeResponse = null
        dialog = null
        back()
    }

    fun safeBrowsingProceed() {
        pendingSafeResponse?.proceed(true)
        pendingSafeResponse = null
        dialog = null
    }

    fun openCustomTabForAttempt() {
        val state = dialog as? DialogState.GoogleSignIn ?: return
        dialog = null
        val tab = tabs[state.tabId] ?: return
        if (::host.isInitialized) host.openCustomTab(tab.url)
    }

    // --------------------------------------------------------------- downloads

    fun confirmDownload() {
        val state = dialog as? DialogState.Download ?: return
        enqueueDownload(state.info)
        dialog = null
    }

    private fun enqueueDownload(info: DownloadRequestInfo) {
        val fileName = Urls.fileNameFrom(info.contentDisposition, info.url, info.mimeType)
        val headers = HashMap<String, String>()
        if (settings.doNotTrack) {
            headers["DNT"] = "1"
            headers["Sec-GPC"] = "1"
        }
        val dmId = downloads.enqueue(info, fileName, headers)
        if (dmId < 0) {
            toast("Could not start the download")
            return
        }
        uiScope.launch {
            db.downloads().insert(
                DownloadRow(
                    url = info.url,
                    fileName = fileName,
                    mime = info.mimeType ?: downloads.mimeFor(fileName),
                    size = info.contentLength,
                    status = "downloading",
                    dmId = dmId
                )
            )
            toast("Downloading $fileName")
        }
        requestNotifications()
    }

    private fun requestNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                getApplication(), "android.permission.POST_NOTIFICATIONS"
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && ::host.isInitialized) {
                host.requestNotificationsPermission()
            }
        }
    }

    private suspend fun pollDownloads() {
        val active = downloadRows.filter { it.status == "downloading" && it.dmId != null }
        if (active.isEmpty()) return
        active.forEach { row ->
            val status = withContext(Dispatchers.IO) { downloads.status(row.dmId ?: return@withContext null) }
                ?: return@forEach
            val progress = if (status.total > 0) {
                (status.downloaded.toFloat() / status.total.toFloat()).coerceIn(0f, 1f)
            } else 0f
            downloadProgress[row.id] = progress
            val newStatus = when (status.status) {
                DownloadManager.STATUS_SUCCESSFUL -> "completed"
                DownloadManager.STATUS_FAILED -> "failed"
                DownloadManager.STATUS_PAUSED -> "paused"
                else -> "downloading"
            }
            if (newStatus != row.status) {
                db.downloads().update(row.copy(status = newStatus, size = if (status.total > 0) status.total else row.size))
            }
        }
    }

    fun openDownloaded(row: DownloadRow) {
        val path = row.localPath
        val ok = when {
            row.dmId != null -> downloads.openDownload(row.dmId, row.mime)
            !path.isNullOrBlank() && path.startsWith("content://") -> openContentUri(path, row.mime)
            !path.isNullOrBlank() -> downloads.openFile(path, row.mime)
            else -> false
        }
        if (!ok) toast("No app can open this file")
    }

    private fun openContentUri(uriString: String, mime: String): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uriString), mime.ifBlank { "application/octet-stream" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getApplication<Application>().startActivity(intent)
        true
    } catch (_: Throwable) {
        false
    }

    fun pauseDownload(row: DownloadRow) {
        row.dmId?.let { downloads.cancel(it) }
        uiScope.launch { db.downloads().update(row.copy(status = "paused")) }
    }

    fun resumeDownload(row: DownloadRow) {
        val info = DownloadRequestInfo(
            url = row.url,
            userAgent = mobileUserAgent,
            contentDisposition = null,
            mimeType = row.mime,
            contentLength = row.size
        )
        val headers = HashMap<String, String>()
        if (settings.doNotTrack) {
            headers["DNT"] = "1"
            headers["Sec-GPC"] = "1"
        }
        val dmId = downloads.enqueue(info, row.fileName, headers)
        uiScope.launch {
            if (dmId > 0) {
                db.downloads().update(row.copy(status = "downloading", dmId = dmId))
            } else {
                toast("Could not resume the download")
            }
        }
    }

    fun cancelDownload(row: DownloadRow) {
        row.dmId?.let { downloads.cancel(it) }
        uiScope.launch { db.downloads().delete(row.id) }
    }

    fun retryDownload(row: DownloadRow) = resumeDownload(row)

    fun clearDownloadHistory() {
        uiScope.launch {
            db.downloads().clear()
            downloadProgress.clear()
        }
    }

    // ----------------------------------------------------------------- history

    fun loadHistory(query: String) {
        historyQuery = query
        uiScope.launch {
            history = if (query.isBlank()) {
                db.history().recentOnce(400)
            } else {
                db.history().search("%$query%")
            }
        }
    }

    fun deleteHistoryItem(id: Long) {
        uiScope.launch {
            db.history().deleteById(id)
            loadHistory(historyQuery)
            refreshMostVisited()
        }
    }

    fun deleteHistoryForHost(host: String) {
        uiScope.launch {
            history.filter { Urls.displayHost(it.url) == host }.forEach { db.history().deleteById(it.id) }
            loadHistory(historyQuery)
            refreshMostVisited()
        }
    }

    fun clearHistory() {
        uiScope.launch {
            db.history().clear()
            loadHistory("")
            refreshMostVisited()
            toast("History cleared")
        }
    }

    private suspend fun refreshMostVisited() {
        mostVisited = try {
            db.history().mostVisited(12)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    // --------------------------------------------------------------- bookmarks

    fun toggleBookmark() {
        val tab = activeTab() ?: return
        if (tab.url.isBlank()) {
            toast("Nothing to bookmark yet")
            return
        }
        val existing = bookmarkUrls.contains(tab.url)
        if (existing) removeBookmark(tab.url) else addBookmark(tab.url, tab.title)
    }

    fun addBookmark(url: String, title: String) {
        uiScope.launch {
            db.bookmarks().insert(
                BookmarkEntity(
                    url = url,
                    title = title.ifBlank { Urls.displayHost(url) },
                    createdAt = System.currentTimeMillis()
                )
            )
            toast("Bookmark added")
        }
    }

    fun removeBookmark(url: String) {
        uiScope.launch {
            db.bookmarks().deleteByUrl(url)
            toast("Bookmark removed")
        }
    }

    fun deleteBookmark(id: Long) {
        uiScope.launch { db.bookmarks().deleteById(id) }
    }

    fun isBookmarked(url: String): Boolean = bookmarkUrls.contains(url)

    fun togglePinned(id: Long, pinned: Boolean) {
        uiScope.launch { db.bookmarks().setPinned(id, pinned) }
    }

    fun moveBookmarkToFolder(id: Long, folderId: Long?) {
        uiScope.launch { db.bookmarks().moveToFolder(id, folderId) }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        uiScope.launch {
            db.folders().insert(FolderEntity(name = name.trim(), createdAt = System.currentTimeMillis()))
        }
    }

    fun deleteFolder(id: Long) {
        uiScope.launch {
            bookmarks.filter { it.folderId == id }.forEach { db.bookmarks().moveToFolder(it.id, null) }
            db.folders().delete(id)
        }
    }

    fun exportBookmarks(): String {
        val builder = StringBuilder()
        builder.append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        builder.append("<TITLE>Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
        bookmarks.forEach { bookmark ->
            val folder = folders.firstOrNull { it.id == bookmark.folderId }
            builder.append("    <DT><A HREF=\"${escapeHtml(bookmark.url)}\"")
            if (folder != null) builder.append(" TAGS=\"${escapeHtml(folder.name)}\"")
            builder.append(">${escapeHtml(bookmark.title)}</A>\n")
        }
        builder.append("</DL><p>\n")
        return builder.toString()
    }

    fun saveBookmarkExportToFile(): String? {
        return try {
            val dir = File(getApplication<Application>().getExternalFilesDir(null) ?: getApplication<Application>().filesDir, "exports")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "deebrowser-bookmarks.html")
            file.writeText(exportBookmarks())
            file.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    fun importBookmarks(uri: Uri) {
        uiScope.launch {
            val html = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                } catch (_: Throwable) {
                    null
                }
            }
            if (html == null) {
                toast("Could not read that file")
                return@launch
            }
            var count = 0
            val regex = Regex("<A\\s+[^>]*HREF\\s*=\\s*\"([^\"]+)\"[^>]*>([^<]*)</A>", RegexOption.IGNORE_CASE)
            regex.findAll(html).forEach { match ->
                val url = match.groupValues[1]
                val title = match.groupValues[2].ifBlank { Urls.displayHost(url) }
                if (!bookmarkUrls.contains(url)) {
                    db.bookmarks().insert(
                        BookmarkEntity(url = url, title = title, createdAt = System.currentTimeMillis())
                    )
                    count++
                }
            }
            toast("Imported $count bookmarks")
        }
    }

    // ------------------------------------------------------------------- find

    fun openFind() {
        findOpen = true
        val session = sessionOf(activeTabId() ?: return)
        if (findQuery.isNotBlank()) session?.findAll(findQuery)
    }

    fun closeFind() {
        findOpen = false
        findQuery = ""
        findActive = 0
        findTotal = 0
        sessionOf(activeTabId() ?: return)?.clearFind()
    }

    fun onFindQueryChanged(query: String) {
        findQuery = query
        sessionOf(activeTabId() ?: return)?.findAll(query)
    }

    fun findNext(forward: Boolean) {
        sessionOf(activeTabId() ?: return)?.findNext(forward)
    }

    // ----------------------------------------------------------------- reader

    fun openReader(tabId: String) {
        val tab = tabs[tabId] ?: return
        val session = ensureSession(tabId) ?: return
        uiScope.launch {
            val raw = evalJs(session, PageJs.extractReader())
            var article: ReaderArticle? = null
            if (!raw.isNullOrBlank()) {
                try {
                    val obj = JSONObject(raw)
                    val content = obj.optString("content")
                    if (content.isNotBlank()) {
                        article = ReaderArticle(
                            title = obj.optString("title").ifBlank { tab.displayTitle },
                            byline = obj.optString("byline"),
                            contentHtml = content,
                            url = tab.url
                        )
                    }
                } catch (_: Throwable) {
                }
            }
            if (article == null) {
                val text = evalJs(session, PageJs.pageText()) ?: ""
                if (text.isNotBlank()) {
                    val paragraphs = text.split(Regex("\\n{1,}"))
                        .map { it.trim() }
                        .filter { it.length > 40 }
                        .take(80)
                        .joinToString("\n") { "<p>${escapeHtml(it)}</p>" }
                    if (paragraphs.isNotBlank()) {
                        article = ReaderArticle(
                            title = tab.displayTitle,
                            byline = Urls.displayHost(tab.url),
                            contentHtml = paragraphs,
                            url = tab.url
                        )
                    }
                }
            }
            if (article == null) {
                toast("Reader mode isn't available on this page")
            } else {
                readerArticle = article
                readerTab = tabId
            }
        }
    }

    fun closeReader() {
        readerArticle = null
        readerTab = null
        stopSpeaking()
    }

    fun buildReaderHtml(article: ReaderArticle): String {
        val dark = when (settings.readerTheme) {
            "dark" -> true
            "sepia" -> false
            else -> settings.themeMode == "dark"
        }
        val background = when (settings.readerTheme) {
            "sepia" -> "#f6ecd9"
            "dark" -> "#121212"
            else -> if (dark) "#121212" else "#ffffff"
        }
        val foreground = when {
            settings.readerTheme == "sepia" -> "#3d2f1f"
            dark -> "#e6e6e6"
            else -> "#1a1a1a"
        }
        val font = settings.readerFontSize
        return """
            <!doctype html><html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              html,body { margin:0; padding:0; background:$background; color:$foreground; }
              body { font-family: Georgia, serif; font-size:${font}px; line-height:1.65; padding:18px 20px 64px; }
              h1 { font-size:${font + 12}px; line-height:1.25; margin: 8px 0 6px; }
              .byline { color:#888; font-size:${font - 4}px; margin-bottom:22px; font-family: sans-serif; }
              p { margin: 0 0 1.1em; }
              img, video, figure, table { max-width:100% !important; height:auto !important; }
              pre { white-space: pre-wrap; word-wrap: break-word; }
              a { color:#3b6ea5; }
              blockquote { border-left:3px solid #bbb; margin-left:0; padding-left:14px; color:#666; }
            </style></head><body>
            <h1>${escapeHtml(article.title)}</h1>
            ${if (article.byline.isBlank()) "" else "<div class=\"byline\">${escapeHtml(article.byline)}</div>"}
            ${article.contentHtml}
            </body></html>
        """.trimIndent()
    }

    fun readerText(article: ReaderArticle): String = try {
        Html.fromHtml(article.contentHtml, Html.FROM_HTML_MODE_LEGACY).toString()
    } catch (_: Throwable) {
        article.title
    }

    // -------------------------------------------------------------------- TTS

    private fun ensureTts(): TextToSpeech? {
        tts?.let { return it }
        val engine = TextToSpeech(getApplication()) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                try {
                    tts?.language = Locale.getDefault()
                    tts?.setSpeechRate(settings.voiceRate)
                } catch (_: Throwable) {
                }
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                uiScope.launch { speaking = true }
            }

            override fun onDone(utteranceId: String?) {
                uiScope.launch { speaking = false }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                uiScope.launch { speaking = false }
            }
        })
        tts = engine
        return engine
    }

    fun readAloud() {
        val article = readerArticle
        if (article != null && readerTab == activeTabId()) {
            speakText(readerText(article))
            return
        }
        val tab = activeTab() ?: return
        val session = ensureSession(tab.id) ?: return
        uiScope.launch {
            val text = evalJs(session, PageJs.pageText()) ?: ""
            if (text.isBlank()) toast("Nothing to read aloud on this page") else speakText(text)
        }
    }

    private fun speakText(text: String) {
        val engine = ensureTts() ?: return
        if (speaking) {
            engine.stop()
            speaking = false
            return
        }
        if (!ttsReady) {
            uiScope.launch {
                delay(400)
                if (ttsReady) speakText(text) else toast("Text to speech isn't ready yet")
            }
            return
        }
        val clean = text.replace(Regex("\\s+"), " ").trim().take(20000)
        if (clean.isEmpty()) return
        try {
            engine.setSpeechRate(settings.voiceRate)
            speaking = true
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "dee-" + System.currentTimeMillis())
        } catch (_: Throwable) {
            speaking = false
            toast("Could not start reading aloud")
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        speaking = false
    }

    // ------------------------------------------------------------------ misc

    fun showMenu(open: Boolean) {
        menuOpen = open
    }

    fun clearContextMenu(tabId: String) {
        updateTab(tabId) { it.copy(contextInfo = null) }
    }

    fun downloadUrl(url: String, mime: String? = null) {
        if (url.isBlank()) return
        dialog = DialogState.Download(
            activeTabId() ?: "",
            DownloadRequestInfo(url, mobileUserAgent, null, mime, -1)
        )
    }

    fun openGroupDialog(tabId: String) {
        groupDialogTab = tabId
    }

    fun closeGroupDialog() {
        groupDialogTab = null
    }

    fun openLinkFromPage(url: String, newTab: Boolean, background: Boolean, otherPane: Boolean) {
        when {
            otherPane -> openInOtherPane(url)
            newTab -> newTab(url, background = background, pane = activePane)
            else -> navigate(url)
        }
    }

    fun showSiteInfo(open: Boolean) {
        siteInfoOpen = open
    }

    fun currentOrigin(): String {
        val tab = activeTab() ?: return ""
        val host = Urls.host(tab.url)
        return if (host.isBlank()) "" else "${if (tab.url.startsWith("http://")) "http" else "https"}://$host"
    }

    fun openSiteSettings(origin: String) {
        siteOrigin = origin
        screen = Screen.SITE
        siteInfoOpen = false
    }

    fun setSiteBlockAds(value: Boolean?) {
        permissions.setSiteBlockAds(siteOrigin, value)
        siteSettingsVersion++
        reloadTabsForSite(siteOrigin)
    }

    fun setSiteJs(value: Boolean?) {
        permissions.setSiteJs(siteOrigin, value)
        siteSettingsVersion++
        reloadTabsForSite(siteOrigin)
    }

    fun setSiteDark(value: Boolean?) {
        permissions.setSiteDark(siteOrigin, value)
        siteSettingsVersion++
        reloadTabsForSite(siteOrigin)
    }

    fun revokeSite() {
        permissions.revokeAll(siteOrigin)
        siteSettingsVersion++
        reloadTabsForSite(siteOrigin)
        toast("Permissions revoked")
    }

    private fun reloadTabsForSite(origin: String) {
        val host = Urls.host(origin)
        tabs.values.filter { Urls.host(it.url) == host }.forEach { tab ->
            val runtime = runtimes[tab.id] ?: return@forEach
            runtime.session?.destroy()
            runtime.session = null
            updateTab(tab.id) { it.copy(error = null) }
            ensureSession(tab.id)
        }
        attachVersion++
    }

    fun shareCurrent() {
        val tab = activeTab() ?: return
        if (tab.url.isBlank()) return
        if (::host.isInitialized) host.shareUrl(tab.url, tab.displayTitle)
    }

    fun copyCurrent() {
        val tab = activeTab() ?: return
        if (tab.url.isBlank()) return
        if (::host.isInitialized) host.copyToClipboard(tab.url) else copyPlain(tab.url)
        toast("Link copied")
    }

    private fun copyPlain(text: String) {
        try {
            val manager = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText("URL", text))
        } catch (_: Throwable) {
        }
    }

    fun shareText(text: String) {
        if (::host.isInitialized) host.shareText(text)
    }

    fun copyText(text: String) {
        if (::host.isInitialized) host.copyToClipboard(text) else copyPlain(text)
        toast("Copied")
    }

    fun searchFor(text: String) {
        if (text.isBlank()) return
        navigate(Urls.searchUrl(text, settings.searchEngine, settings.customEngineTemplate))
    }

    fun exportBookmarksFile() {
        val path = saveBookmarkExportToFile()
        if (path == null) {
            toast("Could not export bookmarks")
            return
        }
        if (::host.isInitialized) host.shareFile(path, "text/html", "Dee Browser bookmarks")
    }

    fun addToHomeScreen() {
        val tab = activeTab() ?: return
        if (tab.url.isBlank()) return
        if (::host.isInitialized) host.addShortcut(tab.displayTitle, tab.url, tab.favicon)
    }

    fun printPage(saveAsPdf: Boolean) {
        val tab = activeTab() ?: return
        val session = activeSession() ?: return
        val adapter = session.printAdapter(tab.displayTitle.ifBlank { "Page" })
        if (adapter == null) {
            toast("Printing isn't available here")
            return
        }
        val jobName = if (saveAsPdf) "${tab.displayTitle.ifBlank { "Page" }}.pdf" else tab.displayTitle
        if (::host.isInitialized) host.printPage(adapter, jobName)
    }

    fun showQr() {
        val tab = activeTab() ?: return
        if (tab.url.isBlank()) return
        qrUrl = tab.url
    }

    fun hideQr() {
        qrUrl = null
    }

    fun enterPip() {
        if (::host.isInitialized) host.enterPip()
    }

    fun openDefaultAppsSettings() {
        if (::host.isInitialized) host.openDefaultAppsSettings()
    }

    fun openCustomTab() {
        val tab = activeTab() ?: return
        if (::host.isInitialized) host.openCustomTab(tab.url)
    }

    fun openScreen(target: Screen) {
        screen = target
        menuOpen = false
        siteInfoOpen = false
        if (target == Screen.HISTORY) loadHistory("")
    }

    fun closeScreen() {
        screen = Screen.BROWSER
    }

    fun showSnackbar(message: String) {
        snackbar = message
    }

    fun clearSnackbar() {
        snackbar = null
    }

    fun onVoiceResult(query: String) {
        voiceQuery = null
        if (query.isNotBlank()) navigate(query)
    }

    fun requestVoiceSearch() {
        if (::host.isInitialized) host.startVoiceSearch()
    }

    // --------------------------------------------------------------- data wipe

    fun clearBrowsingData(range: String) {
        uiScope.launch {
            val now = System.currentTimeMillis()
            val from = when (range) {
                "hour" -> now - 60 * 60 * 1000L
                "day" -> now - 24 * 60 * 60 * 1000L
                "week" -> now - 7 * 24 * 60 * 60 * 1000L
                else -> 0L
            }
            if (from == 0L) db.history().clear() else db.history().deleteRange(from, now)
            withContext(Dispatchers.IO) {
                try {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                    WebViewDatabase.getInstance(getApplication()).clearFormData()
                } catch (_: Throwable) {
                }
            }
            runtimes.values.forEach { runtime ->
                try {
                    runtime.session?.view?.clearCache(true)
                } catch (_: Throwable) {
                }
            }
            loadHistory("")
            refreshMostVisited()
            toast("Browsing data cleared")
        }
    }

    // ------------------------------------------------------------ suggestions

    fun requestSuggestions(query: String) {
        suggestionJob?.cancel()
        val text = query.trim()
        if (text.isEmpty()) {
            suggestions = emptyList()
            return
        }
        suggestionJob = uiScope.launch {
            delay(160)
            val local = localSuggestions(text)
            suggestions = local
            if (!settings.searchSuggestions) return@launch
            val remote = withContext(Dispatchers.IO) { fetchSuggestions(text) }
            val merged = (local + remote.map { Suggestion(it) })
                .distinctBy { it.text.lowercase() }
                .take(8)
            suggestions = merged
        }
    }

    private suspend fun localSuggestions(query: String): List<Suggestion> {
        val results = ArrayList<Suggestion>()
        try {
            if (bookmarkUrls.any { it.contains(query, true) }) {
                bookmarks.filter { it.url.contains(query, true) || it.title.contains(query, true) }
                    .take(3)
                    .forEach { results.add(Suggestion(it.title, it.url, false)) }
            }
            val found = db.history().search("%$query%").take(4)
            found.forEach { entry ->
                if (results.none { it.url == entry.url }) {
                    results.add(Suggestion(entry.title.ifBlank { entry.url }, entry.url, true))
                }
            }
        } catch (_: Throwable) {
        }
        if (Urls.looksLikeUrl(query)) {
            val url = Urls.toUrlOrSearch(query, settings.searchEngine, settings.customEngineTemplate)
            results.add(0, Suggestion(url, url, false))
        }
        return results.take(6)
    }

    private fun fetchSuggestions(query: String): List<String> {
        val engine = settings.searchEngine
        val template = engine.suggest ?: return emptyList()
        val encoded = try {
            java.net.URLEncoder.encode(query, "UTF-8")
        } catch (_: Throwable) {
            query.replace(" ", "+")
        }
        val connection = try {
            URL(template.replace("%s", encoded)).openConnection() as HttpURLConnection
        } catch (_: Throwable) {
            return emptyList()
        }
        return try {
            connection.connectTimeout = 2500
            connection.readTimeout = 2500
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", mobileUserAgent)
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseSuggestions(body)
        } catch (_: Throwable) {
            emptyList()
        } finally {
            try {
                connection.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun parseSuggestions(body: String): List<String> {
        val out = ArrayList<String>()
        try {
            val tokener = JSONTokener(body)
            val root = tokener.nextValue()
            when (root) {
                is JSONArray -> {
                    if (root.length() > 1 && root.opt(1) is JSONArray) {
                        val list = root.getJSONArray(1)
                        for (i in 0 until list.length()) {
                            val value = list.opt(i)
                            if (value is String) out.add(value)
                            else if (value is JSONObject) out.add(value.optString("phrase"))
                        }
                    } else {
                        for (i in 0 until root.length()) {
                            val value = root.opt(i)
                            if (value is String) out.add(value)
                            else if (value is JSONObject) out.add(value.optString("phrase"))
                        }
                    }
                }
                else -> {
                }
            }
        } catch (_: Throwable) {
        }
        return out.filter { it.isNotBlank() }.take(8)
    }

    // -------------------------------------------------------------- lifecycle

    fun onPause() {
        saveSession()
        runtimes.values.forEach { it.session?.pause() }
    }

    fun onResume() {
        runtimes.values.forEach { it.session?.resume() }
    }

    fun saveSessionNow() = saveSession()

    private var persistJob: Job? = null

    private fun persistSoon() {
        persistJob?.cancel()
        persistJob = uiScope.launch {
            delay(700)
            saveSession()
        }
    }

    private fun saveSession() {
        try {
            if (!settings.rememberTabs) {
                sessionStore.clear()
                return
            }
            val persistedPanes = panes.map { pane ->
                val tabsList = pane.tabs.mapNotNull { id ->
                    val tab = tabs[id] ?: return@mapNotNull null
                    if (tab.isPrivate) return@mapNotNull null
                    PersistedTab(
                        id = tab.id,
                        url = tab.url,
                        title = tab.title,
                        desktop = tab.desktopMode,
                        zoom = tab.zoom,
                        muted = tab.muted,
                        pinned = tab.pinned,
                        groupId = tab.groupId
                    )
                }
                val activeIndex = pane.activeTab?.let { pane.tabs.indexOf(it) } ?: 0
                PersistedPane(tabsList, activeIndex.coerceAtLeast(0))
            }
            sessionStore.saveSession(PersistedSession(persistedPanes, closedTabs))
            tabs.values.forEach { tab ->
                if (tab.isPrivate) return@forEach
                val runtime = runtimes[tab.id] ?: return@forEach
                val session = runtime.session ?: return@forEach
                try {
                    val bundle = Bundle()
                    session.saveState(bundle)
                    sessionStore.saveWebState(tab.id, bundle)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun handleNewIntent(url: String) {
        if (url.isBlank()) return
        if (url.startsWith("intent:", true)) {
            val external = Urls.parseExternal(url)
            if (external != null) {
                if (::host.isInitialized && host.openExternalIntent(url, external.fallbackUrl)) return
                if (!external.fallbackUrl.isNullOrBlank()) {
                    navigate(external.fallbackUrl)
                    return
                }
            }
        }
        navigate(url)
    }

    override fun onCleared() {
        try {
            saveSession()
        } catch (_: Throwable) {
        }
        runtimes.values.forEach { it.session?.destroy() }
        runtimes.clear()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        uiScope.cancel()
        appScope.launch {
            try {
                CookieManager.getInstance().flush()
            } catch (_: Throwable) {
            }
        }
        super.onCleared()
    }

    // ------------------------------------------------------------------ utils

    private suspend fun evalJs(session: EngineSession, js: String): String? =
        withTimeoutOrNull(6000) {
            suspendCancellableCoroutine { continuation ->
                session.evaluate(js) { value ->
                    continuation.resumeWith(Result.success(decodeJsString(value)))
                }
            }
        }

    private fun decodeJsString(value: String?): String? {
        if (value == null || value == "null") return null
        return try {
            val parsed = JSONTokener(value).nextValue()
            if (parsed is String) parsed else value
        } catch (_: Throwable) {
            null
        }
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun toast(message: String) {
        snackbar = message
        if (::host.isInitialized) host.toast(message)
    }

    companion object {
        const val REQUEST_CODE_PERMISSIONS = 501
    }
}
