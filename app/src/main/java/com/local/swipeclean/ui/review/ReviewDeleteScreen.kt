package com.local.swipeclean.ui.review

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.compose.AsyncImage
import com.local.swipeclean.domain.model.DeletionReport
import com.local.swipeclean.domain.model.FileCategory
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.preview.PdfPreviewEngine
import com.local.swipeclean.preview.StorageImageModel
import com.local.swipeclean.preview.VideoThumbnailModel
import com.local.swipeclean.ui.components.FileFormatters
import com.local.swipeclean.ui.session.SwipeSessionController
import com.local.swipeclean.ui.theme.DeleteRed
import com.local.swipeclean.ui.theme.KeepGreen
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewDeleteScreen(
    sessionController: SwipeSessionController,
    imageLoader: ImageLoader,
    pdfPreviewEngine: PdfPreviewEngine,
    onBack: () -> Unit
) {
    val sessionState by sessionController.uiState.collectAsStateWithLifecycle()
    val pendingFiles = sessionState.deckState.pendingDelete
    val totalBytes = sessionState.deckState.pendingDeleteBytes
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val view = LocalView.current

    var isGridView by remember { mutableStateOf(true) }
    var showMenu by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var deleteProgressCompleted by remember { mutableIntStateOf(0) }
    var deleteProgressTotal by remember { mutableIntStateOf(0) }
    var deletionReport by remember { mutableStateOf<DeletionReport?>(null) }

    BackHandler(enabled = true) {
        if (!isDeleting) {
            onBack()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = !isDeleting
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Review Queue",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (pendingFiles.isNotEmpty()) {
                            Text(
                                text = "${pendingFiles.size} files · ${FileFormatters.formatBytes(totalBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = DeleteRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                actions = {
                    if (pendingFiles.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                enabled = !isDeleting
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Review menu",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isGridView) "List View" else "Grid View") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isGridView) {
                                                Icons.AutoMirrored.Rounded.ViewList
                                            } else {
                                                Icons.Rounded.GridView
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        isGridView = !isGridView
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rescue All to Keep") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Restore,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        scope.launch {
                                            val count = sessionController.rescueAllPendingDelete()
                                            snackbarHostState.showSnackbar("Rescued $count files back to Keep.")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (pendingFiles.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isDeleting) {
                            Text(
                                text = "Deleting $deleteProgressCompleted of $deleteProgressTotal…",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = DeleteRed
                            )
                            LinearProgressIndicator(
                                progress = {
                                    if (deleteProgressTotal > 0) {
                                        deleteProgressCompleted.toFloat() / deleteProgressTotal.toFloat()
                                    } else {
                                        0f
                                    }
                                },
                                color = DeleteRed,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                            )
                        }
                        Button(
                            onClick = { showConfirmDialog = true },
                            enabled = !isDeleting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DeleteRed,
                                contentColor = Color.White
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Delete Permanently (${FileFormatters.formatBytes(totalBytes)})",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (pendingFiles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = KeepGreen,
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                text = "Queue Is Empty",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "No files are currently staged for deletion.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = onBack,
                                shape = CircleShape
                            ) {
                                Text("Go Back")
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Tap any item to rescue it back to Keep",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                )

                if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(pendingFiles, key = { it.path }) { entry ->
                            PendingDeleteGridTile(
                                entry = entry,
                                imageLoader = imageLoader,
                                pdfPreviewEngine = pdfPreviewEngine,
                                onRescue = {
                                    if (!isDeleting) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        scope.launch {
                                            sessionController.rescueFromPendingDelete(entry.path)
                                            snackbarHostState.showSnackbar("Rescued ${entry.name}")
                                        }
                                    }
                                }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "grouped_list") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    pendingFiles.forEachIndexed { index, entry ->
                                        PendingDeleteGroupedRow(
                                            entry = entry,
                                            imageLoader = imageLoader,
                                            pdfPreviewEngine = pdfPreviewEngine,
                                            onRescue = {
                                                if (!isDeleting) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    scope.launch {
                                                        sessionController.rescueFromPendingDelete(entry.path)
                                                        snackbarHostState.showSnackbar("Rescued ${entry.name}")
                                                    }
                                                }
                                            }
                                        )
                                        if (index < pendingFiles.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 76.dp, end = 16.dp),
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
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = DeleteRed
                )
            },
            title = { Text("Delete ${pendingFiles.size} files permanently?") },
            text = {
                Text(
                    "This permanently deletes ${pendingFiles.size} files from disk and frees ${FileFormatters.formatBytes(totalBytes)}. This action cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        isDeleting = true
                        deleteProgressCompleted = 0
                        deleteProgressTotal = pendingFiles.size
                        scope.launch {
                            val report = sessionController.executePermanentDelete { done, total ->
                                deleteProgressCompleted = done
                                deleteProgressTotal = total
                            }
                            isDeleting = false
                            deletionReport = report
                        }
                    }
                ) {
                    Text("Delete Permanently", color = DeleteRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val report = deletionReport
    if (report != null) {
        AlertDialog(
            onDismissRequest = { deletionReport = null },
            icon = {
                Icon(
                    imageVector = if (report.hasFailures) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = if (report.hasFailures) DeleteRed else KeepGreen
                )
            },
            title = {
                Text(if (report.hasFailures) "Completed with Errors" else "Space Freed")
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Deleted ${report.deletedCount} of ${report.requestedCount} files · Freed ${FileFormatters.formatBytes(report.freedBytes)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold
                    )
                    if (report.hasFailures) {
                        Text(
                            text = "Failed (${report.failures.size}):",
                            style = MaterialTheme.typography.labelMedium,
                            color = DeleteRed,
                            fontWeight = FontWeight.Bold
                        )
                        report.failures.forEach { failure ->
                            Text(
                                text = "• ${failure.file.name}: ${failure.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletionReport = null
                        if (!report.hasFailures) {
                            onBack()
                        }
                    }
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun PendingDeleteGridTile(
    entry: FileEntry,
    imageLoader: ImageLoader,
    pdfPreviewEngine: PdfPreviewEngine,
    onRescue: () -> Unit
) {
    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onRescue),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ReviewThumbnail(
                entry = entry,
                imageLoader = imageLoader,
                pdfPreviewEngine = pdfPreviewEngine,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Column {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = FileFormatters.formatBytes(entry.sizeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = "Tap to rescue",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingDeleteGroupedRow(
    entry: FileEntry,
    imageLoader: ImageLoader,
    pdfPreviewEngine: PdfPreviewEngine,
    onRescue: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRescue)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            ReviewThumbnail(
                entry = entry,
                imageLoader = imageLoader,
                pdfPreviewEngine = pdfPreviewEngine,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${FileFormatters.formatBytes(entry.sizeBytes)} · ${FileFormatters.formatDateTime(entry.lastModified)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = KeepGreen.copy(alpha = 0.14f)
        ) {
            Text(
                text = "Rescue",
                style = MaterialTheme.typography.labelMedium,
                color = KeepGreen,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun ReviewThumbnail(
    entry: FileEntry,
    imageLoader: ImageLoader,
    pdfPreviewEngine: PdfPreviewEngine,
    modifier: Modifier = Modifier
) {
    when (entry.category) {
        FileCategory.IMAGE -> {
            AsyncImage(
                model = remember(entry.path, entry.lastModified, entry.sizeBytes) {
                    StorageImageModel.from(entry)
                },
                imageLoader = imageLoader,
                contentDescription = entry.name,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        }
        FileCategory.VIDEO -> {
            Box(modifier = modifier) {
                AsyncImage(
                    model = remember(entry.path, entry.lastModified, entry.sizeBytes) {
                        VideoThumbnailModel.from(entry)
                    },
                    imageLoader = imageLoader,
                    contentDescription = entry.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        FileCategory.PDF -> {
            var pdfBitmap by remember(entry.path) {
                mutableStateOf<Bitmap?>(pdfPreviewEngine.getCachedPageOne(entry)?.bitmap)
            }
            LaunchedEffect(entry.path) {
                if (pdfBitmap == null) {
                    pdfBitmap = pdfPreviewEngine.preloadPageOne(entry, targetWidthPx = 420)?.bitmap
                }
            }
            if (pdfBitmap != null) {
                Image(
                    bitmap = pdfBitmap!!.asImageBitmap(),
                    contentDescription = entry.name,
                    contentScale = ContentScale.Crop,
                    modifier = modifier
                )
            } else {
                Box(modifier = modifier, contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        tint = DeleteRed,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
        FileCategory.TEXT -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        FileCategory.OFFICE_OR_OTHER, FileCategory.DIRECTORY -> {
            Column(
                modifier = modifier.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
                if (entry.extension.isNotBlank()) {
                    Text(
                        text = entry.extension.uppercase(Locale.ROOT),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
