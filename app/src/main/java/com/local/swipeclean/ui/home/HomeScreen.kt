package com.local.swipeclean.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.swipeclean.data.prefs.ThemeMode
import com.local.swipeclean.data.storage.StoragePathRules
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.FileTypeFilter
import com.local.swipeclean.domain.model.SortOrder
import com.local.swipeclean.shizuku.ShizukuStatus
import com.local.swipeclean.ui.components.FileFormatters
import com.local.swipeclean.ui.components.ShizukuDisconnectedBanner
import com.local.swipeclean.ui.components.StatusPillBar
import com.local.swipeclean.ui.theme.DeleteRed
import com.local.swipeclean.ui.theme.KeepGreen
import com.local.swipeclean.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onShizukuAction: (ShizukuStatus) -> Unit,
    onOpenDeck: () -> Unit,
    onOpenReview: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val shizukuWasEverConnected by viewModel.shizukuWasEverConnected.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showMenu by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showPermissionsSheet by remember { mutableStateOf(false) }
    var showProtectedUnlockDialog by remember { mutableStateOf(false) }
    var showResetKeptDialog by remember { mutableStateOf(false) }

    // System back dismisses sheets/menus first, then steps cleanly back through folder history
    BackHandler(enabled = showOptionsSheet || showPermissionsSheet) {
        showOptionsSheet = false
        showPermissionsSheet = false
    }
    BackHandler(enabled = !showOptionsSheet && !showPermissionsSheet && uiState.canNavigateBack) {
        viewModel.navigateBack()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    val permissionsHealthy = uiState.hasAllFilesAccess && shizukuStatus == ShizukuStatus.CONNECTED
    val statusDotColor = when {
        !uiState.hasAllFilesAccess -> WarningAmber
        shizukuStatus == ShizukuStatus.CONNECTED -> KeepGreen
        shizukuStatus == ShizukuStatus.BINDING || shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED -> WarningAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val hasNonDefaultOptions = uiState.options.fileTypeFilter != FileTypeFilter.ALL ||
        uiState.options.sortOrder != SortOrder.LARGEST_FIRST ||
        !uiState.options.hidePreviouslyKept ||
        uiState.options.includeProtectedSystemFiles

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (uiState.canNavigateBack) {
                        IconButton(onClick = { viewModel.navigateBack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to previous folder"
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = if (uiState.canNavigateUp) uiState.displayFolderName else "SwipeClean",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    // Clean deck filter/sort options button
                    IconButton(onClick = { showOptionsSheet = true }) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Deck options",
                                tint = if (hasNonDefaultOptions) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (hasNonDefaultOptions) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }

                    // Menu bar holding secondary tools & settings so the canvas stays clean
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Menu",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!uiState.hasAllFilesAccess) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(WarningAmber)
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            DropdownMenuItem(
                                text = { Text("Find Exact Duplicates") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                enabled = uiState.rawFilesInFolder.size >= 2 &&
                                    !uiState.isLoadingFolder &&
                                    !uiState.duplicateScan.isScanning,
                                onClick = {
                                    showMenu = false
                                    viewModel.scanAndQueueDuplicates(onOpenReview)
                                }
                            )

                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("Access & Shizuku")
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(statusDotColor)
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Security,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    showPermissionsSheet = true
                                }
                            )

                            val themeLabel = when (themeMode) {
                                ThemeMode.SYSTEM -> "Appearance: Auto"
                                ThemeMode.DARK -> "Appearance: Dark"
                                ThemeMode.LIGHT -> "Appearance: Light"
                            }
                            val themeIcon = when (themeMode) {
                                ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                ThemeMode.DARK -> Icons.Rounded.DarkMode
                                ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            }
                            DropdownMenuItem(
                                text = { Text(themeLabel) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = themeIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onCycleTheme()
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Refresh Folder") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    viewModel.loadCurrentFolder()
                                }
                            )

                            if (uiState.keptHistoryCount > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    thickness = 0.6.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                DropdownMenuItem(
                                    text = { Text("Reset Kept History (${uiState.keptHistoryCount})") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.RestartAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        showResetKeptDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Only show a quiet action banner when All Files Access is missing
            if (!uiState.hasAllFilesAccess) {
                item(key = "missing_storage_permission") {
                    CompactPermissionBanner(
                        title = "All Files Access required",
                        subtitle = "Grant storage access to browse and clean folders in place.",
                        actionLabel = "Grant",
                        accentColor = WarningAmber,
                        onAction = onRequestAllFilesAccess
                    )
                }
            }

            // 2. Show fallback banner only if Shizuku disconnects mid-session
            item(key = "shizuku_banner") {
                ShizukuDisconnectedBanner(
                    shizukuStatus = shizukuStatus,
                    wasEverConnected = shizukuWasEverConnected,
                    onReconnect = { onShizukuAction(shizukuStatus) }
                )
            }

            // 3. Compact, low-profile quick-jump strip
            item(key = "quick_jumps") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StoragePathRules.quickJumpTargets.forEach { target ->
                        val isSelected = StoragePathRules.normalizePath(uiState.currentPath) == target.path
                        QuickJumpPill(
                            target = target,
                            selected = isSelected,
                            onClick = { viewModel.navigateTo(target.path) }
                        )
                    }
                }
            }

            // 4. Interactive breadcrumb bar (only shown when nested inside a folder)
            if (uiState.canNavigateUp) {
                item(key = "breadcrumbs") {
                    BreadcrumbBar(
                        segments = uiState.breadcrumbs,
                        onSelectSegment = { segment -> viewModel.navigateTo(segment.path) }
                    )
                }
            }

            // 5. Focused Folder Clean Bar (only shown when folder has files or active duplicate scan)
            if (uiState.eligibleFileCount > 0 || uiState.duplicateScan.isScanning) {
                item(key = "clean_action_bar") {
                    CompactFolderCleanCard(
                        uiState = uiState,
                        hasNonDefaultOptions = hasNonDefaultOptions,
                        onStartSwiping = { viewModel.startSwipeSession(onOpenDeck) }
                    )
                }
            }

            // 6. Clean Grouped Subfolders List (star of the screen)
            item(key = "subfolders_list") {
                when {
                    uiState.isLoadingFolder -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.5.dp)
                        }
                    }

                    uiState.folderError != null -> {
                        FolderAccessErrorCard(
                            error = uiState.folderError.orEmpty(),
                            requiresShizuku = uiState.requiresShizuku,
                            onPrimaryFix = {
                                if (uiState.requiresShizuku) {
                                    onShizukuAction(shizukuStatus)
                                } else {
                                    onRequestAllFilesAccess()
                                }
                            },
                            onRetry = { viewModel.loadCurrentFolder() }
                        )
                    }

                    uiState.subfolders.isEmpty() -> {
                        if (uiState.eligibleFileCount == 0) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (uiState.keptHistoryCount > 0) {
                                            "All files here are marked kept"
                                        } else {
                                            "Folder is empty"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (uiState.keptHistoryCount > 0) {
                                            "Open the top-right menu to reset kept history for this folder."
                                        } else {
                                            "Choose another folder or use the quick-jump bar above."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "FOLDERS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (uiState.requiresShizuku) {
                                        "${uiState.subfolders.size} · Shizuku"
                                    } else {
                                        "${uiState.subfolders.size}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (uiState.requiresShizuku) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    uiState.subfolders.forEachIndexed { index, folder ->
                                        SubfolderGroupedRow(
                                            folder = folder,
                                            stats = uiState.subfolderStats[folder.path],
                                            onClick = { viewModel.navigateTo(folder.path) }
                                        )
                                        if (index < uiState.subfolders.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Bottom Sheet 1: Deck Filter, Sort & Safety Options
    if (showOptionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            SessionOptionsSheetContent(
                uiState = uiState,
                onSelectFilter = { viewModel.updateFileTypeFilter(it) },
                onSelectSort = { viewModel.updateSortOrder(it) },
                onToggleHideKept = { viewModel.updateHidePreviouslyKept(it) },
                onToggleProtected = { requested ->
                    if (requested) {
                        showProtectedUnlockDialog = true
                    } else {
                        viewModel.updateIncludeProtectedSystemFiles(false)
                    }
                },
                onResetKeptHistory = {
                    showOptionsSheet = false
                    showResetKeptDialog = true
                },
                onDone = { showOptionsSheet = false }
            )
        }
    }

    // Bottom Sheet 2: Storage Access & Shizuku Status (shifted out of main screen into Menu)
    if (showPermissionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPermissionsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Storage & Shizuku",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { showPermissionsSheet = false }) {
                        Text("Done", fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(
                    text = if (permissionsHealthy) {
                        "All storage backends are connected. Standard folders use All Files Access; Android/data and Android/obb use Shizuku."
                    } else {
                        "Grant All Files Access for standard folders, and start Shizuku to browse Android/data and Android/obb."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusPillBar(
                    hasAllFilesAccess = uiState.hasAllFilesAccess,
                    shizukuStatus = shizukuStatus,
                    onRequestAllFilesAccess = onRequestAllFilesAccess,
                    onShizukuAction = { onShizukuAction(shizukuStatus) }
                )
            }
        }
    }

    if (showProtectedUnlockDialog) {
        AlertDialog(
            onDismissRequest = { showProtectedUnlockDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = WarningAmber
                )
            },
            title = { Text("Unlock Protected System Files?") },
            text = {
                Text(
                    "SwipeClean hides .obb packages, .nomedia markers, and app databases (.db, .db-wal, .db-shm, .sqlite) by default so installed apps stay safe.\n\nOnly enable this if you intentionally want to review system files. Subdirectories always remain excluded."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showProtectedUnlockDialog = false
                        viewModel.updateIncludeProtectedSystemFiles(true)
                    }
                ) {
                    Text("Unlock", color = DeleteRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showProtectedUnlockDialog = false }) {
                    Text("Keep Locked")
                }
            }
        )
    }

    if (showResetKeptDialog) {
        AlertDialog(
            onDismissRequest = { showResetKeptDialog = false },
            title = { Text("Reset kept history?") },
            text = {
                Text(
                    "Previously kept files in ${uiState.displayFolderName} (${uiState.keptHistoryCount}) will reappear in your swipe deck. Files on disk remain untouched."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetKeptDialog = false
                        viewModel.resetKeptHistoryForCurrentFolder()
                    }
                ) {
                    Text("Reset", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetKeptDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CompactPermissionBanner(
    title: String,
    subtitle: String,
    actionLabel: String,
    accentColor: Color,
    onAction: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = accentColor.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
            }
        }
    }
}

@Composable
private fun QuickJumpPill(
    target: StoragePathRules.QuickJumpTarget,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (target.usesShizuku) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Shizuku protected",
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = target.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BreadcrumbBar(
    segments: List<BreadcrumbSegment>,
    onSelectSegment: (BreadcrumbSegment) -> Unit
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(segments.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEachIndexed { index, segment ->
            val isLast = index == segments.lastIndex
            Text(
                text = segment.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isLast) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isLast) { onSelectSegment(segment) }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            if (!isLast) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactFolderCleanCard(
    uiState: HomeUiState,
    hasNonDefaultOptions: Boolean,
    onStartSwiping: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${uiState.eligibleFileCount} files · ${FileFormatters.formatBytes(uiState.eligibleTotalBytes)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildString {
                        if (hasNonDefaultOptions) {
                            append("${uiState.options.fileTypeFilter.label} · ${uiState.options.sortOrder.label}")
                        } else {
                            append("Ready to review in place")
                        }
                        if (uiState.keptHistoryCount > 0) {
                            append(" · ${uiState.keptHistoryCount} kept")
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Button(
                    onClick = onStartSwiping,
                    enabled = uiState.eligibleFileCount > 0 && !uiState.isLoadingFolder && !uiState.duplicateScan.isScanning,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Clean",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (uiState.duplicateScan.isScanning) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (uiState.duplicateScan.total > 0) {
                            "Checking duplicates (${uiState.duplicateScan.completed} of ${uiState.duplicateScan.total})…"
                        } else {
                            "Grouping files by exact size…"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (uiState.duplicateScan.total > 0) {
                        LinearProgressIndicator(
                            progress = {
                                uiState.duplicateScan.completed.toFloat() /
                                    uiState.duplicateScan.total.coerceAtLeast(1).toFloat()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubfolderGroupedRow(
    folder: FileEntry,
    stats: SubfolderStats?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val countText = when {
                stats == null || stats.isLoading -> "Calculating…"
                stats.fileCount == 1 -> "1 file"
                else -> "${stats.fileCount} files"
            }
            Text(
                text = countText,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (stats != null && !stats.isLoading && stats.totalBytes > 0L) {
            Text(
                text = FileFormatters.formatBytes(stats.totalBytes),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp)
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun FolderAccessErrorCard(
    error: String,
    requiresShizuku: Boolean,
    onPrimaryFix: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (requiresShizuku) "Shizuku Required" else "Storage Access Needed",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPrimaryFix,
                    shape = CircleShape
                ) {
                    Text(if (requiresShizuku) "Connect Shizuku" else "Grant Access")
                }
                OutlinedButton(
                    onClick = onRetry,
                    shape = CircleShape
                ) {
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun SessionOptionsSheetContent(
    uiState: HomeUiState,
    onSelectFilter: (FileTypeFilter) -> Unit,
    onSelectSort: (SortOrder) -> Unit,
    onToggleHideKept: (Boolean) -> Unit,
    onToggleProtected: (Boolean) -> Unit,
    onResetKeptHistory: () -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Deck Options",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onDone) {
                Text("Done", fontWeight = FontWeight.SemiBold)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "FILE TYPE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.8.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FileTypeFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = uiState.options.fileTypeFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "SORT ORDER",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.8.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SortOrder.entries.forEach { order ->
                    FilterChip(
                        selected = uiState.options.sortOrder == order,
                        onClick = { onSelectSort(order) },
                        label = { Text(order.label) },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hide previously kept",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Modified files reappear automatically",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.options.hidePreviouslyKept,
                        onCheckedChange = onToggleHideKept
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (uiState.options.includeProtectedSystemFiles) {
                                Icons.Rounded.LockOpen
                            } else {
                                Icons.Rounded.Lock
                            },
                            contentDescription = null,
                            tint = if (uiState.options.includeProtectedSystemFiles) {
                                WarningAmber
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Include protected system files",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Locked (.obb, .nomedia, .db, .sqlite)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = uiState.options.includeProtectedSystemFiles,
                        onCheckedChange = onToggleProtected
                    )
                }
            }
        }

        if (uiState.keptHistoryCount > 0) {
            TextButton(
                onClick = onResetKeptHistory,
                modifier = Modifier.align(Alignment.Start)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset kept history for this folder (${uiState.keptHistoryCount})")
            }
        }
    }
}
