package com.deehem.browser

import android.app.PictureInPictureParams
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintManager
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.deehem.browser.ui.ActivityHost
import com.deehem.browser.ui.BrowserRoot
import com.deehem.browser.ui.BrowserViewModel
import com.deehem.browser.ui.theme.DeeTheme
import java.io.File

class MainActivity : ComponentActivity(), ActivityHost {

    private val vm: BrowserViewModel by viewModels()

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result.isNotEmpty() && result.values.all { it }
            vm.onPermissionResult(granted)
        }

    private val notificationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val filePicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = fileCallback
            fileCallback = null
            if (callback == null) return@registerForActivityResult
            if (result.resultCode != RESULT_OK) {
                callback.onReceiveValue(null)
                return@registerForActivityResult
            }
            val data = result.data
            val uris = ArrayList<Uri>()
            val clip = data?.clipData
            if (clip != null) {
                for (index in 0 until clip.itemCount) uris.add(clip.getItemAt(index).uri)
            }
            val single = data?.data
            if (single != null && uris.isEmpty()) uris.add(single)
            callback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        }

    private val voiceLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val text = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) vm.onVoiceResult(text)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        vm.attachHost(this)

        setContent {
            val mode = vm.settings.themeMode
            val dark = when (mode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            LaunchedEffect(vm.privateVisible, vm.settings.privateScreenProtection) {
                if (vm.privateVisible && vm.settings.privateScreenProtection) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            DeeTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    BrowserRoot(
                        vm = vm,
                        onExitApp = { finish() },
                        isFullscreen = { fullscreenView != null },
                        exitFullscreen = { exitFullscreen() }
                    )
                }
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_WEB_SEARCH -> {
                val query = intent.getStringExtra(SearchManager.QUERY)
                if (!query.isNullOrBlank()) vm.navigate(query)
                return
            }
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) vm.navigate(text)
                return
            }
            else -> Unit
        }
        val data = intent.dataString
        if (!data.isNullOrBlank()) {
            if (data.startsWith("content://") || data.startsWith("file://")) {
                vm.navigate(data)
            } else {
                vm.handleNewIntent(data)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onPause() {
        super.onPause()
        vm.onPause()
    }

    override fun onDestroy() {
        try {
            exitFullscreen()
        } catch (_: Throwable) {
        }
        if (isFinishing) vm.saveSessionNow()
        super.onDestroy()
    }

    // ------------------------------------------------------------- ActivityHost

    override fun openFileChooser(callback: ValueCallback<Array<Uri>>) {
        fileCallback?.onReceiveValue(null)
        fileCallback = callback
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            filePicker.launch(Intent.createChooser(intent, "Choose a file"))
        } catch (t: Throwable) {
            fileCallback = null
            callback.onReceiveValue(null)
        }
    }

    override fun shareText(text: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            startActivity(Intent.createChooser(intent, "Share"))
        } catch (_: Throwable) {
        }
    }

    override fun shareUrl(url: String, title: String) {
        shareText(if (title.isBlank()) url else "$title\n$url")
    }

    override fun shareFile(path: String, mime: String, title: String) {
        try {
            val file = File(path)
            if (!file.exists()) {
                toast("File not found")
                return
            }
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime.ifBlank { "text/html" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share"))
        } catch (_: Throwable) {
            toast("Could not share the file")
        }
    }

    override fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun openCustomTab(url: String) {
        if (url.isBlank()) return
        try {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, Uri.parse(url))
        } catch (t: Throwable) {
            vm.navigate(url)
        }
    }

    override fun printPage(adapter: PrintDocumentAdapter?, jobName: String) {
        if (adapter == null) {
            toast("Printing isn't available")
            return
        }
        try {
            val manager = getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(jobName, adapter, PrintAttributes.Builder().build())
        } catch (_: Throwable) {
            toast("Could not open printing")
        }
    }

    override fun addShortcut(title: String, url: String, icon: Bitmap?) {
        try {
            val manager = getSystemService(ShortcutManager::class.java) ?: return
            if (!manager.isRequestPinShortcutSupported) {
                toast("Your launcher doesn't support shortcuts")
                return
            }
            val bitmap = icon ?: ContextCompat.getDrawable(this, R.drawable.ic_launcher_foreground)
                ?.toBitmap(128, 128)
            if (bitmap == null) return
            val shortcut = ShortcutInfo.Builder(this, "dee-" + url.hashCode())
                .setShortLabel(title.ifBlank { "Dee Browser" }.take(24))
                .setLongLabel(title.ifBlank { "Dee Browser" }.take(40))
                .setIcon(Icon.createWithBitmap(bitmap))
                .setIntent(
                    Intent(this, MainActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        data = Uri.parse(url)
                    }
                )
                .build()
            manager.requestPinShortcut(shortcut, null)
        } catch (_: Throwable) {
            toast("Could not add the shortcut")
        }
    }

    override fun enterPip() {
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } catch (_: Throwable) {
            toast("Picture-in-picture isn't available")
        }
    }

    override fun requestRuntimePermissions(permissions: Array<String>) {
        try {
            permissionLauncher.launch(permissions)
        } catch (_: Throwable) {
            vm.onPermissionResult(false)
        }
    }

    override fun requestNotificationsPermission() {
        try {
            notificationLauncher.launch("android.permission.POST_NOTIFICATIONS")
        } catch (_: Throwable) {
        }
    }

    override fun openDefaultAppsSettings() {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: Throwable) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            } catch (_: Throwable) {
            }
        }
    }

    override fun hideKeyboard() {
        try {
            currentFocus?.clearFocus()
            val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            manager.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        } catch (_: Throwable) {
        }
    }

    override fun openExternalIntent(rawUri: String, fallbackUrl: String?): Boolean {
        val intent = try {
            if (rawUri.startsWith("intent:")) {
                Intent.parseUri(rawUri, Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(rawUri))
            }
        } catch (_: Throwable) {
            null
        }
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
                return true
            } catch (_: Throwable) {
            }
        }
        if (!fallbackUrl.isNullOrBlank()) {
            vm.navigate(fallbackUrl)
            return true
        }
        return false
    }

    override fun showFullscreen(view: View?, callback: WebChromeClient.CustomViewCallback?) {
        if (view == null) {
            exitFullscreen()
            return
        }
        fullscreenCallback = callback
        if (fullscreenView != null) return
        try {
            val root = findViewById<FrameLayout>(android.R.id.content)
            fullscreenView = view
            root.addView(
                view,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } catch (_: Throwable) {
            fullscreenView = null
        }
    }

    private fun exitFullscreen() {
        val view = fullscreenView ?: return
        try {
            (view.parent as? ViewGroup)?.removeView(view)
        } catch (_: Throwable) {
        }
        fullscreenView = null
        try {
            fullscreenCallback?.onCustomViewHidden()
        } catch (_: Throwable) {
        }
        fullscreenCallback = null
        try {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowInsetsControllerCompat(window, window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        } catch (_: Throwable) {
        }
    }

    override fun copyToClipboard(text: String) {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("URL", text))
        } catch (_: Throwable) {
        }
    }

    override fun startVoiceSearch() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH
                )
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Search or say a website")
            }
            voiceLauncher.launch(intent)
        } catch (_: Throwable) {
            toast("Voice search isn't available")
        }
    }
}
