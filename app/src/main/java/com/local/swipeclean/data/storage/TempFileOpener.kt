package com.local.swipeclean.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.local.swipeclean.domain.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Opens files in external apps via [FileProvider].
 * - Direct storage files are exposed in place with zero copying.
 * - Shizuku files stream a single temporary copy into `cacheDir/external_open/`,
 *   open via FileProvider, and automatically purge temp copies afterward.
 */
class TempFileOpener(
    private val appContext: Context,
    private val storageRepository: StorageRepository
) {
    private val tempDir: File
        get() = File(appContext.cacheDir, TEMP_SUBDIR)

    suspend fun createViewIntent(entry: FileEntry): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val fileToShare: File = if (!storageRepository.requiresShizuku(entry.path)) {
                File(entry.path)
            } else {
                streamSingleTempCopy(entry)
            }

            val authority = "${appContext.packageName}.fileprovider"
            val contentUri: Uri = FileProvider.getUriForFile(appContext, authority, fileToShare)
            val mimeType = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(entry.extension)
                ?: "*/*"

            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    private suspend fun streamSingleTempCopy(entry: FileEntry): File {
        val dir = tempDir
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val safeName = entry.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val tempFile = File(dir, "${UUID.randomUUID()}_$safeName")
        val pfd = storageRepository.openReadOnly(entry.path).getOrThrow()
        try {
            pfd.use { descriptor ->
                ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
            return tempFile
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    /**
     * Purges temporary copies streamed from Shizuku folders.
     * Pass [maxAgeMs] = 0L to remove all temp files immediately (e.g. on startup/session exit),
     * or a small window on resume to avoid deleting a file actively held by another viewer.
     */
    fun purgeTempFiles(maxAgeMs: Long = 0L) {
        val dir = tempDir
        if (!dir.exists() || !dir.isDirectory) return
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { file ->
            if (maxAgeMs <= 0L || file.lastModified() <= cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    companion object {
        private const val TEMP_SUBDIR = "external_open"
    }
}
