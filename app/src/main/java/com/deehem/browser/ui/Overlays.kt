package com.deehem.browser.ui

import android.graphics.Bitmap
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.deehem.browser.core.Urls
import com.deehem.browser.model.Security
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun SiteInfoSheet(vm: BrowserViewModel) {
    val tab = vm.activeTab() ?: return
    val origin = vm.currentOrigin()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable { vm.showSiteInfo(false) }
    ) {
        Surface(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (tab.security == Security.SECURE) Icons.Filled.Lock else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (tab.security == Security.SECURE) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        Urls.displayHost(tab.url).ifBlank { "Dee Browser" },
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { vm.showSiteInfo(false) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }
                Text(
                    when (tab.security) {
                        Security.SECURE -> "Connection is secure (HTTPS)"
                        Security.INSECURE -> "Connection is not secure (HTTP)"
                        Security.INTERNAL -> "Local or internal page"
                        Security.NONE -> "No page loaded"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (tab.security == Security.INSECURE) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    tab.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                InfoRow("Trackers blocked on this page", tab.blockedCount.toString())
                InfoRow("Desktop site", if (tab.desktopMode) "On" else "Off")
                InfoRow("Text size", "${tab.zoom}%")
                if (tab.groupId != null) {
                    val group = vm.groups.firstOrNull { it.id == tab.groupId }
                    InfoRow("Tab group", group?.name ?: "Group")
                }
                Spacer(Modifier.height(8.dp))
                if (origin.isNotBlank()) {
                    TextButton(
                        onClick = { vm.openSiteSettings(origin) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Site settings for ${Urls.displayHost(origin)}") }
                }
                TextButton(
                    onClick = {
                        vm.copyCurrent()
                        vm.showSiteInfo(false)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Copy link") }
                TextButton(
                    onClick = { vm.addToHomeScreen() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Add to home screen") }
                TextButton(
                    onClick = { vm.openCustomTab() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Open in secure window") }
                if (tab.googleBlocked) {
                    TextButton(
                        onClick = { vm.openCustomTab() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Google sign-in blocked — open secure window") }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun QrOverlay(vm: BrowserViewModel) {
    val url = vm.qrUrl ?: return
    val bitmap = remember(url) { generateQr(url) }
    AlertDialog(
        onDismissRequest = { vm.hideQr() },
        title = { Text("QR code") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR code for this page",
                        modifier = Modifier.size(230.dp)
                    )
                } else {
                    Text("Could not generate a QR code")
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    url,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        confirmButton = { TextButton(onClick = { vm.hideQr() }) { Text("Close") } }
    )
}

private fun generateQr(text: String): Bitmap? = try {
    val size = 512
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bitmap.setPixel(
                x,
                y,
                if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            )
        }
    }
    bitmap
} catch (_: Throwable) {
    null
}

@Composable
fun ReaderOverlay(vm: BrowserViewModel) {
    val article = vm.readerArticle ?: return
    val context = LocalContext.current
    var fontSize by remember { mutableIntStateOf(vm.settings.readerFontSize) }
    var theme by remember { mutableStateOf(vm.settings.readerTheme) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.setSupportZoom(true)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            try {
                webView.destroy()
            } catch (_: Throwable) {
            }
        }
    }
    val html = remember(article, fontSize, theme) {
        vm.settings.readerFontSize = fontSize
        vm.settings.readerTheme = theme
        vm.buildReaderHtml(article)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.closeReader() }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Close reader")
                }
                Text(
                    "Reader",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    theme = when (theme) {
                        "light" -> "sepia"
                        "sepia" -> "dark"
                        else -> "light"
                    }
                }) { Text(theme.replaceFirstChar { it.uppercase() }) }
                TextButton(onClick = { fontSize = (fontSize - 2).coerceAtLeast(14) }) {
                    Text("A-")
                }
                TextButton(onClick = { fontSize = (fontSize + 2).coerceAtMost(30) }) {
                    Text("A+")
                }
                IconButton(onClick = {
                    if (vm.speaking) vm.stopSpeaking() else vm.readAloud()
                }) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Read aloud")
                }
                IconButton(onClick = { vm.shareText(article.url) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Share article")
                }
            }
            AndroidView(
                factory = { webView },
                update = { it.loadDataWithBaseURL(article.url, html, "text/html", "utf-8", null) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun ContextMenuOverlay(vm: BrowserViewModel) {
    val tab = vm.activeTab() ?: return
    val info = tab.contextInfo ?: return
    val tabId = tab.id

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f))
            .clickable { vm.clearContextMenu(tabId) }
    ) {
        Surface(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 10.dp)
            ) {
                val link = info.linkUrl
                if (!link.isNullOrBlank()) {
                    val label = info.anchorText?.takeIf { it.isNotBlank() }?.let {
                        "Open \"${it.take(34)}\""
                    } ?: "Open link"
                    MenuAction(label) {
                        vm.clearContextMenu(tabId)
                        vm.openLinkFromPage(link, false, false, false)
                    }
                    MenuAction("Open in new tab") {
                        vm.clearContextMenu(tabId)
                        vm.openLinkFromPage(link, true, false, false)
                    }
                    MenuAction("Open in background tab") {
                        vm.clearContextMenu(tabId)
                        vm.openLinkFromPage(link, true, true, false)
                    }
                    MenuAction("Open in other pane") {
                        vm.clearContextMenu(tabId)
                        vm.openLinkFromPage(link, false, false, true)
                    }
                    MenuAction("Copy link address") {
                        vm.copyText(link)
                        vm.clearContextMenu(tabId)
                    }
                    MenuAction("Share link") {
                        vm.shareText(link)
                        vm.clearContextMenu(tabId)
                    }
                    MenuAction("Download link") {
                        vm.downloadUrl(link)
                        vm.clearContextMenu(tabId)
                    }
                    HorizontalDivider()
                }
                val image = info.imageUrl
                if (!image.isNullOrBlank()) {
                    MenuAction("Open image in new tab") {
                        vm.clearContextMenu(tabId)
                        vm.newTab(image)
                    }
                    MenuAction("Download image") {
                        vm.downloadUrl(image, "image/*")
                        vm.clearContextMenu(tabId)
                    }
                    MenuAction("Copy image address") {
                        vm.copyText(image)
                        vm.clearContextMenu(tabId)
                    }
                    HorizontalDivider()
                }
                if (!info.selection.isNullOrBlank()) {
                    MenuAction("Search the web for \"${info.selection.take(28)}\"") {
                        vm.searchFor(info.selection)
                        vm.clearContextMenu(tabId)
                    }
                    MenuAction("Copy text") {
                        vm.copyText(info.selection)
                        vm.clearContextMenu(tabId)
                    }
                    MenuAction("Share text") {
                        vm.shareText(info.selection)
                        vm.clearContextMenu(tabId)
                    }
                    HorizontalDivider()
                }
                MenuAction("Copy page address") {
                    vm.copyCurrent()
                    vm.clearContextMenu(tabId)
                }
                MenuAction("Cancel") { vm.clearContextMenu(tabId) }
            }
        }
    }
}

@Composable
private fun MenuAction(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 13.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
