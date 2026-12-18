package ru.mesh.expressive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.FilledTonalButton
import ru.mesh.expressive.ui.components.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import ru.mesh.expressive.ui.platform.rememberImagePickerLauncher
import ru.mesh.expressive.ui.theme.ExpressiveBottomSheetShape
import ru.mesh.expressive.ui.theme.ExpressiveSheetCardShape
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import ru.mesh.expressive.util.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeworkDetailBottomSheet(viewModel: MeshMainViewModel) {
    val selectedHw by viewModel.selectedHomeworkForDetails.collectAsState()
    val isLoadingMaterials by viewModel.isLoadingHomeworkMaterials.collectAsState()
    val isAttachmentUploading by viewModel.isAttachmentUploading.collectAsState()
    val showToast = rememberPlatformToast()
    val clipboardManager = LocalClipboardManager.current

    val hwEntryIdForUpload = selectedHw?.homeworkEntryStudentId
    val attachFileLauncher = rememberImagePickerLauncher { uriOrPath ->
        val entryId = hwEntryIdForUpload
        if (!uriOrPath.isNullOrBlank() && entryId != null && entryId > 0L) {
            viewModel.uploadHomeworkAttachment(entryId, uriOrPath)
        }
    }

    if (selectedHw != null) {
        val hw = selectedHw!!
        val isGlassSheet = LocalBlurredWallpaper.current.bitmap != null
        PlatformModalBottomSheet(
            onDismissRequest = { viewModel.closeHomeworkDetails() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            shape = ExpressiveBottomSheetShape,
            containerColor = if (isGlassSheet) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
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
                                color = if (hw.isDone) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Assignment,
                                        contentDescription = null,
                                        tint = if (hw.isDone) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Text(
                                text = hw.subject,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        val targetDisplay = if (hw.targetDate.isNotBlank()) hw.targetDate else hw.dueDate
                        val dueDisplay = if (hw.dueDate.isNotBlank()) hw.dueDate else targetDisplay
                        val hasDiff = hw.rawTargetDate.isNotBlank() && hw.rawDueDate.isNotBlank() && hw.rawTargetDate != hw.rawDueDate
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = PillShape,
                                color = if (hw.isDone) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (hw.isDone) Icons.Rounded.Check else Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (hw.isDone) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = if (hw.isDone) "Выполнено" else "Не выполнено",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hw.isDone) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            if (targetDisplay.isNotBlank()) {
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = if (hasDiff) "На $targetDisplay • до $dueDisplay" else "Срок: $targetDisplay",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Сегментированная группа: описание задания + компактные даты
                val assignedRaw = hw.assignedDate.ifBlank { hw.date }
                val assignedFormatted = DateUtils.formatRelativeDateTime(assignedRaw)
                val targetText = if (hw.targetDate.isNotBlank()) hw.targetDate else hw.rawTargetDate
                val dueText = if (hw.dueDate.isNotBlank()) hw.dueDate else hw.rawDueDate
                val showSeparateDue = dueText.isNotBlank() && dueText != targetText
                val hasDateInfo = targetText.isNotBlank() || showSeparateDue || assignedFormatted.isNotBlank()
                val segCount = if (hasDateInfo) 2 else 1

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = expressiveSheetSegmentShape(0, segCount),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Задание",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                val cleanDescription = remember(hw.description) {
                                    hw.description
                                        .lines()
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .distinct()
                                        .joinToString("\n")
                                }
                                if (cleanDescription.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(cleanDescription))
                                            showToast("Задание скопировано")
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Копировать задание",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            SelectionContainer {
                                LinkifiedText(
                                    text = hw.description
                                        .lines()
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .distinct()
                                        .joinToString("\n")
                                        .ifBlank { "Описание задания отсутствует" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (hasDateInfo) {
                        Surface(
                            shape = expressiveSheetSegmentShape(1, segCount),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (targetText.isNotBlank() || showSeparateDue) {
                                    val scheduleLine = buildString {
                                        if (targetText.isNotBlank()) append("На урок: $targetText")
                                        if (showSeparateDue) {
                                            if (isNotEmpty()) append("  •  ")
                                            append("До: $dueText")
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.School,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = scheduleLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                if (assignedFormatted.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.AccessTime,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Выдано: $assignedFormatted",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val (normalizedTeacherFiles, normalizedTestMaterials) = remember(hw.teacherFiles, hw.testMaterials) {
                    ru.mesh.expressive.data.repository.partitionTestAndFileMaterials(
                        hw.teacherFiles,
                        hw.testMaterials
                    )
                }

                // Прикрепленные тесты (ЦДЗ) из деталей урока
                if (normalizedTestMaterials.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveSheetCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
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
                            normalizedTestMaterials.forEachIndexed { idx, testMat ->
                                val resolvedEntryId = testMat.homeworkEntryId
                                    ?: hw.homeworkEntryId
                                val resolvedMaterialUuid = testMat.materialUuid
                                    ?: hw.materialRefs?.getOrNull(idx)?.uuid
                                    ?: hw.materialRefs?.firstOrNull()?.uuid
                                val testTitle = "${hw.subject}: ${testMat.title}"
                                DigitalTestMaterialRow(
                                    testMat = testMat,
                                    onOpen = { url ->
                                        viewModel.openTestExecution(
                                            url = url,
                                            title = testTitle,
                                            homeworkEntryId = resolvedEntryId,
                                            materialUuid = resolvedMaterialUuid,
                                            lessonId = hw.lessonId,
                                            typeName = testMat.typeName,
                                        )
                                    },
                                    onOpenResults = { url ->
                                        viewModel.openTestResults(
                                            url = url,
                                            title = testTitle,
                                            homeworkEntryId = resolvedEntryId,
                                            materialUuid = resolvedMaterialUuid,
                                            lessonId = hw.lessonId
                                        )
                                    }
                                )
                            }
                        }
                    }
                } else if (hw.hasDigitalTest || !hw.digitalTestUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveSheetCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Rounded.Quiz,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Цифровой тест",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when {
                                                !hw.digitalTestUrl.isNullOrBlank() -> "Задание из библиотеки МЭШ"
                                                isLoadingMaterials -> "Загружаем ссылку на задание..."
                                                else -> "Не удалось получить ссылку на тест"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                val directUrl = hw.digitalTestUrl?.takeIf { it.isNotBlank() }
                                when {
                                    directUrl != null -> {
                                        val fallbackEntryId = hw.homeworkEntryId
                                            ?: normalizedTestMaterials.firstOrNull { it.homeworkEntryId != null }?.homeworkEntryId
                                        Button(
                                            onClick = {
                                                viewModel.openTestExecution(
                                                    url = directUrl,
                                                    title = "${hw.subject}: Тест",
                                                    homeworkEntryId = fallbackEntryId,
                                                    materialUuid = hw.materialRefs?.firstOrNull()?.uuid,
                                                    lessonId = hw.lessonId
                                                )
                                            },
                                            shape = PillShape
                                        ) {
                                            Text("Выполнить", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    isLoadingMaterials -> {
                                        FilledTonalButton(
                                            onClick = {},
                                            enabled = false,
                                            shape = PillShape
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    }
                                    else -> {
                                        FilledTonalButton(
                                            onClick = { viewModel.openHomeworkDetails(hw, forceRefresh = true) },
                                            shape = PillShape
                                        ) {
                                            Text("Повторить", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Файлы от учителя
                val allTeacherFiles = (normalizedTeacherFiles + hw.attachments.map { att ->
                    val cleanTitle = att.name.ifBlank { "Файл задания" }
                    val ext = cleanTitle.substringAfterLast('.', "").lowercase()
                    val cleanTypeName = when (ext) {
                        "pdf" -> "PDF документ"
                        "odt" -> "Документ ODT"
                        "doc", "docx" -> "Документ Word"
                        "ppt", "pptx" -> "Презентация PowerPoint"
                        "xls", "xlsx" -> "Таблица Excel"
                        "zip", "rar", "7z" -> "Архив"
                        "png", "jpg", "jpeg" -> "Изображение"
                        else -> "Файл задания"
                    }
                    ru.mesh.expressive.data.model.LessonMaterialItem(
                        title = cleanTitle,
                        typeName = cleanTypeName,
                        url = att.url,
                        isFile = true
                    )
                }).distinctBy { it.url ?: it.title }

                if (allTeacherFiles.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TeacherAttachmentsSection(
                        files = allTeacherFiles,
                        viewModel = viewModel,
                        lessonId = hw.lessonId
                    )
                }

                // Прикрепление файлов ученика к ДЗ
                val entryStudentId = hw.homeworkEntryStudentId
                if (entryStudentId != null && entryStudentId > 0L) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveSheetCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Мои файлы к ДЗ",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (isAttachmentUploading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }

                            if (hw.attachments.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    hw.attachments.forEach { att ->
                                        val attId = att.fileId ?: att.id
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    if (att.url.isNotBlank()) {
                                                        viewModel.openAttachment(att.url, att.name.ifBlank { "Файл" })
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = att.name.ifBlank { "Прикрепленный файл" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (attId != null && attId > 0L) {
                                                    IconButton(
                                                        onClick = { viewModel.deleteHomeworkAttachment(entryStudentId, attId) },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Удалить",
                                                            modifier = Modifier.size(18.dp),
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = { attachFileLauncher() },
                                enabled = !isAttachmentUploading,
                                modifier = Modifier.fillMaxWidth(),
                                shape = PillShape
                            ) {
                                Icon(
                                    Icons.Rounded.AttachFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isAttachmentUploading) "Загрузка..." else "Прикрепить файл к ДЗ")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Status toggle button
                Button(
                    onClick = {
                        viewModel.toggleHomework(hw.id)
                        viewModel.closeHomeworkDetails()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hw.isDone) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                        contentColor = if (hw.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        if (hw.isDone) Icons.Rounded.Close else Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hw.isDone) "Вернуть в невыполненные" else "Отметить выполненным",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
