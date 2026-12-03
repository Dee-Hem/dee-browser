package com.deehem.browser.ui

import android.content.res.Configuration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.deehem.browser.model.PageError
import kotlin.math.abs

@Composable
fun BrowserPanes(vm: BrowserViewModel) {
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var ratio by rememberSaveable { mutableFloatStateOf(0.5f) }
    val ids = vm.panes.map { it.id }.take(2)

    if (!vm.split || ids.size < 2) {
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            PaneColumn(vm, ids.firstOrNull() ?: 0, Modifier.fillMaxSize())
        }
        return
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val total = if (landscape) constraints.maxWidth.toFloat() else constraints.maxHeight.toFloat()
        val snap = {
            ratio = listOf(0.25f, 0.5f, 0.75f).minByOrNull { abs(it - ratio) } ?: 0.5f
        }
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                PaneColumn(vm, ids[0], Modifier.weight(ratio))
                DividerHandle(
                    vertical = true,
                    onDrag = { delta -> ratio = (ratio + delta / total).coerceIn(0.25f, 0.75f) },
                    onRelease = snap,
                    onReset = { ratio = 0.5f }
                )
                PaneColumn(vm, ids[1], Modifier.weight(1f - ratio))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                PaneColumn(vm, ids[0], Modifier.weight(ratio))
                DividerHandle(
                    vertical = false,
                    onDrag = { delta -> ratio = (ratio + delta / total).coerceIn(0.25f, 0.75f) },
                    onRelease = snap,
                    onReset = { ratio = 0.5f }
                )
                PaneColumn(vm, ids[1], Modifier.weight(1f - ratio))
            }
        }
    }
}

@Composable
private fun DividerHandle(
    vertical: Boolean,
    onDrag: (Float) -> Unit,
    onRelease: () -> Unit,
    onReset: () -> Unit
) {
    val handle = Modifier
        .then(
            if (vertical) Modifier.fillMaxHeight().width(14.dp)
            else Modifier.fillMaxWidth().height(14.dp)
        )
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .draggable(
            orientation = if (vertical) Orientation.Horizontal else Orientation.Vertical,
            state = rememberDraggableState { delta -> onDrag(delta) },
            onDragStopped = { onRelease() }
        )
        .pointerInput(Unit) {
            detectTapGestures(onDoubleTap = { onReset() })
        }
    Box(handle, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(if (vertical) 3.dp else 44.dp, if (vertical) 44.dp else 3.dp)
                .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
        )
    }
}

@Composable
fun PaneColumn(vm: BrowserViewModel, paneId: Int, modifier: Modifier) {
    val configuration = LocalConfiguration.current
    val showStrip = configuration.screenWidthDp >= 600 ||
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val pane = vm.panes.firstOrNull { it.id == paneId }
    val active = pane?.activeTab
    val tab = vm.tab(active)
    val highlight = vm.split && vm.activePane == paneId

    Column(modifier.fillMaxSize()) {
        if (showStrip) {
            TabStrip(vm, paneId)
        }
        AnimatedVisibility(
            visible = !(vm.toolbarHidden && !vm.split),
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut()
        ) {
            Column {
                BrowserToolbar(vm, paneId)
                if (highlight) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
        if (!vm.split && vm.bookmarks.any { it.pinned }) {
            BookmarksBar(vm)
        }
        Box(Modifier.weight(1f)) {
            PaneSurface(vm, paneId)
        }
        val isActivePane = vm.activePane == paneId
        if (vm.findOpen && isActivePane) {
            FindBar(vm)
        }
    }
}

@Composable
fun PaneSurface(vm: BrowserViewModel, paneId: Int) {
    val pane = vm.panes.firstOrNull { it.id == paneId }
    val tabId = pane?.activeTab
    val tab = vm.tab(tabId)
    val attach = vm.attachVersion
    val error = tab?.error

    Box(Modifier.fillMaxSize()) {
        if (tab == null || tab.url.isBlank()) {
            if (tab?.isPrivate == true) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Private tab", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "This tab won't appear in your history and its cookies are wiped when you close it.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    InlineSearch(vm)
                }
            } else {
                NewTabPage(vm, paneId)
            }
        } else {
            key(tabId, attach) {
                AndroidView(
                    factory = { context ->
                        FrameLayout(context).apply {
                            setBackgroundColor(android.graphics.Color.WHITE)
                        }
                    },
                    update = { container -> vm.attachPane(paneId, container) },
                    modifier = Modifier.fillMaxSize()
                )
            }
            PullToRefreshLayer(vm)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(tabId) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitPointerEvent(PointerEventPass.Initial)
                                    .changes.firstOrNull { it.pressed && !it.previousPressed }
                                    ?: continue
                                val startX = down.position.x
                                val edge = 44f
                                if (startX > edge && startX < size.width - edge) continue
                                var dragX = 0f
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    dragX = change.position.x - startX
                                    if (!change.pressed) break
                                }
                                if (dragX > 160f) vm.back()
                                else if (dragX < -160f) vm.forward()
                            }
                        }
                    }
            )
        }
        if (error != null) {
            ErrorOverlay(error, vm)
        }
    }
}

@Composable
private fun PullToRefreshLayer(vm: BrowserViewModel) {
    var pull by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { pull = 0f },
                        onDragEnd = {
                            if (pull > 220f) vm.reloadOrStop()
                            pull = 0f
                        },
                        onDragCancel = { pull = 0f }
                    ) { change, dragAmount ->
                        val view = vm.activeSessionView() ?: return@detectVerticalDragGestures
                        if (view.scrollY <= 0 && dragAmount > 0) {
                            pull = (pull + dragAmount).coerceAtMost(600f)
                            change.consume()
                        }
                    }
                }
        )
        if (pull > 8f) {
            CircularProgressIndicator(
                progress = (pull / 600f).coerceIn(0f, 1f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .size(34.dp),
                strokeWidth = 3.dp
            )
        }
    }
}

@Composable
private fun ErrorOverlay(error: PageError, vm: BrowserViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(52.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(error.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            error.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            error.url,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.reloadOrStop() }) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Try again")
            }
            if (vm.activeTab()?.canGoBack == true) {
                OutlinedButton(onClick = { vm.back() }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Go back")
                }
            }
        }
    }
}

@Composable
fun InlineSearch(vm: BrowserViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            placeholder = { Text("Search the web") },
            modifier = Modifier.weight(1f),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                imeAction = androidx.compose.ui.text.input.ImeAction.Go
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onGo = {
                    if (text.isNotBlank()) {
                        vm.navigate(text)
                        text = ""
                    }
                }
            )
        )
    }
}
