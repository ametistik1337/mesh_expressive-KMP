package ru.mesh.expressive.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import ru.mesh.expressive.feature.cdz.CdzNativeScreen
import ru.mesh.expressive.feature.cdz.CdzSolveViewModel
import ru.mesh.expressive.ui.platform.openExternalUrl
import ru.mesh.expressive.ui.theme.LocalIsDarkTheme
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

/**
 * Полноэкранный нативный решатель ЦДЗ в отдельном окне [Dialog].
 */
@Composable
fun CdzSolveOverlay(viewModel: MeshMainViewModel) {
    val launch by viewModel.activeCdzSolve.collectAsState()
    val current = launch ?: return

    val wallpaperPath by viewModel.wallpaperPath.collectAsState()
    val wallpaperDim by viewModel.wallpaperDim.collectAsState()
    val wallpaperBlur by viewModel.wallpaperBlur.collectAsState()
    val isDarkTheme = LocalIsDarkTheme.current
    val hasWallpaper = !wallpaperPath.isNullOrBlank()

    val solveViewModel = remember(current.nonce) {
        CdzSolveViewModel(
            sessionManager = viewModel.sessionManager,
            startUrl = current.url,
            refreshLaunchUrl = { viewModel.refreshActiveTestLaunchUrl() },
            materialUuid = current.materialUuid,
            homeworkEntryId = current.homeworkEntryId,
        )
    }
    DisposableEffect(solveViewModel) {
        onDispose { solveViewModel.cancelAutoFinish() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .background(
                if (hasWallpaper) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.background.copy(alpha = 1f)
                }
            ),
    ) {
            if (hasWallpaper) {
                WallpaperBackground(
                    wallpaperPath = wallpaperPath,
                    dimAlpha = wallpaperDim,
                    blurRadius = wallpaperBlur,
                    isDarkTheme = isDarkTheme,
                )
            }
            CdzNativeScreen(
                viewModel = solveViewModel,
                title = current.title,
                pageUrl = current.url,
                hasWallpaper = hasWallpaper,
                onClose = { viewModel.closeCdzSolve() },
                onOpenResult = { url -> viewModel.openCdzResult(url) },
                onOpenInBrowser = {
                    viewModel.closeCdzSolve()
                    viewModel.openTestInAppBrowser(current.url, current.title)
                },
                onOpenExternalBrowser = {
                    runCatching { openExternalUrl(current.url) }
                },
            )
        }
}
