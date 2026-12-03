package com.deehem.browser.core

import android.content.Context

/** Per-site permission grants and overrides, all revocable. */
class PermissionStore(context: Context) {

    private val prefs = context.getSharedPreferences("dee_sites", Context.MODE_PRIVATE)

    private fun key(origin: String, kind: String) = "$kind:${origin.lowercase()}"

    fun isGranted(origin: String, resource: String): Boolean =
        prefs.getBoolean(key(origin, "grant_$resource"), false)

    fun grant(origin: String, resource: String) {
        prefs.edit().putBoolean(key(origin, "grant_$resource"), true).apply()
        rememberSite(origin)
    }

    fun deny(origin: String, resource: String) {
        prefs.edit().putBoolean(key(origin, "grant_$resource"), false).apply()
        rememberSite(origin)
    }

    fun siteBlockAds(origin: String): Boolean? =
        if (prefs.contains(key(origin, "block_ads")))
            prefs.getBoolean(key(origin, "block_ads"), true) else null

    fun setSiteBlockAds(origin: String, value: Boolean?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key(origin, "block_ads"))
        else editor.putBoolean(key(origin, "block_ads"), value)
        editor.apply()
        rememberSite(origin)
    }

    fun siteJs(origin: String): Boolean? =
        if (prefs.contains(key(origin, "js"))) prefs.getBoolean(key(origin, "js"), true) else null

    fun setSiteJs(origin: String, value: Boolean?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key(origin, "js"))
        else editor.putBoolean(key(origin, "js"), value)
        editor.apply()
        rememberSite(origin)
    }

    fun siteDark(origin: String): Boolean? =
        if (prefs.contains(key(origin, "dark"))) prefs.getBoolean(key(origin, "dark"), true) else null

    fun setSiteDark(origin: String, value: Boolean?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key(origin, "dark"))
        else editor.putBoolean(key(origin, "dark"), value)
        editor.apply()
        rememberSite(origin)
    }

    fun revokeAll(origin: String) {
        val lower = origin.lowercase()
        val editor = prefs.edit()
        prefs.all.keys.filter { it.endsWith(":$lower") }.forEach { editor.remove(it) }
        editor.apply()
        val sites = prefs.getStringSet("sites", emptySet())?.toMutableSet() ?: mutableSetOf()
        sites.remove(lower)
        prefs.edit().putStringSet("sites", sites).apply()
    }

    fun knownSites(): List<String> =
        prefs.getStringSet("sites", emptySet())?.sorted() ?: emptyList()

    private fun rememberSite(origin: String) {
        val sites = prefs.getStringSet("sites", emptySet())?.toMutableSet() ?: mutableSetOf()
        sites.add(origin.lowercase())
        prefs.edit().putStringSet("sites", sites).apply()
    }
}
