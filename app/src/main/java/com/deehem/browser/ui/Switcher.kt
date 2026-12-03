package com.deehem.browser.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import com.deehem.browser.model.TabUi
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TabSwitcherOverlay(vm: BrowserViewModel) {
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
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Tabs (${vm.tabCount()})",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.newTab("", pane = vm.activePane) }) { Text("New tab") }
                TextButton(onClick = { vm.closeAllTabs() }) { Text("Close all") }
                TextButton(onClick = { vm.closeSwitcher() }) { Text("Done") }
            }
            OutlinedTextField(
                value = vm.tabSearch,
                onValueChange = { vm.updateTabSearch(it) },
                singleLine = true,
                placeholder = { Text("Search tabs") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )
            Spacer(Modifier.height(8.dp))

            val query = vm.tabSearch
            val filtered = vm.allTabs().filter { tab ->
                query.isBlank() ||
                    tab.displayTitle.contains(query, true) ||
                    tab.url.contains(query, true)
            }

            if (filtered.isEmpty()) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("No tabs match that search", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { tab ->
                        TabCard(vm, tab)
                    }
                }
            }

            if (vm.closedTabs.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { vm.reopenClosed() }) { Text("Reopen closed tab") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { vm.clearClosedTabs() }) { Text("Clear list") }
                }
            }
        }
    }
    vm.groupDialogTab?.let { GroupDialog(vm) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabCard(vm: BrowserViewModel, tab: TabUi) {
    var offset by remember(tab.id) { mutableFloatStateOf(0f) }
    var menuOpen by remember(tab.id) { mutableStateOf(false) }
    val previewVersion = vm.previewVersion
    val preview = vm.thumbnail(tab.id)
    val active = vm.activeTabId() == tab.id
    val group = tab.groupId?.let { id -> vm.groups.firstOrNull { it.id == id } }

    Box(
        Modifier
            .offset { IntOffset(offset.roundToInt(), 0) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta -> offset += delta },
                onDragStopped = {
                    if (abs(offset) > 240f) vm.closeTab(tab.id) else offset = 0f
                }
            )
            .combinedClickable(
                onClick = { vm.reopenTab(tab.id) },
                onLongClick = { menuOpen = true }
            )
    ) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (active) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .then(
                    if (active) Modifier.border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(12.dp)
                    ) else Modifier
                )
        ) {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(122.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (preview != null) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                tab.displayTitle.trim().firstOrNull()?.uppercase() ?: "?",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (tab.isPrivate) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "Private tab",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(16.dp)
                        )
                    }
                    if (tab.pinned) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .size(16.dp)
                        )
                    }
                    if (group != null) {
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(5.dp)
                                .background(Color(group.color))
                        )
                    }
                }
                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Text(
                        tab.displayTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        tab.url.ifBlank { "New tab" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (group != null) {
                        Text(
                            group.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(group.color)
                        )
                    }
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Close") },
                onClick = { vm.closeTab(tab.id); menuOpen = false }
            )
            DropdownMenuItem(
                text = { Text("Close other tabs") },
                onClick = { vm.closeOthers(tab.id); menuOpen = false }
            )
            DropdownMenuItem(
                text = { Text("Duplicate") },
                onClick = { vm.duplicateTab(tab.id); menuOpen = false }
            )
            DropdownMenuItem(
                text = { Text(if (tab.pinned) "Unpin tab" else "Pin tab") },
                onClick = { vm.togglePin(tab.id); menuOpen = false }
            )
            DropdownMenuItem(
                text = { Text("Move to other pane") },
                onClick = { vm.moveTabToOtherPane(tab.id); menuOpen = false }
            )
            DropdownMenuItem(
                text = { Text("Add to group") },
                onClick = { vm.openGroupDialog(tab.id); menuOpen = false }
            )
            if (tab.groupId != null) {
                DropdownMenuItem(
                    text = { Text("Remove from group") },
                    onClick = { vm.setGroup(tab.id, null); menuOpen = false }
                )
            }
        }
    }
}

@Composable
private fun GroupDialog(vm: BrowserViewModel) {
    val tabId = vm.groupDialogTab ?: return
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { vm.closeGroupDialog() },
        title = { Text("Tab group") },
        text = {
            Column {
                if (vm.groups.isEmpty()) {
                    Text(
                        "No groups yet. Create one below.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    vm.groups.forEach { group ->
                        TextButton(onClick = {
                            vm.setGroup(tabId, group.id)
                            vm.closeGroupDialog()
                        }) {
                            Box(
                                Modifier
                                    .size(12.dp)
                                    .background(Color(group.color), RoundedCornerShape(3.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(group.name)
                        }
                    }
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("New group name") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isNotBlank()) {
                    vm.createGroup(name.trim(), 0xFF1A5FB4.toInt(), tabId)
                }
                vm.closeGroupDialog()
            }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = { vm.closeGroupDialog() }) { Text("Cancel") }
        }
    )
}

