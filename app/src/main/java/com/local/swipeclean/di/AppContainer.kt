package com.local.swipeclean.di

import android.content.Context
import coil.ImageLoader
import com.local.swipeclean.data.db.KeptFileRepository
import com.local.swipeclean.data.db.SwipeCleanDatabase
import com.local.swipeclean.data.prefs.ThemePreferences
import com.local.swipeclean.data.storage.DirectStorageBackend
import com.local.swipeclean.data.storage.RoutingStorageRepository
import com.local.swipeclean.data.storage.ShizukuStorageBackend
import com.local.swipeclean.data.storage.StorageRepository
import com.local.swipeclean.data.storage.TempFileOpener
import com.local.swipeclean.domain.duplicate.DuplicateFinder
import com.local.swipeclean.preview.PdfPreviewEngine
import com.local.swipeclean.preview.PreviewPreloader
import com.local.swipeclean.preview.TextSnippetLoader
import com.local.swipeclean.preview.VideoMetadataCache
import com.local.swipeclean.preview.createSwipeCleanImageLoader
import com.local.swipeclean.shizuku.ShizukuConnectionManager
import com.local.swipeclean.ui.session.SwipeSessionController

class AppContainer(appContext: Context) {
    val themePreferences = ThemePreferences(appContext)
    val shizukuManager = ShizukuConnectionManager(appContext)

    private val directBackend = DirectStorageBackend()
    private val shizukuBackend = ShizukuStorageBackend(shizukuManager)
    val storageRepository: StorageRepository = RoutingStorageRepository(
        directBackend = directBackend,
        shizukuBackend = shizukuBackend
    )

    val database = SwipeCleanDatabase.create(appContext)
    val keptFileRepository = KeptFileRepository(database.keptFileDao())
    val duplicateFinder = DuplicateFinder()

    val imageLoader: ImageLoader = createSwipeCleanImageLoader(appContext, storageRepository)
    val pdfPreviewEngine = PdfPreviewEngine(storageRepository)
    val textSnippetLoader = TextSnippetLoader(storageRepository)
    val videoMetadataCache = VideoMetadataCache(storageRepository)
    val previewPreloader = PreviewPreloader(
        appContext = appContext,
        imageLoader = imageLoader,
        pdfPreviewEngine = pdfPreviewEngine,
        textSnippetLoader = textSnippetLoader,
        videoMetadataCache = videoMetadataCache
    )

    val tempFileOpener = TempFileOpener(appContext, storageRepository)

    val sessionController = SwipeSessionController(
        storageRepository = storageRepository,
        keptFileRepository = keptFileRepository
    )
}
