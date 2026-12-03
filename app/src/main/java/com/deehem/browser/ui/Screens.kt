package com.deehem.browser.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.deehem.browser.core.Urls
import com.deehem.browser.data.BookmarkEntity
import com.deehem.browser.data.DownloadRow
import com.deehem.browser.data.HistoryEntry
import com.deehem.browser.model.Screen
import com.deehem.browser.model.SearchEngine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
private fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        actions()
    }
}

@Composable
fun HistoryScreen(vm: BrowserViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenHeader("History", vm::closeScreen) {
            TextButton(onClick = { vm.clearHistory() }) { Text("Clear all") }
        }
        OutlinedTextField(
            value = vm.historyQuery,
            onValueChange = { vm.loadHistory(it) },
            singleLine = true,
            placeholder = { Text("Search history") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        )
        Spacer(Modifier.height(8.dp))
        if (vm.history.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No history yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            val grouped = vm.history.groupBy { dayLabel(it.visitedAt) }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                grouped.forEach { (day, entries) ->
                    item(key = "day-$day") {
                        Text(
                            day,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp)
                        )
                    }
                    items(entries, key = { it.id }) { entry ->
                        HistoryRow(vm, entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(vm: BrowserViewModel, entry: HistoryEntry) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { vm.navigate(entry.url) }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                entry.title.ifBlank { Urls.displayHost(entry.url) },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${Urls.displayHost(entry.url)} • ${timeLabel(entry.visitedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        IconButton(onClick = { vm.deleteHistoryItem(entry.id) }) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "Delete entry",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun DownloadsScreen(vm: BrowserViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenHeader("Downloads", vm::closeScreen) {
            TextButton(onClick = { vm.clearDownloadHistory() }) { Text("Clear") }
        }
        if (vm.downloadRows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing downloaded yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(vm.downloadRows, key = { it.id }) { row ->
                    DownloadItem(vm, row)
                }
            }
        }
    }
}

@Composable
private fun DownloadItem(vm: BrowserViewModel, row: DownloadRow) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(row.fileName, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(
                "${statusLabel(row.status)} • ${Urls.displayHost(row.url)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (row.status == "downloading") {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = (vm.downloadProgress[row.id] ?: 0f).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                when (row.status) {
                    "completed" -> {
                        TextButton(onClick = { vm.openDownloaded(row) }) { Text("Open") }
                        TextButton(onClick = { vm.cancelDownload(row) }) { Text("Remove") }
                    }
                    "downloading" -> {
                        TextButton(onClick = { vm.pauseDownload(row) }) { Text("Pause") }
                        TextButton(onClick = { vm.cancelDownload(row) }) { Text("Cancel") }
                    }
                    "paused" -> {
                        TextButton(onClick = { vm.resumeDownload(row) }) { Text("Resume") }
                        TextButton(onClick = { vm.cancelDownload(row) }) { Text("Cancel") }
                    }
                    else -> {
                        TextButton(onClick = { vm.retryDownload(row) }) { Text("Retry") }
                        TextButton(onClick = { vm.cancelDownload(row) }) { Text("Remove") }
                    }
                }
            }
        }
    }
}

@Composable
fun BookmarksScreen(vm: BrowserViewModel) {
    var selectedFolder by remember { mutableStateOf<Long?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importBookmarks(uri)
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenHeader("Bookmarks", vm::closeScreen) {
            TextButton(onClick = { vm.exportBookmarksFile() }) { Text("Export") }
            TextButton(onClick = { importLauncher.launch(arrayOf("text/html", "text/plain", "*/*")) }) {
                Text("Import")
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderChip("All", selectedFolder == null) { selectedFolder = null }
            vm.folders.forEach { folder ->
                FolderChip(folder.name, selectedFolder == folder.id) { selectedFolder = folder.id }
            }
            FolderChip("+ New folder", false) { showNewFolder = true }
            if (selectedFolder != null) {
                TextButton(onClick = { vm.deleteFolder(selectedFolder!!); selectedFolder = null }) {
                    Text("Delete folder")
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val list = vm.bookmarks.filter { selectedFolder == null || it.folderId == selectedFolder }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No bookmarks here yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 6.dp)) {
                items(list, key = { it.id }) { bookmark ->
                    BookmarkRow(vm, bookmark)
                }
            }
        }
    }

    if (showNewFolder) {
        AlertDialog(
            onDismissRequest = { showNewFolder = false },
            title = { Text("New folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    label = { Text("Folder name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.createFolder(folderName)
                    folderName = ""
                    showNewFolder = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolder = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FolderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun BookmarkRow(vm: BrowserViewModel, bookmark: BookmarkEntity) {
    var menuOpen by remember(bookmark.id) { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { vm.navigate(bookmark.url) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { vm.togglePinned(bookmark.id, !bookmark.pinned) }) {
            Icon(
                Icons.Filled.Star,
                contentDescription = if (bookmark.pinned) "Unpin" else "Pin",
                tint = if (bookmark.pinned) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                bookmark.title.ifBlank { Urls.displayHost(bookmark.url) },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                Urls.displayHost(bookmark.url),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Bookmark options")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                vm.folders.forEach { folder ->
                    DropdownMenuItem(
                        text = { Text("Move to ${folder.name}") },
                        onClick = {
                            vm.moveBookmarkToFolder(bookmark.id, folder.id)
                            menuOpen = false
                        }
                    )
                }
                if (bookmark.folderId != null) {
                    DropdownMenuItem(
                        text = { Text("Remove from folder") },
                        onClick = {
                            vm.moveBookmarkToFolder(bookmark.id, null)
                            menuOpen = false
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Delete bookmark") },
                    onClick = {
                        vm.deleteBookmark(bookmark.id)
                        menuOpen = false
                    }
                )
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: BrowserViewModel) {
    val settings = vm.settings
    var refresh by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val refreshTick = refresh
    var showClear by remember { mutableStateOf(false) }
    var template by remember { mutableStateOf(settings.customEngineTemplate) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenHeader("Settings", vm::closeScreen)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
            item { SectionLabel("Appearance") }
            item {
                ChoiceRow(
                    "Theme",
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                    settings.themeMode
                ) {
                    settings.updateThemeMode(it)
                    refresh++
                }
            }
            item {
                SettingSwitch(
                    "Darken web pages",
                    "Uses WebView's algorithmic dark mode where supported",
                    settings.forceDarkPages
                ) {
                    settings.updateForceDarkPages(it)
                    refresh++
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Reader text size", Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        settings.readerFontSize = (settings.readerFontSize - 2).coerceAtLeast(14)
                        refresh++
                    }) { Text("A-") }
                    Spacer(Modifier.width(8.dp))
                    Text("${settings.readerFontSize}px")
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = {
                        settings.readerFontSize = (settings.readerFontSize + 2).coerceAtMost(30)
                        refresh++
                    }) { Text("A+") }
                }
            }

            item { SectionLabel("Search") }
            item {
                ChoiceRow(
                    "Search engine",
                    SearchEngine.values().map { it.id to it.label },
                    settings.searchEngineId
                ) {
                    settings.searchEngineId = it
                    refresh++
                }
            }
            if (settings.searchEngineId == SearchEngine.CUSTOM.id) {
                item {
                    OutlinedTextField(
                        value = template,
                        onValueChange = {
                            template = it
                            settings.customEngineTemplate = it
                        },
                        singleLine = true,
                        label = { Text("Search URL (%s is the query)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                SettingSwitch(
                    "Search suggestions",
                    "Fetch suggestions while typing",
                    settings.searchSuggestions
                ) {
                    settings.searchSuggestions = it
                    refresh++
                }
            }

            item { SectionLabel("Privacy and security") }
            item {
                SettingSwitch(
                    "Block ads and trackers",
                    "Uses the bundled blocklist on every site",
                    settings.blockAds
                ) {
                    settings.updateBlockAds(it)
                    refresh++
                }
            }
            item {
                SettingSwitch("Always use HTTPS", "Upgrade typed addresses to HTTPS", settings.httpsOnly) {
                    settings.httpsOnly = it
                    refresh++
                }
            }
            item {
                SettingSwitch(
                    "Send Do Not Track",
                    "Adds DNT and GPC headers to page loads",
                    settings.doNotTrack
                ) {
                    settings.doNotTrack = it
                    refresh++
                }
            }
            item {
                SettingSwitch(
                    "Block third-party cookies",
                    "",
                    settings.blockThirdPartyCookies
                ) {
                    settings.blockThirdPartyCookies = it
                    refresh++
                }
            }
            item {
                SettingSwitch("Block pop-ups", "Only scripted pop-ups, not tap links", settings.blockPopups) {
                    settings.blockPopups = it
                    refresh++
                }
            }
            item {
                SettingSwitch(
                    "Hide private tabs when switching apps",
                    "Adds FLAG_SECURE while a private tab is open",
                    settings.privateScreenProtection
                ) {
                    settings.updatePrivateScreenProtection(it)
                    refresh++
                }
            }
            item {
                SettingSwitch("Request desktop site by default", "", settings.desktopByDefault) {
                    settings.desktopByDefault = it
                    refresh++
                }
            }
            item {
                SettingSwitch("Sync scrolling in split screen", "", settings.syncScroll) {
                    settings.updateSyncScroll(it)
                    refresh++
                }
            }
            item {
                SettingSwitch(
                    "Play audio from both panes",
                    "Off keeps only the active pane audible",
                    settings.playBothPanesAudio
                ) {
                    settings.updatePlayBothPanesAudio(it)
                    refresh++
                }
            }
            item {
                SettingSwitch("Reopen tabs on start", "", settings.rememberTabs) {
                    settings.updateRememberTabs(it)
                    refresh++
                }
            }

            item { SectionLabel("Data") }
            item {
                TextButton(onClick = { showClear = true }) { Text("Clear browsing data") }
            }
            item {
                TextButton(onClick = { vm.openDefaultAppsSettings() }) {
                    Text("Set Dee Browser as default browser")
                }
            }

            item { SectionLabel("Site permissions") }
            val sites = vm.permissions.knownSites()
            if (sites.isEmpty()) {
                item {
                    Text(
                        "No sites have stored permissions yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(sites) { site ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(Urls.displayHost(site), Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = { vm.openSiteSettings(site) }) { Text("Manage") }
                    }
                }
            }

            item { SectionLabel("About") }
            item {
                TextButton(onClick = { vm.openScreen(Screen.ABOUT) }) {
                    Text("About Dee Browser")
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("Clear browsing data") },
            text = {
                Column {
                    Text("Choose how much history to remove. Cookies and cache are cleared too.")
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "hour" to "Last hour",
                        "day" to "Last 24 hours",
                        "week" to "Last 7 days",
                        "all" to "Everything"
                    ).forEach { (range, label) ->
                        TextButton(onClick = {
                            vm.clearBrowsingData(range)
                            showClear = false
                        }) { Text(label) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (value, label) ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (value == selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { onSelect(value) }
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (value == selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AboutScreen(vm: BrowserViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenHeader("About", vm::closeScreen)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text("Dee Browser", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Version 1.0.0",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "A fast, private Android browser built with Kotlin and Jetpack Compose. " +
                    "It runs on the system WebView, so pages render with the same engine " +
                    "your device already keeps updated.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(18.dp))
            Text("Built in features", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Split screen with two independent panes",
                "Unlimited tabs, groups, pinned tabs and previews",
                "Private tabs with an isolated WebView profile",
                "Ad and tracker blocking",
                "Reader mode, find in page and read aloud",
                "Downloads with the system DownloadManager",
                "History, bookmarks, folders, import and export",
                "Print, save as PDF, share, QR codes and home screen shortcuts"
            ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            Spacer(Modifier.height(18.dp))
            Text("Privacy", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "History and bookmarks stay on this device. Private tabs are never written " +
                    "to history, and their cookies are cleared when they close. Dee Browser has " +
                    "no account, no analytics and no remote sync.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Some sites (for example Google sign-in) block embedded browsers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
fun SiteSettingsScreen(vm: BrowserViewModel) {
    val origin = vm.siteOrigin
    val siteVersion = vm.siteSettingsVersion
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenHeader("Site settings", vm::closeScreen)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                Urls.displayHost(origin),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                origin,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            TriState(
                "Block ads and trackers",
                vm.permissions.siteBlockAds(origin)
            ) { value -> vm.setSiteBlockAds(value) }
            TriState(
                "JavaScript",
                vm.permissions.siteJs(origin)
            ) { value -> vm.setSiteJs(value) }
            TriState(
                "Darken this site",
                vm.permissions.siteDark(origin)
            ) { value -> vm.setSiteDark(value) }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text(
                "Revoking clears stored permissions and reloads this site.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { vm.revokeSite() }) { Text("Revoke permissions") }
        }
    }
}

@Composable
private fun TriState(title: String, value: Boolean?, onChange: (Boolean?) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = value == null, onClick = { onChange(null) })
            Text("Use global setting", Modifier.clickable { onChange(null) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = value == true, onClick = { onChange(true) })
            Text("Allow", Modifier.clickable { onChange(true) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = value == false, onClick = { onChange(false) })
            Text("Block", Modifier.clickable { onChange(false) })
        }
    }
}

private fun dayLabel(time: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = time }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val yesterday = now.clone() as Calendar
    yesterday.add(Calendar.DAY_OF_YEAR, -1)
    val isYesterday = yesterday.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return when {
        sameDay -> "Today"
        isYesterday -> "Yesterday"
        else -> SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date(time))
    }
}

private fun timeLabel(time: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

private fun statusLabel(status: String): String = when (status) {
    "downloading" -> "Downloading"
    "completed" -> "Completed"
    "paused" -> "Paused"
    "failed" -> "Failed"
    else -> status
}
