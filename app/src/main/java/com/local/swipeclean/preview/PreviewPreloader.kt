package com.local.swipeclean.preview

import android.content.Context
import coil.ImageLoader
import coil.request.ImageRequest
import com.local.swipeclean.domain.model.FileCategory
import com.local.swipeclean.domain.model.FileEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Coordinates preloading strictly for the active card + next 2 cards (window size <= 3).
 * Cancels out-of-window preload work immediately when swiping fast.
 */
class PreviewPreloader(
    private val appContext: Context,
    private val imageLoader: ImageLoader,
    private val pdfPreviewEngine: PdfPreviewEngine,
    private val textSnippetLoader: TextSnippetLoader,
    private val videoMetadataCache: VideoMetadataCache
) {
    private val activeJobs = mutableMapOf<String, Job>()

    fun preloadWindow(scope: CoroutineScope, windowEntries: List<FileEntry>) {
        val windowPaths = windowEntries.mapTo(hashSetOf()) { it.path }

        // Cancel preload jobs for cards that left the active+2 window
        val iterator = activeJobs.iterator()
        while (iterator.hasNext()) {
            val (path, job) = iterator.next()
            if (path !in windowPaths) {
                job.cancel()
                iterator.remove()
            }
        }

        for (entry in windowEntries) {
            if (activeJobs.containsKey(entry.path)) continue
            when (entry.category) {
                FileCategory.IMAGE -> {
                    val request = ImageRequest.Builder(appContext)
                        .data(StorageImageModel.from(entry))
                        .build()
                    imageLoader.enqueue(request)
                }
                FileCategory.VIDEO -> {
                    val thumbRequest = ImageRequest.Builder(appContext)
                        .data(VideoThumbnailModel.from(entry))
                        .build()
                    imageLoader.enqueue(thumbRequest)
                    activeJobs[entry.path] = scope.launch {
                        videoMetadataCache.loadDurationMs(entry)
                    }
                }
                FileCategory.PDF -> {
                    activeJobs[entry.path] = scope.launch {
                        pdfPreviewEngine.preloadPageOne(entry)
                    }
                }
                FileCategory.TEXT -> {
                    activeJobs[entry.path] = scope.launch {
                        textSnippetLoader.loadSnippet(entry)
                    }
                }
                FileCategory.OFFICE_OR_OTHER, FileCategory.DIRECTORY -> Unit
            }
        }
    }

    fun cancelAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }
}
