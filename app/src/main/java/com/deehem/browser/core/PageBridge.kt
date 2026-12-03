package com.deehem.browser.core

import android.util.Base64
import android.webkit.JavascriptInterface
import com.deehem.browser.model.ContextInfo
import org.json.JSONObject

interface PageEvents {
    fun onContextMenu(info: ContextInfo)
    fun onBlob(name: String, mime: String, bytes: ByteArray)
    fun onScroll(dy: Float)
    fun onGoogleBlocked()
    fun onBlobError()
}

/** Token-checked bridge exposed to the page as `window.Dee`. */
class PageBridge(private val token: String, private val events: PageEvents) {

    @JavascriptInterface
    fun onContext(t: String, json: String) {
        if (t != token) return
        try {
            val obj = JSONObject(json)
            val info = ContextInfo(
                linkUrl = obj.optStringOrNull("linkUrl"),
                imageUrl = obj.optStringOrNull("imageUrl"),
                anchorText = obj.optStringOrNull("anchorText"),
                selection = obj.optStringOrNull("selection"),
                title = obj.optStringOrNull("title")
            )
            if (info.linkUrl == null && info.imageUrl == null &&
                info.selection.isNullOrBlank()
            ) {
                return
            }
            events.onContextMenu(info)
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun onBlob(t: String, name: String, mime: String, base64: String) {
        if (t != token) return
        try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isNotEmpty()) events.onBlob(name, mime, bytes)
        } catch (_: Throwable) {
            events.onBlobError()
        }
    }

    @JavascriptInterface
    fun onBlobError(t: String) {
        if (t != token) return
        events.onBlobError()
    }

    @JavascriptInterface
    fun onScroll(t: String, dy: Float) {
        if (t != token) return
        events.onScroll(dy)
    }

    @JavascriptInterface
    fun onGoogleBlocked(t: String) {
        if (t != token) return
        events.onGoogleBlocked()
    }
}

private fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = optString(key, "")
    return value.ifBlank { null }
}
