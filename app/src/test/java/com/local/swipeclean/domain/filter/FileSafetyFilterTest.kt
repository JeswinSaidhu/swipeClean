package com.local.swipeclean.domain.filter

import com.local.swipeclean.data.storage.StoragePathRules
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.FileTypeFilter
import com.local.swipeclean.domain.model.SessionOptions
import com.local.swipeclean.domain.model.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileSafetyFilterTest {

    private fun entry(
        name: String,
        sizeBytes: Long = 1024L,
        lastModified: Long = 1000L,
        isDirectory: Boolean = false
    ) = FileEntry(
        name = name,
        path = "/storage/emulated/0/Android/obb/com.example.game/$name",
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        isDirectory = isDirectory
    )

    @Test
    fun excludesProtectedFilesAndDirectoriesByDefault() {
        val dir = entry("cache_dir", isDirectory = true)
        val obb = entry("main.123.com.example.game.obb")
        val obbUpper = entry("PATCH.124.OBB")
        val nomedia = entry(".nomedia")
        val db = entry("app.db")
        val dbWal = entry("app.db-wal")
        val dbShm = entry("app.db-shm")
        val sqlite = entry("user_data.sqlite")
        val sqlite3 = entry("legacy.sqlite3")

        val photo = entry("screenshot.png")
        val video = entry("clip.mp4")
        val pdf = entry("manual.pdf")
        val log = entry("crash.log")

        val all = listOf(dir, obb, obbUpper, nomedia, db, dbWal, dbShm, sqlite, sqlite3, photo, video, pdf, log)

        val defaultFiltered = FileSafetyFilter.filterAndSort(all, SessionOptions())
        assertEquals(
            setOf(photo.name, video.name, pdf.name, log.name),
            defaultFiltered.map { it.name }.toSet()
        )
    }

    @Test
    fun unlockingProtectedToggleAllowsSystemFilesButStillExcludesDirectories() {
        val dir = entry("subfolder", isDirectory = true)
        val obb = entry("main.1.obb")
        val db = entry("state.db")
        val photo = entry("pic.jpg")

        val unlocked = FileSafetyFilter.filterAndSort(
            entries = listOf(dir, obb, db, photo),
            options = SessionOptions(includeProtectedSystemFiles = true)
        )

        assertFalse(unlocked.any { it.isDirectory })
        assertEquals(setOf("main.1.obb", "state.db", "pic.jpg"), unlocked.map { it.name }.toSet())
    }

    @Test
    fun appliesTypeFilterSortOrderAndHiddenKeptPaths() {
        val smallPhoto = entry("b_small.jpg", sizeBytes = 500L, lastModified = 200L)
        val bigPhoto = entry("a_big.heic", sizeBytes = 5000L, lastModified = 100L)
        val keptPhoto = entry("kept.webp", sizeBytes = 9000L, lastModified = 300L)
        val video = entry("movie.mkv", sizeBytes = 100_000L, lastModified = 50L)

        val photosLargest = FileSafetyFilter.filterAndSort(
            entries = listOf(smallPhoto, bigPhoto, keptPhoto, video),
            options = SessionOptions(
                fileTypeFilter = FileTypeFilter.PHOTOS,
                sortOrder = SortOrder.LARGEST_FIRST,
                hidePreviouslyKept = true
            ),
            keptPathsToHide = setOf(keptPhoto.path)
        )
        assertEquals(listOf(bigPhoto, smallPhoto), photosLargest)

        val oldestFirst = FileSafetyFilter.filterAndSort(
            entries = listOf(smallPhoto, bigPhoto, video),
            options = SessionOptions(sortOrder = SortOrder.OLDEST_FIRST)
        )
        assertEquals(listOf(video, bigPhoto, smallPhoto), oldestFirst)
    }

    @Test
    fun storagePathRulesRouteRestrictedFoldersToShizukuAndMediaToDirect() {
        assertTrue(StoragePathRules.requiresShizuku("/storage/emulated/0/Android/data"))
        assertTrue(StoragePathRules.requiresShizuku("/storage/emulated/0/Android/data/com.whatsapp/files"))
        assertTrue(StoragePathRules.requiresShizuku("/storage/emulated/0/Android/obb"))
        assertTrue(StoragePathRules.requiresShizuku("/storage/emulated/0/Android/obb/com.game/"))

        assertFalse(StoragePathRules.requiresShizuku("/storage/emulated/0/Android/media"))
        assertFalse(StoragePathRules.requiresShizuku("/storage/emulated/0/Android/media/com.whatsapp"))
        assertFalse(StoragePathRules.requiresShizuku("/storage/emulated/0/DCIM/Camera"))
        assertFalse(StoragePathRules.requiresShizuku("/storage/emulated/0/Download"))
    }
}
