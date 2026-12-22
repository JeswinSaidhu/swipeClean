package com.local.swipeclean.ui.deck

import android.graphics.Bitmap
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.domain.model.FileCategory
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.preview.ActivePdfSession
import com.local.swipeclean.preview.PdfPreviewEngine
import com.local.swipeclean.preview.PfdDataSource
import com.local.swipeclean.preview.StorageImageModel
import com.local.swipeclean.preview.TextPreviewSnippet
import com.local.swipeclean.preview.TextSnippetLoader
import com.local.swipeclean.preview.VideoMetadataCache
import com.local.swipeclean.preview.VideoThumbnailModel
import com.local.swipeclean.ui.components.FileFormatters
import java.util.Locale

@Composable
fun PreviewCardContent(
    entry: FileEntry,
    isActiveCard: Boolean,
    showMetadataOverlay: Boolean,
    onToggleMetadata: () -> Unit,
    onZoomStateChanged: (Boolean) -> Unit,
    onOpenExternal: (FileEntry) -> Unit,
    storageRepository: StorageRepository,
    imageLoader: ImageLoader,
    pdfPreviewEngine: PdfPreviewEngine,
    textSnippetLoader: TextSnippetLoader,
    videoMetadataCache: VideoMetadataCache,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (entry.category) {
                FileCategory.IMAGE -> ImageCardPreview(
                    entry = entry,
                    isActiveCard = isActiveCard,
                    imageLoader = imageLoader,
                    onToggleMetadata = onToggleMetadata,
                    onZoomStateChanged = onZoomStateChanged
                )
                FileCategory.VIDEO -> VideoCardPreview(
                    entry = entry,
                    isActiveCard = isActiveCard,
                    storageRepository = storageRepository,
                    imageLoader = imageLoader,
                    videoMetadataCache = videoMetadataCache,
                    onToggleMetadata = onToggleMetadata
                )
                FileCategory.PDF -> PdfCardPreview(
                    entry = entry,
                    isActiveCard = isActiveCard,
                    pdfPreviewEngine = pdfPreviewEngine,
                    onToggleMetadata = onToggleMetadata
                )
                FileCategory.TEXT -> TextCardPreview(
                    entry = entry,
                    textSnippetLoader = textSnippetLoader,
                    onToggleMetadata = onToggleMetadata
                )
                FileCategory.OFFICE_OR_OTHER, FileCategory.DIRECTORY -> MetadataFileCardPreview(
                    entry = entry,
                    onOpenExternal = onOpenExternal
                )
            }

            // Compact bottom info scrim for media cards when full overlay is collapsed
            if (!showMetadataOverlay && (entry.category == FileCategory.IMAGE || entry.category == FileCategory.VIDEO)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(modifier = Modifier.padding(end = 96.dp)) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${FileFormatters.formatBytes(entry.sizeBytes)} • ${FileFormatters.formatDateTime(entry.lastModified)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Full metadata overlay toggled by tap or Info button
            AnimatedVisibility(
                visible = showMetadataOverlay && entry.category != FileCategory.OFFICE_OR_OTHER,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                MetadataOverlaySheet(
                    entry = entry,
                    onOpenExternal = { onOpenExternal(entry) },
                    onDismiss = onToggleMetadata
                )
            }
        }
    }
}

@Composable
private fun ImageCardPreview(
    entry: FileEntry,
    isActiveCard: Boolean,
    imageLoader: ImageLoader,
    onToggleMetadata: () -> Unit,
    onZoomStateChanged: (Boolean) -> Unit
) {
    var scale by remember(entry.path) { mutableFloatStateOf(1f) }
    var panOffset by remember(entry.path) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale, isActiveCard) {
        if (isActiveCard) {
            onZoomStateChanged(scale > 1.02f)
        }
    }

    DisposableEffect(entry.path) {
        onDispose {
            if (isActiveCard) onZoomStateChanged(false)
        }
    }

    val gestureModifier = if (isActiveCard) {
        Modifier
            .pointerInput(entry.path) {
                detectTapGestures(
                    onTap = { onToggleMetadata() },
                    onDoubleTap = {
                        if (scale > 1.02f) {
                            scale = 1f
                            panOffset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(entry.path) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2 || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = nextScale
                            if (nextScale > 1.02f) {
                                val maxX = size.width * (nextScale - 1f) / 2f
                                val maxY = size.height * (nextScale - 1f) / 2f
                                panOffset = Offset(
                                    x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else {
                                panOffset = Offset.Zero
                                if (pressedCount >= 2) {
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(gestureModifier),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = remember(entry.path, entry.lastModified, entry.sizeBytes) {
                StorageImageModel.from(entry)
            },
            imageLoader = imageLoader,
            contentDescription = entry.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = panOffset.x,
                    translationY = panOffset.y
                )
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoCardPreview(
    entry: FileEntry,
    isActiveCard: Boolean,
    storageRepository: StorageRepository,
    imageLoader: ImageLoader,
    videoMetadataCache: VideoMetadataCache,
    onToggleMetadata: () -> Unit
) {
    val context = LocalContext.current
    var isMuted by remember(entry.path) { mutableStateOf(true) }
    var durationMs by remember(entry.path) { mutableStateOf(videoMetadataCache.getCachedDurationMs(entry)) }
    var isFirstFrameRendered by remember(entry.path) { mutableStateOf(false) }

    LaunchedEffect(entry.path) {
        if (durationMs == null) {
            durationMs = videoMetadataCache.loadDurationMs(entry)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onToggleMetadata)
    ) {
        // Cached thumbnail underneath prevents any black flash while ExoPlayer buffers frame 0
        AsyncImage(
            model = remember(entry.path, entry.lastModified, entry.sizeBytes) {
                VideoThumbnailModel.from(entry)
            },
            imageLoader = imageLoader,
            contentDescription = entry.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        if (isActiveCard) {
            val exoPlayer = remember(entry.path) {
                val dataSourceFactory = PfdDataSource.Factory(storageRepository)
                val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
                ExoPlayer.Builder(context)
                    .setMediaSourceFactory(mediaSourceFactory)
                    .build()
                    .apply {
                        repeatMode = Player.REPEAT_MODE_ONE
                        volume = 0f
                        playWhenReady = true
                        setMediaItem(MediaItem.fromUri(PfdDataSource.buildUri(entry.path)))
                        prepare()
                    }
            }

            LaunchedEffect(exoPlayer, isMuted) {
                exoPlayer.volume = if (isMuted) 0f else 1f
            }

            DisposableEffect(exoPlayer) {
                val listener = object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        isFirstFrameRendered = true
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY && exoPlayer.duration > 0L) {
                            durationMs = exoPlayer.duration
                        }
                    }
                }
                exoPlayer.addListener(listener)
                onDispose {
                    exoPlayer.removeListener(listener)
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                    exoPlayer.release()
                }
            }

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player != exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(alpha = if (isFirstFrameRendered) 1f else 0f)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PlayCircleOutline,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
            )
        }

        // Video duration badge + Mute/Unmute toggle
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Text(
                    text = FileFormatters.formatDurationMs(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            if (isActiveCard) {
                Surface(
                    onClick = { isMuted = !isMuted },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Icon(
                        imageVector = if (isMuted) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = if (isMuted) "Unmute video" else "Mute video",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfCardPreview(
    entry: FileEntry,
    isActiveCard: Boolean,
    pdfPreviewEngine: PdfPreviewEngine,
    onToggleMetadata: () -> Unit
) {
    val cached = remember(entry.path) { pdfPreviewEngine.getCachedPageOne(entry) }
    var currentBitmap by remember(entry.path) { mutableStateOf<Bitmap?>(cached?.bitmap) }
    var pageIndex by remember(entry.path) { mutableIntStateOf(0) }
    var pageCount by remember(entry.path) { mutableIntStateOf(cached?.pageCount ?: 0) }
    var isLoading by remember(entry.path) { mutableStateOf(cached == null) }
    var activeSession by remember(entry.path) { mutableStateOf<ActivePdfSession?>(null) }

    // Open active PdfRenderer session strictly for the top active card and close on exit
    if (isActiveCard) {
        DisposableEffect(entry.path) {
            onDispose {
                activeSession?.close()
                activeSession = null
            }
        }

        LaunchedEffect(entry.path) {
            val session = pdfPreviewEngine.openActiveSession(entry)
            activeSession = session
            if (session != null) {
                pageCount = session.pageCount
                if (currentBitmap == null) {
                    currentBitmap = session.renderPage(0)
                }
            } else if (currentBitmap == null) {
                val fallback = pdfPreviewEngine.preloadPageOne(entry)
                if (fallback != null) {
                    currentBitmap = fallback.bitmap
                    pageCount = fallback.pageCount
                }
            }
            isLoading = false
        }

        LaunchedEffect(entry.path, pageIndex, activeSession) {
            val session = activeSession ?: return@LaunchedEffect
            if (pageIndex == 0 && currentBitmap != null && cached != null) return@LaunchedEffect
            isLoading = true
            val rendered = session.renderPage(pageIndex)
            if (rendered != null) {
                currentBitmap = rendered
            }
            isLoading = false
        }
    } else {
        LaunchedEffect(entry.path) {
            if (currentBitmap == null) {
                val snap = pdfPreviewEngine.preloadPageOne(entry)
                if (snap != null) {
                    currentBitmap = snap.bitmap
                    pageCount = snap.pageCount
                }
                isLoading = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onToggleMetadata)
    ) {
        val bitmap = currentBitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = entry.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            )
        } else if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = "Unable to render PDF preview",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Top badge: Page X / N + filename
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            if (pageCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "Page ${pageIndex + 1} / $pageCount",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Prev / Next Page Buttons
        if (isActiveCard && pageCount > 1) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.72f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = { if (pageIndex > 0) pageIndex-- },
                        enabled = pageIndex > 0
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "Previous page",
                            tint = if (pageIndex > 0) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    Text(
                        text = "${pageIndex + 1} / $pageCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                    IconButton(
                        onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                        enabled = pageIndex < pageCount - 1
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Next page",
                            tint = if (pageIndex < pageCount - 1) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextCardPreview(
    entry: FileEntry,
    textSnippetLoader: TextSnippetLoader,
    onToggleMetadata: () -> Unit
) {
    var snippet by remember(entry.path) { mutableStateOf<TextPreviewSnippet?>(textSnippetLoader.getCached(entry)) }
    var error by remember(entry.path) { mutableStateOf<String?>(null) }

    LaunchedEffect(entry.path) {
        if (snippet == null) {
            textSnippetLoader.loadSnippet(entry).fold(
                onSuccess = { snippet = it },
                onFailure = { error = it.message ?: "Unable to read file" }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onToggleMetadata)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${FileFormatters.formatBytes(entry.sizeBytes)} • ${entry.extension.uppercase(Locale.ROOT)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (snippet?.isTruncated == true) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "First 4 KB",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ) {
            when {
                error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = error.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
                snippet == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                else -> Text(
                    text = snippet?.text?.ifBlank { "(Empty file)" }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun MetadataFileCardPreview(
    entry: FileEntry,
    onOpenExternal: (FileEntry) -> Unit
) {
    val ext = entry.extension.uppercase(Locale.ROOT).ifBlank { "FILE" }
    val icon = when (entry.extension) {
        "zip", "rar", "7z", "tar", "gz" -> Icons.Rounded.Archive
        "xls", "xlsx", "ods", "csv" -> Icons.Rounded.TableChart
        "doc", "docx", "ppt", "pptx", "odt", "rtf" -> Icons.Rounded.Description
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(92.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        ) {
            Text(
                text = ext,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = entry.name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetadataLine("Size", FileFormatters.formatBytes(entry.sizeBytes))
                MetadataLine("Modified", FileFormatters.formatDateTime(entry.lastModified))
                MetadataLine("Parent", entry.parentPath)
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Button(
            onClick = { onOpenExternal(entry) },
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Tap to Open", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MetadataOverlaySheet(
    entry: FileEntry,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onDismiss),
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.84f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Path: ${entry.parentPath}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Size: ${FileFormatters.formatBytes(entry.sizeBytes)} (${entry.sizeBytes} bytes)",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = "Modified: ${FileFormatters.formatDateTime(entry.lastModified)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onOpenExternal,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open in External App")
            }
        }
    }
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
