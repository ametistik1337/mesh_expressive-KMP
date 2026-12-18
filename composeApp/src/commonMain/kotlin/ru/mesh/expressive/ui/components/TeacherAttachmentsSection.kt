package ru.mesh.expressive.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.FilledTonalButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.data.model.LessonMaterialItem
import ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

@Composable
fun TeacherAttachmentsSection(
    files: List<LessonMaterialItem>,
    viewModel: MeshMainViewModel,
    lessonId: Long? = null,
    modifier: Modifier = Modifier
) {
    if (files.isEmpty()) return

    val downloadedFiles by viewModel.downloadedFileNames.collectAsState()
    val downloadingUrl by viewModel.currentlyDownloadingUrl.collectAsState()
    var isExpanded by remember(files) { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "teacher_files_arrow"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { isExpanded = !isExpanded }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.AttachFile,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "ФАЙЛЫ ОТ УЧИТЕЛЯ",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = PillShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = "${files.size}",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (isExpanded) "Свернуть" else "Развернуть",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = arrowRotation },
                tint = MaterialTheme.colorScheme.primary
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
        Column(
            modifier = Modifier.padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            files.forEachIndexed { idx, fileMat ->
                val ext = fileMat.title.substringAfterLast('.', "").lowercase()
                val (icon, tintColor) = getFileVisuals(ext)
                val isVideo = fileMat.typeName.contains("Видео", ignoreCase = true) ||
                    ext in setOf("mp4", "m4v", "mov", "webm") ||
                    fileMat.url.orEmpty().substringBefore('?').lowercase()
                        .let { url -> listOf(".mp4", ".m4v", ".mov", ".webm").any(url::endsWith) }
                val isWebScenario = !isVideo && (
                    fileMat.typeName.contains("Сценарий", ignoreCase = true) ||
                        fileMat.typeName.contains("Интерактив", ignoreCase = true) ||
                        (fileMat.isLessonMaterial && fileMat.typeName.contains("Тест", ignoreCase = true)) ||
                        fileMat.url.orEmpty().contains("uchebnik.mos.ru/cms/materials", ignoreCase = true) ||
                        fileMat.url.orEmpty().contains("/launcher/", ignoreCase = true) ||
                        fileMat.url.orEmpty().endsWith("/view", ignoreCase = true)
                    )
                val isDownloaded = !isWebScenario && !isVideo &&
                    (downloadedFiles.contains(fileMat.title) || PlatformFileDownloader.isDownloaded(fileMat.title))
                val isCurrentDownloading = downloadingUrl == fileMat.url && !fileMat.url.isNullOrBlank()
                val segShape = expressiveSheetSegmentShape(idx, files.size)

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segShape)
                        .clickable {
                            val url = fileMat.url.orEmpty()
                            if (url.isNotBlank()) {
                                if (isWebScenario) {
                                    viewModel.openTestExecution(
                                        url = url,
                                        title = fileMat.title,
                                        homeworkEntryId = fileMat.homeworkEntryId,
                                        materialUuid = fileMat.materialUuid,
                                        lessonId = lessonId,
                                        typeName = fileMat.typeName,
                                    )
                                } else if (isVideo) {
                                    viewModel.downloadAttachment(
                                        url = url,
                                        fileName = videoDownloadName(fileMat.title, url),
                                        openAfterDownload = false,
                                    )
                                } else {
                                    viewModel.openAttachment(url, fileMat.title)
                                }
                            }
                        },
                    shape = segShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(tintColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = tintColor
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fileMat.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = fileMat.typeName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        if (isWebScenario) {
                            FilledTonalButton(
                                onClick = {
                                    val url = fileMat.url.orEmpty()
                                    if (url.isNotBlank()) {
                                        viewModel.openTestExecution(
                                            url = url,
                                            title = fileMat.title,
                                            homeworkEntryId = fileMat.homeworkEntryId,
                                            materialUuid = fileMat.materialUuid,
                                            lessonId = lessonId,
                                            typeName = fileMat.typeName,
                                        )
                                    }
                                },
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Открыть", style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (isCurrentDownloading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (isVideo) {
                            FilledTonalButton(
                                onClick = {
                                    val url = fileMat.url.orEmpty()
                                    if (url.isNotBlank()) {
                                        viewModel.downloadAttachment(
                                            url = url,
                                            fileName = videoDownloadName(fileMat.title, url),
                                            openAfterDownload = false,
                                        )
                                    }
                                },
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Скачать", style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (isDownloaded) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ExpressiveIconButton(
                                    tooltipText = "Скачать",
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    onClick = {
                                        if (!fileMat.url.isNullOrBlank()) {
                                            viewModel.downloadAttachment(fileMat.url, fileMat.title, openAfterDownload = false)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Download,
                                        contentDescription = "Скачать",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.openAttachment(fileMat.url.orEmpty(), fileMat.title)
                                    },
                                    shape = PillShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Открыть", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    if (!fileMat.url.isNullOrBlank()) {
                                        viewModel.downloadAttachment(fileMat.url, fileMat.title, openAfterDownload = false)
                                    }
                                },
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Скачать", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private fun videoDownloadName(title: String, url: String): String {
    val lastSegment = url.substringBefore('?').substringAfterLast('/')
    val extension = lastSegment.substringAfterLast('.', "")
        .lowercase()
        .takeIf { it in setOf("mp4", "m4v", "mov", "webm") }
        ?: title.substringAfterLast('.', "").lowercase()
            .takeIf { it in setOf("mp4", "m4v", "mov", "webm") }
        ?: "mp4"
    val base = title.trim()
        .removeSuffix(".$extension")
        .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
        .trim()
        .take(72)
        .ifBlank { "video" }
    return "$base.$extension"
}

private fun getFileVisuals(extension: String): Pair<ImageVector, Color> {
    return when (extension.lowercase()) {
        "pdf" -> Icons.Rounded.PictureAsPdf to Color(0xFFE53935)
        "mp4", "m4v", "mov", "webm" -> Icons.Rounded.Videocam to Color(0xFFD81B60)
        "odt", "doc", "docx" -> Icons.Rounded.Description to Color(0xFF1E88E5)
        "xls", "xlsx", "csv" -> Icons.Rounded.TableChart to Color(0xFF43A047)
        "ppt", "pptx" -> Icons.Rounded.Slideshow to Color(0xFFFB8C00)
        "zip", "rar", "7z", "tar", "gz" -> Icons.Rounded.FolderZip to Color(0xFF8E24AA)
        "png", "jpg", "jpeg", "webp", "gif" -> Icons.Rounded.Image to Color(0xFF00ACC1)
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile to Color(0xFF5C6BC0)
    }
}
