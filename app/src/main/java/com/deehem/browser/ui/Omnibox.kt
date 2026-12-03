package com.deehem.browser.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deehem.browser.core.HistoryLink
import com.deehem.browser.core.Urls
import com.deehem.browser.model.Security
import com.deehem.browser.model.TabUi

@Composable
fun BrowserToolbar(vm: BrowserViewModel, paneId: Int) {
    val tab = vm.tab(vm.panes.firstOrNull { it.id == paneId }?.activeTab)
    val isActivePane = vm.activePane == paneId
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryNavButton(
                icon = Icons.Filled.ArrowBack,
                description = "Back",
                enabled = tab?.canGoBack == true,
                onClick = {
                    vm.activatePane(paneId)
                    vm.back()
                },
                loadHistory = { if (isActivePane) vm.backHistory() else emptyList() },
                onPick = { offset ->
                    vm.activatePane(paneId)
                    vm.goToHistoryOffset(offset)
                }
            )
            if (tab?.canGoForward == true) {
                HistoryNavButton(
                    icon = Icons.Filled.ArrowForward,
                    description = "Forward",
                    enabled = true,
                    onClick = {
                        vm.activatePane(paneId)
                        vm.forward()
                    },
                    loadHistory = { if (isActivePane) vm.forwardHistory() else emptyList() },
                    onPick = { offset ->
                        vm.activatePane(paneId)
                        vm.goToHistoryOffset(offset)
                    }
                )
            }
            OmniboxField(vm, paneId, tab, Modifier.weight(1f))
            IconButton(onClick = {
                vm.activatePane(paneId)
                vm.reloadOrStop()
            }) {
                Icon(
                    if (tab?.loading == true) Icons.Filled.Close else Icons.Filled.Refresh,
                    contentDescription = if (tab?.loading == true) "Stop" else "Reload"
                )
            }
            TextButton(onClick = { vm.openSwitcher() }) {
                Text("${vm.tabCount()}", style = MaterialTheme.typography.labelLarge)
            }
            Box {
                IconButton(onClick = {
                    vm.activatePane(paneId)
                    if (!isActivePane) vm.showMenu(true) else menuExpanded = true
                }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Menu")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    BrowserMenu(vm, tab) { menuExpanded = false }
                }
            }
        }
        if (tab?.loading == true) {
            LinearProgressIndicator(
                progress = (tab.progress.coerceIn(0, 100)) / 100f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }
    }
}

@Composable
fun OmniboxField(
    vm: BrowserViewModel,
    paneId: Int,
    tab: TabUi?,
    modifier: Modifier
) {
    val focusManager = LocalFocusManager.current
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var focused by remember { mutableStateOf(false) }
    val display = tab?.url?.takeIf { it.isNotBlank() } ?: ""

    LaunchedEffect(display, tab?.id) {
        if (!focused) value = TextFieldValue(display, TextRange(display.length))
    }
    LaunchedEffect(tab?.id) {
        focused = false
    }

    Box(modifier) {
        TextField(
            value = value,
            onValueChange = {
                value = it
                vm.requestSuggestions(it.text)
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            placeholder = { Text("Search or type a URL") },
            leadingIcon = {
                IconButton(onClick = {
                    vm.activatePane(paneId)
                    vm.showSiteInfo(true)
                }) {
                    Icon(
                        imageVector = when (tab?.security) {
                            Security.SECURE -> Icons.Filled.Lock
                            Security.INSECURE -> Icons.Filled.Warning
                            else -> Icons.Filled.Search
                        },
                        contentDescription = "Site information",
                        tint = if (tab?.security == Security.INSECURE) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (value.text.isNotEmpty()) {
                        IconButton(onClick = {
                            value = TextFieldValue()
                            vm.requestSuggestions("")
                        }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Clear",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            },
            shape = RoundedCornerShape(24.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(
                onGo = {
                    val text = value.text
                    if (text.isNotBlank()) {
                        vm.activatePane(paneId)
                        vm.navigate(text)
                    }
                    focused = false
                    focusManager.clearFocus()
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused) {
                        vm.activatePane(paneId)
                        vm.requestSuggestions(value.text.ifBlank { display })
                    } else {
                        vm.requestSuggestions("")
                    }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var lastTime = 0L
                        var lastPosition = androidx.compose.ui.geometry.Offset.Zero
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val down = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                            val now = System.currentTimeMillis()
                            val distance = (down.position - lastPosition).getDistance()
                            if (now - lastTime < 320 && distance < 52f) {
                                val text = value.text
                                value = value.copy(selection = TextRange(0, text.length))
                                lastTime = 0
                            } else {
                                lastTime = now
                                lastPosition = down.position
                            }
                        }
                    }
                }
        )
        DropdownMenu(
            expanded = focused && vm.suggestions.isNotEmpty(),
            onDismissRequest = { vm.requestSuggestions("") },
            modifier = Modifier.fillMaxWidth(0.94f)
        ) {
            vm.suggestions.forEach { suggestion ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                suggestion.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (suggestion.url != null && suggestion.url != suggestion.text) {
                                Text(
                                    suggestion.url,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    onClick = {
                        vm.openSuggestion(suggestion)
                        value = TextFieldValue(suggestion.url ?: suggestion.text)
                        focused = false
                        focusManager.clearFocus()
                    }
                )
            }
        }
    }
}

@Composable
private fun BrowserMenu(vm: BrowserViewModel, tab: TabUi?, close: () -> Unit) {
    val bookmarked = tab != null && vm.isBookmarked(tab.url)
    val hasUrl = !tab?.url.isNullOrBlank()
    MenuItem("New tab") { vm.newTab(""); close() }
    MenuItem("New private tab") { vm.openNewPrivateTab(); close() }
    MenuItem(if (vm.split) "Close split screen" else "Split screen") { vm.toggleSplit(); close() }
    if (vm.split) {
        MenuItem("Move tab to other pane") { tab?.id?.let { vm.moveTabToOtherPane(it) }; close() }
        MenuItem("Swap panes") { vm.swapPanes(); close() }
    }
    HorizontalDivider()
    if (hasUrl) {
        MenuItem(if (bookmarked) "Remove bookmark" else "Add bookmark") {
            vm.toggleBookmark()
            close()
        }
    }
    MenuItem("Bookmarks") { vm.openScreen(com.deehem.browser.model.Screen.BOOKMARKS); close() }
    MenuItem("History") { vm.openScreen(com.deehem.browser.model.Screen.HISTORY); close() }
    MenuItem("Downloads") { vm.openScreen(com.deehem.browser.model.Screen.DOWNLOADS); close() }
    HorizontalDivider()
    MenuItem("Find in page") { vm.openFind(); close() }
    if (hasUrl) {
        MenuItem("Reader mode") { tab?.id?.let { vm.openReader(it) }; close() }
        MenuItem(if (vm.speaking) "Stop reading aloud" else "Read aloud") {
            if (vm.speaking) vm.stopSpeaking() else vm.readAloud()
            close()
        }
        MenuItem(if (tab?.desktopMode == true) "Request mobile site" else "Request desktop site") {
            tab?.id?.let { vm.toggleDesktopMode(it) }
            close()
        }
        MenuItem("Zoom in") { vm.zoomBy(10); close() }
        MenuItem("Zoom out") { vm.zoomBy(-10); close() }
        MenuItem("Reset zoom") { vm.setZoom(100); close() }
        HorizontalDivider()
        MenuItem("Share") { vm.shareCurrent(); close() }
        MenuItem("Copy link") { vm.copyCurrent(); close() }
        MenuItem("QR code") { vm.showQr(); close() }
        MenuItem("Add to home screen") { vm.addToHomeScreen(); close() }
        MenuItem("Picture-in-picture") { vm.enterPip(); close() }
        MenuItem("Print") { vm.printPage(false); close() }
        MenuItem("Save as PDF") { vm.printPage(true); close() }
        MenuItem("Open in other pane") { tab?.url?.let { vm.openInOtherPane(it) }; close() }
        MenuItem("Open in secure window") { vm.openCustomTab(); close() }
        HorizontalDivider()
    }
    if (tab != null) {
        MenuItem(if (tab.pinned) "Unpin tab" else "Pin tab") { vm.togglePin(tab.id); close() }
        MenuItem(if (tab.muted) "Unmute tab" else "Mute tab") { vm.toggleMute(tab.id); close() }
        MenuItem("Mute this pane") { vm.togglePaneMute(); close() }
        MenuItem("Duplicate tab") { vm.duplicateTab(tab.id); close() }
        MenuItem("Close tab") { vm.closeTab(tab.id); close() }
        HorizontalDivider()
    }
    MenuItem("Settings") { vm.openScreen(com.deehem.browser.model.Screen.SETTINGS); close() }
    MenuItem("Default browser") { vm.openDefaultAppsSettings(); close() }
    MenuItem("About Dee Browser") { vm.openScreen(com.deehem.browser.model.Screen.ABOUT); close() }
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, onClick = onClick)
}

@Composable
fun FindBar(vm: BrowserViewModel) {
    Surface(tonalElevation = 4.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = vm.findQuery,
                onValueChange = { vm.onFindQueryChanged(it) },
                singleLine = true,
                placeholder = { Text("Find in page") },
                textStyle = MaterialTheme.typography.bodySmall,
                shape = RoundedCornerShape(18.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (vm.findTotal == 0) "0/0" else "${vm.findActive}/${vm.findTotal}",
                style = MaterialTheme.typography.labelMedium
            )
            IconButton(onClick = { vm.findNext(false) }) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match")
            }
            IconButton(onClick = { vm.findNext(true) }) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match")
            }
            IconButton(onClick = { vm.closeFind() }) {
                Icon(Icons.Filled.Close, contentDescription = "Close find bar")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryNavButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    loadHistory: () -> List<HistoryLink>,
    onPick: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(46.dp)
                .combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = { expanded = true }
                )
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = description,
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val items = loadHistory()
            if (items.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No history") },
                    onClick = { expanded = false }
                )
            } else {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    item.title.ifBlank { Urls.displayHost(item.url) },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    Urls.displayHost(item.url),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        onClick = {
                            onPick(item.offset)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TabStrip(vm: BrowserViewModel, paneId: Int) {
    val tabs = vm.tabsForPane(paneId)
    val active = vm.panes.firstOrNull { it.id == paneId }?.activeTab
    LazyRow(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(tabs, key = { it.id }) { tab ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (tab.id == active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .widthIn(max = 190.dp)
                    .height(34.dp)
            ) {
                Row(
                    Modifier
                        .padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (tab.pinned) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        tab.displayTitle,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = 140.dp)
                    )
                    IconButton(
                        onClick = { vm.closeTab(tab.id) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close tab",
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
        item {
            IconButton(
                onClick = { vm.newTab("", pane = paneId) },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New tab", modifier = Modifier.size(18.dp))
            }
        }
    }
}
