package com.local.swipeclean.preview

import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.domain.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

data class TextPreviewSnippet(
    val text: String,
    val isTruncated: Boolean,
    val bytesRead: Int
)

/**
 * Reads strictly at most 4 KB from any text/code/log file via [ParcelFileDescriptor]
 * and immediately closes the FD in a deterministic `use` block.
 */
class TextSnippetLoader(
    private val storageRepository: StorageRepository
) {
    private val cache = LruCache<String, TextPreviewSnippet>(16)

    private fun cacheKey(entry: FileEntry): String =
        "${entry.path}:${entry.lastModified}:${entry.sizeBytes}"

    fun getCached(entry: FileEntry): TextPreviewSnippet? = cache.get(cacheKey(entry))

    suspend fun loadSnippet(entry: FileEntry): Result<TextPreviewSnippet> =
        withContext(Dispatchers.IO) {
            val key = cacheKey(entry)
            cache.get(key)?.let { return@withContext Result.success(it) }

            runCatching {
                val pfd = storageRepository.openReadOnly(entry.path).getOrThrow()
                val buffer = ByteArray(MAX_PREVIEW_BYTES)
                var totalRead = 0
                pfd.use { descriptor ->
                    ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                        while (totalRead < MAX_PREVIEW_BYTES) {
                            val read = input.read(buffer, totalRead, MAX_PREVIEW_BYTES - totalRead)
                            if (read <= 0) break
                            totalRead += read
                        }
                    }
                }
                val rawText = String(buffer, 0, totalRead, StandardCharsets.UTF_8)
                    .replace("\u0000", "")
                val snippet = TextPreviewSnippet(
                    text = rawText,
                    isTruncated = entry.sizeBytes > MAX_PREVIEW_BYTES || totalRead >= MAX_PREVIEW_BYTES,
                    bytesRead = totalRead
                )
                cache.put(key, snippet)
                snippet
            }
        }

    fun clearCache() {
        cache.evictAll()
    }

    companion object {
        const val MAX_PREVIEW_BYTES = 4 * 1024 // 4 KB strict cap
    }
}
