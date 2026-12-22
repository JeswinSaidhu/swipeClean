package com.local.swipeclean.data.storage

import android.os.ParcelFileDescriptor
import com.local.swipeclean.domain.model.FileEntry

interface StorageRepository {
    suspend fun listEntries(dirPath: String): Result<List<FileEntry>>
    suspend fun openReadOnly(filePath: String): Result<ParcelFileDescriptor>
    suspend fun deleteFile(filePath: String): Result<Boolean>
    suspend fun exists(filePath: String): Result<Boolean>
    suspend fun computeSha256(filePath: String): Result<String>
    fun requiresShizuku(path: String): Boolean = StoragePathRules.requiresShizuku(path)
}
