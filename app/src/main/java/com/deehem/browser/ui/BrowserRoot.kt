package com.deehem.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deehem.browser.model.Screen
import kotlinx.coroutines.delay

@Composable
fun BrowserRoot(
    vm: BrowserViewModel,
    onExitApp: () -> Unit,
    isFullscreen: () -> Boolean,
    exitFullscreen: () -> Unit
) {
    BackHandler {
        when {
            isFullscreen() -> exitFullscreen()
            vm.readerArticle != null -> vm.closeReader()
            vm.dialog != null -> vm.dismissDialog()
            vm.switcherOpen -> vm.closeSwitcher()
            vm.screen != Screen.BROWSER -> vm.closeScreen()
            vm.findOpen -> vm.closeFind()
            vm.siteInfoOpen -> vm.showSiteInfo(false)
            vm.qrUrl != null -> vm.hideQr()
            vm.activeTab()?.contextInfo != null -> {
                vm.activeTab()?.id?.let { vm.clearContextMenu(it) }
            }
            vm.activeTab()?.canGoBack == true -> vm.back()
            else -> onExitApp()
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (vm.screen) {
            Screen.BROWSER -> BrowserPanes(vm)
            Screen.HISTORY -> HistoryScreen(vm)
            Screen.DOWNLOADS -> DownloadsScreen(vm)
            Screen.BOOKMARKS -> BookmarksScreen(vm)
            Screen.SETTINGS -> SettingsScreen(vm)
            Screen.ABOUT -> AboutScreen(vm)
            Screen.SITE -> SiteSettingsScreen(vm)
        }

        if (vm.switcherOpen) {
            TabSwitcherOverlay(vm)
        }
        DialogHost(vm)
        if (vm.siteInfoOpen) {
            SiteInfoSheet(vm)
        }
        if (vm.qrUrl != null) {
            QrOverlay(vm)
        }
        if (vm.activeTab()?.contextInfo != null) {
            ContextMenuOverlay(vm)
        }
        if (vm.readerArticle != null) {
            ReaderOverlay(vm)
        }

        val message = vm.snackbar
        if (message != null) {
            LaunchedEffect(message) {
                delay(2600)
                vm.clearSnackbar()
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (vm.canUndoAll) {
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {
                            vm.undoCloseAll()
                            vm.clearSnackbar()
                        }) {
                            Text(
                                "Undo",
                                color = MaterialTheme.colorScheme.inversePrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
