package com.deehem.browser.core

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.deehem.browser.model.DownloadRequestInfo
import java.io.File

/** Wraps DownloadManager and blob/data URL saving. */
class DownloadsHelper(private val context: Context) {

    private val manager: DownloadManager? =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    data class Status(val id: Long, val status: Int, val downloaded: Long, val total: Long)

    fun enqueue(info: DownloadRequestInfo, fileName: String, extraHeaders: Map<String, String>): Long {
        val dm = manager ?: return -1
        return try {
            val request = DownloadManager.Request(Uri.parse(info.url))
            request.setTitle(fileName)
            request.setDescription(info.url)
            request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            request.setAllowedOverMetered(true)
            request.setAllowedOverRoaming(true)
            info.mimeType?.let { if (it.isNotBlank()) request.setMimeType(it) }
            info.userAgent?.let { if (it.isNotBlank()) request.addRequestHeader("User-Agent", it) }
            extraHeaders.forEach { (key, value) -> request.addRequestHeader(key, value) }
            try {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            } catch (_: Throwable) {
                request.setDestinationInExternalFilesDir(
                    context, Environment.DIRECTORY_DOWNLOADS, fileName
                )
            }
            dm.enqueue(request)
        } catch (_: Throwable) {
            -1L
        }
    }

    fun status(id: Long): Status? {
        val dm = manager ?: return null
        return try {
            dm.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                if (cursor == null || !cursor.moveToFirst()) return null
                val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val downloaded =
                    cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                Status(id, status, downloaded, total)
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun openDownload(dmId: Long, mime: String): Boolean {
        val dm = manager ?: return false
        return try {
            val uri = dm.getUriForDownloadedFile(dmId) ?: return false
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime.ifBlank { "application/octet-stream" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openFile(path: String, mime: String): Boolean {
        return try {
            val file = File(path)
            if (!file.exists()) return false
            val authority = context.packageName + ".fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime.ifBlank { mimeFor(path) })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun cancel(dmId: Long) {
        try {
            manager?.remove(dmId)
        } catch (_: Throwable) {
        }
    }

    /** Saves blob:/data: bytes into the Downloads collection and returns the local path. */
    fun saveBlob(name: String, mime: String, bytes: ByteArray): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime.ifBlank { "application/octet-stream" })
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return saveToAppDir(name, bytes)
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } else {
                saveToDownloadsLegacy(name, bytes)
            }
        } catch (_: Throwable) {
            saveToAppDir(name, bytes)
        }
    }

    private fun saveToDownloadsLegacy(name: String, bytes: ByteArray): String? {
        return try {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, name)
            file.writeBytes(bytes)
            file.absolutePath
        } catch (_: Throwable) {
            saveToAppDir(name, bytes)
        }
    }

    private fun saveToAppDir(name: String, bytes: ByteArray): String? {
        return try {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, name)
            file.writeBytes(bytes)
            file.absolutePath
        } catch (_: Throwable) {
            null
        }
    }

    fun mimeFor(path: String): String {
        val ext = path.substringAfterLast('.', "")
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
            ?: "application/octet-stream"
    }
}
