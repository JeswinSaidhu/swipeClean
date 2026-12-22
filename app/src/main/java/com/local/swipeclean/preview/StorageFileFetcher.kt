package com.local.swipeclean.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageDecoderDecoder
import coil.decode.ImageSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.Options
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.domain.model.FileEntry
import okio.buffer
import okio.source
import java.io.IOException

data class StorageImageModel(
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val extension: String
) {
    companion object {
        fun from(entry: FileEntry) = StorageImageModel(
            path = entry.path,
            sizeBytes = entry.sizeBytes,
            lastModified = entry.lastModified,
            extension = entry.extension
        )
    }
}

data class VideoThumbnailModel(
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long
) {
    companion object {
        fun from(entry: FileEntry) = VideoThumbnailModel(
            path = entry.path,
            sizeBytes = entry.sizeBytes,
            lastModified = entry.lastModified
        )
    }
}

class StorageImageKeyer : Keyer<StorageImageModel> {
    override fun key(data: StorageImageModel, options: Options): String =
        "img:${data.path}:${data.lastModified}:${data.sizeBytes}"
}

class VideoThumbnailKeyer : Keyer<VideoThumbnailModel> {
    override fun key(data: VideoThumbnailModel, options: Options): String =
        "vid_thumb:${data.path}:${data.lastModified}:${data.sizeBytes}"
}

/**
 * Coil Fetcher that decodes images directly from either Direct Storage or Shizuku
 * ParcelFileDescriptor. Closing Coil's [ImageSource] closes [ParcelFileDescriptor.AutoCloseInputStream],
 * deterministically releasing the underlying file descriptor with zero leaks.
 */
class StorageFileFetcher(
    private val data: StorageImageModel,
    private val options: Options,
    private val storageRepository: StorageRepository
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val pfd = storageRepository.openReadOnly(data.path).getOrThrow()
        val bufferedSource = try {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).source().buffer()
        } catch (t: Throwable) {
            runCatching { pfd.close() }
            throw t
        }

        val mimeType = if (data.extension.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(data.extension)
        } else {
            null
        }

        return SourceResult(
            source = ImageSource(source = bufferedSource, context = options.context),
            mimeType = mimeType,
            dataSource = DataSource.DISK
        )
    }

    class Factory(
        private val storageRepository: StorageRepository
    ) : Fetcher.Factory<StorageImageModel> {
        override fun create(
            data: StorageImageModel,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = StorageFileFetcher(data, options, storageRepository)
    }
}

/**
 * Extracts a single scaled frame from a video file via [MediaMetadataRetriever] on a
 * [ParcelFileDescriptor], then immediately releases both retriever and PFD.
 */
class VideoThumbnailFetcher(
    private val data: VideoThumbnailModel,
    private val options: Options,
    private val storageRepository: StorageRepository
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val pfd = storageRepository.openReadOnly(data.path).getOrThrow()
        val bitmap: Bitmap = pfd.use { descriptor ->
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(descriptor.fileDescriptor)
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        -1L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        720,
                        720
                    ) ?: retriever.getFrameAtTime(-1L)
                } else {
                    retriever.getFrameAtTime(-1L)
                }
                frame ?: throw IOException("Unable to decode video frame for ${data.path}")
            } finally {
                runCatching { retriever.release() }
            }
        }
        return DrawableResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    class Factory(
        private val storageRepository: StorageRepository
    ) : Fetcher.Factory<VideoThumbnailModel> {
        override fun create(
            data: VideoThumbnailModel,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = VideoThumbnailFetcher(data, options, storageRepository)
    }
}

fun createSwipeCleanImageLoader(
    context: Context,
    storageRepository: StorageRepository
): ImageLoader {
    return ImageLoader.Builder(context)
        .components {
            add(StorageImageKeyer())
            add(VideoThumbnailKeyer())
            add(StorageFileFetcher.Factory(storageRepository))
            add(VideoThumbnailFetcher.Factory(storageRepository))
            add(ImageDecoderDecoder.Factory())
        }
        .memoryCache {
            MemoryCache.Builder(context)
                .maxSizePercent(0.25)
                .build()
        }
        .crossfade(false)
        .build()
}
