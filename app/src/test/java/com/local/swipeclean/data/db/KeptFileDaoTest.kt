package com.local.swipeclean.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.local.swipeclean.domain.model.FileEntry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeptFileDaoTest {

    private lateinit var database: SwipeCleanDatabase
    private lateinit var repository: KeptFileRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SwipeCleanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = KeptFileRepository(database.keptFileDao(), clock = { 1_700_000_000_000L })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun persistsKeptFilesAndInvalidatesWhenLastModifiedOrSizeChanges() = runTest {
        val folder = "/storage/emulated/0/DCIM/Camera"
        val original = FileEntry(
            name = "IMG_001.jpg",
            path = "$folder/IMG_001.jpg",
            sizeBytes = 4_200_000L,
            lastModified = 1_700_000_000L,
            isDirectory = false
        )
        val unmodifiedSecond = FileEntry(
            name = "IMG_002.jpg",
            path = "$folder/IMG_002.jpg",
            sizeBytes = 1_800_000L,
            lastModified = 1_700_000_500L,
            isDirectory = false
        )

        repository.markKept(original)
        repository.markKept(unmodifiedSecond)

        assertTrue(repository.isUnchangedAndKept(original))
        assertEquals(2, repository.countKeptInFolder(folder))

        // Simulate user editing IMG_001.jpg -> lastModified changes
        val modifiedTimestamp = original.copy(lastModified = original.lastModified + 5_000L)
        assertFalse(repository.isUnchangedAndKept(modifiedTimestamp))

        // Simulate size changing with same timestamp -> also invalidated
        val modifiedSize = original.copy(sizeBytes = original.sizeBytes + 128L)
        assertFalse(repository.isUnchangedAndKept(modifiedSize))

        val matchingPaths = repository.getMatchingKeptPaths(
            folderPath = folder,
            currentEntries = listOf(modifiedTimestamp, unmodifiedSecond)
        )
        assertEquals(setOf(unmodifiedSecond.path), matchingPaths)
    }

    @Test
    fun unmarkKeptAndResetFolderHistoryAreScopedToTargetFolder() = runTest {
        val dcimFile = FileEntry(
            name = "a.jpg",
            path = "/storage/emulated/0/DCIM/a.jpg",
            sizeBytes = 100L,
            lastModified = 10L,
            isDirectory = false
        )
        val dcimFile2 = FileEntry(
            name = "b.jpg",
            path = "/storage/emulated/0/DCIM/b.jpg",
            sizeBytes = 200L,
            lastModified = 20L,
            isDirectory = false
        )
        val downloadFile = FileEntry(
            name = "doc.pdf",
            path = "/storage/emulated/0/Download/doc.pdf",
            sizeBytes = 300L,
            lastModified = 30L,
            isDirectory = false
        )

        repository.markKept(dcimFile)
        repository.markKept(dcimFile2)
        repository.markKept(downloadFile)

        // Undo Keep for a single file
        repository.unmarkKept(dcimFile.path)
        assertFalse(repository.isUnchangedAndKept(dcimFile))
        assertTrue(repository.isUnchangedAndKept(dcimFile2))

        // Reset kept history for DCIM must not affect Download
        val cleared = repository.resetFolderHistory("/storage/emulated/0/DCIM")
        assertEquals(1, cleared)
        assertEquals(0, repository.countKeptInFolder("/storage/emulated/0/DCIM"))
        assertTrue(repository.isUnchangedAndKept(downloadFile))
    }
}
