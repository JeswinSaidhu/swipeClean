package com.local.swipeclean.shizuku

import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlin.system.exitProcess

/**
 * Runs inside the Shizuku privileged shell process (UID 2000).
 * Strictly uses standard Java/Kotlin File and ParcelFileDescriptor APIs — never shells out.
 */
@Keep
class PrivilegedFileService : IPrivilegedFileService.Stub() {

    override fun listEntries(dirPath: String?): List<FileNodeParcelable> {
        if (dirPath.isNullOrBlank()) return emptyList()
        val dir = File(dirPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val children = dir.listFiles() ?: return emptyList()
        return children.map { child ->
            val isDir = child.isDirectory
            FileNodeParcelable(
                name = child.name,
                path = child.absolutePath,
                sizeBytes = if (isDir) 0L else child.length(),
                lastModified = child.lastModified(),
                isDirectory = isDir
            )
        }
    }

    override fun openReadOnly(filePath: String?): ParcelFileDescriptor? {
        if (filePath.isNullOrBlank()) return null
        return try {
            val file = File(filePath)
            if (!file.exists() || !file.isFile) return null
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (_: Throwable) {
            null
        }
    }

    override fun deleteFile(filePath: String?): Boolean {
        if (filePath.isNullOrBlank()) return false
        return try {
            val file = File(filePath)
            // Safety guard: never delete directories from the swipe cleaner.
            if (!file.exists() || !file.isFile) return false
            file.delete()
        } catch (_: Throwable) {
            false
        }
    }

    override fun exists(filePath: String?): Boolean {
        if (filePath.isNullOrBlank()) return false
        return try {
            File(filePath).exists()
        } catch (_: Throwable) {
            false
        }
    }

    override fun computeSha256(filePath: String?): String? {
        if (filePath.isNullOrBlank()) return null
        return try {
            val file = File(filePath)
            if (!file.exists() || !file.isFile) return null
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
        } catch (_: Throwable) {
            null
        }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
