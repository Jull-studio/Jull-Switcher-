package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SharedCopyResult(
    val uris: List<Uri>,
    val skippedCount: Int,
    val tooLargeCount: Int,
)

/**
 * Copies incoming Share Intent files into cacheDir/shared_uploads with strict size limits
 * and exposes them via FileProvider.
 *
 * Guarantees:
 * - Files already handed to a WebView during this session are NEVER deleted.
 * - Old leftover files (> 24h) are cleaned up on app startup.
 * - All filenames are sanitized (including : * ? " < > |).
 */
object SharedFileCache {
    private const val TAG = "SharedFileCache"
    private const val CACHE_SUBDIR = "shared_uploads"
    private const val MAX_FILE_BYTES = 25L * 1024L * 1024L // 25 MB per file
    private const val MAX_TOTAL_BYTES = 50L * 1024L * 1024L // 50 MB total cache
    private const val MAX_AGE_MS = 24L * 60L * 60L * 1000L // 24 hours

    private val handedOffFiles: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t\\x00-\\x1F]"), "_")
            .replace("..", "_")
            .trim()
            .trim('.')
            .take(120)
        return cleaned.ifBlank { "file_${System.currentTimeMillis()}" }
    }

    fun copyIncomingUris(context: Context, incomingUris: List<Uri>): SharedCopyResult {
        val dir = File(context.cacheDir, CACHE_SUBDIR).apply { if (!exists()) mkdirs() }
        val resultUris = ArrayList<Uri>(incomingUris.size)
        var skipped = 0
        var tooLarge = 0
        var currentTotal = dir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

        for (sourceUri in incomingUris) {
            val rawName = queryDisplayName(context, sourceUri) ?: "lampiran"
            val mimeType = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull()
            val safeName = ensureExtension(sanitizeFileName(rawName), mimeType)
            val uniqueName = "${UUID.randomUUID().toString().take(8)}_$safeName"
            val destFile = File(dir, uniqueName)

            val copiedBytes = runCatching {
                val declaredSize = querySize(context, sourceUri)
                if (declaredSize != null && (declaredSize > MAX_FILE_BYTES || currentTotal + declaredSize > MAX_TOTAL_BYTES)) {
                    tooLarge++
                    return@runCatching -1L
                }
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var totalRead = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalRead += read
                            if (totalRead > MAX_FILE_BYTES || currentTotal + totalRead > MAX_TOTAL_BYTES) {
                                tooLarge++
                                return@use -1L
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                        totalRead
                    }
                } ?: run {
                    skipped++
                    -2L
                }
            }.onFailure { err ->
                Log.w(TAG, "Gagal menyalin file share $safeName", err)
                skipped++
            }.getOrDefault(-2L)

            if (copiedBytes > 0L && destFile.exists()) {
                currentTotal += copiedBytes
                val authority = "${context.packageName}.fileprovider"
                val providerUri = runCatching {
                    FileProvider.getUriForFile(context, authority, destFile)
                }.getOrNull()
                if (providerUri != null) {
                    resultUris.add(providerUri)
                } else {
                    destFile.delete()
                    skipped++
                }
            } else {
                if (copiedBytes == 0L) skipped++
                if (destFile.exists()) destFile.delete()
            }
        }

        return SharedCopyResult(uris = resultUris, skippedCount = skipped, tooLargeCount = tooLarge)
    }

    /**
     * Marks these URIs as handed off to a WebView so they are never deleted in this process.
     */
    fun markHandedToWebView(uris: Iterable<Uri>) {
        uris.forEach { uri ->
            uri.lastPathSegment?.takeIf { it.isNotBlank() }?.let(handedOffFiles::add)
        }
    }

    /**
     * Removes stale files (> 24h) on app launch, skipping any file marked in use.
     */
    fun cleanupOldFiles(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val dir = File(context.cacheDir, CACHE_SUBDIR)
        if (!dir.exists()) return
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (!file.isFile) continue
            if (handedOffFiles.contains(file.name)) continue
            if (nowMs - file.lastModified() > MAX_AGE_MS) {
                runCatching { file.delete() }
            }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun querySize(context: Context, uri: Uri): Long? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
                }
        }.getOrNull()
    }

    private fun ensureExtension(fileName: String, mimeType: String?): String {
        if (fileName.contains('.') && fileName.substringAfterLast('.').length in 1..10) {
            return fileName
        }
        val ext = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it.lowercase()) }
        return if (!ext.isNullOrBlank()) "$fileName.$ext" else fileName
    }
}
