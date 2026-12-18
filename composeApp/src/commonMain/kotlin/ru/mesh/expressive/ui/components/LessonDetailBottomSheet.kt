package ru.mesh.expressive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.FilledTonalButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import coil3.compose.LocalPlatformContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import ru.mesh.expressive.data.model.AcademicClassRankItem
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.MarkDateFormatter
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

@Composable
fun ZoomControlsPill(
    scale: Float,
    onZoomOut: () -> Unit,
    onReset: () -> Unit,
    onZoomIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onZoomOut,
                enabled = scale > 1.01f,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ZoomOut,
                    contentDescription = "Уменьшить",
                    tint = if (scale > 1.01f) Color.White else Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
            TextButton(
                onClick = onReset,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(
                    text = "${(scale * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            IconButton(
                onClick = onZoomIn,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ZoomIn,
                    contentDescription = "Увеличить",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonDetailBottomSheet(viewModel: MeshMainViewModel) {
    val selectedLesson by viewModel.selectedLessonForDetails.collectAsState()
    val isLoading by viewModel.isLessonDetailsLoading.collectAsState()
    val isUploadingWorkPhoto by viewModel.isUploadingWorkPhoto.collectAsState()
    val uploadedWorkPhotosMap by viewModel.uploadedWorkPhotos.collectAsState()
    val workPhotoUploadError by viewModel.workPhotoUploadError.collectAsState()
    val launchPhotoPicker = rememberPlatformImagePicker { uriStr ->
        val lessonId = selectedLesson?.id?.replace("ev_", "")?.substringBefore("_")?.toLongOrNull()
        if (uriStr != null && lessonId != null) {
            viewModel.uploadLessonWorkPhoto(lessonId, uriStr)
        }
    }

    val launchCamera = rememberPlatformCameraLauncher { uriStr ->
        val lessonId = selectedLesson?.id?.replace("ev_", "")?.substringBefore("_")?.toLongOrNull()
        if (uriStr != null && lessonId != null) {
            viewModel.uploadLessonWorkPhoto(lessonId, uriStr)
        }
    }

    val provideBrokenCameraJpeg = rememberBrokenCameraJpegProvider()

    if (selectedLesson != null) {
        val lesson = selectedLesson!!
        val isGlassSheet = LocalBlurredWallpaper.current.bitmap != null
        PlatformModalBottomSheet(
            onDismissRequest = { viewModel.closeLessonDetails() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            shape = ExpressiveBottomSheetShape,
            containerColor = if (isGlassSheet) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
            dragHandle = if (isGlassSheet) null else {
                {
                    BottomSheetDefaults.DragHandle(
                        width = 32.dp,
                        height = 4.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isGlassSheet) {
                            Modifier
                                .cardBackdropBlur(ExpressiveBottomSheetShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.36f))
                                .padding(top = 18.dp)
                        } else {
                            Modifier
                        }
                    )
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                val (normalizedLessonFiles, normalizedLessonTests) = remember(lesson.fileMaterials, lesson.testMaterials) {
                    ru.mesh.expressive.data.repository.partitionTestAndFileMaterials(
                        lesson.fileMaterials,
                        lesson.testMaterials
                    )
                }

                // Hero Header (M3 Expressive)
                Surface(
                    shape = ExpressiveSheetCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = lesson.subject,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )

                            val hasMarkOrPoint = lesson.marks.isNotEmpty() || lesson.mark != null || lesson.isPoint || !lesson.rawMark.isNullOrBlank()
                            if (hasMarkOrPoint) {
                                val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
                                if (lesson.marks.size > 1) {
                                    val badgeSize = if (lesson.marks.size > 2) 44.dp else 52.dp
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        lesson.marks.forEach { markItem ->
                                            val isPoint = markItem.isPoint || markItem.rawValue.endsWith(".") || markItem.rawValue == "."
                                            val baseMarkText = formatMarkBadgeText(
                                                rawValue = markItem.rawValue,
                                                numericValue = markItem.value,
                                                isPoint = isPoint,
                                                isExpired = markItem.isPointExpired,
                                                effectiveValue = markItem.effectiveValue
                                            )
                                            val weightSuper = if (markItem.weight > 1.0) formatWeightSuperscript(markItem.weight) else ""
                                            val markText = "$baseMarkText$weightSuper"
                                            val (markBg, markFg, _) = getMarkPlaqueColors(
                                                rawValue = markItem.rawValue,
                                                numericValue = markItem.value,
                                                isPoint = isPoint,
                                                isExpired = markItem.isPointExpired,
                                                isDark = isDark
                                            )
                                            val badgeFontSize = when {
                                                markText.length >= 4 -> 13.sp
                                                markText.length == 3 -> 15.sp
                                                markText.length == 2 -> 18.sp
                                                else -> 22.sp
                                            }

                                            Surface(
                                                shape = M3Cookie7Shape(points = 8),
                                                color = markBg,
                                                modifier = Modifier
                                                    .size(badgeSize)
                                                    .clip(M3Cookie7Shape(points = 8))
                                                    .clickable {
                                                        viewModel.openMarkDetails(markItem)
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = markText,
                                                        fontSize = badgeFontSize,
                                                        fontWeight = FontWeight.Bold,
                                                        color = markFg,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    val isPoint = lesson.isPoint || lesson.rawMark?.endsWith(".") == true || lesson.rawMark == "."
                                    val baseMarkText = formatMarkBadgeText(
                                        rawValue = lesson.rawMark,
                                        numericValue = lesson.mark,
                                        isPoint = isPoint,
                                        isExpired = lesson.isPointExpired,
                                        effectiveValue = lesson.mark ?: 0
                                    )
                                    val weightVal = lesson.marks.firstOrNull()?.weight ?: lesson.markWeight
                                    val weightSuper = if (weightVal > 1.0) formatWeightSuperscript(weightVal) else ""
                                    val markText = "$baseMarkText$weightSuper"
                                    val (markBg, markFg, _) = getMarkPlaqueColors(
                                        rawValue = lesson.rawMark,
                                        numericValue = lesson.mark,
                                        isPoint = isPoint,
                                        isExpired = lesson.isPointExpired,
                                        isDark = isDark
                                    )
                                    val badgeFontSize = when {
                                        markText.length >= 4 -> 13.sp
                                        markText.length == 3 -> 15.sp
                                        markText.length == 2 -> 18.sp
                                        else -> 22.sp
                                    }

                                    Surface(
                                        shape = M3Cookie7Shape(points = 8),
                                        color = markBg,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(M3Cookie7Shape(points = 8))
                                            .clickable {
                                                viewModel.openMarkDetails(lesson)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = markText,
                                                fontSize = badgeFontSize,
                                                fontWeight = FontWeight.Bold,
                                                color = markFg,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val isElectronic = lesson.isElectronicLesson && !lesson.isCanceled
                        val hasTime = lesson.startTime.isNotBlank() && lesson.endTime.isNotBlank()
                        val hasRoom = lesson.room.isNotBlank() && !(isElectronic && lesson.room == "Кабинет")
                        val hasTeacher = lesson.teacherName.isNotBlank() && lesson.teacherName != "Учитель"
                        val isControlWork = lesson.isControlWork ||
                            lesson.lessonFormName?.contains("Контрольн", ignoreCase = true) == true
                        val isReplaced = lesson.isReplaced && !lesson.isCanceled
                        val pairParts = lesson.mergedLessons?.takeIf { it.size > 1 }
                        if (hasTime || hasRoom || hasTeacher || isControlWork || isReplaced || isElectronic || pairParts != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isElectronic) {
                                    item {
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Computer,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                                Text(
                                                    text = "Электронный урок",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                                if (pairParts != null) {
                                    item {
                                        val breakdown = pairParts.joinToString(" + ") { "${it.startTime}–${it.endTime}" }
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.ViewStream,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                                Text(
                                                    text = "Пара ($breakdown)",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                                if (isReplaced) {
                                    item {
                                        val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
                                        Surface(
                                            shape = PillShape,
                                            color = if (isDark) ScoreOrangeContainerDark else ScoreOrangeContainerLight
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.SwapHoriz,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = if (isDark) ScoreOrangeDark else ScoreOrangeLight
                                                )
                                                Text(
                                                    text = "Замена учителя",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isDark) ScoreOrangeDark else ScoreOrangeLight
                                                )
                                            }
                                        }
                                    }
                                }
                                if (isControlWork) {
                                    item {
                                        val badgeText = lesson.lessonFormName?.takeIf { it.isNotBlank() }
                                            ?: "Контрольная работа"
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Assignment,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Text(
                                                    text = badgeText,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    }
                                }
                                if (hasTime) {
                                    item {
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Schedule,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "${lesson.startTime} – ${lesson.endTime}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                                if (hasRoom) {
                                    item {
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.MeetingRoom,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.secondary
                                                )
                                                Text(
                                                    text = lesson.room,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                                if (hasTeacher) {
                                    item {
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                                Text(
                                                    text = lesson.teacherName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLoading) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Сегментированная группа: Тема урока + Домашнее задание (M3 Expressive: зазор 2.dp)
                val hasTopic = !lesson.topic.isNullOrBlank()
                val lessonSegCount = if (hasTopic) 2 else 1
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (hasTopic) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = expressiveSheetSegmentShape(0, lessonSegCount),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.MenuBook,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Тема урока",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinkifiedText(
                                    text = lesson.topic!!,
                                    modifier = Modifier.fillMaxWidth(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    val hwShape = expressiveSheetSegmentShape(if (hasTopic) 1 else 0, lessonSegCount)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(hwShape)
                            .then(
                                if (!lesson.homework.isNullOrBlank()) {
                                    Modifier.clickable {
                                        val lessonIdLong = lesson.id.replace("ev_", "").substringBefore("_").toLongOrNull()
                                        viewModel.openHomeworkDetails(
                                            ru.mesh.expressive.data.model.HomeworkItem(
                                                id = lesson.id,
                                                lessonId = lessonIdLong,
                                                subject = lesson.subject,
                                                subjectId = lesson.subjectId,
                                                description = lesson.homework,
                                                date = lesson.date,
                                                dueDate = lesson.date,
                                                teacherFiles = normalizedLessonFiles.filterNot { mat ->
                                                    mat.isLessonMaterial && ru.mesh.expressive.data.repository.isExplicitDigitalTest(
                                                        type = null,
                                                        typeName = mat.typeName
                                                    )
                                                },
                                                testMaterials = normalizedLessonTests,
                                                hasDigitalTest = normalizedLessonTests.isNotEmpty(),
                                                materialsCount = normalizedLessonFiles.size + normalizedLessonTests.size
                                            )
                                        )
                                    }
                                } else Modifier
                            ),
                        shape = hwShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.EditNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Заданное на этот урок задание",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (!lesson.homework.isNullOrBlank()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.ChevronRight,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (!lesson.homework.isNullOrBlank()) {
                                LinkifiedText(
                                    text = lesson.homework,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Text(
                                    text = "Домашнее задание на этот урок не задано",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Место проведения (только адрес здания)
                val placeAddress = lesson.locationInfo?.takeIf { it.isNotBlank() }
                if (placeAddress != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveSheetCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Place,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Место проведения",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinkifiedText(
                                text = placeAddress,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Teacher Files Card
                val lessonNumericId = lesson.id.replace("ev_", "").substringBefore("_").toLongOrNull()
                if (normalizedLessonFiles.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TeacherAttachmentsSection(
                        files = normalizedLessonFiles,
                        viewModel = viewModel,
                        lessonId = lessonNumericId
                    )
                }

                // Student Work Photo Attachment Card
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveSheetCardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.AddAPhoto,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Фото работы к уроку",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (isUploadingWorkPhoto) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        val sourceItems = lesson.mergedLessons?.takeIf { it.isNotEmpty() } ?: listOf(lesson)
                        val uploadedForLesson = sourceItems.flatMap { part ->
                            val idLong = part.id.replace("ev_", "").substringBefore("_").toLongOrNull()
                            if (idLong != null) uploadedWorkPhotosMap[idLong].orEmpty() else emptyList()
                        }.distinct()
                        if (uploadedForLesson.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            uploadedForLesson.forEach { fileName ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = ScoreGreen
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (!workPhotoUploadError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = workPhotoUploadError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    launchPhotoPicker()
                                },
                                enabled = !isUploadingWorkPhoto,
                                shape = PillShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isUploadingWorkPhoto) "Загрузка..." else "Прикрепить фото")
                            }

                            ExpressiveIconButton(
                                tooltipText = "Сделать фото",
                                onClick = {
                                    launchCamera()
                                },
                                enabled = !isUploadingWorkPhoto,
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CameraAlt,
                                    contentDescription = "Сделать фото",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            ExpressiveIconButton(
                                tooltipText = "Ломанный файл",
                                onClick = {
                                    val lessonId = lesson.id.replace("ev_", "").substringBefore("_").toLongOrNull()
                                    val brokenUri = provideBrokenCameraJpeg()
                                    if (lessonId != null && brokenUri != null) {
                                        viewModel.uploadLessonWorkPhoto(lessonId, brokenUri)
                                    }
                                },
                                enabled = !isUploadingWorkPhoto,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(48.dp),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                ),
                                contentColor = MaterialTheme.colorScheme.error
                            ) {
                                Icon(
                                    Icons.Rounded.BrokenImage,
                                    contentDescription = "Ломанный файл",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Test Materials Card (Only Tests!)
                if (normalizedLessonTests.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveSheetCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Quiz,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Прикрепленные тесты (ЦДЗ)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val lessonNumericId = lesson.id.replace("ev_", "").substringBefore("_").toLongOrNull()
                            normalizedLessonTests.forEach { testMat ->
                                val testTitle = "${lesson.subject}: ${testMat.title}"
                                DigitalTestMaterialRow(
                                    testMat = testMat,
                                    onOpen = { url ->
                                        viewModel.openTestExecution(
                                            url = url,
                                            title = testTitle,
                                            homeworkEntryId = testMat.homeworkEntryId,
                                            materialUuid = testMat.materialUuid,
                                            lessonId = lessonNumericId,
                                            typeName = testMat.typeName,
                                        )
                                    },
                                    onOpenResults = { url ->
                                        viewModel.openTestResults(
                                            url = url,
                                            title = testTitle,
                                            homeworkEntryId = testMat.homeworkEntryId,
                                            materialUuid = testMat.materialUuid,
                                            lessonId = lessonNumericId
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // If Mark exists or is point, card(s) to view Mark details and class statistics
                val hasMarkCard = lesson.marks.isNotEmpty() || lesson.mark != null || lesson.isPoint || !lesson.rawMark.isNullOrBlank()
                if (hasMarkCard) {
                    if (lesson.marks.size > 1) {
                        lesson.marks.forEach { markItem ->
                            Spacer(modifier = Modifier.height(12.dp))
                            val isPt = markItem.isPoint || markItem.rawValue.endsWith(".") || markItem.rawValue == "."
                            val baseDisplayMark = when {
                                markItem.rawValue.isNotBlank() -> markItem.rawValue
                                isPt -> if (markItem.value > 0) "${markItem.value}." else "•"
                                markItem.value > 0 -> "${markItem.value}"
                                else -> "•"
                            }
                            val weightSuper = if (markItem.weight > 1.0) formatWeightSuperscript(markItem.weight) else ""
                            val displayMark = "$baseDisplayMark$weightSuper"
                            val formattedPtDate = if (isPt && !markItem.pointDate.isNullOrBlank()) {
                                ru.mesh.expressive.util.DateUtils.formatPointDate(markItem.pointDate)
                            } else null

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.openMarkDetails(markItem)
                                    },
                                shape = ExpressiveSheetCardShape,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isPt) ScoreOrangeContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (isPt) "Точка: $displayMark" else "Оценка: $displayMark",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isPt) ScoreOrange else MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            if (isPt) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                    shape = PillShape,
                                                    color = ScoreOrange
                                                ) {
                                                    Text(
                                                        text = "Временная",
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }
                                        val form = markItem.controlFormName ?: "Ответ на уроке"
                                        Text(
                                            text = "Форма: $form • Вес: ${markItem.weight}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!formattedPtDate.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "Выставляется до $formattedPtDate",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ScoreOrange
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = { viewModel.openMarkDetails(markItem) },
                                        shape = PillShape
                                    ) {
                                        Text("Статистика", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                        val isPt = lesson.isPoint || lesson.rawMark?.endsWith(".") == true || lesson.rawMark == "."
                        val baseDisplayMark = when {
                            !lesson.rawMark.isNullOrBlank() -> lesson.rawMark!!
                            isPt -> if (lesson.mark != null) "${lesson.mark}." else "•"
                            lesson.mark != null -> "${lesson.mark}"
                            else -> "•"
                        }
                        val weightVal = lesson.marks.firstOrNull()?.weight ?: lesson.markWeight
                        val weightSuper = if (weightVal > 1.0) formatWeightSuperscript(weightVal) else ""
                        val displayMark = "$baseDisplayMark$weightSuper"
                        val formattedPtDate = if (isPt && !lesson.pointDate.isNullOrBlank()) {
                            ru.mesh.expressive.util.DateUtils.formatPointDate(lesson.pointDate)
                        } else null

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.openMarkDetails(lesson)
                                },
                            shape = ExpressiveSheetCardShape,
                            colors = CardDefaults.cardColors(
                                containerColor = if (isPt) ScoreOrangeContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (isPt) "Точка: $displayMark" else "Оценка: $displayMark",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPt) ScoreOrange else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        if (isPt) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                shape = PillShape,
                                                color = ScoreOrange
                                            ) {
                                                Text(
                                                    text = "Временная",
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                    val form = lesson.markControlForm ?: "Ответ на уроке"
                                    Text(
                                        text = "Форма: $form • Вес: $weightVal",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!formattedPtDate.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Выставляется до $formattedPtDate",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ScoreOrange
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.openMarkDetails(lesson) },
                                    shape = PillShape
                                ) {
                                    Text("Статистика", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkDetailBottomSheet(viewModel: MeshMainViewModel) {
    val selectedMarkLesson by viewModel.selectedMarkLesson.collectAsState()
    val detailedMark by viewModel.selectedMarkDetailed.collectAsState()
    val isDetailedLoading by viewModel.isMarkDetailedLoading.collectAsState()
    val ranks by viewModel.markSubjectRanks.collectAsState()
    val isRanksLoading by viewModel.isMarkSubjectRanksLoading.collectAsState()

    if (selectedMarkLesson != null) {
        val lesson = selectedMarkLesson!!
        val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
        val isPoint = lesson.isPoint || (detailedMark?.isPoint == true) || lesson.rawMark?.endsWith(".") == true || (detailedMark?.value?.endsWith(".") == true) || lesson.rawMark == "."
        val isPointCorrected = detailedMark?.isPointCorrected == true || lesson.isPointCorrected || (detailedMark?.history.orEmpty().any { it.before?.isPoint == true || it.before?.value == "." })
        val markHistory = detailedMark?.history.orEmpty()
        val pointDateRaw = detailedMark?.pointDate ?: lesson.pointDate
        val formattedPointDate = ru.mesh.expressive.util.DateUtils.formatPointDate(pointDateRaw)
        val isExpired = lesson.isPointExpired || (detailedMark?.isPointExpired == true)
        val weightVal = detailedMark?.weight ?: lesson.markWeight

        val rawVal = detailedMark?.value ?: lesson.rawMark
        val displayVal = when {
            isPoint && isExpired -> if ((lesson.mark ?: 0) > 0) "${lesson.mark}" else "2"
            !rawVal.isNullOrBlank() -> rawVal
            isPoint -> if (lesson.mark != null) "${lesson.mark}." else "•"
            lesson.mark != null -> "${lesson.mark}"
            else -> "—"
        }

        val myMarkNumeric = when {
            isPoint && isExpired -> if ((lesson.mark ?: 0) > 0) lesson.mark else 2
            else -> lesson.mark ?: displayVal.removeSuffix(".").toIntOrNull()
        }

        val badgeVal = formatMarkBadgeText(
            rawValue = rawVal,
            numericValue = myMarkNumeric,
            isPoint = isPoint,
            isExpired = isExpired,
            effectiveValue = myMarkNumeric ?: 0
        )
        val badgeValFormatted = if (isPointCorrected && !isPoint && !badgeVal.contains("*")) "$badgeVal*" else badgeVal

        val (markBadgeBg, markBadgeFg, _) = getMarkPlaqueColors(
            rawValue = rawVal,
            numericValue = myMarkNumeric,
            isPoint = isPoint,
            isExpired = isExpired,
            isDark = isDark
        )

        PlatformModalBottomSheet(
            onDismissRequest = { viewModel.closeMarkDetails() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            shape = ExpressiveBottomSheetShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
            dragHandle = {
                BottomSheetDefaults.DragHandle(
                    width = 32.dp,
                    height = 4.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                // Grade & Subject header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = M3Cookie7Shape(points = 8),
                        color = markBadgeBg,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val weightSuper = if (weightVal > 1.0) formatWeightSuperscript(weightVal) else ""
                            val badgeText = "$badgeValFormatted$weightSuper"
                            val badgeFontSize = when {
                                badgeText.length >= 4 -> 14.sp
                                badgeText.length == 3 -> 17.sp
                                badgeText.length == 2 -> 22.sp
                                else -> 28.sp
                            }
                            Text(
                                text = badgeText,
                                fontSize = badgeFontSize,
                                fontWeight = FontWeight.Bold,
                                color = markBadgeFg,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (isPoint) {
                                val dotColor = if (isExpired) {
                                    if (isDark) Color(0xFFFF5252) else Color(0xFFD32F2F)
                                } else {
                                    if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 6.dp, y = (-2).dp)
                                        .size(6.5.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = lesson.subject,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isPoint) {
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isExpired) {
                                    Surface(
                                        shape = PillShape,
                                        color = if (isDark) ScoreRedContainerDark else ScoreRedContainerLight
                                    ) {
                                        Text(
                                            text = "Точка истекла",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) ScoreRedDark else ScoreRedLight
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = PillShape,
                                        color = if (isDark) Color(0xFF2C2218) else Color(0xFFFFF3E0)
                                    ) {
                                        Text(
                                            text = if (!formattedPointDate.isNullOrBlank()) "Точка до $formattedPointDate" else "Точка",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
                                        )
                                    }
                                }
                            } else if (isPointCorrected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = PillShape,
                                    color = if (isDark) ScoreBlueContainerDark else ScoreBlueContainerLight
                                ) {
                                    Text(
                                        text = "Точка исправлена на $displayVal",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) ScoreBlueDark else ScoreBlueLight
                                    )
                                }
                            }
                        }
                        val form = detailedMark?.controlFormName ?: lesson.markControlForm ?: "Ответ на уроке"
                        if (!isPoint && displayVal != badgeVal && displayVal != "—") {
                            Text(
                                text = "Оценка: $displayVal",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = markBadgeFg
                            )
                        }
                        Text(
                            text = "Форма контроля: $form",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Вес оценки: $weightVal",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // If it is an active point, display info card with point expiration date
                if (isPoint && !isExpired) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isDark) Color(0xFF2C2218) else Color(0xFFFFF3E0)
                        ),
                        border = BorderStroke(1.dp, if (isDark) Color(0xFFFB843D).copy(alpha = 0.45f) else Color(0xFFFFCC80))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.HourglassTop,
                                contentDescription = null,
                                tint = if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (!formattedPointDate.isNullOrBlank()) "Будет выставлена: $formattedPointDate" else "Временная отметка (точка)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Пока оценка не выставлена окончательно, есть возможность сдать работу или улучшить оценку.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Teacher comment if present
                val commentText = detailedMark?.comment ?: lesson.markComment
                if (!commentText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Comment,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            LinkifiedText(
                                text = commentText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Date and time
                Spacer(modifier = Modifier.height(12.dp))
                val rawCreatedAt = detailedMark?.createdAt ?: lesson.markCreatedAt ?: lesson.date
                val formattedDate = ru.mesh.expressive.util.DateUtils.formatRelativeDateTime(rawCreatedAt)
                if (formattedDate.isNotBlank()) {
                    Surface(
                        shape = ExpressiveSheetCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AccessTime,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Дата выставления: $formattedDate",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Прикрепленные учителем сканы/фото работы («Результаты»)
                val resultFiles = detailedMark?.allResultFiles.orEmpty()
                if (resultFiles.isNotEmpty()) {
                    val platformContext = LocalPlatformContext.current
                    var previewImageUrl by remember { mutableStateOf<String?>(null) }

                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = ExpressiveSheetCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Результаты",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(resultFiles.size) { index ->
                                    val file = resultFiles[index]
                                    val url = file.fileUrl.orEmpty()
                                    val ext = (file.type ?: url.substringAfterLast('.', "")).lowercase()
                                    val displayFileName = file.fileName?.takeIf { it.isNotBlank() }
                                        ?: "Файл ${file.ordinal ?: (index + 1)}${if (ext.isNotBlank()) ".$ext" else ""}"
                                    val isImage = ext in listOf("jpg", "jpeg", "png", "webp", "gif", "bmp") ||
                                        url.contains(".jpg", ignoreCase = true) ||
                                        url.contains(".jpeg", ignoreCase = true) ||
                                        url.contains(".png", ignoreCase = true) ||
                                        url.contains(".webp", ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .size(width = 144.dp, height = 104.dp)
                                            .clip(ExpressiveSheetInnerShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                            .clickable {
                                                if (isImage) {
                                                    previewImageUrl = url
                                                } else {
                                                    viewModel.openAttachment(url, displayFileName)
                                                }
                                            }
                                    ) {
                                        if (isImage) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(platformContext)
                                                    .data(url)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = displayFileName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.Center,
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Icon(
                                                    Icons.Rounded.InsertDriveFile,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = displayFileName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 2,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.62f),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp)
                                                .size(28.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isImage) Icons.Rounded.ZoomIn else Icons.Rounded.OpenInNew,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (previewImageUrl != null) {
                        var zoomScale by remember(previewImageUrl) { mutableFloatStateOf(1f) }
                        var zoomOffset by remember(previewImageUrl) { mutableStateOf(Offset.Zero) }
                        Dialog(
                            onDismissRequest = { previewImageUrl = null },
                            properties = DialogProperties(usePlatformDefaultWidth = false)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.94f))
                                    .pointerInput(previewImageUrl) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.type == PointerEventType.Scroll) {
                                                    val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                                    if (deltaY != 0f) {
                                                        val factor = if (deltaY < 0f) 1.15f else 1f / 1.15f
                                                        val newScale = (zoomScale * factor).coerceIn(1f, 4f)
                                                        zoomScale = newScale
                                                        if (newScale <= 1f) zoomOffset = Offset.Zero
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    .pointerInput(previewImageUrl) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val newScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                            zoomScale = newScale
                                            zoomOffset = if (newScale > 1f) zoomOffset + pan else Offset.Zero
                                        }
                                    }
                                    .pointerInput(previewImageUrl) {
                                        detectDragGestures { change, dragAmount ->
                                            if (zoomScale > 1f) {
                                                change.consume()
                                                zoomOffset += dragAmount
                                            }
                                        }
                                    }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(platformContext)
                                        .data(previewImageUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Скан работы",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = zoomScale
                                            scaleY = zoomScale
                                            translationX = zoomOffset.x
                                            translationY = zoomOffset.y
                                        }
                                )
                                ExpressiveIconButton(
                                    onClick = { previewImageUrl = null },
                                    tooltipText = "Закрыть",
                                    containerColor = Color.Black.copy(alpha = 0.6f),
                                    contentColor = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .statusBarsPadding()
                                        .padding(16.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                                }
                                ZoomControlsPill(
                                    scale = zoomScale,
                                    onZoomOut = {
                                        val next = (zoomScale / 1.25f).coerceIn(1f, 4f)
                                        zoomScale = next
                                        if (next <= 1f) zoomOffset = Offset.Zero
                                    },
                                    onReset = {
                                        zoomScale = 1f
                                        zoomOffset = Offset.Zero
                                    },
                                    onZoomIn = {
                                        zoomScale = (zoomScale * 1.25f).coerceIn(1f, 4f)
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(bottom = 20.dp)
                                )
                            }
                        }
                    }
                }

                // History of mark corrections (matching original MESH getFlatMarksHistory)
                if (markHistory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = ExpressiveSheetCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "История изменений",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            markHistory.forEachIndexed { idx, hItem ->
                                val beforeVal = when {
                                    hItem.before?.isPoint == true || hItem.before?.value == "." -> "• Точка"
                                    !hItem.before?.value.isNullOrBlank() -> hItem.before?.value!!
                                    else -> "• Точка"
                                }
                                val afterVal = when {
                                    hItem.after?.isPoint == true || hItem.after?.value == "." -> "• Точка"
                                    !hItem.after?.value.isNullOrBlank() -> hItem.after?.value!!
                                    else -> displayVal
                                }
                                val dateBeforeStr = hItem.before?.createdAt ?: hItem.date ?: ""
                                val dateAfterStr = hItem.after?.createdAt ?: hItem.date ?: ""
                                val formattedDateBefore = if (dateBeforeStr.isNotBlank()) ru.mesh.expressive.util.DateUtils.formatRelativeDateTime(dateBeforeStr) else ""
                                val formattedDateAfter = if (dateAfterStr.isNotBlank()) ru.mesh.expressive.util.DateUtils.formatRelativeDateTime(dateAfterStr) else ""

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    // Before Node
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = PillShape,
                                            color = if (beforeVal.contains("Точка"))
                                                (if (isDark) Color(0xFF2C2218) else Color(0xFFFFF3E0))
                                            else
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                        ) {
                                            Text(
                                                text = beforeVal,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (beforeVal.contains("Точка"))
                                                    (if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100))
                                                else
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (formattedDateBefore.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = formattedDateBefore,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    // Arrow Connector
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp)
                                            .size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowForward,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    // After Node
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        val afterNum = afterVal.removeSuffix("*").toIntOrNull()
                                        val (afterBg, afterFg) = when {
                                            afterVal.contains("Точка") -> (if (isDark) Color(0xFF2C2218) else Color(0xFFFFF3E0)) to (if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100))
                                            (afterNum ?: 0) >= 5 -> (if (isDark) ScoreGreenContainerDark else ScoreGreenContainerLight) to (if (isDark) ScoreGreenDark else ScoreGreenLight)
                                            (afterNum ?: 0) == 4 -> (if (isDark) ScoreBlueContainerDark else ScoreBlueContainerLight) to (if (isDark) ScoreBlueDark else ScoreBlueLight)
                                            (afterNum ?: 0) == 3 -> (if (isDark) ScoreOrangeContainerDark else ScoreOrangeContainerLight) to (if (isDark) ScoreOrangeDark else ScoreOrangeLight)
                                            else -> (if (isDark) ScoreRedContainerDark else ScoreRedContainerLight) to (if (isDark) ScoreRedDark else ScoreRedLight)
                                        }
                                        Surface(
                                            shape = PillShape,
                                            color = afterBg
                                        ) {
                                            Text(
                                                text = if (afterVal.contains("Точка") || afterVal.contains("*")) afterVal else "$afterVal*",
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = afterFg
                                            )
                                        }
                                        if (formattedDateAfter.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = formattedDateAfter,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (idx < markHistory.size - 1) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Class Results Section (Оценки класса за эту работу)
                val serverDistributions = detailedMark?.classResults?.marksDistributions.orEmpty()
                val fallbackDistributions = remember(serverDistributions, ranks) {
                    if (serverDistributions.isNotEmpty() || ranks.isEmpty()) emptyList()
                    else {
                        val counts = ranks.mapNotNull { r ->
                            // Only real per-student marks for this work. The old fallback rounded the
                            // student's average mark and presented it as a lesson mark (invented data).
                            if (r.lessonMark in 2..5) r.lessonMark else null
                        }.groupingBy { it }.eachCount()
                        val total = counts.values.sum().coerceAtLeast(1)
                        counts.entries.sortedByDescending { it.key }.map { (markVal, cnt) ->
                            ru.mesh.expressive.data.model.ClassMarksDistributionDTO(
                                percentageOfStudents = (cnt * 100.0 / total).toInt(),
                                numberOfStudents = cnt,
                                markValue = ru.mesh.expressive.data.model.DistributionMarkValueDTO(five = markVal)
                            )
                        }
                    }
                }
                val distributions = if (serverDistributions.isNotEmpty()) serverDistributions else fallbackDistributions
                val totalStudents = if (serverDistributions.isNotEmpty()) {
                    detailedMark?.classResults?.totalStudents ?: distributions.sumOf { it.numberOfStudents ?: 0 }
                } else {
                    distributions.sumOf { it.numberOfStudents ?: 0 }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (distributions.isNotEmpty()) "Оценки класса за работу" else "Рейтинг класса за урок",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (distributions.isNotEmpty() && totalStudents > 0) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "$totalStudents ${if (totalStudents % 10 == 1 && totalStudents % 100 != 11) "оценка" else "оценок"}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (ranks.isNotEmpty()) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "${ranks.size} уч.",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (isDetailedLoading || isRanksLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else if (distributions.isNotEmpty()) {
                    // Official class mark distribution (сегментированная группа M3 Expressive)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val sortedDist = distributions.sortedByDescending { it.markValue?.five ?: 0 }
                        sortedDist.forEachIndexed { idx, dist ->
                            val markVal = dist.markValue?.five ?: 0
                            val count = dist.numberOfStudents ?: 0
                            val pct = (dist.percentageOfStudents ?: 0).toFloat()
                            // `five` is the server's five-point conversion; `origin` is the mark as given.
                            val originLabel = dist.markValue?.origin?.trim()?.takeIf { it.isNotEmpty() }
                            val isMyGrade = myMarkNumeric != null && (
                                if (originLabel != null) originLabel == myMarkNumeric.toString() else myMarkNumeric == markVal
                                )

                            val (gradeBg, gradeFg) = when (markVal) {
                                5 -> (if (isDark) ScoreGreenContainerDark else ScoreGreenContainerLight) to (if (isDark) ScoreGreenDark else ScoreGreenLight)
                                4 -> (if (isDark) ScoreBlueContainerDark else ScoreBlueContainerLight) to (if (isDark) ScoreBlueDark else ScoreBlueLight)
                                3 -> (if (isDark) ScoreOrangeContainerDark else ScoreOrangeContainerLight) to (if (isDark) ScoreOrangeDark else ScoreOrangeLight)
                                else -> (if (isDark) ScoreRedContainerDark else ScoreRedContainerLight) to (if (isDark) ScoreRedDark else ScoreRedLight)
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = expressiveSheetSegmentShape(idx, sortedDist.size),
                                color = if (isMyGrade) {
                                    if (isDark) gradeBg.copy(alpha = 0.45f) else gradeBg.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = gradeBg,
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = originLabel ?: "$markVal",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = gradeFg
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = "$count ${if (count % 10 == 1 && count % 100 != 11) "ученик" else if (count % 10 in 2..4 && (count % 100 !in 12..14)) "ученика" else "учеников"}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (isMyGrade) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                    shape = PillShape,
                                                    color = gradeFg
                                                ) {
                                                    Text(
                                                        text = "Ваша оценка",
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isDark) Color(0xFF1B1B1F) else Color.White
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = "${pct.toInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = gradeFg
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    LinearProgressIndicator(
                                        progress = { (pct / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape),
                                        color = gradeFg,
                                        trackColor = if (isDark) Color(0xFF2B2930) else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else if (ranks.isNotEmpty()) {
                    // Fallback to classmates academic ranking without fake lesson marks
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ranks.forEachIndexed { idx, item ->
                            val isMe = item.isCurrentUser
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = expressiveSheetSegmentShape(idx, ranks.size),
                                color = if (isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${item.rankPlace}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = item.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (item.gamificationId.isNotBlank()) {
                                                Text(
                                                    text = item.gamificationId,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    color = if (isMe) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }
                                    if (item.averageMark > 0.0) {
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = "ср. ${formatTwoDecimals(item.averageMark)}",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveSheetCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Text(
                            text = "Оценки других учеников класса за эту работу ещё не выставлены",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun isZeroScoreText(scoreText: String?): Boolean {
    val trimmed = scoreText?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    val match = Regex("""^(\d+(?:[.,]\d+)?)\s*(?:/|из)\s*(\d+(?:[.,]\d+)?)$""", RegexOption.IGNORE_CASE)
        .find(trimmed)
    if (match != null) {
        val score = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return false
        val maxScore = match.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return false
        return maxScore > 0.0 && score == 0.0
    }
    val pctMatch = Regex("""^(\d+(?:[.,]\d+)?)\s*%$""").find(trimmed)
    if (pctMatch != null) {
        val pct = pctMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return false
        return pct == 0.0
    }
    return false
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DigitalTestMaterialRow(
    testMat: ru.mesh.expressive.data.model.LessonMaterialItem,
    onOpen: (String) -> Unit,
    onOpenResults: ((String) -> Unit)? = null
) {
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val hasCompletionStatus = testMat.isDone || testMat.needsReview
    val targetUrl = testMat.url?.takeIf { it.isNotBlank() }
    val openResultsAction: (String) -> Unit = onOpenResults ?: onOpen

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = testMat.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = testMat.typeName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            if (testMat.isDone) {
                val isZeroScore = isZeroScoreText(testMat.resultScoreText)
                val badgeBg = if (isZeroScore) {
                    if (isDark) ScoreOrangeContainerDark else ScoreOrangeContainerLight
                } else {
                    if (isDark) ScoreGreenContainerDark else ScoreGreenContainerLight
                }
                val badgeFg = if (isZeroScore) {
                    if (isDark) ScoreOrangeDark else ScoreOrangeLight
                } else {
                    if (isDark) ScoreGreenDark else ScoreGreenLight
                }
                val badgeIcon = if (isZeroScore) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle
                val statusLabel = if (!testMat.resultScoreText.isNullOrBlank()) {
                    "Выполнено • ${testMat.resultScoreText}"
                } else {
                    "Выполнено"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (targetUrl != null) Modifier.clickable { openResultsAction(targetUrl) }
                            else Modifier
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else if (testMat.needsReview) {
                val orangeBg = if (isDark) ScoreOrangeContainerDark else ScoreOrangeContainerLight
                val orangeFg = if (isDark) ScoreOrangeDark else ScoreOrangeLight
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = orangeBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (targetUrl != null) Modifier.clickable { openResultsAction(targetUrl) }
                            else Modifier
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = orangeFg,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "На проверке",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = orangeFg,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            if (testMat.isCached) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cached,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "из кэша",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (targetUrl != null) {
            Spacer(modifier = Modifier.height(10.dp))
            if (hasCompletionStatus) {
                val leftShape = RoundedCornerShape(
                    topStart = 12.dp,
                    bottomStart = 12.dp,
                    topEnd = 4.dp,
                    bottomEnd = 4.dp
                )
                val rightShape = RoundedCornerShape(
                    topStart = 4.dp,
                    bottomStart = 4.dp,
                    topEnd = 12.dp,
                    bottomEnd = 12.dp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FilledTonalButton(
                        onClick = { openResultsAction(targetUrl) },
                        shape = leftShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Assessment,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Результаты",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = { onOpen(targetUrl) },
                        shape = rightShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Новая попытка",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Button(
                    onClick = { onOpen(targetUrl) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Выполнить",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@org.jetbrains.compose.ui.tooling.preview.Preview
@Composable
private fun DigitalTestMaterialRowDarkPreview() {
    MeshExpressiveTheme(dynamicColor = false, darkTheme = true) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DigitalTestMaterialRow(
                testMat = ru.mesh.expressive.data.model.LessonMaterialItem(
                    title = "ДЗ 46. Дробно-рациональные уравнения",
                    typeName = "Кратковременный тест",
                    url = "https://school.mos.ru",
                    isDone = true,
                    resultScoreText = "10 из 10"
                ),
                onOpen = {}
            )
            DigitalTestMaterialRow(
                testMat = ru.mesh.expressive.data.model.LessonMaterialItem(
                    title = "Пунктуационный анализ",
                    typeName = "Тест",
                    url = "https://school.mos.ru",
                    needsReview = true
                ),
                onOpen = {}
            )
            DigitalTestMaterialRow(
                testMat = ru.mesh.expressive.data.model.LessonMaterialItem(
                    title = "Новый тест по алгебре",
                    typeName = "Кратковременный тест",
                    url = "https://school.mos.ru"
                ),
                onOpen = {}
            )
        }
    }
}

private fun formatTwoDecimals(value: Double): String {
    val rounded = kotlin.math.round(value * 100.0).toLong()
    val intPart = rounded / 100
    val fracPart = kotlin.math.abs(rounded % 100)
    return "$intPart.${fracPart.toString().padStart(2, '0')}"
}
