package com.local.swipeclean.data.storage

import android.os.ParcelFileDescriptor
import com.local.swipeclean.domain.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest

class DirectStorageBackend : StorageRepository {

    override suspend fun listEntries(dirPath: String): Result<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(dirPath)
                if (!dir.exists()) {
                    throw FileNotFoundException("Folder not found: $dirPath")
                }
                if (!dir.isDirectory) {
                    throw IOException("Path is not a directory: $dirPath")
                }
                val children = dir.listFiles()
                    ?: throw SecurityException("Unable to read directory (grant All Files Access): $dirPath")
                children.map { child ->
                    val isDir = child.isDirectory
                    FileEntry(
                        name = child.name,
                        path = child.absolutePath,
                        sizeBytes = if (isDir) 0L else child.length(),
                        lastModified = child.lastModified(),
                        isDirectory = isDir
                    )
                }
            }
        }

    override suspend fun openReadOnly(filePath: String): Result<ParcelFileDescriptor> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.exists() || !file.isFile) {
                    throw FileNotFoundException("File not found: $filePath")
                }
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        }

    override suspend fun deleteFile(filePath: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.exists()) {
                    false
                } else if (!file.isFile) {
                    throw IllegalArgumentException("Refusing to delete directory: $filePath")
                } else {
                    file.delete()
                }
            }
        }

    override suspend fun exists(filePath: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching { File(filePath).exists() }
        }

    override suspend fun computeSha256(filePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.exists() || !file.isFile) {
                    throw FileNotFoundException("File not found: $filePath")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(16 * 1024)
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                    }
                }
                digest.digest().joinToString(separator = "") { "%02x".format(it) }
            }
        }
}
