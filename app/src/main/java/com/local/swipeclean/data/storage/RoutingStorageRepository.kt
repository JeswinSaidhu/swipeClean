package com.local.swipeclean.data.storage

import android.os.ParcelFileDescriptor
import com.local.swipeclean.domain.model.FileEntry

class RoutingStorageRepository(
    private val directBackend: StorageRepository,
    private val shizukuBackend: StorageRepository
) : StorageRepository {

    private fun backendFor(path: String): StorageRepository =
        if (StoragePathRules.requiresShizuku(path)) shizukuBackend else directBackend

    override suspend fun listEntries(dirPath: String): Result<List<FileEntry>> =
        backendFor(dirPath).listEntries(dirPath)

    override suspend fun openReadOnly(filePath: String): Result<ParcelFileDescriptor> =
        backendFor(filePath).openReadOnly(filePath)

    override suspend fun deleteFile(filePath: String): Result<Boolean> =
        backendFor(filePath).deleteFile(filePath)

    override suspend fun exists(filePath: String): Result<Boolean> =
        backendFor(filePath).exists(filePath)

    override suspend fun computeSha256(filePath: String): Result<String> =
        backendFor(filePath).computeSha256(filePath)
}
