package com.local.swipeclean.ui.session

import com.local.swipeclean.data.db.KeptFileRepository
import com.local.swipeclean.data.storage.StoragePathRules
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.domain.deck.SwipeDeckState
import com.local.swipeclean.domain.deck.SwipeDeckStateMachine
import com.local.swipeclean.domain.filter.FileSafetyFilter
import com.local.swipeclean.domain.model.DeletionFailure
import com.local.swipeclean.domain.model.DeletionReport
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.SessionOptions
import com.local.swipeclean.domain.model.SwipeDecision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ActiveSessionUiState(
    val folderPath: String = StoragePathRules.DCIM,
    val options: SessionOptions = SessionOptions(),
    val deckState: SwipeDeckState = SwipeDeckState(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val keptHistoryCountInFolder: Int = 0
) {
    val folderDisplayName: String
        get() {
            val normalized = StoragePathRules.normalizePath(folderPath)
            return normalized.substringAfterLast('/').ifBlank { "Internal Storage" }
        }
}

class SwipeSessionController(
    private val storageRepository: StorageRepository,
    private val keptFileRepository: KeptFileRepository
) {
    private val stateMachine = SwipeDeckStateMachine()
    private val actionMutex = Mutex()

    private val _uiState = MutableStateFlow(ActiveSessionUiState())
    val uiState: StateFlow<ActiveSessionUiState> = _uiState.asStateFlow()

    suspend fun startFolderSession(
        folderPath: String,
        options: SessionOptions
    ) = actionMutex.withLock {
        val normalized = StoragePathRules.normalizePath(folderPath)
        _uiState.update {
            it.copy(
                folderPath = normalized,
                options = options,
                isLoading = true,
                errorMessage = null
            )
        }

        val entriesResult = storageRepository.listEntries(normalized)
        entriesResult.fold(
            onSuccess = { rawEntries ->
                val keptPaths = if (options.hidePreviouslyKept) {
                    keptFileRepository.getMatchingKeptPaths(normalized, rawEntries)
                } else {
                    emptySet()
                }
                val keptCount = keptFileRepository.countKeptInFolder(normalized)
                val filteredDeck = FileSafetyFilter.filterAndSort(
                    entries = rawEntries,
                    options = options,
                    keptPathsToHide = keptPaths
                )
                val sameFolderPending = if (_uiState.value.folderPath == normalized) {
                    val diskPaths = rawEntries.mapTo(hashSetOf()) { it.path }
                    stateMachine.state.pendingDelete.filter { it.path in diskPaths }
                } else {
                    emptyList()
                }
                val nextDeckState = stateMachine.loadDeck(
                    files = filteredDeck,
                    initialPendingDelete = sameFolderPending
                )
                _uiState.update {
                    it.copy(
                        folderPath = normalized,
                        options = options,
                        deckState = nextDeckState,
                        isLoading = false,
                        errorMessage = null,
                        keptHistoryCountInFolder = keptCount
                    )
                }
            },
            onFailure = { error ->
                stateMachine.clearSession()
                _uiState.update {
                    it.copy(
                        deckState = stateMachine.state,
                        isLoading = false,
                        errorMessage = error.message ?: "Unable to open folder"
                    )
                }
            }
        )
    }

    suspend fun stageDuplicatesForReview(
        folderPath: String,
        options: SessionOptions,
        duplicates: List<FileEntry>
    ) = actionMutex.withLock {
        val normalized = StoragePathRules.normalizePath(folderPath)
        val sameFolder = _uiState.value.folderPath == normalized
        val nextState = if (sameFolder) {
            stateMachine.stageAdditionalDuplicates(duplicates)
        } else {
            stateMachine.loadDeck(files = emptyList(), initialPendingDelete = duplicates)
        }
        val keptCount = keptFileRepository.countKeptInFolder(normalized)
        _uiState.update {
            it.copy(
                folderPath = normalized,
                options = options,
                deckState = nextState,
                isLoading = false,
                errorMessage = null,
                keptHistoryCountInFolder = keptCount
            )
        }
    }

    suspend fun swipeRightKeep(): FileEntry? = actionMutex.withLock {
        val kept = stateMachine.swipeRightKeep() ?: return null
        keptFileRepository.markKept(kept)
        val keptCount = keptFileRepository.countKeptInFolder(_uiState.value.folderPath)
        _uiState.update {
            it.copy(
                deckState = stateMachine.state,
                keptHistoryCountInFolder = keptCount
            )
        }
        kept
    }

    suspend fun swipeLeftQueueDelete(): FileEntry? = actionMutex.withLock {
        val queued = stateMachine.swipeLeftQueueDelete() ?: return null
        _uiState.update { it.copy(deckState = stateMachine.state) }
        queued
    }

    suspend fun undo(): SwipeDecision? = actionMutex.withLock {
        val undone = stateMachine.undo() ?: return null
        if (undone.decision == SwipeDecision.KEEP) {
            keptFileRepository.unmarkKept(undone.file.path)
        }
        val keptCount = keptFileRepository.countKeptInFolder(_uiState.value.folderPath)
        _uiState.update {
            it.copy(
                deckState = stateMachine.state,
                keptHistoryCountInFolder = keptCount
            )
        }
        undone.decision
    }

    suspend fun rescueFromPendingDelete(path: String): FileEntry? = actionMutex.withLock {
        val rescued = stateMachine.rescueFromPendingDelete(path) ?: return null
        keptFileRepository.markKept(rescued)
        val keptCount = keptFileRepository.countKeptInFolder(_uiState.value.folderPath)
        _uiState.update {
            it.copy(
                deckState = stateMachine.state,
                keptHistoryCountInFolder = keptCount
            )
        }
        rescued
    }

    suspend fun rescueAllPendingDelete(): Int = actionMutex.withLock {
        val paths = stateMachine.state.pendingDelete.map { it.path }
        if (paths.isEmpty()) return 0
        paths.forEach { path ->
            val rescued = stateMachine.rescueFromPendingDelete(path)
            if (rescued != null) {
                keptFileRepository.markKept(rescued)
            }
        }
        val keptCount = keptFileRepository.countKeptInFolder(_uiState.value.folderPath)
        _uiState.update {
            it.copy(
                deckState = stateMachine.state,
                keptHistoryCountInFolder = keptCount
            )
        }
        paths.size
    }

    suspend fun resetKeptHistoryForCurrentFolder(): Int {
        val folder = _uiState.value.folderPath
        val cleared = keptFileRepository.resetFolderHistory(folder)
        startFolderSession(folder, _uiState.value.options)
        return cleared
    }

    suspend fun executePermanentDelete(
        onProgress: (completed: Int, total: Int) -> Unit
    ): DeletionReport = withContext(Dispatchers.IO) {
        val targets = actionMutex.withLock { stateMachine.state.pendingDelete.toList() }
        val total = targets.size
        if (total == 0) {
            return@withContext DeletionReport(0, 0, 0L, emptyList())
        }

        val deletedPaths = hashSetOf<String>()
        val failures = mutableListOf<DeletionFailure>()
        var freedBytes = 0L

        targets.forEachIndexed { index, entry ->
            val result = storageRepository.deleteFile(entry.path)
            result.fold(
                onSuccess = { deleted ->
                    if (deleted) {
                        deletedPaths.add(entry.path)
                        freedBytes += entry.sizeBytes
                    } else {
                        val stillExists = storageRepository.exists(entry.path).getOrDefault(true)
                        if (!stillExists) {
                            deletedPaths.add(entry.path)
                            freedBytes += entry.sizeBytes
                        } else {
                            failures.add(
                                DeletionFailure(
                                    file = entry,
                                    reason = "File could not be deleted (permission denied or in use)."
                                )
                            )
                        }
                    }
                },
                onFailure = { error ->
                    failures.add(
                        DeletionFailure(
                            file = entry,
                            reason = error.message ?: "Unexpected deletion error"
                        )
                    )
                }
            )
            onProgress(index + 1, total)
        }

        actionMutex.withLock {
            val updated = stateMachine.markPermanentlyDeleted(deletedPaths)
            _uiState.update { it.copy(deckState = updated) }
        }

        DeletionReport(
            requestedCount = total,
            deletedCount = deletedPaths.size,
            freedBytes = freedBytes,
            failures = failures
        )
    }
}
