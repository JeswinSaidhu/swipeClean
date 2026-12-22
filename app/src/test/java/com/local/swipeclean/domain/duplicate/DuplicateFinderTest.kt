package com.local.swipeclean.domain.duplicate

import com.local.swipeclean.domain.model.FileEntry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateFinderTest {

    private fun file(
        name: String,
        sizeBytes: Long,
        lastModified: Long,
        isDirectory: Boolean = false
    ) = FileEntry(
        name = name,
        path = "/storage/emulated/0/Download/$name",
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        isDirectory = isDirectory
    )

    @Test
    fun groupsBySizeFirstThenSha256AndPreservesOldestOriginal() = runTest {
        val uniqueSize = file("unique.jpg", sizeBytes = 1111L, lastModified = 10L)

        // Same size (2000), identical hash -> oldest (t=100) must be kept, newer 2 queued
        val dupOldest = file("photo_orig.jpg", sizeBytes = 2000L, lastModified = 100L)
        val dupCopy1 = file("photo_copy1.jpg", sizeBytes = 2000L, lastModified = 200L)
        val dupCopy2 = file("photo_copy2.jpg", sizeBytes = 2000L, lastModified = 300L)
        // Same size (2000), DIFFERENT hash -> must NOT be queued
        val sameSizeDiffContent = file("different_2000.jpg", sizeBytes = 2000L, lastModified = 250L)

        // Protected .obb files with identical size must be skipped by default
        val obb1 = file("main1.obb", sizeBytes = 9999L, lastModified = 10L)
        val obb2 = file("main2.obb", sizeBytes = 9999L, lastModified = 20L)

        val hashedPaths = mutableListOf<String>()
        val fakeHashes = mapOf(
            dupOldest.path to "hash_aaa",
            dupCopy1.path to "hash_aaa",
            dupCopy2.path to "hash_aaa",
            sameSizeDiffContent.path to "hash_bbb"
        )

        val progressEvents = mutableListOf<Pair<Int, Int>>()
        val finder = DuplicateFinder()
        val result = finder.findExactDuplicates(
            entries = listOf(uniqueSize, dupCopy2, dupOldest, sameSizeDiffContent, dupCopy1, obb1, obb2),
            includeProtectedSystemFiles = false,
            computeSha256 = { entry ->
                hashedPaths.add(entry.path)
                Result.success(fakeHashes.getValue(entry.path))
            },
            onProgress = { done, total -> progressEvents.add(done to total) }
        )

        // Unique size and protected .obb files must NEVER be hashed
        assertFalse(uniqueSize.path in hashedPaths)
        assertFalse(obb1.path in hashedPaths)
        assertFalse(obb2.path in hashedPaths)
        assertEquals(4, result.hashedFilesCount)
        assertEquals(4, progressEvents.size)
        assertEquals(4 to 4, progressEvents.last())

        // Exactly 1 duplicate group: oldest original kept, 2 copies queued
        assertEquals(1, result.groups.size)
        val group = result.groups.single()
        assertEquals(dupOldest, group.originalKept)
        assertEquals(listOf(dupCopy1, dupCopy2), group.duplicatesToQueue)
        assertEquals(listOf(dupCopy1, dupCopy2), result.queuedDuplicates)
        assertEquals(4000L, result.totalReclaimableBytes)
        assertTrue(sameSizeDiffContent !in result.queuedDuplicates)
    }
}
