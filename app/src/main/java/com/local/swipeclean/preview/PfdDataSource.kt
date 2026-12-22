package com.local.swipeclean.preview

import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import com.local.swipeclean.data.storage.StorageRepository
import kotlinx.coroutines.runBlocking
import java.io.FileInputStream
import java.io.IOException

/**
 * Media3 [DataSource] that reads video bytes directly from a [ParcelFileDescriptor]
 * provided by [StorageRepository] (either Direct Storage or Shizuku UserService).
 * Supports random-access seeking via [FileInputStream.getChannel] and guarantees
 * deterministic FD closure in [close] and error paths.
 */
@OptIn(UnstableApi::class)
class PfdDataSource(
    private val storageRepository: StorageRepository
) : BaseDataSource(/* isNetwork = */ false) {

    private var uri: Uri? = null
    private var pfd: ParcelFileDescriptor? = null
    private var inputStream: FileInputStream? = null
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        val filePath = dataSpec.uri.getQueryParameter(QUERY_PATH)
            ?: throw IOException("Missing file path parameter in URI: ${dataSpec.uri}")

        transferInitializing(dataSpec)

        var openedPfd: ParcelFileDescriptor? = null
        var openedStream: FileInputStream? = null
        try {
            openedPfd = runBlocking { storageRepository.openReadOnly(filePath) }.getOrThrow()
            openedStream = FileInputStream(openedPfd.fileDescriptor)
            val channel = openedStream.channel
            val fileSize = channel.size()

            if (dataSpec.position > fileSize) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            if (dataSpec.position > 0L) {
                channel.position(dataSpec.position)
            }

            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else {
                fileSize - dataSpec.position
            }
            if (bytesRemaining < 0L) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }

            pfd = openedPfd
            inputStream = openedStream
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: IOException) {
            runCatching { openedStream?.close() }
            runCatching { openedPfd?.close() }
            throw e
        } catch (t: Throwable) {
            runCatching { openedStream?.close() }
            runCatching { openedPfd?.close() }
            throw IOException("Failed to open PFD video source for $filePath", t)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val stream = inputStream ?: return C.RESULT_END_OF_INPUT
        val bytesToRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(bytesRemaining, length.toLong()).toInt()
        }

        val bytesRead = stream.read(buffer, offset, bytesToRead)
        if (bytesRead == -1) {
            return C.RESULT_END_OF_INPUT
        }
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }
        bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        try {
            inputStream?.close()
        } finally {
            inputStream = null
            try {
                pfd?.close()
            } finally {
                pfd = null
                if (opened) {
                    opened = false
                    transferEnded()
                }
            }
        }
    }

    class Factory(
        private val storageRepository: StorageRepository
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = PfdDataSource(storageRepository)
    }

    companion object {
        private const val SCHEME = "swipeclean-pfd"
        private const val AUTHORITY = "file"
        private const val QUERY_PATH = "path"

        fun buildUri(filePath: String): Uri = Uri.Builder()
            .scheme(SCHEME)
            .authority(AUTHORITY)
            .appendQueryParameter(QUERY_PATH, filePath)
            .build()
    }
}
