package com.local.swipeclean.ui.deck

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import com.local.swipeclean.data.storage.StoragePathRules
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.domain.model.SwipeDecision
import com.local.swipeclean.preview.PdfPreviewEngine
import com.local.swipeclean.preview.PreviewPreloader
import com.local.swipeclean.preview.TextSnippetLoader
import com.local.swipeclean.preview.VideoMetadataCache
import com.local.swipeclean.shizuku.ShizukuStatus
import com.local.swipeclean.ui.components.FileFormatters
import com.local.swipeclean.ui.components.ShizukuDisconnectedBanner
import com.local.swipeclean.ui.session.SwipeSessionController
import com.local.swipeclean.ui.theme.DeleteRed
import com.local.swipeclean.ui.theme.KeepGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeDeckScreen(
    sessionController: SwipeSessionController,
    storageRepository: StorageRepository,
    imageLoader: ImageLoader,
    pdfPreviewEngine: PdfPreviewEngine,
    textSnippetLoader: TextSnippetLoader,
    videoMetadataCache: VideoMetadataCache,
    previewPreloader: PreviewPreloader,
    shizukuStatus: ShizukuStatus,
    shizukuWasEverConnected: Boolean,
    onReconnectShizuku: () -> Unit,
    onOpenExternal: (FileEntry) -> Unit,
    onOpenReview: () -> Unit,
    onBack: () -> Unit
) {
    val sessionState by sessionController.uiState.collectAsStateWithLifecycle()
    val deckState = sessionState.deckState
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showMetadataOverlay by remember { mutableStateOf(false) }
    var programmaticSwipe by remember { mutableStateOf<ProgrammaticSwipeRequest?>(null) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var showResetKeptDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = showMetadataOverlay) {
        showMetadataOverlay = false
    }
    BackHandler(enabled = !showMetadataOverlay) {
        onBack()
    }

    LaunchedEffect(deckState.currentCard?.path) {
        showMetadataOverlay = false
    }

    LaunchedEffect(deckState.preloadWindow) {
        previewPreloader.preloadWindow(this, deckState.preloadWindow)
    }

    DisposableEffect(Unit) {
        onDispose {
            previewPreloader.cancelAll()
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = if (deckState.totalCount > 0) {
            deckState.reviewedCount.toFloat() / deckState.totalCount.toFloat()
        } else {
            0f
        },
        label = "deck_progress"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to folders"
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = sessionState.folderDisplayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val progressLabel = when {
                                deckState.totalCount == 0 -> "0 files"
                                deckState.isComplete -> "${deckState.totalCount} of ${deckState.totalCount} reviewed"
                                else -> "${deckState.reviewedCount + 1} of ${deckState.totalCount}"
                            }
                            Text(
                                text = progressLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        // Show Queue Pill only when items are queued (keeps bar uncluttered at 0)
                        if (deckState.pendingDeleteCount > 0) {
                            Surface(
                                onClick = onOpenReview,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${deckState.pendingDeleteCount} · ${FileFormatters.formatBytes(deckState.pendingDeleteBytes)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Clean Menu Bar for secondary card & folder actions
                        Box {
                            IconButton(onClick = { overflowExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Deck menu",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                val activeCard = deckState.currentCard
                                if (activeCard != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (showMetadataOverlay) "Hide File Details" else "File Details")
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Info,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            showMetadataOverlay = !showMetadataOverlay
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Open in External App") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            onOpenExternal(activeCard)
                                        }
                                    )
                                }

                                DropdownMenuItem(
                                    text = { Text("Review Queue (${deckState.pendingDeleteCount})") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenReview()
                                    }
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )

                                DropdownMenuItem(
                                    text = { Text("Reset Kept History") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.RestartAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        showResetKeptDialog = true
                                    }
                                )
                            }
                        }
                    }
                )

                if (deckState.totalCount > 0) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!sessionState.isLoading && !deckState.isComplete && deckState.currentCard != null) {
                DeckCompactControlDock(
                    canUndo = deckState.canUndo,
                    onUndo = {
                        scope.launch { sessionController.undo() }
                    },
                    onDelete = {
                        val current = deckState.currentCard ?: return@DeckCompactControlDock
                        programmaticSwipe = ProgrammaticSwipeRequest(
                            cardPath = current.path,
                            decision = SwipeDecision.QUEUE_DELETE
                        )
                    },
                    onInfoOrOpen = {
                        val current = deckState.currentCard ?: return@DeckCompactControlDock
                        if (showMetadataOverlay) {
                            onOpenExternal(current)
                        } else {
                            showMetadataOverlay = true
                        }
                    },
                    onKeep = {
                        val current = deckState.currentCard ?: return@DeckCompactControlDock
                        programmaticSwipe = ProgrammaticSwipeRequest(
                            cardPath = current.path,
                            decision = SwipeDecision.KEEP
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (StoragePathRules.requiresShizuku(sessionState.folderPath)) {
                ShizukuDisconnectedBanner(
                    shizukuStatus = shizukuStatus,
                    wasEverConnected = shizukuWasEverConnected,
                    onReconnect = onReconnectShizuku,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    sessionState.isLoading -> {
                        CircularProgressIndicator(strokeWidth = 2.5.dp)
                    }
                    sessionState.errorMessage != null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = sessionState.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Button(onClick = onBack, shape = CircleShape) {
                                Text("Back to Folders")
                            }
                        }
                    }
                    deckState.isComplete -> {
                        DeckCompletedState(
                            keptCount = deckState.keptInSession.size,
                            pendingCount = deckState.pendingDeleteCount,
                            pendingBytes = deckState.pendingDeleteBytes,
                            canUndo = deckState.canUndo,
                            onUndoLast = { scope.launch { sessionController.undo() } },
                            onOpenReview = onOpenReview,
                            onBackToFolders = onBack
                        )
                    }
                    else -> {
                        SwipeableCardStack(
                            visibleCards = deckState.preloadWindow,
                            programmaticSwipe = programmaticSwipe,
                            onProgrammaticSwipeConsumed = { programmaticSwipe = null },
                            onCommitKeep = {
                                scope.launch { sessionController.swipeRightKeep() }
                            },
                            onCommitQueueDelete = {
                                scope.launch { sessionController.swipeLeftQueueDelete() }
                            },
                            cardContent = { entry, isActiveCard, onZoomChanged ->
                                PreviewCardContent(
                                    entry = entry,
                                    isActiveCard = isActiveCard,
                                    showMetadataOverlay = isActiveCard && showMetadataOverlay,
                                    onToggleMetadata = { showMetadataOverlay = !showMetadataOverlay },
                                    onZoomStateChanged = onZoomChanged,
                                    onOpenExternal = onOpenExternal,
                                    storageRepository = storageRepository,
                                    imageLoader = imageLoader,
                                    pdfPreviewEngine = pdfPreviewEngine,
                                    textSnippetLoader = textSnippetLoader,
                                    videoMetadataCache = videoMetadataCache
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showResetKeptDialog) {
        AlertDialog(
            onDismissRequest = { showResetKeptDialog = false },
            title = { Text("Reset kept history?") },
            text = {
                Text(
                    "All previously kept files in ${sessionState.folderDisplayName} will reappear in this deck. Files on disk remain untouched."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetKeptDialog = false
                        scope.launch {
                            val cleared = sessionController.resetKeptHistoryForCurrentFolder()
                            snackbarHostState.showSnackbar("Reset kept history ($cleared entries).")
                        }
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
private fun DeckCompactControlDock(
    canUndo: Boolean,
    onUndo: () -> Unit,
    onDelete: () -> Unit,
    onInfoOrOpen: () -> Unit,
    onKeep: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.4f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo last swipe",
                        modifier = Modifier.size(19.dp)
                    )
                }

                FilledIconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = DeleteRed,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Queue for deletion",
                        modifier = Modifier.size(27.dp)
                    )
                }

                FilledIconButton(
                    onClick = onKeep,
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = KeepGreen,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Keep in place",
                        modifier = Modifier.size(27.dp)
                    )
                }

                FilledIconButton(
                    onClick = onInfoOrOpen,
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Info or open file",
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckCompletedState(
    keptCount: Int,
    pendingCount: Int,
    pendingBytes: Long,
    canUndo: Boolean,
    onUndoLast: () -> Unit,
    onOpenReview: () -> Unit,
    onBackToFolders: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = KeepGreen,
                modifier = Modifier.size(60.dp)
            )
            Text(
                text = "All Caught Up",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "$keptCount kept in place · $pendingCount queued (${FileFormatters.formatBytes(pendingBytes)})",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (pendingCount > 0) {
                Button(
                    onClick = onOpenReview,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeleteRed,
                        contentColor = Color.White
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = "Review & Free ${FileFormatters.formatBytes(pendingBytes)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canUndo) {
                    OutlinedButton(
                        onClick = onUndoLast,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Undo Last")
                    }
                }
                OutlinedButton(
                    onClick = onBackToFolders,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text("Done")
                }
            }
        }
    }
}
