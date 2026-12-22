package com.local.swipeclean.domain.deck

import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.SwipeDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeDeckStateMachineTest {

    private fun file(name: String, sizeBytes: Long = 1000L, lastModified: Long = 100L) = FileEntry(
        name = name,
        path = "/storage/emulated/0/DCIM/$name",
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        isDirectory = false
    )

    @Test
    fun keepAndQueueDeleteAndUndoFromBothStates() {
        val f1 = file("a.jpg", 500L)
        val f2 = file("b.mp4", 2500L)
        val f3 = file("c.pdf", 800L)
        val f4 = file("d.txt", 200L)

        val machine = SwipeDeckStateMachine()
        machine.loadDeck(listOf(f1, f2, f3, f4))

        assertEquals(f1, machine.state.currentCard)
        // Preload window must be capped at active + next 2 cards (3 total)
        assertEquals(listOf(f1, f2, f3), machine.state.preloadWindow)
        assertFalse(machine.state.canUndo)

        // 1. Swipe right -> Keep f1
        val kept = machine.swipeRightKeep()
        assertEquals(f1, kept)
        assertEquals(f2, machine.state.currentCard)
        assertEquals(listOf(f1), machine.state.keptInSession)
        assertTrue(machine.state.pendingDelete.isEmpty())
        assertEquals(1, machine.state.reviewedCount)
        assertTrue(machine.state.canUndo)

        // 2. Swipe left -> Queue f2 for pending delete
        val queued = machine.swipeLeftQueueDelete()
        assertEquals(f2, queued)
        assertEquals(f3, machine.state.currentCard)
        assertEquals(listOf(f2), machine.state.pendingDelete)
        assertEquals(1, machine.state.pendingDeleteCount)
        assertEquals(2500L, machine.state.pendingDeleteBytes)

        // 3. Undo from QUEUE_DELETE restores f2 and empties pendingDelete
        val undoDelete = machine.undo()
        assertEquals(f2, undoDelete?.file)
        assertEquals(SwipeDecision.QUEUE_DELETE, undoDelete?.decision)
        assertEquals(f2, machine.state.currentCard)
        assertTrue(machine.state.pendingDelete.isEmpty())
        assertEquals(1, machine.state.reviewedCount)

        // 4. Undo from KEEP restores f1 and empties keptInSession
        val undoKeep = machine.undo()
        assertEquals(f1, undoKeep?.file)
        assertEquals(SwipeDecision.KEEP, undoKeep?.decision)
        assertEquals(f1, machine.state.currentCard)
        assertTrue(machine.state.keptInSession.isEmpty())
        assertEquals(0, machine.state.reviewedCount)
        assertFalse(machine.state.canUndo)
        assertNull(machine.undo())
    }

    @Test
    fun rescueFromPendingDeleteMovesFileToKept() {
        val f1 = file("a.jpg", 1000L)
        val f2 = file("b.jpg", 2000L)

        val machine = SwipeDeckStateMachine()
        machine.loadDeck(listOf(f1, f2))
        machine.swipeLeftQueueDelete()
        machine.swipeLeftQueueDelete()

        assertTrue(machine.state.isComplete)
        assertEquals(2, machine.state.pendingDeleteCount)

        val rescued = machine.rescueFromPendingDelete(f1.path)
        assertEquals(f1, rescued)
        assertEquals(listOf(f2), machine.state.pendingDelete)
        assertEquals(listOf(f1), machine.state.keptInSession)
    }

    @Test
    fun resumeDeckHidesPersistedKeptAndPreservesSurvivingPending() {
        val f1 = file("kept.jpg", 1000L)
        val f2 = file("queued.jpg", 2000L)
        val f3 = file("remaining.jpg", 3000L)
        val f4 = file("new_file.jpg", 4000L)

        val machine = SwipeDeckStateMachine()
        machine.loadDeck(listOf(f1, f2, f3))
        machine.swipeRightKeep() // f1 kept
        machine.swipeLeftQueueDelete() // f2 queued

        // Simulate returning to folder later: f1 is in Room kept DB, f2 still on disk, f4 added
        val resumed = machine.resumeDeck(
            scannedEligibleFiles = listOf(f1, f2, f3, f4),
            persistedKeptPaths = setOf(f1.path)
        )

        assertEquals(listOf(f3, f4), resumed.deck)
        assertEquals(f3, resumed.currentCard)
        assertEquals(listOf(f2), resumed.pendingDelete)
        assertEquals(0, resumed.currentIndex)
    }

    @Test
    fun markPermanentlyDeletedRemovesFromPendingAndUndoHistory() {
        val f1 = file("delete_me.mp4", 9000L)
        val f2 = file("keep_me.jpg", 1000L)

        val machine = SwipeDeckStateMachine()
        machine.loadDeck(listOf(f1, f2))
        machine.swipeLeftQueueDelete()

        machine.markPermanentlyDeleted(setOf(f1.path))
        assertTrue(machine.state.pendingDelete.isEmpty())
        assertFalse(machine.state.canUndo)
        assertEquals(f2, machine.state.currentCard)
    }
}
