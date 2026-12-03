package com.deehem.browser.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deehem.browser.model.SearchEngine

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("dee_settings", Context.MODE_PRIVATE)

    var themeMode by mutableStateOf(prefs.getString("theme_mode", "system") ?: "system")
        private set
    var blockAds by mutableStateOf(prefs.getBoolean("block_ads", true))
        private set
    var forceDarkPages by mutableStateOf(prefs.getBoolean("force_dark", false))
        private set
    var rememberTabs by mutableStateOf(prefs.getBoolean("remember_tabs", true))
        private set
    var syncScroll by mutableStateOf(prefs.getBoolean("sync_scroll", false))
        private set
    var playBothPanesAudio by mutableStateOf(prefs.getBoolean("both_panes_audio", false))
        private set
    var privateScreenProtection by mutableStateOf(prefs.getBoolean("private_secure", true))
        private set

    fun updateThemeMode(value: String) {
        themeMode = value
        prefs.edit().putString("theme_mode", value).apply()
    }

    fun updateBlockAds(value: Boolean) {
        blockAds = value
        prefs.edit().putBoolean("block_ads", value).apply()
    }

    fun updateForceDarkPages(value: Boolean) {
        forceDarkPages = value
        prefs.edit().putBoolean("force_dark", value).apply()
    }

    fun updateRememberTabs(value: Boolean) {
        rememberTabs = value
        prefs.edit().putBoolean("remember_tabs", value).apply()
    }

    fun updateSyncScroll(value: Boolean) {
        syncScroll = value
        prefs.edit().putBoolean("sync_scroll", value).apply()
    }

    fun updatePlayBothPanesAudio(value: Boolean) {
        playBothPanesAudio = value
        prefs.edit().putBoolean("both_panes_audio", value).apply()
    }

    fun updatePrivateScreenProtection(value: Boolean) {
        privateScreenProtection = value
        prefs.edit().putBoolean("private_secure", value).apply()
    }

    var searchEngineId: String
        get() = prefs.getString("engine", SearchEngine.GOOGLE.id) ?: SearchEngine.GOOGLE.id
        set(value) = prefs.edit().putString("engine", value).apply()

    val searchEngine: SearchEngine get() = SearchEngine.from(searchEngineId)

    var customEngineTemplate: String
        get() = prefs.getString("custom_engine", "https://www.google.com/search?q=%s")
            ?: "https://www.google.com/search?q=%s"
        set(value) = prefs.edit().putString("custom_engine", value).apply()

    var httpsOnly: Boolean
        get() = prefs.getBoolean("https_only", false)
        set(value) = prefs.edit().putBoolean("https_only", value).apply()

    var doNotTrack: Boolean
        get() = prefs.getBoolean("dnt", true)
        set(value) = prefs.edit().putBoolean("dnt", value).apply()

    var blockThirdPartyCookies: Boolean
        get() = prefs.getBoolean("third_party_cookies", false)
        set(value) = prefs.edit().putBoolean("third_party_cookies", value).apply()

    var blockPopups: Boolean
        get() = prefs.getBoolean("popups", true)
        set(value) = prefs.edit().putBoolean("popups", value).apply()

    var desktopByDefault: Boolean
        get() = prefs.getBoolean("desktop_default", false)
        set(value) = prefs.edit().putBoolean("desktop_default", value).apply()

    var textZoom: Int
        get() = prefs.getInt("text_zoom", 100)
        set(value) = prefs.edit().putInt("text_zoom", value.coerceIn(50, 250)).apply()

    var voiceRate: Float
        get() = prefs.getFloat("voice_rate", 1.0f)
        set(value) = prefs.edit().putFloat("voice_rate", value).apply()

    var speakArticles: Boolean
        get() = prefs.getBoolean("speak_articles", true)
        set(value) = prefs.edit().putBoolean("speak_articles", value).apply()

    var searchSuggestions: Boolean
        get() = prefs.getBoolean("suggestions", true)
        set(value) = prefs.edit().putBoolean("suggestions", value).apply()

    var readerFontSize: Int
        get() = prefs.getInt("reader_font", 18)
        set(value) = prefs.edit().putInt("reader_font", value.coerceIn(14, 30)).apply()

    var readerTheme: String
        get() = prefs.getString("reader_theme", "light") ?: "light"
        set(value) = prefs.edit().putString("reader_theme", value).apply()

    var lastHomeInput: String
        get() = prefs.getString("home_input", "") ?: ""
        set(value) = prefs.edit().putString("home_input", value).apply()
}
