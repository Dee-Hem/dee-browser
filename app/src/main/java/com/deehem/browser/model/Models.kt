package com.deehem.browser.model

import android.graphics.Bitmap

enum class SearchEngine(
    val id: String,
    val label: String,
    val template: String,
    val suggest: String?
) {
    GOOGLE(
        "google", "Google",
        "https://www.google.com/search?q=%s",
        "https://suggestqueries.google.com/complete/search?client=firefox&hl=en&q=%s"
    ),
    DUCKDUCKGO(
        "duckduckgo", "DuckDuckGo",
        "https://duckduckgo.com/?q=%s",
        "https://duckduckgo.com/ac/?q=%s&type=list"
    ),
    BING(
        "bing", "Bing",
        "https://www.bing.com/search?q=%s",
        "https://api.bing.com/osjson.aspx?query=%s"
    ),
    ECOSIA(
        "ecosia", "Ecosia",
        "https://www.ecosia.org/search?q=%s",
        null
    ),
    STARTPAGE(
        "startpage", "Startpage",
        "https://www.startpage.com/sp/search?query=%s",
        null
    ),
    CUSTOM("custom", "Custom", "", null);

    companion object {
        fun from(id: String?): SearchEngine = values().firstOrNull { it.id == id } ?: GOOGLE
    }
}

enum class Security { NONE, SECURE, INSECURE, INTERNAL }

data class PageError(
    val title: String,
    val message: String,
    val code: Int,
    val url: String
)

data class ReaderArticle(
    val title: String,
    val byline: String,
    val contentHtml: String,
    val url: String
)

data class ContextInfo(
    val linkUrl: String? = null,
    val imageUrl: String? = null,
    val anchorText: String? = null,
    val selection: String? = null,
    val title: String? = null
)

data class DownloadRequestInfo(
    val url: String,
    val userAgent: String?,
    val contentDisposition: String?,
    val mimeType: String?,
    val contentLength: Long
)

data class ClosedTab(val url: String, val title: String, val closedAt: Long = System.currentTimeMillis())

data class TabUi(
    val id: String,
    val isPrivate: Boolean = false,
    val url: String = "",
    val title: String = "",
    val favicon: Bitmap? = null,
    val progress: Int = 0,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val desktopMode: Boolean = false,
    val error: PageError? = null,
    val groupId: Long? = null,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val zoom: Int = 100,
    val security: Security = Security.NONE,
    val blockedCount: Int = 0,
    val readerAvailable: Boolean = false,
    val readerActive: Boolean = false,
    val googleBlocked: Boolean = false,
    val contextInfo: ContextInfo? = null
) {
    val displayTitle: String get() = if (title.isNotBlank()) title else url.ifBlank { "New tab" }
}

data class PaneUi(
    val id: Int,
    val tabs: List<String> = emptyList(),
    val activeTab: String? = null
)

enum class Screen { BROWSER, HISTORY, DOWNLOADS, BOOKMARKS, SETTINGS, ABOUT, SITE }

sealed interface DialogState {
    data class Ssl(val tabId: String, val host: String, val error: String) : DialogState
    data class HttpAuth(val tabId: String, val host: String, val realm: String) : DialogState
    data class Permission(val tabId: String, val origin: String, val resources: List<String>) : DialogState
    data class Geolocation(val tabId: String, val origin: String) : DialogState
    data class Alert(val tabId: String, val message: String) : DialogState
    data class Confirm(val tabId: String, val message: String) : DialogState
    data class Prompt(val tabId: String, val message: String, val default: String) : DialogState
    data class Download(val tabId: String, val info: DownloadRequestInfo) : DialogState
    data class External(val tabId: String, val uri: String, val fallback: String?, val label: String) : DialogState
    data class SafeBrowsing(val tabId: String, val url: String, val threat: String) : DialogState
    data class GoogleSignIn(val tabId: String) : DialogState
}

data class Suggestion(val text: String, val url: String? = null, val fromHistory: Boolean = false)
