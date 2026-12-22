package com.local.swipeclean.domain.deck

import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.SwipeDecision
import com.local.swipeclean.domain.model.SwipeHistoryEntry

data class SwipeDeckState(
    val deck: List<FileEntry> = emptyList(),
    val currentIndex: Int = 0,
    val keptInSession: List<FileEntry> = emptyList(),
    val pendingDelete: List<FileEntry> = emptyList(),
    val history: List<SwipeHistoryEntry> = emptyList()
) {
    val currentCard: FileEntry?
        get() = deck.getOrNull(currentIndex)

    val preloadWindow: List<FileEntry>
        get() = if (currentIndex < deck.size) {
            deck.subList(currentIndex, minOf(currentIndex + 3, deck.size))
        } else {
            emptyList()
        }

    val totalCount: Int get() = deck.size
    val reviewedCount: Int get() = currentIndex.coerceAtMost(deck.size)
    val isComplete: Boolean get() = currentIndex >= deck.size
    val canUndo: Boolean get() = history.isNotEmpty()
    val pendingDeleteCount: Int get() = pendingDelete.size
    val pendingDeleteBytes: Long get() = pendingDelete.sumOf { it.sizeBytes }
}

/**
 * Pure deterministic state machine for the Swipe Deck.
 * Guarantees:
 * - Swiping right (KEEP) never mutates or moves files; only marks them kept.
 * - Swiping left (QUEUE_DELETE) only stages files in [SwipeDeckState.pendingDelete].
 * - Undo cleanly restores the immediately previous card from either KEEP or QUEUE_DELETE.
 */
class SwipeDeckStateMachine(
    initialState: SwipeDeckState = SwipeDeckState()
) {
    var state: SwipeDeckState = initialState
        private set

    fun loadDeck(
        files: List<FileEntry>,
        initialPendingDelete: List<FileEntry> = emptyList()
    ): SwipeDeckState {
        val pendingPaths = initialPendingDelete.mapTo(hashSetOf()) { it.path }
        val filteredDeck = files.filterNot { it.path in pendingPaths }
        state = SwipeDeckState(
            deck = filteredDeck,
            currentIndex = 0,
            keptInSession = emptyList(),
            pendingDelete = initialPendingDelete.distinctBy { it.path },
            history = emptyList()
        )
        return state
    }

    /**
     * Resumes a deck from a fresh scan of disk files while excluding already-kept paths
     * and preserving any staged Pending Delete items that still exist on disk.
     */
    fun resumeDeck(
        scannedEligibleFiles: List<FileEntry>,
        persistedKeptPaths: Set<String>
    ): SwipeDeckState {
        val diskPaths = scannedEligibleFiles.mapTo(hashSetOf()) { it.path }
        val survivingPending = state.pendingDelete.filter { it.path in diskPaths }
        val pendingPaths = survivingPending.mapTo(hashSetOf()) { it.path }

        val remainingDeck = scannedEligibleFiles.filter { entry ->
            entry.path !in persistedKeptPaths && entry.path !in pendingPaths
        }
        state = SwipeDeckState(
            deck = remainingDeck,
            currentIndex = 0,
            keptInSession = emptyList(),
            pendingDelete = survivingPending,
            history = emptyList()
        )
        return state
    }

    fun swipeRightKeep(): FileEntry? {
        val card = state.currentCard ?: return null
        state = state.copy(
            currentIndex = state.currentIndex + 1,
            keptInSession = state.keptInSession + card,
            history = state.history + SwipeHistoryEntry(card, SwipeDecision.KEEP)
        )
        return card
    }

    fun swipeLeftQueueDelete(): FileEntry? {
        val card = state.currentCard ?: return null
        val updatedPending = if (state.pendingDelete.any { it.path == card.path }) {
            state.pendingDelete
        } else {
            state.pendingDelete + card
        }
        state = state.copy(
            currentIndex = state.currentIndex + 1,
            pendingDelete = updatedPending,
            history = state.history + SwipeHistoryEntry(card, SwipeDecision.QUEUE_DELETE)
        )
        return card
    }

    fun undo(): SwipeHistoryEntry? {
        val last = state.history.lastOrNull() ?: return null
        val newHistory = state.history.dropLast(1)
        val newIndex = (state.currentIndex - 1).coerceAtLeast(0)
        val newKept = if (last.decision == SwipeDecision.KEEP) {
            state.keptInSession.filterNot { it.path == last.file.path }
        } else {
            state.keptInSession
        }
        val newPending = if (last.decision == SwipeDecision.QUEUE_DELETE) {
            state.pendingDelete.filterNot { it.path == last.file.path }
        } else {
            state.pendingDelete
        }
        state = state.copy(
            currentIndex = newIndex,
            keptInSession = newKept,
            pendingDelete = newPending,
            history = newHistory
        )
        return last
    }

    fun stageAdditionalDuplicates(duplicates: List<FileEntry>): SwipeDeckState {
        val existingPaths = state.pendingDelete.mapTo(hashSetOf()) { it.path }
        val additions = duplicates.filter { it.path !in existingPaths }
        if (additions.isEmpty()) return state
        val additionPaths = additions.mapTo(hashSetOf()) { it.path }

        // Remove newly queued items from remaining unreviewed deck cards if present
        val reviewedPrefix = state.deck.take(state.currentIndex)
        val remainingSuffix = state.deck.drop(state.currentIndex).filterNot { it.path in additionPaths }
        state = state.copy(
            deck = reviewedPrefix + remainingSuffix,
            pendingDelete = state.pendingDelete + additions
        )
        return state
    }

    /**
     * Rescues a file from the Pending Delete queue back to Keep.
     */
    fun rescueFromPendingDelete(path: String): FileEntry? {
        val target = state.pendingDelete.firstOrNull { it.path == path } ?: return null
        val updatedHistory = state.history.map { entry ->
            if (entry.file.path == path && entry.decision == SwipeDecision.QUEUE_DELETE) {
                entry.copy(decision = SwipeDecision.KEEP)
            } else {
                entry
            }
        }
        state = state.copy(
            pendingDelete = state.pendingDelete.filterNot { it.path == path },
            keptInSession = if (state.keptInSession.any { it.path == path }) {
                state.keptInSession
            } else {
                state.keptInSession + target
            },
            history = updatedHistory
        )
        return target
    }

    /**
     * Removes files that were permanently deleted from disk on the Review screen.
     * Also clears them from Undo history since deleted files cannot be undone.
     */
    fun markPermanentlyDeleted(deletedPaths: Set<String>): SwipeDeckState {
        if (deletedPaths.isEmpty()) return state
        state = state.copy(
            pendingDelete = state.pendingDelete.filterNot { it.path in deletedPaths },
            history = state.history.filterNot { it.file.path in deletedPaths }
        )
        return state
    }

    fun clearSession() {
        state = SwipeDeckState()
    }
}
