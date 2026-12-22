package com.local.swipeclean.data.db

import com.local.swipeclean.data.storage.StoragePathRules
import com.local.swipeclean.domain.model.FileEntry

/**
 * Wraps [KeptFileDao] with exact (absolutePath, lastModified, sizeBytes) fingerprint validation.
 * If a previously kept file is modified on disk (lastModified or sizeBytes changes),
 * it is automatically invalidated and shown again in the Swipe Deck.
 */
class KeptFileRepository(
    private val dao: KeptFileDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun markKept(entry: FileEntry) {
        val normalizedPath = StoragePathRules.normalizePath(entry.path)
        val normalizedFolder = StoragePathRules.normalizePath(entry.parentPath)
        dao.upsert(
            KeptFileEntity(
                absolutePath = normalizedPath,
                folderPath = normalizedFolder,
                lastModified = entry.lastModified,
                sizeBytes = entry.sizeBytes,
                keptAtEpochMs = clock()
            )
        )
    }

    suspend fun unmarkKept(absolutePath: String) {
        dao.deleteByPath(StoragePathRules.normalizePath(absolutePath))
    }

    suspend fun isUnchangedAndKept(entry: FileEntry): Boolean {
        val record = dao.getByPath(StoragePathRules.normalizePath(entry.path)) ?: return false
        return record.lastModified == entry.lastModified && record.sizeBytes == entry.sizeBytes
    }

    suspend fun getMatchingKeptPaths(folderPath: String, currentEntries: List<FileEntry>): Set<String> {
        val normalizedFolder = StoragePathRules.normalizePath(folderPath)
        val recordsByPath = dao.getByFolder(normalizedFolder).associateBy { it.absolutePath }
        if (recordsByPath.isEmpty()) return emptySet()

        return currentEntries.mapNotNullTo(hashSetOf()) { entry ->
            val normalizedPath = StoragePathRules.normalizePath(entry.path)
            val record = recordsByPath[normalizedPath]
            if (record != null &&
                record.lastModified == entry.lastModified &&
                record.sizeBytes == entry.sizeBytes
            ) {
                entry.path
            } else {
                null
            }
        }
    }

    suspend fun countKeptInFolder(folderPath: String): Int =
        dao.countByFolder(StoragePathRules.normalizePath(folderPath))

    suspend fun resetFolderHistory(folderPath: String): Int =
        dao.deleteByFolder(StoragePathRules.normalizePath(folderPath))
}
