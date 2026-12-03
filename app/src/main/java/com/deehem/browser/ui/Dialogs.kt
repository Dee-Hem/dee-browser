package com.deehem.browser.ui

import android.webkit.PermissionRequest
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.deehem.browser.core.Urls
import com.deehem.browser.model.DialogState
import java.util.Locale

@Composable
fun DialogHost(vm: BrowserViewModel) {
    val dialog = vm.dialog ?: return
    when (dialog) {
        is DialogState.Ssl -> AlertDialog(
            onDismissRequest = { vm.dismissDialog() },
            title = { Text("Connection not secure") },
            text = {
                Column {
                    Text(
                        "The certificate for ${dialog.host.ifBlank { "this site" }} isn't trusted. " +
                            "Someone may be trying to intercept your connection."
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        dialog.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.sslProceed() }) { Text("Proceed anyway") }
            },
            dismissButton = {
                TextButton(onClick = { vm.sslCancel() }) { Text("Go back") }
            }
        )

        is DialogState.HttpAuth -> HttpAuthDialog(vm, dialog)
        is DialogState.Permission -> PermissionDialog(vm, dialog)
        is DialogState.Geolocation -> AlertDialog(
            onDismissRequest = { vm.dismissDialog() },
            title = { Text("Allow location?") },
            text = {
                Text("${dialog.origin.ifBlank { "This site" }} wants to know your location.")
            },
            confirmButton = { TextButton(onClick = { vm.allowGeolocation() }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { vm.dismissDialog() }) { Text("Block") } }
        )

        is DialogState.Alert -> AlertDialog(
            onDismissRequest = { vm.jsAlertOk() },
            title = { Text("This page says") },
            text = { Text(dialog.message) },
            confirmButton = { TextButton(onClick = { vm.jsAlertOk() }) { Text("OK") } }
        )

        is DialogState.Confirm -> AlertDialog(
            onDismissRequest = { vm.jsConfirm(false) },
            title = { Text("This page asks") },
            text = { Text(dialog.message) },
            confirmButton = { TextButton(onClick = { vm.jsConfirm(true) }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { vm.jsConfirm(false) }) { Text("Cancel") } }
        )

        is DialogState.Prompt -> PromptDialog(vm, dialog)
        is DialogState.Download -> DownloadDialog(vm, dialog)

        is DialogState.External -> AlertDialog(
            onDismissRequest = { vm.dismissDialog() },
            title = { Text("Open in another app?") },
            text = {
                Column {
                    Text("This link wants to open the ${dialog.label} app:")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        dialog.uri,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.externalOpen() }) { Text("Open") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.externalSearch() }) { Text("Search instead") }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { vm.dismissDialog() }) { Text("Cancel") }
                }
            }
        )

        is DialogState.SafeBrowsing -> AlertDialog(
            onDismissRequest = { vm.safeBrowsingBack() },
            title = { Text("Dangerous site blocked") },
            text = {
                Column {
                    Text("Safe Browsing flagged this page as ${dialog.threat.lowercase()}.")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        dialog.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.safeBrowsingProceed() }) { Text("Continue anyway") }
            },
            dismissButton = {
                TextButton(onClick = { vm.safeBrowsingBack() }) { Text("Go back") }
            }
        )

        is DialogState.GoogleSignIn -> AlertDialog(
            onDismissRequest = { vm.dismissDialog() },
            title = { Text("Google sign-in is blocked here") },
            text = {
                Text(
                    "Google doesn't allow signing in from an embedded browser view. " +
                        "You can open this page in a secure browser window instead."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.openCustomTabForAttempt() }) { Text("Open secure window") }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissDialog() }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HttpAuthDialog(vm: BrowserViewModel, dialog: DialogState.HttpAuth) {
    var username by remember(dialog.host) { mutableStateOf("") }
    var password by remember(dialog.host) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { vm.dismissDialog() },
        title = { Text("Sign in required") },
        text = {
            Column {
                Text(
                    "${dialog.host} is asking for a username and password" +
                        if (dialog.realm.isNotBlank()) " for ${dialog.realm}." else "."
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    singleLine = true,
                    label = { Text("Username") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.submitHttpAuth(username, password) }) { Text("Sign in") }
        },
        dismissButton = { TextButton(onClick = { vm.dismissDialog() }) { Text("Cancel") } }
    )
}

@Composable
private fun PermissionDialog(vm: BrowserViewModel, dialog: DialogState.Permission) {
    val labels = dialog.resources.map { resource ->
        when (resource) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "your camera"
            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "your microphone"
            PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "protected media"
            PermissionRequest.RESOURCE_MIDI_SYSEX -> "MIDI devices"
            else -> resource.substringAfterLast(".")
        }
    }.distinct()
    AlertDialog(
        onDismissRequest = { vm.dismissDialog() },
        title = { Text("Permission request") },
        text = {
            Text(
                "${dialog.origin.ifBlank { "This site" }} wants to use ${labels.joinToString(" and ")}."
            )
        },
        confirmButton = {
            TextButton(onClick = { vm.allowWebPermission() }) { Text("Allow") }
        },
        dismissButton = {
            TextButton(onClick = { vm.dismissDialog() }) { Text("Block") }
        }
    )
}

@Composable
private fun PromptDialog(vm: BrowserViewModel, dialog: DialogState.Prompt) {
    var value by remember(dialog.message) { mutableStateOf(dialog.default) }
    AlertDialog(
        onDismissRequest = { vm.jsConfirm(false) },
        title = { Text("This page asks") },
        text = {
            Column {
                if (dialog.message.isNotBlank()) {
                    Text(dialog.message)
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.jsPromptSubmit(value) }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = { vm.jsConfirm(false) }) { Text("Cancel") }
        }
    )
}

@Composable
private fun DownloadDialog(vm: BrowserViewModel, dialog: DialogState.Download) {
    val name = Urls.fileNameFrom(
        dialog.info.contentDisposition,
        dialog.info.url,
        dialog.info.mimeType
    )
    AlertDialog(
        onDismissRequest = { vm.dismissDialog() },
        title = { Text("Download file?") },
        text = {
            Column {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${dialog.info.mimeType ?: "Unknown type"} • ${formatSize(dialog.info.contentLength)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    Urls.displayHost(dialog.info.url),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.confirmDownload() }) { Text("Download") }
        },
        dismissButton = { TextButton(onClick = { vm.dismissDialog() }) { Text("Cancel") } }
    )
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "unknown size"
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    }
}
