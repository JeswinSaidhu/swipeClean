package com.local.swipeclean.domain.model

import java.util.Locale

data class FileEntry(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isDirectory: Boolean
) {
    val extension: String
        get() {
            val dotIndex = name.lastIndexOf('.')
            return if (dotIndex > 0 && dotIndex < name.length - 1) {
                name.substring(dotIndex + 1).lowercase(Locale.ROOT)
            } else {
                ""
            }
        }

    val parentPath: String
        get() {
            val trimmed = path.trimEnd('/')
            val slash = trimmed.lastIndexOf('/')
            return if (slash > 0) trimmed.substring(0, slash) else "/"
        }

    val category: FileCategory
        get() = FileCategory.fromFileName(name, isDirectory)
}
