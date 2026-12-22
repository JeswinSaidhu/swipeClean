package com.local.swipeclean.ui.home

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.local.swipeclean.data.db.KeptFileRepository
import com.local.swipeclean.data.storage.StoragePathRules
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.domain.duplicate.DuplicateFinder
import com.local.swipeclean.domain.filter.FileSafetyFilter
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.FileTypeFilter
import com.local.swipeclean.domain.model.SessionOptions
import com.local.swipeclean.domain.model.SortOrder
import com.local.swipeclean.shizuku.ShizukuConnectionManager
import com.local.swipeclean.shizuku.ShizukuStatus
import com.local.swipeclean.ui.session.SwipeSessionController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale

data class SubfolderStats(
    val fileCount: Int,
    val totalBytes: Long,
    val isLoading: Boolean = false
)

data class DuplicateScanProgress(
    val isScanning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0
)

data class BreadcrumbSegment(
    val label: String,
    val path: String
)

data class HomeUiState(
    val currentPath: String = StoragePathRules.STORAGE_ROOT,
    val hasHistoryBack: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val isLoadingFolder: Boolean = false,
    val folderError: String? = null,
    val subfolders: List<FileEntry> = emptyList(),
    val subfolderStats: Map<String, SubfolderStats> = emptyMap(),
    val rawFilesInFolder: List<FileEntry> = emptyList(),
    val eligibleFileCount: Int = 0,
    val eligibleTotalBytes: Long = 0L,
    val keptHistoryCount: Int = 0,
    val options: SessionOptions = SessionOptions(),
    val duplicateScan: DuplicateScanProgress = DuplicateScanProgress(),
    val snackbarMessage: String? = null
) {
    val canNavigateUp: Boolean
        get() {
            val normalized = StoragePathRules.normalizePath(currentPath)
            return normalized != StoragePathRules.STORAGE_ROOT &&
                normalized.startsWith(StoragePathRules.STORAGE_ROOT)
        }

    val canNavigateBack: Boolean
        get() = hasHistoryBack || canNavigateUp

    val requiresShizuku: Boolean
        get() = StoragePathRules.requiresShizuku(currentPath)

    val displayFolderName: String
        get() {
            val normalized = StoragePathRules.normalizePath(currentPath)
            return if (normalized == StoragePathRules.STORAGE_ROOT) {
                "Internal Storage"
            } else {
                normalized.substringAfterLast('/').ifBlank { "Internal Storage" }
            }
        }

    val breadcrumbs: List<BreadcrumbSegment>
        get() {
            val normalized = StoragePathRules.normalizePath(currentPath)
            val root = StoragePathRules.STORAGE_ROOT
            val segments = mutableListOf(BreadcrumbSegment("Storage", root))
            if (normalized.length > root.length && normalized.startsWith("$root/")) {
                val relative = normalized.removePrefix("$root/")
                var running = root
                relative.split('/').filter { it.isNotBlank() }.forEach { part ->
                    running = "$running/$part"
                    segments.add(BreadcrumbSegment(part, running))
                }
            }
            return segments
        }
}

class HomeViewModel(
    private val storageRepository: StorageRepository,
    private val keptFileRepository: KeptFileRepository,
    private val duplicateFinder: DuplicateFinder,
    private val shizukuManager: ShizukuConnectionManager,
    private val sessionController: SwipeSessionController
) : ViewModel() {

    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuManager.status
    val shizukuWasEverConnected: StateFlow<Boolean> = shizukuManager.wasEverConnected

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val navigationHistory = ArrayDeque<String>()
    private var browseJob: Job? = null
    private var statsJob: Job? = null
    private var duplicateJob: Job? = null
    private var cachedKeptPaths: Set<String> = emptySet()

    init {
        refreshPermissions()
        navigateTo(StoragePathRules.STORAGE_ROOT, recordHistory = false)

        viewModelScope.launch {
            shizukuManager.status.collect { status ->
                if (status == ShizukuStatus.CONNECTED &&
                    _uiState.value.requiresShizuku &&
                    _uiState.value.folderError != null
                ) {
                    loadCurrentFolder()
                }
            }
        }
    }

    fun refreshPermissions() {
        val granted = Environment.isExternalStorageManager()
        _uiState.update { it.copy(hasAllFilesAccess = granted) }
        shizukuManager.refreshStatus()
        if (granted && _uiState.value.folderError != null && !_uiState.value.requiresShizuku) {
            loadCurrentFolder()
        }
    }

    fun navigateTo(path: String, recordHistory: Boolean = true) {
        val normalized = StoragePathRules.normalizePath(path)
        val previous = StoragePathRules.normalizePath(_uiState.value.currentPath)
        if (recordHistory && normalized != previous) {
            navigationHistory.addLast(previous)
            if (navigationHistory.size > 40) {
                navigationHistory.removeFirst()
            }
        }
        _uiState.update {
            it.copy(
                currentPath = normalized,
                hasHistoryBack = navigationHistory.isNotEmpty(),
                folderError = null
            )
        }
        loadCurrentFolder()
    }

    /**
     * Handles system Back gesture / Back button cleanly:
     * 1. Pops previous visited folder from history if available.
     * 2. Otherwise walks up to parent folder until Storage Root.
     * Returns true if handled internally (preventing app close).
     */
    fun navigateBack(): Boolean {
        if (navigationHistory.isNotEmpty()) {
            val previous = navigationHistory.removeLast()
            _uiState.update {
                it.copy(
                    currentPath = previous,
                    hasHistoryBack = navigationHistory.isNotEmpty(),
                    folderError = null
                )
            }
            loadCurrentFolder()
            return true
        }
        if (_uiState.value.canNavigateUp) {
            navigateUp()
            return true
        }
        return false
    }

    fun navigateUp() {
        val current = StoragePathRules.normalizePath(_uiState.value.currentPath)
        if (current == StoragePathRules.STORAGE_ROOT) return
        val parent = current.substringBeforeLast('/', StoragePathRules.STORAGE_ROOT)
        val safeParent = if (parent.length < StoragePathRules.STORAGE_ROOT.length) {
            StoragePathRules.STORAGE_ROOT
        } else {
            parent
        }
        navigateTo(safeParent, recordHistory = false)
    }

    fun loadCurrentFolder() {
        browseJob?.cancel()
        statsJob?.cancel()
        val targetPath = _uiState.value.currentPath

        browseJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingFolder = true,
                    folderError = null,
                    subfolders = emptyList(),
                    subfolderStats = emptyMap(),
                    rawFilesInFolder = emptyList()
                )
            }

            val result = storageRepository.listEntries(targetPath)
            result.fold(
                onSuccess = { entries ->
                    val dirs = entries
                        .filter { it.isDirectory }
                        .sortedBy { it.name.lowercase(Locale.ROOT) }
                    val files = entries.filterNot { it.isDirectory }

                    val keptPaths = keptFileRepository.getMatchingKeptPaths(targetPath, files)
                    val keptCount = keptFileRepository.countKeptInFolder(targetPath)
                    cachedKeptPaths = keptPaths

                    val options = _uiState.value.options
                    val eligible = FileSafetyFilter.filterAndSort(
                        entries = files,
                        options = options,
                        keptPathsToHide = if (options.hidePreviouslyKept) keptPaths else emptySet()
                    )

                    _uiState.update {
                        it.copy(
                            isLoadingFolder = false,
                            folderError = null,
                            subfolders = dirs,
                            rawFilesInFolder = files,
                            eligibleFileCount = eligible.size,
                            eligibleTotalBytes = eligible.sumOf { f -> f.sizeBytes },
                            keptHistoryCount = keptCount
                        )
                    }
                    loadSubfolderStatsAsync(dirs)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingFolder = false,
                            folderError = err.message ?: "Unable to read folder",
                            subfolders = emptyList(),
                            rawFilesInFolder = emptyList(),
                            eligibleFileCount = 0,
                            eligibleTotalBytes = 0L
                        )
                    }
                }
            )
        }
    }

    private fun loadSubfolderStatsAsync(subfolders: List<FileEntry>) {
        if (subfolders.isEmpty()) return
        statsJob?.cancel()
        statsJob = viewModelScope.launch(Dispatchers.IO) {
            val semaphore = Semaphore(4)
            subfolders.forEach { dir ->
                _uiState.update { state ->
                    state.copy(
                        subfolderStats = state.subfolderStats + (
                            dir.path to SubfolderStats(0, 0L, isLoading = true)
                            )
                    )
                }
            }
            subfolders.forEach { dir ->
                launch {
                    semaphore.withPermit {
                        val children = storageRepository.listEntries(dir.path).getOrNull().orEmpty()
                        val fileChildren = children.filterNot { it.isDirectory }
                        val stats = SubfolderStats(
                            fileCount = fileChildren.size,
                            totalBytes = fileChildren.sumOf { it.sizeBytes },
                            isLoading = false
                        )
                        _uiState.update { state ->
                            state.copy(subfolderStats = state.subfolderStats + (dir.path to stats))
                        }
                    }
                }
            }
        }
    }

    fun updateFileTypeFilter(filter: FileTypeFilter) {
        updateOptions { it.copy(fileTypeFilter = filter) }
    }

    fun updateSortOrder(order: SortOrder) {
        updateOptions { it.copy(sortOrder = order) }
    }

    fun updateHidePreviouslyKept(hide: Boolean) {
        updateOptions { it.copy(hidePreviouslyKept = hide) }
    }

    fun updateIncludeProtectedSystemFiles(include: Boolean) {
        updateOptions { it.copy(includeProtectedSystemFiles = include) }
    }

    private fun updateOptions(transform: (SessionOptions) -> SessionOptions) {
        val current = _uiState.value
        val updatedOptions = transform(current.options)
        val eligible = FileSafetyFilter.filterAndSort(
            entries = current.rawFilesInFolder,
            options = updatedOptions,
            keptPathsToHide = if (updatedOptions.hidePreviouslyKept) cachedKeptPaths else emptySet()
        )
        _uiState.update {
            it.copy(
                options = updatedOptions,
                eligibleFileCount = eligible.size,
                eligibleTotalBytes = eligible.sumOf { f -> f.sizeBytes }
            )
        }
    }

    fun resetKeptHistoryForCurrentFolder() {
        val folderPath = _uiState.value.currentPath
        viewModelScope.launch {
            val cleared = keptFileRepository.resetFolderHistory(folderPath)
            cachedKeptPaths = emptySet()
            val current = _uiState.value
            val eligible = FileSafetyFilter.filterAndSort(
                entries = current.rawFilesInFolder,
                options = current.options,
                keptPathsToHide = emptySet()
            )
            _uiState.update {
                it.copy(
                    keptHistoryCount = 0,
                    eligibleFileCount = eligible.size,
                    eligibleTotalBytes = eligible.sumOf { f -> f.sizeBytes },
                    snackbarMessage = if (cleared > 0) {
                        "Reset kept history for $cleared files."
                    } else {
                        "No kept history in this folder."
                    }
                )
            }
        }
    }

    fun startSwipeSession(onReady: () -> Unit) {
        val state = _uiState.value
        viewModelScope.launch {
            sessionController.startFolderSession(state.currentPath, state.options)
            onReady()
        }
    }

    fun scanAndQueueDuplicates(onDuplicatesReady: () -> Unit) {
        if (_uiState.value.duplicateScan.isScanning) return
        duplicateJob?.cancel()
        val state = _uiState.value

        duplicateJob = viewModelScope.launch {
            _uiState.update {
                it.copy(duplicateScan = DuplicateScanProgress(isScanning = true, 0, 0))
            }
            val result = duplicateFinder.findExactDuplicates(
                entries = state.rawFilesInFolder,
                includeProtectedSystemFiles = state.options.includeProtectedSystemFiles,
                computeSha256 = { entry -> storageRepository.computeSha256(entry.path) },
                onProgress = { completed, total ->
                    _uiState.update {
                        it.copy(
                            duplicateScan = DuplicateScanProgress(
                                isScanning = true,
                                completed = completed,
                                total = total
                            )
                        )
                    }
                }
            )
            _uiState.update {
                it.copy(duplicateScan = DuplicateScanProgress(isScanning = false))
            }

            if (result.queuedDuplicates.isEmpty()) {
                _uiState.update {
                    it.copy(snackbarMessage = "No exact duplicates found in this folder.")
                }
            } else {
                sessionController.stageDuplicatesForReview(
                    folderPath = state.currentPath,
                    options = state.options,
                    duplicates = result.queuedDuplicates
                )
                onDuplicatesReady()
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    class Factory(
        private val storageRepository: StorageRepository,
        private val keptFileRepository: KeptFileRepository,
        private val duplicateFinder: DuplicateFinder,
        private val shizukuManager: ShizukuConnectionManager,
        private val sessionController: SwipeSessionController
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                storageRepository = storageRepository,
                keptFileRepository = keptFileRepository,
                duplicateFinder = duplicateFinder,
                shizukuManager = shizukuManager,
                sessionController = sessionController
            ) as T
        }
    }
}
