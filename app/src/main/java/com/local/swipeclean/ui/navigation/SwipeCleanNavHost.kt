package com.local.swipeclean.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.local.swipeclean.data.prefs.ThemeMode
import com.local.swipeclean.di.AppContainer
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.shizuku.ShizukuStatus
import com.local.swipeclean.ui.deck.SwipeDeckScreen
import com.local.swipeclean.ui.home.HomeScreen
import com.local.swipeclean.ui.home.HomeViewModel
import com.local.swipeclean.ui.review.ReviewDeleteScreen

private object Routes {
    const val HOME = "home"
    const val DECK = "deck"
    const val REVIEW = "review"
}

private val AppleDecelerateEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

@Composable
fun SwipeCleanNavHost(
    container: AppContainer,
    themeMode: ThemeMode,
    resumeTick: Int,
    onCycleTheme: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onShizukuAction: (ShizukuStatus) -> Unit,
    onOpenExternal: (FileEntry) -> Unit
) {
    val navController = rememberNavController()
    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(
            storageRepository = container.storageRepository,
            keptFileRepository = container.keptFileRepository,
            duplicateFinder = container.duplicateFinder,
            shizukuManager = container.shizukuManager,
            sessionController = container.sessionController
        )
    )

    val shizukuStatus by container.shizukuManager.status.collectAsStateWithLifecycle()
    val shizukuWasEverConnected by container.shizukuManager.wasEverConnected.collectAsStateWithLifecycle()

    LaunchedEffect(resumeTick) {
        if (resumeTick > 0) {
            homeViewModel.refreshPermissions()
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(320, easing = AppleDecelerateEasing)
            ) + fadeIn(tween(240))
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                targetOffset = { it / 4 },
                animationSpec = tween(320, easing = AppleDecelerateEasing)
            ) + fadeOut(tween(200))
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                initialOffset = { it / 4 },
                animationSpec = tween(300, easing = AppleDecelerateEasing)
            ) + fadeIn(tween(220))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(300, easing = AppleDecelerateEasing)
            ) + fadeOut(tween(200))
        }
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                viewModel = homeViewModel,
                themeMode = themeMode,
                onCycleTheme = onCycleTheme,
                onRequestAllFilesAccess = onRequestAllFilesAccess,
                onShizukuAction = onShizukuAction,
                onOpenDeck = { navController.navigate(Routes.DECK) },
                onOpenReview = { navController.navigate(Routes.REVIEW) }
            )
        }

        composable(Routes.DECK) {
            SwipeDeckScreen(
                sessionController = container.sessionController,
                storageRepository = container.storageRepository,
                imageLoader = container.imageLoader,
                pdfPreviewEngine = container.pdfPreviewEngine,
                textSnippetLoader = container.textSnippetLoader,
                videoMetadataCache = container.videoMetadataCache,
                previewPreloader = container.previewPreloader,
                shizukuStatus = shizukuStatus,
                shizukuWasEverConnected = shizukuWasEverConnected,
                onReconnectShizuku = { onShizukuAction(shizukuStatus) },
                onOpenExternal = onOpenExternal,
                onOpenReview = { navController.navigate(Routes.REVIEW) },
                onBack = {
                    homeViewModel.loadCurrentFolder()
                    navController.popBackStack()
                }
            )
        }

        composable(Routes.REVIEW) {
            ReviewDeleteScreen(
                sessionController = container.sessionController,
                imageLoader = container.imageLoader,
                pdfPreviewEngine = container.pdfPreviewEngine,
                onBack = {
                    homeViewModel.loadCurrentFolder()
                    navController.popBackStack()
                }
            )
        }
    }
}
