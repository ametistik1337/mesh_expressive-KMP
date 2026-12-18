package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.PlatformModalBottomSheet
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import ru.mesh.expressive.ui.components.ExpressiveIconButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.FilledTonalButton
import ru.mesh.expressive.ui.components.OutlinedButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.mesh.expressive.data.model.*
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.components.M3WavyProgressIndicator
import ru.mesh.expressive.ui.components.expressiveBounceClick
import kotlinx.datetime.LocalDate
import ru.mesh.expressive.ui.platform.formatDecimal
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

private enum class ExamsSubTab(val title: String) {
    RESULTS("Результаты"),
    PREP("Подготовка"),
    RATING("Рейтинг")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamsScreen(viewModel: MeshMainViewModel) {
    val govExams by viewModel.govExams.collectAsState()
    val egeOgeExams by viewModel.egeOgeExams.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isExamsLoading by viewModel.isExamsLoading.collectAsState()
    val subjectSummaries by viewModel.subjectSummaries.collectAsState()
    val academicRanks by viewModel.academicClassRanks.collectAsState()
    val ratingInfo by viewModel.ratingInfo.collectAsState()

    val selectedPrepDetail by viewModel.selectedPrepExamDetail.collectAsState()
    val isPrepDetailLoading by viewModel.isPrepDetailLoading.collectAsState()
    val selectedTaskMaterials by viewModel.selectedTaskMaterials.collectAsState()
    val isTaskMaterialsLoading by viewModel.isTaskMaterialsLoading.collectAsState()

    var activeSubTab by remember { mutableStateOf(ExamsSubTab.RESULTS) }
    var selectedExamDetail by remember { mutableStateOf<GovExamItem?>(null) }
    var activePrepExam by remember { mutableStateOf<EgeOgeExamDTO?>(null) }
    var activePrepTask by remember { mutableStateOf<EgeOgeTaskDTO?>(null) }
    var hasRequestedInitial by remember { mutableStateOf(false) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    val pullRefreshScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (!hasRequestedInitial) {
            hasRequestedInitial = true
            if (govExams.isEmpty() && egeOgeExams.isEmpty()) {
                viewModel.refreshExams()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            M3ConnectedButtonGroup(
                items = ExamsSubTab.entries,
                selectedItem = activeSubTab,
                onItemSelected = { activeSubTab = it },
                label = { it.title },
                showCheckmark = true,
                scrollable = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        AnimatedVisibility(visible = isExamsLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(3.dp)
                    .clip(PillShape)
            )
        }

        ExpressivePullToRefreshBox(
            isRefreshing = isManualRefreshing,
            onRefresh = {
                if (!isManualRefreshing) {
                    pullRefreshScope.launch {
                        isManualRefreshing = true
                        try {
                            kotlinx.coroutines.withTimeoutOrNull(8000L) {
                                viewModel.refreshExamsSuspend()
                            }
                        } finally {
                            isManualRefreshing = false
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when (activeSubTab) {
                ExamsSubTab.RESULTS -> ExamsResultsTab(
                    exams = govExams,
                    onOpenDetail = { selectedExamDetail = it },
                    onGoToPrep = { activeSubTab = ExamsSubTab.PREP },
                    onGoToRating = { activeSubTab = ExamsSubTab.RATING }
                )
                ExamsSubTab.PREP -> ExamsPrepTab(
                    exams = egeOgeExams,
                    onSelectExam = { exam ->
                        activePrepExam = exam
                        activePrepTask = null
                        viewModel.loadPrepExamTasks(exam.examId)
                    }
                )
                ExamsSubTab.RATING -> {
                    val fiveColorThreshold by viewModel.fiveColorThreshold.collectAsState()
                    ExamsRatingTab(
                        exams = govExams,
                        subjectSummaries = subjectSummaries,
                        academicRanks = academicRanks,
                        ratingInfo = ratingInfo,
                        fiveColorThreshold = fiveColorThreshold.toDouble()
                    )
                }
            }
        }
    }

    // Детальная шторка результатов экзамена (ГИА / ЕГЭ / ОГЭ / Пробник)
    if (selectedExamDetail != null) {
        GovExamDetailBottomSheet(
            exam = selectedExamDetail!!,
            viewModel = viewModel,
            onDismiss = { selectedExamDetail = null }
        )
    }

    // Шторка подготовки (задания и материалы предмета ЕГЭ/ОГЭ)
    if (activePrepExam != null) {
        PrepExamBottomSheet(
            exam = activePrepExam!!,
            detail = selectedPrepDetail,
            isDetailLoading = isPrepDetailLoading,
            activeTask = activePrepTask,
            taskMaterials = selectedTaskMaterials,
            isTaskMaterialsLoading = isTaskMaterialsLoading,
            viewModel = viewModel,
            onSelectTask = { task ->
                activePrepTask = task
                viewModel.loadPrepTaskMaterials(activePrepExam!!.examId, task.effectiveId)
            },
            onBackToTasks = {
                activePrepTask = null
                viewModel.clearPrepTaskMaterials()
            },
            onDismiss = {
                activePrepExam = null
                activePrepTask = null
                viewModel.clearPrepExamDetail()
            }
        )
    }
}

@Composable
private fun ExamsResultsTab(
    exams: List<GovExamItem>,
    onOpenDetail: (GovExamItem) -> Unit,
    onGoToPrep: () -> Unit,
    onGoToRating: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val tags = remember(exams) {
        val dynamicTags = exams.map { it.tagLabel }.distinct()
        listOf("Все") + dynamicTags
    }
    var selectedTag by remember(tags) { mutableStateOf("Все") }

    val filtered = remember(exams, selectedTag) {
        if (selectedTag == "Все") exams
        else exams.filter { it.tagLabel == selectedTag }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
    ) {
        if (exams.isNotEmpty()) {
            item {
                ExamsHeroSummaryCard(exams = exams)
            }

            if (tags.size > 2) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(tags) { tag ->
                            val isSelected = selectedTag == tag
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedTag = tag },
                                label = {
                                    Text(
                                        text = tag,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                shape = PillShape
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveHeroShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AssignmentTurnedIn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Результатов ГИА пока нет",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Сервер МЭШ вернул пустой список ГИА/ОГЭ/ЕГЭ для этого профиля. Используйте вкладку «Подготовка» для тренировки или «Рейтинг» для оценки готовности по предметам.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            FilledTonalButton(onClick = onGoToPrep, shape = PillShape) {
                                Text("Подготовка")
                            }
                            OutlinedButton(onClick = onGoToRating, shape = PillShape) {
                                Text("Рейтинг")
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { "${it.id}_${it.examsId}_${it.date}" }) { exam ->
                GovExamCard(
                    exam = exam,
                    onClick = { onOpenDetail(exam) },
                    onDownloadClick = { url ->
                        scope.launch {
                            val fileName = "Результаты_${exam.tagLabel}_${exam.name}_${exam.date}.pdf"
                                .replace(" ", "_")
                            ru.mesh.expressive.ui.components.PlatformFileDownloader.openDownloadedOrUrl(fileName, url)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ExamsHeroSummaryCard(exams: List<GovExamItem>) {
    val passedCount = exams.count { isExamPassed(it) }
    val egeScores = exams
        .filter { it.formaGia.equals("ЕГЭ", ignoreCase = true) || it.percentMarkValue != null }
        .mapNotNull { it.percentMarkValue ?: it.numericMark }
    val ogeScores = exams
        .filter { !it.formaGia.equals("ЕГЭ", ignoreCase = true) && !it.isCredit && it.percentMarkValue == null }
        .mapNotNull { it.numericMark }
        .filter { it in 2..5 }

    val progressFraction = if (exams.isNotEmpty()) passedCount.toFloat() / exams.size.toFloat() else 0f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveHeroShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Государственная аттестация",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${exams.size} экзаменов и пробников",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            M3WavyProgressIndicator(
                progress = progressFraction,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = "Порог пройден: $passedCount/${exams.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                if (egeScores.isNotEmpty()) {
                    val avg = egeScores.average()
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "Ср. балл: ${formatDecimal(avg, 1)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                } else if (ogeScores.isNotEmpty()) {
                    val avg = ogeScores.average()
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "Ср. оценка: ${formatDecimal(avg, 2)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GovExamCard(
    exam: GovExamItem,
    onClick: () -> Unit,
    onDownloadClick: (String) -> Unit
) {
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val statusColor = resolveExamColor(exam, isDark)
    val badgeText = when {
        exam.percentMarkValue != null && exam.isApprobation -> "% выполнения"
        exam.isCredit || exam.formaGia.equals("Другое", ignoreCase = true) -> "Зачётная работа"
        else -> "Тестовый балл"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .expressiveBounceClick(onClick = onClick),
        shape = ExpressiveCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExamCircularBadge(exam = exam, color = statusColor)

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (exam.date.isNotBlank()) {
                            Text(
                                text = formatExamDate(exam.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = exam.tagLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = PillShape,
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = exam.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (exam.isMandatory) "Обязательный" else "По выбору",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (exam.isMandatory) {
                                if (isDark) ScoreOrangeDark else ScoreOrangeLight
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )

                        if (exam.primaryMarkValue != null && exam.primaryMarkBasis != null) {
                            Text(
                                text = "${exam.primaryMarkValue} из ${exam.primaryMarkBasis} перв.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (exam.variant != null && exam.variant > 0) {
                            Text(
                                text = "Вар. ${exam.variant}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Подробнее",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!exam.resultUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { onDownloadClick(exam.resultUrl) },
                    shape = PillShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Скачать результаты", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ExamCircularBadge(
    exam: GovExamItem,
    color: Color,
    sizeDp: Int = 60
) {
    val targetFraction = remember(exam) {
        when {
            exam.isCredit || exam.formaGia.equals("Другое", ignoreCase = true) -> {
                if (exam.normalizedMarkValue == "1") 1f else 0.15f
            }
            exam.percentMarkValue != null && exam.isApprobation -> {
                (exam.percentMarkValue.toFloat() / 100f).coerceIn(0f, 1f)
            }
            exam.numericMark != null && exam.numericBasis != null && exam.numericBasis!! > 0 -> {
                (exam.numericMark!!.toFloat() / exam.numericBasis!!.toFloat()).coerceIn(0f, 1f)
            }
            exam.numericMark != null && exam.numericMark!! in 1..5 -> {
                (exam.numericMark!!.toFloat() / 5f).coerceIn(0f, 1f)
            }
            else -> 0f
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "examCircle"
    )

    val displayValue = remember(exam) {
        when {
            exam.isCredit || exam.formaGia.equals("Другое", ignoreCase = true) -> {
                if (exam.normalizedMarkValue == "1") "Зачёт" else "Незач."
            }
            exam.percentMarkValue != null && exam.isApprobation -> "${exam.percentMarkValue}%"
            exam.normalizedMarkValue.isNotBlank() -> exam.normalizedMarkValue
            else -> "—"
        }
    }

    Box(
        modifier = Modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = color.copy(alpha = 0.18f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animatedFraction,
                useCenter = false,
                style = stroke
            )
        }
        Text(
            text = displayValue,
            style = if (displayValue.length > 3) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GovExamDetailBottomSheet(
    exam: GovExamItem,
    viewModel: MeshMainViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val statusColor = resolveExamColor(exam, isDark)
    val passed = isExamPassed(exam)
    var isDownloading by remember { mutableStateOf(false) }

    PlatformModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        shape = ExpressiveBottomSheetShape,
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                ExamCircularBadge(exam = exam, color = statusColor, sizeDp = 68)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = exam.tagLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            shape = PillShape,
                            color = statusColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = if (passed) "Порог пройден" else "Ниже порога",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = exam.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (exam.date.isNotBlank()) {
                        Text(
                            text = "Дата проведения: ${formatExamDate(exam.date)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Сегментированная сетка показателей (M3 Expressive 2dp gap)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ExamMetricTile(
                        label = "Итоговый результат",
                        value = if (exam.normalizedMarkBasis.isNotBlank()) {
                            "${exam.normalizedMarkValue} / ${exam.normalizedMarkBasis}"
                        } else exam.normalizedMarkValue.ifBlank { "—" },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                    )
                    ExamMetricTile(
                        label = "Первичные баллы",
                        value = if (exam.primaryMarkValue != null && exam.primaryMarkBasis != null) {
                            "${exam.primaryMarkValue} из ${exam.primaryMarkBasis}"
                        } else "—",
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 16.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ExamMetricTile(
                        label = "Порог сдачи",
                        value = if (exam.positiveResultThreshold > 0) "${exam.positiveResultThreshold}" else "—",
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 16.dp, bottomEnd = 6.dp)
                    )
                    ExamMetricTile(
                        label = if (exam.percentMarkValue != null) "Выполнение" else "Вариант",
                        value = when {
                            exam.percentMarkValue != null -> "${exam.percentMarkValue}%"
                            exam.variant != null && exam.variant > 0 -> "№ ${exam.variant}"
                            else -> "—"
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 16.dp)
                    )
                }
            }

            // Разбивка по частям A / B / C / D
            val partScores = listOfNotNull(
                exam.scoreA?.let { "Часть A (краткий ответ)" to it },
                exam.scoreB?.let { "Часть B (повышенный уровень)" to it },
                exam.scoreC?.let { "Часть C (развёрнутый ответ)" to it },
                exam.scoreD?.let { "Часть D (дополнительно)" to it }
            )
            if (partScores.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Разбивка по частям заданий",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        partScores.forEach { (partName, score) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = partName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "$score б.",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!exam.resultUrl.isNullOrBlank()) {
                Button(
                    onClick = {
                        if (isDownloading) return@Button
                        isDownloading = true
                        scope.launch {
                            val fileName = "Результаты_${exam.tagLabel}_${exam.name}_${exam.date}.pdf"
                                .replace(" ", "_")
                            viewModel.downloadAttachment(exam.resultUrl, fileName, openAfterDownload = true)
                            isDownloading = false
                        }
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isDownloading) "Скачивание бланков..." else "Скачать бланки и результаты")
                }
            }
        }
    }
}

@Composable
private fun ExamMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ExamsPrepTab(
    exams: List<EgeOgeExamDTO>,
    onSelectExam: (EgeOgeExamDTO) -> Unit
) {
    var selectedLevel by remember { mutableStateOf("Все") }
    val levels = listOf("Все", "ЕГЭ", "ОГЭ")

    val filtered = remember(exams, selectedLevel) {
        if (selectedLevel == "Все") exams
        else exams.filter { it.levelName.orEmpty().contains(selectedLevel, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
    ) {
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(levels) { lvl ->
                    val isSelected = selectedLevel == lvl
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedLevel = lvl },
                        label = { Text(lvl, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                        shape = PillShape
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ExpressiveEmptyState(
                    title = "Список предметов подготовки пуст",
                    subtitle = "Потяните вниз для загрузки каталога ЕГЭ и ОГЭ из библиотеки МЭШ",
                    icon = Icons.Rounded.MenuBook
                )
            }
        } else {
            items(filtered, key = { it.examId }) { exam ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .expressiveBounceClick { onSelectExam(exam) },
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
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
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = exam.examName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!exam.levelName.isNullOrBlank()) {
                                    Text(
                                        text = exam.levelName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Открыть задания",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrepExamBottomSheet(
    exam: EgeOgeExamDTO,
    detail: EgeOgeSubjectDetailDTO?,
    isDetailLoading: Boolean,
    activeTask: EgeOgeTaskDTO?,
    taskMaterials: EgeOgeTaskMaterialsDTO?,
    isTaskMaterialsLoading: Boolean,
    viewModel: MeshMainViewModel,
    onSelectTask: (EgeOgeTaskDTO) -> Unit,
    onBackToTasks: () -> Unit,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    PlatformModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        shape = ExpressiveBottomSheetShape,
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
                .heightIn(min = 280.dp, max = 560.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (activeTask != null) {
                    ExpressiveIconButton(
                        tooltipText = "Назад к заданиям",
                        onClick = onBackToTasks,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад к заданиям")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = exam.examName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = activeTask?.effectiveTitle ?: (exam.levelName ?: "Задания и материалы МЭШ"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (activeTask == null) {
                val effectiveTasks = detail?.tasks?.takeIf { it.isNotEmpty() } ?: exam.tasks.orEmpty()
                when {
                    isDetailLoading && effectiveTasks.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    effectiveTasks.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Задания по этому предмету временно недоступны",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(effectiveTasks) { idx, task ->
                                val segShape = expressiveSheetSegmentShape(idx, effectiveTasks.size)
                                Surface(
                                    onClick = { onSelectTask(task) },
                                    shape = segShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.effectiveTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (!task.description.isNullOrBlank()) {
                                                Text(
                                                    text = task.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                when {
                    isTaskMaterialsLoading -> {
                        Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    taskMaterials == null -> {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Материалы задания не найдены",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        val allMaterials = remember(taskMaterials) {
                            buildList {
                                taskMaterials.videoMaterials.orEmpty().forEach { add("Видеоразбор" to it) }
                                taskMaterials.workbookMaterial?.let { add("Рабочая тетрадь" to it) }
                                taskMaterials.executionMaterial?.let { add("Отработка" to it) }
                                taskMaterials.testMaterials.orEmpty().forEach { add("Тест" to it) }
                            }
                        }
                        if (allMaterials.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Для этого задания пока нет материалов",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(allMaterials) { (kind, mat) ->
                                    Surface(
                                        onClick = {
                                            scope.launch {
                                                val directUrl = mat.url?.takeIf { it.isNotBlank() }
                                                val resolved = directUrl ?: viewModel.resolveExamMaterialUrl(
                                                    materialType = mat.materialType ?: mat.type ?: "test",
                                                    materialId = mat.effectiveId
                                                )
                                                if (!resolved.isNullOrBlank()) {
                                                    uriHandler.openUri(resolved)
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = when (kind) {
                                                    "Видеоразбор" -> Icons.Rounded.PlayCircle
                                                    "Рабочая тетрадь" -> Icons.Rounded.Description
                                                    else -> Icons.Rounded.Quiz
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = kind,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = mat.effectiveTitle,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
}

@Composable
private fun ExamsRatingTab(
    exams: List<GovExamItem>,
    subjectSummaries: List<SubjectSummary>,
    academicRanks: List<AcademicClassRankItem>,
    ratingInfo: RatingInfo,
    fiveColorThreshold: Double = 4.50
) {
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val myClassRank = academicRanks.find { it.isCurrentUser }?.rankPlace?.takeIf { it > 0 } ?: ratingInfo.classRank
    val totalInClass = academicRanks.size.takeIf { it > 0 } ?: ratingInfo.totalInClass

    val scoredExams = remember(exams) {
        exams.filter { it.numericMark != null || it.percentMarkValue != null }
    }
    val bestExam = remember(scoredExams) {
        scoredExams.maxByOrNull { it.percentMarkValue ?: it.numericMark ?: 0 }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveHeroShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Экзаменационный рейтинг",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (myClassRank > 0) "$myClassRank место в классе" else "Сводка по экзаменам",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    if (totalInClass > 0 && myClassRank > 0) {
                        Text(
                            text = "Среди $totalInClass учеников класса по общей успеваемости",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                        )
                    }

                    if (bestExam != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            val bestScore = bestExam.percentMarkValue?.let { "$it%" } ?: bestExam.normalizedMarkValue
                            Text(
                                text = "Лучший результат: ${bestExam.name} ($bestScore)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (scoredExams.isEmpty() && subjectSummaries.isEmpty()) {
            item {
                ExpressiveEmptyState(
                    title = "Недостаточно данных для рейтинга",
                    subtitle = "После появления результатов экзаменов или оценок здесь появится аналитика по предметам",
                    icon = Icons.Rounded.EmojiEvents
                )
            }
        } else {
            if (scoredExams.isNotEmpty()) {
                item {
                    Text(
                        text = "Прогресс по экзаменам",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(scoredExams) { exam ->
                    val fraction = when {
                        exam.percentMarkValue != null -> (exam.percentMarkValue / 100f).coerceIn(0f, 1f)
                        exam.numericMark != null && exam.numericBasis != null && exam.numericBasis!! > 0 -> {
                            (exam.numericMark!!.toFloat() / exam.numericBasis!!.toFloat()).coerceIn(0f, 1f)
                        }
                        exam.numericMark != null && exam.numericMark!! in 1..5 -> {
                            (exam.numericMark!!.toFloat() / 5f).coerceIn(0f, 1f)
                        }
                        else -> 0f
                    }
                    val color = resolveExamColor(exam, isDark)
                    val matchingSubj = subjectSummaries.find {
                        it.subject.equals(exam.name, ignoreCase = true) ||
                            it.subject.contains(exam.name.substringBefore(" "), ignoreCase = true)
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = exam.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = buildString {
                                            append(exam.tagLabel)
                                            if (matchingSubj != null && matchingSubj.averageMark > 0.0) {
                                                append(" • Ср. в журнале: ${formatDecimal(matchingSubj.averageMark, 2)}")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = exam.percentMarkValue?.let { "$it%" } ?: exam.normalizedMarkValue,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = color
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(PillShape),
                                color = color,
                                trackColor = color.copy(alpha = 0.16f)
                            )
                        }
                    }
                }
            }
            if (subjectSummaries.isNotEmpty()) {
                item {
                    Text(
                        text = "Готовность по предметам (журнал)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                val rankedSubjects = subjectSummaries
                    .filter { it.averageMark > 0.0 }
                    .sortedByDescending { it.averageMark }

                items(rankedSubjects, key = { it.subjectId }) { subj ->
                    val subjFraction = (subj.averageMark.toFloat() / 5f).coerceIn(0f, 1f)
                    val subjColor = when {
                        subj.averageMark >= fiveColorThreshold -> if (isDark) ScoreGreenDark else ScoreGreenLight
                        subj.averageMark >= 3.5 -> if (isDark) ScoreOrangeDark else ScoreOrangeLight
                        else -> if (isDark) ScoreRedDark else ScoreRedLight
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = subj.subject,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatDecimal(subj.averageMark, 2),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = subjColor
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { subjFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(PillShape),
                                color = subjColor,
                                trackColor = subjColor.copy(alpha = 0.16f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun isExamPassed(exam: GovExamItem): Boolean {
    if (exam.isCredit || exam.formaGia.equals("Другое", ignoreCase = true)) {
        return exam.normalizedMarkValue == "1"
    }
    val numeric = exam.numericMark ?: return false
    return if (exam.positiveResultThreshold > 0) {
        numeric >= exam.positiveResultThreshold
    } else if (numeric in 2..5) {
        numeric >= 3
    } else {
        true
    }
}

private fun resolveExamColor(exam: GovExamItem, isDark: Boolean): Color {
    val green = if (isDark) ScoreGreenDark else ScoreGreenLight
    val orange = if (isDark) ScoreOrangeDark else ScoreOrangeLight
    val red = if (isDark) ScoreRedDark else ScoreRedLight

    if (exam.isCredit || exam.formaGia.equals("Другое", ignoreCase = true)) {
        return if (exam.normalizedMarkValue == "1") green else red
    }

    if (exam.formaGia.equals("ОГЭ", ignoreCase = true) || exam.formaGia.startsWith("ГВЭ", ignoreCase = true)) {
        return when (exam.normalizedMarkValue) {
            "5" -> green
            "4" -> orange
            else -> red
        }
    }

    val score = exam.percentMarkValue ?: exam.numericMark ?: return orange
    return when {
        exam.positiveResultThreshold > 0 && score < exam.positiveResultThreshold -> red
        score >= 85 -> green
        score >= 50 -> orange
        else -> red
    }
}

private fun formatExamDate(raw: String): String {
    return try {
        val clean = raw.substringBefore("T")
        val date = LocalDate.parse(clean)
        val dd = date.dayOfMonth.toString().padStart(2, '0')
        val mm = date.monthNumber.toString().padStart(2, '0')
        "$dd.$mm.${date.year}"
    } catch (_: Exception) {
        raw
    }
}
