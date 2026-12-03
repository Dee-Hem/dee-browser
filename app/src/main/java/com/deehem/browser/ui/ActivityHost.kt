package com.deehem.browser.ui

import android.graphics.Bitmap
import android.net.Uri
import android.print.PrintDocumentAdapter
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient

/** Everything the ViewModel needs from the Activity. Implemented by MainActivity. */
interface ActivityHost {
    fun openFileChooser(callback: ValueCallback<Array<Uri>>)
    fun shareText(text: String)
    fun shareUrl(url: String, title: String)
    fun shareFile(path: String, mime: String, title: String)
    fun toast(message: String)
    fun openCustomTab(url: String)
    fun printPage(adapter: PrintDocumentAdapter?, jobName: String)
    fun addShortcut(title: String, url: String, icon: Bitmap?)
    fun enterPip()
    fun requestRuntimePermissions(permissions: Array<String>)
    fun requestNotificationsPermission()
    fun openDefaultAppsSettings()
    fun hideKeyboard()
    fun openExternalIntent(rawUri: String, fallbackUrl: String?): Boolean
    fun showFullscreen(view: View?, callback: WebChromeClient.CustomViewCallback?)
    fun copyToClipboard(text: String)
    fun startVoiceSearch()
}
