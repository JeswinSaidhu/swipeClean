package com.local.swipeclean.domain.model

import java.util.Locale

enum class FileCategory {
    IMAGE,
    VIDEO,
    PDF,
    TEXT,
    OFFICE_OR_OTHER,
    DIRECTORY;

    companion object {
        val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "avif"
        )
        val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "mov", "webm", "3gp", "m4v", "avi"
        )
        val PDF_EXTENSIONS = setOf("pdf")
        val TEXT_EXTENSIONS = setOf(
            "txt", "md", "csv", "json", "xml", "log", "kt", "java",
            "yaml", "yml", "ini", "cfg", "conf", "properties", "html", "css", "js", "ts"
        )
        val DOCUMENT_EXTENSIONS = PDF_EXTENSIONS + TEXT_EXTENSIONS + setOf(
            "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "epub"
        )

        fun fromFileName(name: String, isDirectory: Boolean): FileCategory {
            if (isDirectory) return DIRECTORY
            val dot = name.lastIndexOf('.')
            val ext = if (dot > 0 && dot < name.length - 1) {
                name.substring(dot + 1).lowercase(Locale.ROOT)
            } else {
                ""
            }
            return when {
                ext in IMAGE_EXTENSIONS -> IMAGE
                ext in VIDEO_EXTENSIONS -> VIDEO
                ext in PDF_EXTENSIONS -> PDF
                ext in TEXT_EXTENSIONS -> TEXT
                else -> OFFICE_OR_OTHER
            }
        }
    }
}
