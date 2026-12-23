package ru.mesh.expressive.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.FilledTonalButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.remote.*
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3CircularWavyLoader
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

enum class GradebookCategory(
    val cacheKey: String,
    val title: String,
    val forms: List<String>
) {
    EXAMS_AND_TESTS("exams_tests", "Зачёты и экз.", listOf("EXAM", "TEST")),
    COURSE_WORK("course_work", "Курсовые", listOf("COURSE_WORK")),
    PRACTICE("practice", "Практика", listOf("PRACTICE")),
    GIA("gia", "ГИА", listOf("GIA"))
}

@Composable
fun GradebookScreen(
    viewModel: MeshMainViewModel,
    modifier: Modifier = Modifier
) {
    val profile by viewModel.studentProfile.collectAsState()
    val attestationsMap by viewModel.collegeAttestations.collectAsState()
    val isLoading by viewModel.isCollegeAttestationLoading.collectAsState()
    val error by viewModel.collegeAttestationError.collectAsState()
    val isPdfDownloading by viewModel.isAttestationPdfDownloading.collectAsState()

    var activeCategory by remember { mutableStateOf(GradebookCategory.EXAMS_AND_TESTS) }
    var selectedYearId by remember { mutableStateOf<Int?>(null) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val currentData = attestationsMap[activeCategory.cacheKey]

    LaunchedEffect(activeCategory, selectedYearId) {
        viewModel.loadCollegeAttestation(
            cacheKey = activeCategory.cacheKey,
            attestationForms = activeCategory.forms,
            academicYearId = selectedYearId,
            isCurrentYear = if (selectedYearId == null) true else null,
            forceRefresh = currentData == null
        )
    }

    GradebookContent(
        profile = profile,
        activeCategory = activeCategory,
        selectedYearId = selectedYearId,
        data = currentData,
        isLoading = isLoading,
        isManualRefreshing = isManualRefreshing,
        error = error,
        isPdfDownloading = isPdfDownloading,
        onCategorySelected = { category ->
            activeCategory = category
        },
        onYearSelected = { yearId ->
            selectedYearId = yearId
            viewModel.loadCollegeAttestation(
                cacheKey = activeCategory.cacheKey,
                attestationForms = activeCategory.forms,
                academicYearId = yearId,
                isCurrentYear = null,
                forceRefresh = true
            )
        },
        onRefresh = {
            if (!isManualRefreshing) {
                scope.launch {
                    isManualRefreshing = true
                    try {
                        withTimeoutOrNull(8000L) {
                            viewModel.loadCollegeAttestation(
                                cacheKey = activeCategory.cacheKey,
                                attestationForms = activeCategory.forms,
                                academicYearId = selectedYearId,
                                isCurrentYear = if (selectedYearId == null) true else null,
                                forceRefresh = true
                            )
                        }
                    } finally {
                        isManualRefreshing = false
                    }
                }
            }
        },
        onDownloadPdf = { viewModel.downloadAttestationPdf() },
        modifier = modifier
    )
}

@Composable
fun GradebookContent(
    profile: StudentProfile,
    activeCategory: GradebookCategory,
    selectedYearId: Int?,
    data: AttestationResponseDTO?,
    isLoading: Boolean,
    isManualRefreshing: Boolean,
    error: String?,
    isPdfDownloading: Boolean,
    onCategorySelected: (GradebookCategory) -> Unit,
    onYearSelected: (Int) -> Unit,
    onRefresh: () -> Unit,
    onDownloadPdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val years = remember(data?.years) { data?.years.orEmpty() }
    val activeYearId = remember(years, selectedYearId, data?.semesters) {
        selectedYearId
            ?: years.firstOrNull { it.isCurrentYear == true }?.academicYearId
            ?: data?.semesters?.firstOrNull()?.academicYearId
            ?: years.firstOrNull()?.academicYearId
    }
    val semesters = remember(data?.semesters, activeYearId) {
        val all = data?.semesters.orEmpty()
        if (activeYearId == null) all
        else all.filter { it.academicYearId == null || it.academicYearId == activeYearId }.ifEmpty { all }
    }
    var selectedSemesterIdx by remember(activeCategory, activeYearId, semesters) {
        mutableIntStateOf(0)
    }
    val activeSemester = semesters.getOrNull(selectedSemesterIdx)

    ExpressivePullToRefreshBox(
        isRefreshing = isManualRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GradebookHeroCard(
                    profile = profile,
                    isPdfDownloading = isPdfDownloading,
                    onDownloadPdf = onDownloadPdf
                )
            }

            item {
                M3ConnectedButtonGroup(
                    items = GradebookCategory.entries,
                    selectedItem = activeCategory,
                    onItemSelected = onCategorySelected,
                    label = { it.title },
                    showCheckmark = true,
                    scrollable = true
                )
            }

            if (years.size > 1 && activeCategory != GradebookCategory.GIA) {
                item {
                    val selectedYear = years.firstOrNull { it.academicYearId == activeYearId } ?: years.first()
                    M3ConnectedButtonGroup(
                        items = years,
                        selectedItem = selectedYear,
                        onItemSelected = { year ->
                            year.academicYearId?.let(onYearSelected)
                        },
                        label = { year ->
                            val course = year.classLevelName?.takeIf { it.isNotBlank() }
                            val yr = year.academicYearName?.takeIf { it.isNotBlank() }
                            listOfNotNull(course, yr).joinToString(" • ").ifBlank { "Учебный год" }
                        },
                        showCheckmark = false,
                        scrollable = true
                    )
                }
            }

            if (activeCategory != GradebookCategory.GIA && semesters.size > 1) {
                item {
                    val semesterIndices = semesters.indices.toList()
                    M3ConnectedButtonGroup(
                        items = semesterIndices,
                        selectedItem = selectedSemesterIdx.coerceIn(semesterIndices.first(), semesterIndices.last()),
                        onItemSelected = { selectedSemesterIdx = it },
                        label = { idx ->
                            semesters[idx].name?.takeIf { it.isNotBlank() } ?: "${idx + 1} семестр"
                        },
                        showCheckmark = false,
                        scrollable = true
                    )
                }
            }

            when {
                isLoading && data == null -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                M3CircularWavyLoader(
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Загрузка зачетной книжки...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                error != null && data == null -> {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveEmptyState(
                                icon = Icons.Rounded.CloudOff,
                                title = "Не удалось загрузить данные",
                                subtitle = error
                            )
                            Button(onClick = onRefresh, shape = PillShape) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Повторить")
                            }
                        }
                    }
                }
                activeCategory == GradebookCategory.GIA -> {
                    val gia = data?.gia
                    val forms = gia?.giaForms.orEmpty()
                    val diploma = gia?.diploma
                    if (diploma == null && forms.isEmpty()) {
                        item {
                            ExpressiveEmptyState(
                                icon = Icons.Rounded.School,
                                title = "Данных по ГИА пока нет",
                                subtitle = "Информация о государственной итоговой аттестации и дипломе появится после допуска"
                            )
                        }
                    } else {
                        if (diploma != null) {
                            item {
                                GradebookDiplomaCard(diploma = diploma)
                            }
                        }
                        itemsIndexed(
                            items = forms,
                            key = { _, form ->
                                "gia_${form.subjectId}_${form.subjectName}_${form.examDate}"
                            },
                            contentType = { _, _ -> "gia_form" }
                        ) { idx, form ->
                            GradebookGiaFormRow(
                                form = form,
                                index = idx,
                                count = forms.size
                            )
                        }
                    }
                }
                else -> {
                    val forms = activeSemester?.attestationForms.orEmpty()
                        .filter { !it.subjects.isNullOrEmpty() }
                    if (forms.isEmpty()) {
                        item {
                            ExpressiveEmptyState(
                                icon = Icons.Rounded.MenuBook,
                                title = "Нет записей в этом разделе",
                                subtitle = "По выбранной форме аттестации оценок и предметов пока нет"
                            )
                        }
                    } else {
                        forms.forEach { form ->
                            val sectionLabel = attestationFormTitle(form.attestationFormName)
                            if (sectionLabel != null) {
                                item(key = "header_${activeSemester?.attestationPeriodsId}_${form.attestationFormName}") {
                                    Text(
                                        text = sectionLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                                    )
                                }
                            }
                            val subjects = form.subjects.orEmpty()
                            itemsIndexed(
                                items = subjects,
                                key = { idx, subj ->
                                    "${activeSemester?.attestationPeriodsId}_${form.attestationFormName}_${subj.subjectId}_${subj.subjectName}"
                                },
                                contentType = { _, _ -> "gradebook_subject" }
                            ) { idx, subj ->
                                GradebookSubjectRow(
                                    subject = subj,
                                    formName = form.attestationFormName,
                                    index = idx,
                                    count = subjects.size
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradebookHeroCard(
    profile: StudentProfile,
    isPdfDownloading: Boolean,
    onDownloadPdf: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveHeroShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = buildString {
                            append("Зачетная книжка")
                            if (profile.gradeBookNumber.isNotBlank()) {
                                append(" №\u00A0${profile.gradeBookNumber}")
                            }
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (profile.gradeBookDate.isNotBlank()) {
                        Text(
                            text = "Выдана ${formatGradebookDate(profile.gradeBookDate)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onDownloadPdf,
                    enabled = !isPdfDownloading,
                    shape = PillShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (isPdfDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PDF", fontWeight = FontWeight.SemiBold)
                }
            }

            val schoolAndGroup = listOfNotNull(
                profile.schoolName.takeIf { it.isNotBlank() },
                profile.className.takeIf { it.isNotBlank() }
            ).joinToString(" • ")

            if (schoolAndGroup.isNotBlank() || profile.professionSpecialtyName.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (schoolAndGroup.isNotBlank()) {
                            Text(
                                text = schoolAndGroup,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (profile.professionSpecialtyName.isNotBlank()) {
                            val specText = listOfNotNull(
                                profile.professionSpecialtyCode.takeIf { it.isNotBlank() },
                                profile.professionSpecialtyName
                            ).joinToString(" ")
                            Text(
                                text = specText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradebookSubjectRow(
    subject: AttestationSubjectDTO,
    formName: String?,
    index: Int,
    count: Int
) {
    var expanded by remember { mutableStateOf(false) }
    val shape = expressiveSheetSegmentShape(index, count)
    val markDisplay = remember(subject.mark) { formatAttestationMark(subject.mark) }
    val teachersText = remember(subject.teachers) {
        subject.teachers?.filter { it.isNotBlank() }?.joinToString(", ").orEmpty()
    }
    val teacherLabel = remember(formName) {
        if (formName == "PRACTICE") "Руководитель от образовательной организации" else "Преподаватель"
    }
    val markLabel = remember(formName) {
        if (formName == "PRACTICE") "Присвоенная квалификация, разряд/оценка" else "Оценка"
    }

    Surface(
        onClick = { expanded = !expanded },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = subject.subjectName?.takeIf { it.isNotBlank() } ?: "Дисциплина",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (expanded) 5 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaParts = buildList {
                        subject.hours?.let { add("$it ч.") }
                        if (!subject.date.isNullOrBlank()) {
                            add(formatGradebookDate(subject.date))
                        }
                        if (!expanded && teachersText.isNotBlank()) {
                            add(teachersText)
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                GradebookMarkBadge(markDisplay = markDisplay)
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                    expandVertically(spring(dampingRatio = 0.9f, stiffness = 700f)),
                exit = fadeOut(spring(dampingRatio = 1.0f, stiffness = 1600f)) +
                    shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 700f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(2.dp))
                    if (!subject.theme.isNullOrBlank()) {
                        GradebookDetailLine("Тема курсового проекта (работы)", subject.theme)
                    }
                    if (teachersText.isNotBlank()) {
                        GradebookDetailLine(teacherLabel, teachersText)
                    }
                    subject.hours?.let {
                        GradebookDetailLine("Количество часов", "$it ч.")
                    }
                    if (!subject.date.isNullOrBlank()) {
                        GradebookDetailLine("Дата сдачи", formatGradebookDate(subject.date))
                    }
                    GradebookDetailLine(markLabel, markDisplay.fullText)
                    if (subject.mark?.isGoodReason == true) {
                        GradebookDetailLine("Примечание", "Уважительная причина")
                    }
                }
            }
        }
    }
}

@Composable
private fun GradebookGiaFormRow(
    form: AttestationGiaFormDTO,
    index: Int,
    count: Int
) {
    val markDisplay = remember(form.mark) { formatAttestationMark(form.mark) }
    Surface(
        shape = expressiveSheetSegmentShape(index, count),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = form.subjectName?.takeIf { it.isNotBlank() } ?: "Форма ГИА",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                GradebookMarkBadge(markDisplay = markDisplay)
            }
            if (!form.theme.isNullOrBlank()) {
                GradebookDetailLine("Тема ВКР / дипломного проекта", form.theme)
            }
            if (!form.supervisorName.isNullOrBlank()) {
                GradebookDetailLine("Руководитель", form.supervisorName)
            }
            if (!form.examCommissionChairmanName.isNullOrBlank()) {
                GradebookDetailLine("Председатель ГЭК", form.examCommissionChairmanName)
            }
            if (!form.defenseDate.isNullOrBlank()) {
                GradebookDetailLine("Дата защиты", formatGradebookDate(form.defenseDate))
            }
            if (!form.examDate.isNullOrBlank()) {
                GradebookDetailLine("Дата проведения", formatGradebookDate(form.examDate))
            }
            if (!form.orderDate.isNullOrBlank()) {
                GradebookDetailLine("Дата допуска", formatGradebookDate(form.orderDate))
            }
        }
    }
}

@Composable
private fun GradebookDiplomaCard(diploma: AttestationDiplomaDTO) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Диплом",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            if (!diploma.qualificationName.isNullOrBlank()) {
                GradebookDetailLine("Квалификация", diploma.qualificationName)
            }
            if (!diploma.registrationNumber.isNullOrBlank()) {
                GradebookDetailLine("Регистрационный номер", diploma.registrationNumber)
            }
            if (!diploma.commissionDecisionDate.isNullOrBlank()) {
                GradebookDetailLine("Решение ГЭК", formatGradebookDate(diploma.commissionDecisionDate))
            }
            if (!diploma.issueDate.isNullOrBlank()) {
                GradebookDetailLine("Дата выдачи", formatGradebookDate(diploma.issueDate))
            }
        }
    }
}

@Composable
private fun GradebookDetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f)
        )
    }
}

private data class MarkDisplay(
    val badgeText: String,
    val fullText: String,
    val containerColor: Color? = null,
    val contentColor: Color? = null,
    val isDebt: Boolean = false,
    val isPositive: Boolean = false,
    val isNeutral: Boolean = false
)

@Composable
private fun GradebookMarkBadge(markDisplay: MarkDisplay) {
    val bg = when {
        markDisplay.isDebt -> MaterialTheme.colorScheme.errorContainer
        markDisplay.isPositive -> MaterialTheme.colorScheme.primaryContainer
        markDisplay.isNeutral -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val fg = when {
        markDisplay.isDebt -> MaterialTheme.colorScheme.onErrorContainer
        markDisplay.isPositive -> MaterialTheme.colorScheme.onPrimaryContainer
        markDisplay.isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Text(
            text = markDisplay.badgeText,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = if (markDisplay.badgeText.length <= 2) FontFamily.Monospace else FontFamily.Default,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private fun formatAttestationMark(mark: AttestationMarkDTO?): MarkDisplay {
    if (mark == null) {
        return MarkDisplay(badgeText = "—", fullText = "Не выставлена", isNeutral = true)
    }
    if (mark.academicDebt == true) {
        return MarkDisplay(badgeText = "АЗ", fullText = "Академическая задолженность", isDebt = true)
    }
    return when (mark.gradeSystemType) {
        "approve" -> {
            if (mark.value == 1) {
                MarkDisplay(badgeText = "Зачет", fullText = "Зачет", isPositive = true)
            } else {
                MarkDisplay(
                    badgeText = mark.description?.takeIf { it.isNotBlank() } ?: "Незачет",
                    fullText = mark.description?.takeIf { it.isNotBlank() } ?: "Незачет",
                    isDebt = mark.value == 0 || mark.attested == false,
                    isNeutral = mark.value == null
                )
            }
        }
        "five" -> {
            val v = mark.value
            when {
                v == null || v == 2 -> MarkDisplay(
                    badgeText = v?.toString() ?: "—",
                    fullText = mark.description ?: (v?.toString() ?: "Не выставлена"),
                    isDebt = v == 2,
                    isNeutral = v == null
                )
                else -> {
                    val desc = mark.description?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    MarkDisplay(
                        badgeText = v.toString(),
                        fullText = "$v$desc",
                        isPositive = v >= 4
                    )
                }
            }
        }
        else -> {
            val vStr = mark.value?.toString() ?: mark.description?.takeIf { it.isNotBlank() } ?: "—"
            val desc = mark.description?.takeIf { it.isNotBlank() && it != vStr }?.let { " ($it)" }.orEmpty()
            MarkDisplay(
                badgeText = vStr,
                fullText = "$vStr$desc",
                isNeutral = mark.value == null && mark.description.isNullOrBlank()
            )
        }
    }
}

private fun attestationFormTitle(formName: String?): String? = when (formName) {
    "EXAM" -> "Экзамены"
    "TEST" -> "Зачеты"
    else -> null
}

private fun formatGradebookDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return try {
        val parsed = LocalDate.parse(raw.substringBefore("T").trim())
        val dd = parsed.dayOfMonth.toString().padStart(2, '0')
        val mm = parsed.monthNumber.toString().padStart(2, '0')
        "$dd.$mm.${parsed.year}"
    } catch (_: Exception) {
        raw
    }
}

private fun previewAttestationResponse() = AttestationResponseDTO(
    years = listOf(
        AttestationYearDTO(
            academicYearName = "2025-2026",
            classLevelName = "2 курс",
            classLevelId = 16,
            academicYearId = 13,
            isCurrentYear = true
        )
    ),
    semesters = listOf(
        AttestationSemesterDTO(
            academicYearId = 13,
            attestationPeriodsId = 835,
            name = "1 семестр",
            attestationForms = listOf(
                AttestationFormDTO(
                    attestationFormName = "EXAM",
                    subjects = listOf(
                        AttestationSubjectDTO(
                            subjectId = 1,
                            subjectName = "Компьютерные сети",
                            hours = 120,
                            date = "2025-12-24",
                            teachers = listOf("Иванова И.И."),
                            mark = AttestationMarkDTO(
                                finalMarkId = 5020,
                                value = 5,
                                attested = true,
                                gradeSystemType = "five",
                                description = "отлично"
                            )
                        ),
                        AttestationSubjectDTO(
                            subjectId = 2,
                            subjectName = "Операционные системы и среды",
                            hours = 104,
                            date = "2025-12-27",
                            teachers = listOf("Смирнова А.Е."),
                            mark = AttestationMarkDTO(
                                finalMarkId = 5033,
                                value = 4,
                                attested = true,
                                gradeSystemType = "five",
                                description = "хорошо"
                            )
                        )
                    )
                ),
                AttestationFormDTO(
                    attestationFormName = "TEST",
                    subjects = listOf(
                        AttestationSubjectDTO(
                            subjectId = 3,
                            subjectName = "Иностранный язык в профессиональной деятельности",
                            hours = 76,
                            date = "2025-12-15",
                            teachers = listOf("Сидорова С.Е."),
                            mark = AttestationMarkDTO(
                                finalMarkId = 5050,
                                value = 1,
                                attested = true,
                                gradeSystemType = "approve"
                            )
                        )
                    )
                )
            )
        )
    )
)

private fun previewCollegeProfile() = StudentProfile(
    firstName = "Николай",
    lastName = "Соколов",
    className = "ИСИП-22",
    schoolName = "Колледж связи и ИТ",
    gradeBookNumber = "2025-490037",
    gradeBookDate = "2025-09-01",
    professionSpecialtyCode = "09.02.06",
    professionSpecialtyName = "Сетевое и системное администрирование"
)

@Preview
@Composable
fun GradebookDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.surface) {
            GradebookContent(
                profile = previewCollegeProfile(),
                activeCategory = GradebookCategory.EXAMS_AND_TESTS,
                selectedYearId = 13,
                data = previewAttestationResponse(),
                isLoading = false,
                isManualRefreshing = false,
                error = null,
                isPdfDownloading = false,
                onCategorySelected = {},
                onYearSelected = {},
                onRefresh = {},
                onDownloadPdf = {}
            )
        }
    }
}

@Preview
@Composable
fun GradebookLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.surface) {
            GradebookContent(
                profile = previewCollegeProfile(),
                activeCategory = GradebookCategory.EXAMS_AND_TESTS,
                selectedYearId = 13,
                data = previewAttestationResponse(),
                isLoading = false,
                isManualRefreshing = false,
                error = null,
                isPdfDownloading = false,
                onCategorySelected = {},
                onYearSelected = {},
                onRefresh = {},
                onDownloadPdf = {}
            )
        }
    }
}
