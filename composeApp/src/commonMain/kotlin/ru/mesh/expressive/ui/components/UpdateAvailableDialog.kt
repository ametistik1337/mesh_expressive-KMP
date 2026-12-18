package ru.mesh.expressive.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.mesh.expressive.data.remote.GitHubReleaseInfo
import ru.mesh.expressive.data.remote.getOsTypeName
import ru.mesh.expressive.ui.platform.isDesktopPlatform
import ru.mesh.expressive.ui.theme.ExpressiveCardShape
import ru.mesh.expressive.ui.theme.PillShape

@Composable
fun UpdateAvailableDialog(
    releaseInfo: GitHubReleaseInfo,
    onDismiss: () -> Unit,
    onFallbackOpenBrowser: (String) -> Unit
) {
    val scope = rememberCoroutineScope()

    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var needsPermission by remember { mutableStateOf(false) }
    var triggerInstallAfterPerm by remember { mutableStateOf(false) }

    val updater = rememberPlatformAppUpdater { granted ->
        if (granted) {
            needsPermission = false
            triggerInstallAfterPerm = true
        } else {
            needsPermission = true
            errorText = "Разрешите установку из этого источника для автообновления"
        }
    }

    val targetDownloadUrl = when {
        isDesktopPlatform() -> releaseInfo.desktopDownloadUrl
        getOsTypeName() == "ios" -> releaseInfo.iosDownloadUrl
        else -> releaseInfo.apkDownloadUrl
    }

    fun startDownloadAndInstall() {
        val downloadUrl = targetDownloadUrl
        if (!updater.supportsInAppInstall || downloadUrl.isNullOrBlank()) {
            onFallbackOpenBrowser(releaseInfo.htmlUrl)
            return
        }
        isDownloading = true
        errorText = null
        progress = 0f
        scope.launch {
            val result = updater.downloadAndInstall(
                downloadUrl = downloadUrl,
                tagName = releaseInfo.tagName,
                onProgress = { p -> progress = p }
            )
            isDownloading = false
            when (result) {
                UpdateActionResult.Installed -> Unit
                UpdateActionResult.NeedsPermission -> needsPermission = true
                UpdateActionResult.FallbackBrowser -> onFallbackOpenBrowser(releaseInfo.htmlUrl)
                is UpdateActionResult.Error -> errorText = result.message
            }
        }
    }

    LaunchedEffect(triggerInstallAfterPerm) {
        if (triggerInstallAfterPerm) {
            triggerInstallAfterPerm = false
            startDownloadAndInstall()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        shape = ExpressiveCardShape,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Доступно обновление",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = releaseInfo.tagName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                if (releaseInfo.name.isNotBlank() && releaseInfo.name != releaseInfo.tagName) {
                    Text(
                        text = releaseInfo.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (releaseInfo.body.isNotBlank()) {
                    Surface(
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                    ) {
                        Text(
                            text = releaseInfo.body.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                } else {
                    Text(
                        text = "Свежая сборка с улучшениями и исправлениями ошибок доступна на GitHub.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isDownloading) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (progress > 0f) "Скачивание APK: ${(progress * 100).toInt()}%" else "Подготовка к скачиванию...",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(PillShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(PillShape)
                        )
                    }
                }

                if (needsPermission) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Для автообновления нужно разрешить установку приложений из этого источника.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (updater.supportsInAppInstall && !updater.canRequestInstall()) {
                        needsPermission = true
                        updater.requestInstallPermission()
                    } else {
                        startDownloadAndInstall()
                    }
                },
                enabled = !isDownloading,
                shape = PillShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = when {
                        needsPermission -> Icons.Rounded.Security
                        updater.supportsInAppInstall && !targetDownloadUrl.isNullOrBlank() -> Icons.Rounded.Download
                        else -> Icons.AutoMirrored.Rounded.ArrowForward
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        isDownloading -> "Скачивание..."
                        needsPermission -> "Разрешить"
                        updater.hasDownloadedUpdate() -> "Установить"
                        else -> "Обновить"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDownloading,
                shape = PillShape
            ) {
                Text("Позже", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}
