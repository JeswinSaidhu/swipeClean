package com.local.swipeclean.preview

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.domain.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable

data class PdfPageSnapshot(
    val bitmap: Bitmap,
    val pageIndex: Int,
    val pageCount: Int
)

/**
 * Manages PDF rendering directly from [ParcelFileDescriptor] without copying files out
 * of restricted storage.
 * - Preloaded cards render Page 1 into a small LRU cache and close PFD immediately.
 * - Active cards open a single [ActivePdfSession] that must be closed on card exit.
 */
class PdfPreviewEngine(
    private val storageRepository: StorageRepository
) {
    private val pageOneCache = LruCache<String, PdfPageSnapshot>(8)

    private fun cacheKey(entry: FileEntry): String =
        "${entry.path}:${entry.lastModified}:${entry.sizeBytes}"

    fun getCachedPageOne(entry: FileEntry): PdfPageSnapshot? = pageOneCache.get(cacheKey(entry))

    suspend fun preloadPageOne(entry: FileEntry, targetWidthPx: Int = 1080): PdfPageSnapshot? =
        withContext(Dispatchers.IO) {
            val key = cacheKey(entry)
            pageOneCache.get(key)?.let { return@withContext it }

            val pfd = storageRepository.openReadOnly(entry.path).getOrNull() ?: return@withContext null
            pfd.use { descriptor ->
                runCatching {
                    PdfRenderer(descriptor).use { renderer ->
                        if (renderer.pageCount <= 0) return@runCatching null
                        val bitmap = renderPageFromRenderer(renderer, 0, targetWidthPx)
                        PdfPageSnapshot(
                            bitmap = bitmap,
                            pageIndex = 0,
                            pageCount = renderer.pageCount
                        ).also { snapshot ->
                            pageOneCache.put(key, snapshot)
                        }
                    }
                }.getOrNull()
            }
        }

    suspend fun openActiveSession(entry: FileEntry): ActivePdfSession? =
        withContext(Dispatchers.IO) {
            val pfd = storageRepository.openReadOnly(entry.path).getOrNull() ?: return@withContext null
            try {
                val renderer = PdfRenderer(pfd)
                ActivePdfSession(
                    pfd = pfd,
                    renderer = renderer,
                    pageCount = renderer.pageCount
                )
            } catch (_: Throwable) {
                runCatching { pfd.close() }
                null
            }
        }

    fun clearCache() {
        pageOneCache.evictAll()
    }
}

class ActivePdfSession(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    val pageCount: Int
) : Closeable {

    private val lock = Mutex()
    @Volatile
    private var closed = false

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int = 1080): Bitmap? =
        withContext(Dispatchers.IO) {
            lock.withLock {
                if (closed || pageIndex !in 0 until pageCount) return@withContext null
                runCatching {
                    renderPageFromRenderer(renderer, pageIndex, targetWidthPx)
                }.getOrNull()
            }
        }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

private fun renderPageFromRenderer(
    renderer: PdfRenderer,
    pageIndex: Int,
    targetWidthPx: Int
): Bitmap {
    renderer.openPage(pageIndex).use { page ->
        val safeWidth = targetWidthPx.coerceIn(360, 1440)
        val aspectRatio = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
        val targetHeight = (safeWidth * aspectRatio).toInt().coerceIn(360, 2200)
        val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }
}

/**
 * Lightweight duration reader for video badges, closing both retriever and PFD immediately.
 */
class VideoMetadataCache(
    private val storageRepository: StorageRepository
) {
    private val durationCache = LruCache<String, Long>(64)

    private fun key(entry: FileEntry): String =
        "${entry.path}:${entry.lastModified}:${entry.sizeBytes}"

    fun getCachedDurationMs(entry: FileEntry): Long? = durationCache.get(key(entry))

    suspend fun loadDurationMs(entry: FileEntry): Long? = withContext(Dispatchers.IO) {
        val cacheKey = key(entry)
        durationCache.get(cacheKey)?.let { return@withContext it }

        val pfd = storageRepository.openReadOnly(entry.path).getOrNull() ?: return@withContext null
        pfd.use { descriptor ->
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(descriptor.fileDescriptor)
                val duration = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                if (duration != null && duration >= 0L) {
                    durationCache.put(cacheKey, duration)
                }
                duration
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
}
