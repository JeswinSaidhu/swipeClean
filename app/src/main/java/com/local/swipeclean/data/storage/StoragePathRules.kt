package com.local.swipeclean.data.storage

object StoragePathRules {
    const val STORAGE_ROOT = "/storage/emulated/0"
    const val ANDROID_OBB = "$STORAGE_ROOT/Android/obb"
    const val ANDROID_DATA = "$STORAGE_ROOT/Android/data"
    const val ANDROID_MEDIA = "$STORAGE_ROOT/Android/media"
    const val DCIM = "$STORAGE_ROOT/DCIM"
    const val DOWNLOADS = "$STORAGE_ROOT/Download"
    const val DOCUMENTS = "$STORAGE_ROOT/Documents"

    data class QuickJumpTarget(
        val label: String,
        val path: String,
        val usesShizuku: Boolean
    )

    val quickJumpTargets: List<QuickJumpTarget> = listOf(
        QuickJumpTarget("DCIM", DCIM, usesShizuku = false),
        QuickJumpTarget("Downloads", DOWNLOADS, usesShizuku = false),
        QuickJumpTarget("Documents", DOCUMENTS, usesShizuku = false),
        QuickJumpTarget("Android/media", ANDROID_MEDIA, usesShizuku = false),
        QuickJumpTarget("Android/data", ANDROID_DATA, usesShizuku = true),
        QuickJumpTarget("Android/obb", ANDROID_OBB, usesShizuku = true)
    )

    fun normalizePath(path: String): String {
        val collapsed = path.replace(Regex("/+"), "/")
        return if (collapsed.length > 1) collapsed.trimEnd('/') else collapsed
    }

    /**
     * Only Android/data and Android/obb (and their children) require Shizuku.
     * Android/media and standard folders use Direct Storage (MANAGE_EXTERNAL_STORAGE).
     */
    fun requiresShizuku(path: String): Boolean {
        val normalized = normalizePath(path)
        return normalized == ANDROID_DATA ||
            normalized.startsWith("$ANDROID_DATA/") ||
            normalized == ANDROID_OBB ||
            normalized.startsWith("$ANDROID_OBB/")
    }
}
