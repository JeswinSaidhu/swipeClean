package com.local.swipeclean.domain.model

enum class FileTypeFilter(val label: String) {
    ALL("All Supported"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    DOCUMENTS("Documents")
}

enum class SortOrder(val label: String) {
    LARGEST_FIRST("Largest First"),
    OLDEST_FIRST("Oldest First"),
    NEWEST_FIRST("Newest First"),
    NAME_ASC("Name A–Z")
}

data class SessionOptions(
    val fileTypeFilter: FileTypeFilter = FileTypeFilter.ALL,
    val sortOrder: SortOrder = SortOrder.LARGEST_FIRST,
    val hidePreviouslyKept: Boolean = true,
    val includeProtectedSystemFiles: Boolean = false
)
