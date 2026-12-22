package com.local.swipeclean.domain.filter

import com.local.swipeclean.domain.model.FileCategory
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.FileTypeFilter
import com.local.swipeclean.domain.model.SessionOptions
import com.local.swipeclean.domain.model.SortOrder
import java.util.Locale

object FileSafetyFilter {

    private val PROTECTED_EXACT_NAMES = setOf(
        ".nomedia"
    )

    private val PROTECTED_SUFFIXES = listOf(
        ".obb",
        ".db",
        ".db-wal",
        ".db-shm",
        ".db-journal",
        ".sqlite",
        ".sqlite3",
        ".sqlite-wal",
        ".sqlite-shm"
    )

    /**
     * Returns true if the file is an app binary/database/marker file that must be
     * protected from accidental deletion by default.
     */
    fun isProtectedSystemFile(entry: FileEntry): Boolean {
        if (entry.isDirectory) return true
        val lowerName = entry.name.lowercase(Locale.ROOT)
        if (lowerName in PROTECTED_EXACT_NAMES) return true
        return PROTECTED_SUFFIXES.any { suffix -> lowerName.endsWith(suffix) }
    }

    /**
     * Returns true if the entry is allowed into the swipe deck under the given safety setting.
     * Subdirectories are ALWAYS excluded regardless of [includeProtectedSystemFiles].
     */
    fun isEligibleForDeck(
        entry: FileEntry,
        includeProtectedSystemFiles: Boolean = false
    ): Boolean {
        if (entry.isDirectory) return false
        if (!includeProtectedSystemFiles && isProtectedSystemFile(entry)) return false
        return true
    }

    fun matchesTypeFilter(entry: FileEntry, filter: FileTypeFilter): Boolean {
        if (entry.isDirectory) return false
        return when (filter) {
            FileTypeFilter.ALL -> true
            FileTypeFilter.PHOTOS -> entry.category == FileCategory.IMAGE
            FileTypeFilter.VIDEOS -> entry.category == FileCategory.VIDEO
            FileTypeFilter.DOCUMENTS -> entry.extension in FileCategory.DOCUMENT_EXTENSIONS
        }
    }

    fun filterAndSort(
        entries: List<FileEntry>,
        options: SessionOptions,
        keptPathsToHide: Set<String> = emptySet()
    ): List<FileEntry> {
        val filtered = entries.filter { entry ->
            isEligibleForDeck(entry, options.includeProtectedSystemFiles) &&
                matchesTypeFilter(entry, options.fileTypeFilter) &&
                (!options.hidePreviouslyKept || entry.path !in keptPathsToHide)
        }
        return sortEntries(filtered, options.sortOrder)
    }

    fun sortEntries(entries: List<FileEntry>, sortOrder: SortOrder): List<FileEntry> {
        return when (sortOrder) {
            SortOrder.LARGEST_FIRST -> entries.sortedWith(
                compareByDescending<FileEntry> { it.sizeBytes }.thenBy { it.name.lowercase(Locale.ROOT) }
            )
            SortOrder.OLDEST_FIRST -> entries.sortedWith(
                compareBy<FileEntry> { it.lastModified }.thenBy { it.name.lowercase(Locale.ROOT) }
            )
            SortOrder.NEWEST_FIRST -> entries.sortedWith(
                compareByDescending<FileEntry> { it.lastModified }.thenBy { it.name.lowercase(Locale.ROOT) }
            )
            SortOrder.NAME_ASC -> entries.sortedBy { it.name.lowercase(Locale.ROOT) }
        }
    }
}
