package com.deehem.browser.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebSettings
import com.deehem.browser.model.SearchEngine
import com.deehem.browser.model.Security
import java.net.URLEncoder

data class ExternalTarget(val uri: String, val fallbackUrl: String?, val label: String)

object Urls {

    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

    fun chromeVersion(context: Context): String {
        val ua = try {
            WebSettings.getDefaultUserAgent(context)
        } catch (_: Throwable) {
            ""
        }
        val match = Regex("Chrome/([0-9.]+)").find(ua)
        return match?.groupValues?.getOrNull(1) ?: "120.0.0.0"
    }

    /** Chrome-like mobile UA rebuilt from the real WebView version, without "; wv" or "Version/x.x". */
    fun mobileUserAgent(context: Context): String {
        val chrome = chromeVersion(context)
        val model = android.os.Build.MODEL ?: "Android"
        val release = android.os.Build.VERSION.RELEASE ?: "14"
        return "Mozilla/5.0 (Linux; Android $release; $model) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$chrome Mobile Safari/537.36"
    }

    fun desktopUserAgent(context: Context): String {
        val chrome = chromeVersion(context)
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$chrome Safari/537.36"
    }

    fun searchUrl(query: String, engine: SearchEngine, customTemplate: String): String {
        val encoded = try {
            URLEncoder.encode(query, "UTF-8")
        } catch (_: Throwable) {
            query.replace(" ", "+")
        }
        val template = if (engine == SearchEngine.CUSTOM) {
            if (customTemplate.contains("%s")) customTemplate
            else "https://www.google.com/search?q=%s"
        } else engine.template
        return template.replace("%s", encoded)
    }

    fun looksLikeUrl(input: String): Boolean {
        val text = input.trim()
        if (text.isEmpty() || text.contains(" ")) return false
        if (text.startsWith("localhost") || text.startsWith("127.0.0.1")) return true
        if (Regex("^[0-9]{1,3}(\\.[0-9]{1,3}){3}(:[0-9]+)?(/.*)?$").matches(text)) return true
        // Host with a dot and a plausible TLD, optional port/path.
        return Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?)+(:[0-9]+)?([/?#].*)?$").matches(text)
    }

    fun toUrlOrSearch(input: String, engine: SearchEngine, customTemplate: String): String {
        val text = input.trim()
        if (text.isEmpty()) return ""
        if (text.startsWith("about:", true) || text.startsWith("file:", true) ||
            text.startsWith("content:", true) || text.startsWith("data:", true) ||
            text.startsWith("javascript:", true) || text.startsWith("intent:", true)
        ) {
            return text
        }
        if (text.startsWith("http://", true) || text.startsWith("https://", true)) return text
        if (schemeRegex.containsMatchIn(text) && !Regex("^[a-zA-Z0-9]+\\.[a-zA-Z]{2,}:").containsMatchIn(text)) {
            return text
        }
        if (looksLikeUrl(text)) {
            return if (text.startsWith("localhost") || text.startsWith("127.0.0.1")) "http://$text" else "https://$text"
        }
        return searchUrl(text, engine, customTemplate)
    }

    fun host(url: String): String = try {
        Uri.parse(url).host ?: ""
    } catch (_: Throwable) {
        ""
    }

    fun displayHost(url: String): String {
        val u = try {
            Uri.parse(url)
        } catch (_: Throwable) {
            return url
        }
        val host = u.host ?: return url
        return if (u.port > 0) "$host:${u.port}" else host
    }

    fun securityOf(url: String): Security = when {
        url.startsWith("https://", true) -> Security.SECURE
        url.startsWith("http://", true) -> Security.INSECURE
        url.startsWith("file://", true) || url.startsWith("content://", true) -> Security.INTERNAL
        url.isBlank() -> Security.NONE
        else -> Security.INTERNAL
    }

    fun isHttp(url: String): Boolean =
        url.startsWith("http://", true) || url.startsWith("https://", true)

    fun upgradeToHttps(url: String): String {
        if (!url.startsWith("http://", true)) return url
        val host = host(url)
        if (host == "localhost" || host == "127.0.0.1" || host.endsWith(".local")) return url
        return "https://" + url.substring("http://".length)
    }

    fun parseExternal(raw: String): ExternalTarget? {
        if (raw.startsWith("intent:", true)) {
            return try {
                val intent = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
                val fallback = intent.getStringExtra("browser_fallback_url")
                val label = intent.data?.scheme ?: "app"
                ExternalTarget(raw, fallback, label)
            } catch (_: Throwable) {
                null
            }
        }
        if (!schemeRegex.containsMatchIn(raw)) return null
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true) ||
            raw.startsWith("about:", true) || raw.startsWith("file:", true) ||
            raw.startsWith("content:", true) || raw.startsWith("data:", true) ||
            raw.startsWith("javascript:", true) || raw.startsWith("blob:", true)
        ) {
            return null
        }
        val scheme = raw.substringBefore(":", "").lowercase()
        if (scheme.isEmpty()) return null
        return ExternalTarget(raw, null, scheme)
    }

    fun fileNameFrom(contentDisposition: String?, url: String, mime: String?): String {
        val fromHeader = contentDisposition?.let { header ->
            val star = Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)
            if (star != null) {
                try {
                    java.net.URLDecoder.decode(star.groupValues[1].trim().trim('"'), "UTF-8")
                } catch (_: Throwable) {
                    null
                }
            } else {
                val plain = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(header)
                plain?.groupValues?.getOrNull(1)?.trim()
            }
        }
        val candidate = fromHeader?.takeIf { it.isNotBlank() }
            ?: url.substringAfterLast('/').substringBefore('?').takeIf { it.isNotBlank() }
            ?: "download"
        val cleaned = candidate.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120)
        val extension = when {
            cleaned.contains('.') -> ""
            mime == "application/pdf" -> ".pdf"
            mime == "image/jpeg" -> ".jpg"
            mime == "image/png" -> ".png"
            mime?.startsWith("text/html") == true -> ".html"
            mime?.startsWith("text/") == true -> ".txt"
            mime == "application/zip" -> ".zip"
            else -> ".bin"
        }
        return cleaned + extension
    }
}
