package com.local.swipeclean.data.storage

import android.os.ParcelFileDescriptor
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.shizuku.IPrivilegedFileService
import com.local.swipeclean.shizuku.ShizukuConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class ShizukuUnavailableException(message: String) : IOException(message)

class ShizukuStorageBackend(
    private val connectionManager: ShizukuConnectionManager
) : StorageRepository {

    private suspend fun requireService(): IPrivilegedFileService {
        return connectionManager.getOrBindService()
            ?: throw ShizukuUnavailableException(
                "Shizuku service is not connected. Start Shizuku and grant permission to access Android/data and Android/obb."
            )
    }

    override suspend fun listEntries(dirPath: String): Result<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val service = requireService()
                service.listEntries(dirPath).orEmpty().map { it.toFileEntry() }
            }.onFailure {
                connectionManager.refreshStatus()
            }
        }

    override suspend fun openReadOnly(filePath: String): Result<ParcelFileDescriptor> =
        withContext(Dispatchers.IO) {
            runCatching {
                val service = requireService()
                service.openReadOnly(filePath)
                    ?: throw IOException("Privileged service could not open file: $filePath")
            }.onFailure {
                connectionManager.refreshStatus()
            }
        }

    override suspend fun deleteFile(filePath: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val service = requireService()
                service.deleteFile(filePath)
            }.onFailure {
                connectionManager.refreshStatus()
            }
        }

    override suspend fun exists(filePath: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val service = requireService()
                service.exists(filePath)
            }.onFailure {
                connectionManager.refreshStatus()
            }
        }

    override suspend fun computeSha256(filePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val service = requireService()
                service.computeSha256(filePath)
                    ?: throw IOException("Privileged service could not hash file: $filePath")
            }.onFailure {
                connectionManager.refreshStatus()
            }
        }
}
