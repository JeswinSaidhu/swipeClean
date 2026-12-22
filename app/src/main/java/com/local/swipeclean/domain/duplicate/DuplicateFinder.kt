package com.local.swipeclean.domain.duplicate

import com.local.swipeclean.domain.filter.FileSafetyFilter
import com.local.swipeclean.domain.model.FileEntry

data class DuplicateGroup(
    val sha256: String,
    val sizeBytes: Long,
    val originalKept: FileEntry,
    val duplicatesToQueue: List<FileEntry>
)

data class DuplicateScanResult(
    val groups: List<DuplicateGroup>,
    val queuedDuplicates: List<FileEntry>,
    val hashedFilesCount: Int
) {
    val totalReclaimableBytes: Long
        get() = queuedDuplicates.sumOf { it.sizeBytes }
}

class DuplicateFinder {

    /**
     * Groups eligible files by exact file size first, then computes SHA-256 ONLY for files
     * that share an identical size. Within each identical-hash group, keeps the oldest copy
     * (lowest lastModified, deterministic path tie-breaker) untouched in place and returns all
     * remaining duplicates ready to stage in the Pending Delete queue.
     */
    suspend fun findExactDuplicates(
        entries: List<FileEntry>,
        includeProtectedSystemFiles: Boolean = false,
        computeSha256: suspend (FileEntry) -> Result<String>,
        onProgress: ((completed: Int, total: Int) -> Unit)? = null
    ): DuplicateScanResult {
        val eligible = entries.filter {
            FileSafetyFilter.isEligibleForDeck(it, includeProtectedSystemFiles)
        }

        val sizeCandidateGroups = eligible
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size >= 2 }

        val totalToHash = sizeCandidateGroups.sumOf { it.size }
        if (totalToHash == 0) {
            onProgress?.invoke(0, 0)
            return DuplicateScanResult(
                groups = emptyList(),
                queuedDuplicates = emptyList(),
                hashedFilesCount = 0
            )
        }

        var hashedCount = 0
        val duplicateGroups = mutableListOf<DuplicateGroup>()

        for (sameSizeGroup in sizeCandidateGroups) {
            val byHash = linkedMapOf<String, MutableList<FileEntry>>()
            for (file in sameSizeGroup) {
                val hashResult = computeSha256(file)
                hashedCount++
                onProgress?.invoke(hashedCount, totalToHash)

                val digest = hashResult.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
                byHash.getOrPut(digest) { mutableListOf() }.add(file)
            }

            for ((digest, matchingFiles) in byHash) {
                if (matchingFiles.size >= 2) {
                    val sortedOldestFirst = matchingFiles.sortedWith(
                        compareBy<FileEntry> { it.lastModified }.thenBy { it.path }
                    )
                    duplicateGroups.add(
                        DuplicateGroup(
                            sha256 = digest,
                            sizeBytes = sortedOldestFirst.first().sizeBytes,
                            originalKept = sortedOldestFirst.first(),
                            duplicatesToQueue = sortedOldestFirst.drop(1)
                        )
                    )
                }
            }
        }

        val allQueued = duplicateGroups.flatMap { it.duplicatesToQueue }
        return DuplicateScanResult(
            groups = duplicateGroups,
            queuedDuplicates = allQueued,
            hashedFilesCount = hashedCount
        )
    }
}
