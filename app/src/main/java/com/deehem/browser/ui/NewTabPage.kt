package com.deehem.browser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deehem.browser.core.Urls

@Composable
fun NewTabPage(vm: BrowserViewModel, paneId: Int) {
    val tab = vm.tab(vm.panes.firstOrNull { it.id == paneId }?.activeTab)
    var query by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val scroll = rememberScrollState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp, vertical = 22.dp)
    ) {
        Text(
            "Dee Browser",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            if (tab?.isPrivate == true) "Private browsing — nothing is saved."
            else "Search the web or pick up where you left off.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                vm.requestSuggestions(it)
            },
            singleLine = true,
            placeholder = { Text("Search or type a URL") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(
                onGo = {
                    if (query.isNotBlank()) {
                        vm.navigate(query)
                        query = ""
                        focusManager.clearFocus()
                    }
                }
            )
        )

        val pinned = vm.bookmarks.filter { it.pinned }.take(8)
        if (pinned.isNotEmpty()) {
            SectionTitle("Pinned")
            SpeedDial(pinned.map { it.url to it.title }) { vm.navigate(it) }
        }

        if (vm.mostVisited.isNotEmpty()) {
            SectionTitle("Most visited")
            SpeedDial(vm.mostVisited.take(8).map { it.url to it.title.ifBlank { hostOf(it.url) } }) {
                vm.navigate(it)
            }
        }

        if (vm.bookmarks.isNotEmpty()) {
            SectionTitle("Recent bookmarks")
            vm.bookmarks.take(6).forEach { bookmark ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.navigate(bookmark.url) }
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            bookmark.title.ifBlank { hostOf(bookmark.url) },
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            hostOf(bookmark.url),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (vm.closedTabs.isNotEmpty()) {
            SectionTitle("Recently closed")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(vm.closedTabs.take(10)) { closed ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .width(150.dp)
                            .clickable {
                                if (closed.url.isBlank()) vm.newTab("", pane = paneId)
                                else vm.navigateTo(closed.url)
                            }
                    ) {
                        Text(
                            closed.title.ifBlank { hostOf(closed.url) },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

private fun hostOf(url: String): String = Urls.displayHost(url)

@Composable
fun BookmarksBar(vm: BrowserViewModel) {
    val pinned = vm.bookmarks.filter { it.pinned }
    if (pinned.isEmpty()) return
    LazyRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(pinned, key = { it.id }) { bookmark ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable { vm.navigate(bookmark.url) }
            ) {
                Text(
                    bookmark.title.ifBlank { hostOf(bookmark.url) },
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Spacer(Modifier.height(24.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun SpeedDial(items: List<Pair<String, String>>, onClick: (String) -> Unit) {
    val limited = items.take(8)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        limited.chunked(4).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { pair ->
                    SpeedItem(pair.first, pair.second, Modifier.weight(1f), onClick)
                }
                repeat(4 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SpeedItem(
    url: String,
    title: String,
    modifier: Modifier,
    onClick: (String) -> Unit
) {
    Column(
        modifier
            .clickable { onClick(url) }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(50.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    title.trim().firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
