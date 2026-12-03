package com.deehem.browser.core

import android.content.Context
import android.net.Uri

/**
 * Host-suffix blocklist loaded from bundled assets. Requests are matched on the host name,
 * first-party and essential requests are always allowed.
 */
class ContentBlocker(context: Context) {

    private val suffixes = HashSet<String>()

    val cosmeticCss: String = """
        [id^="google_ads"], [id^="div-gpt-ad"], .ad-slot, .ad-banner, .adsbygoogle,
        [class*="advert"], [id*="advert"], .sponsored-post, [data-ad], [data-ad-slot],
        iframe[src*="doubleclick.net"], iframe[src*="googlesyndication.com"],
        ins.adsbygoogle, .ad-container, #ad, #ads, .ad-wrapper, .ad-placeholder {
            display: none !important; visibility: hidden !important; height: 0 !important;
        }
    """.trimIndent()

    private val essential = setOf(
        "googleapis.com", "gstatic.com", "google.com", "googleusercontent.com",
        "cloudflare.com", "cloudfront.net", "jsdelivr.net", "unpkg.com",
        "cdnjs.cloudflare.com", "bootstrapcdn.com", "fontawesome.com", "gravatar.com",
        "gvt1.com", "gvt2.com", "ytimg.com", "ggpht.com", "schema.org", "w3.org"
    )

    init {
        try {
            context.assets.open("blocklist.txt").bufferedReader().useLines { lines ->
                lines.forEach { raw ->
                    val line = raw.substringBefore('#').trim().lowercase()
                    if (line.isNotEmpty()) suffixes.add(line)
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun cleanHost(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withoutScheme = if (raw.contains("://")) {
            try { Uri.parse(raw).host ?: "" } catch (_: Throwable) { "" }
        } else {
            raw
        }
        return withoutScheme.substringBefore('/').substringBefore(':').trim().lowercase()
    }

    fun isFirstParty(requestHost: String, pageHost: String?): Boolean {
        val req = cleanHost(requestHost)
        val page = cleanHost(pageHost)
        if (req.isEmpty() || page.isEmpty()) return true
        return req == page || req.endsWith(".$page") || page.endsWith(".$req")
    }

    fun shouldBlock(url: String, pageUrl: String?, blockingEnabled: Boolean): Boolean {
        if (!blockingEnabled) return false
        val host = cleanHost(url)
        if (host.isEmpty()) return false
        val pageHost = cleanHost(pageUrl)
        if (isFirstParty(host, pageHost)) return false
        if (essential.any { host == it || host.endsWith(".$it") }) return false
        for (suffix in suffixes) {
            if (host == suffix || host.endsWith(".$suffix")) return true
        }
        return false
    }
}
