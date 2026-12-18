package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.PlatformModalBottomSheet
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.FilledTonalButton
import ru.mesh.expressive.ui.components.OutlinedButton
import ru.mesh.expressive.ui.components.TextButton
import ru.mesh.expressive.ui.components.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.data.model.*
import ru.mesh.expressive.data.repository.SoftSkillsDataMapper
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.components.M3WavyProgressIndicator
import ru.mesh.expressive.ui.platform.showPlatformToast
import ru.mesh.expressive.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun SoftSkillsScreen(viewModel: ru.mesh.expressive.ui.viewmodel.MeshMainViewModel) {
    val state by viewModel.softSkillsState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    LaunchedEffect(Unit) {
        if (state.periods.isEmpty() && !state.isLoading) {
            viewModel.loadSoftSkills()
        }
    }

    LaunchedEffect(state.actionMessage) {
        val msg = state.actionMessage
        if (!msg.isNullOrBlank()) {
            showPlatformToast(msg)
            viewModel.clearSoftSkillsActionMessage()
        }
    }

    SoftSkillsScreenContent(
        state = state,
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.loadSoftSkills(state.selectedAcademicYearId, state.selectedPeriodId) },
        onSelectAcademicYear = { viewModel.selectSoftSkillsAcademicYear(it) },
        onSelectPeriod = { viewModel.selectSoftSkillsPeriod(it) },
        onSelectTeacher = { viewModel.selectSoftSkillsTeacher(it) },
        onSaveSurvey = { answers, onDone -> viewModel.saveSoftSkillsSurvey(answers, onDone) },
        onDeleteSurvey = { viewModel.deleteSoftSkillsSurvey() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoftSkillsScreenContent(
    state: SoftSkillsUiState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSelectAcademicYear: (Long) -> Unit,
    onSelectPeriod: (Long) -> Unit,
    onSelectTeacher: (Long?) -> Unit,
    onSaveSurvey: (Map<Long, Long>, (Boolean) -> Unit) -> Unit,
    onDeleteSurvey: () -> Unit
) {
    var showSurveySheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var sheetError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.actionMessage, showSurveySheet) {
        if (showSurveySheet && !state.actionMessage.isNullOrBlank()) {
            sheetError = state.actionMessage
        }
    }

    ExpressivePullToRefreshBox(
        isRefreshing = isRefreshing || state.isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
        ) {
            // 1. Hero Card
            item {
                SoftSkillsHeroCard(
                    state = state,
                    onOpenSurvey = {
                        sheetError = null
                        showSurveySheet = true
                    },
                    onRequestDelete = { showDeleteConfirm = true }
                )
            }

            // 2. Academic Year Selector (if > 1 year)
            if (state.academicYears.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Учебный год",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.academicYears, key = { it.id }) { ay ->
                                val isSelected = ay.id == state.selectedAcademicYearId
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onSelectAcademicYear(ay.id) },
                                    label = {
                                        Text(
                                            text = if (ay.isCurrent) "${ay.name} (текущий)" else ay.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    shape = PillShape
                                )
                            }
                        }
                    }
                }
            }

            // 3. Period Selector (M3ConnectedButtonGroup)
            if (state.periods.isNotEmpty()) {
                item {
                    val selectedPeriod = state.selectedPeriod ?: state.periods.first()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Период оценки",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${selectedPeriod.beginDate} .. ${selectedPeriod.endDate}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        M3ConnectedButtonGroup(
                            items = state.periods,
                            selectedItem = selectedPeriod,
                            onItemSelected = { onSelectPeriod(it.periodId) },
                            label = { it.periodName },
                            showIndicatorDot = { it.existTeacherAnswer },
                            scrollable = state.periods.size > 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 4. Error Banner
            if (!state.error.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = state.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onRefresh) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Повторить",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            // 5. Teacher Deanon Selector
            item {
                TeacherDeanonSection(
                    teachers = state.teachers,
                    selectedStaffId = state.selectedStaffId,
                    overallTeacherAverage = state.overallTeacherAverage,
                    onSelectTeacher = onSelectTeacher
                )
            }

            // 6. Loading or Empty State or Skill Groups
            if (state.isLoading && state.groups.isEmpty()) {
                item {
                    Surface(
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            M3WavyProgressIndicator(
                                progress = 0.65f,
                                modifier = Modifier.fillMaxWidth(0.7f)
                            )
                            Text(
                                text = "Загружаем анкеты учителей и самооценку...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (state.groups.isEmpty()) {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ExpressiveEmptyState(
                            icon = Icons.Rounded.Psychology,
                            title = "Данных за период нет",
                            subtitle = "Учителя и ученик ещё не заполнили анкету SoftSkills за выбранный период."
                        )
                        FilledTonalButton(
                            onClick = onRefresh,
                            shape = PillShape
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Обновить")
                        }
                    }
                }
            } else {
                state.groups.forEach { group ->
                    item(key = "group_hdr_${group.groupId}") {
                        SkillGroupHeader(
                            group = group,
                            selectedStaffId = state.selectedStaffId
                        )
                    }
                    items(
                        items = group.questions,
                        key = { "q_${group.groupId}_${it.questionId}" }
                    ) { question ->
                        SkillQuestionCard(
                            question = question,
                            selectedStaffId = state.selectedStaffId,
                            showAllTeachersBreakdown = state.selectedStaffId == null && question.teacherEntries.isNotEmpty()
                        )
                    }
                }
            }
        }
    }

    if (showSurveySheet) {
        SelfEvaluationModalSheet(
            state = state,
            errorText = sheetError,
            onDismiss = {
                sheetError = null
                showSurveySheet = false
            },
            onSubmit = { answers ->
                sheetError = null
                onSaveSurvey(answers) { ok ->
                    if (ok) {
                        sheetError = null
                        showSurveySheet = false
                    }
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Удалить самооценку?") },
            text = {
                Text("Самооценка за период «${state.selectedPeriod?.periodName.orEmpty()}» будет удалена.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSurvey()
                    }
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Отмена")
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
        )
    }
}

@Composable
private fun SoftSkillsHeroCard(
    state: SoftSkillsUiState,
    onOpenSurvey: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val teacherAvg = state.overallTeacherAverage
    val studentAvg = state.overallStudentAverage
    val selectedTeacher = state.selectedTeacher
    val period = state.selectedPeriod

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveHeroShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append("Учебные навыки")
                            if (state.academicYearName.isNotBlank()) append(" • ${state.academicYearName}")
                            state.parallel?.let { append(" • $it кл.") }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (teacherAvg != null) {
                            "Оценка учителей: ${teacherAvg.roundToInt()}%"
                        } else {
                            "Нет оценок учителей"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = buildString {
                            if (selectedTeacher != null) {
                                append("Фильтр: ${selectedTeacher.teacherFio}")
                            } else {
                                append("Оценили учителей: ${state.teachers.count { it.answeredCount > 0 }}")
                            }
                            if (studentAvg != null) {
                                append(" • Моя: ${studentAvg.roundToInt()}%")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(M3Cookie7Shape(7))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // Status Badges from API
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (period != null) {
                    HeroPillBadge(
                        text = if (period.existTeacherAnswer) "Учителя ответили" else "Учителя не ответили",
                        highlight = period.existTeacherAnswer
                    )
                    HeroPillBadge(
                        text = if (period.existStudentAnswer) "Самооценка есть" else "Без самооценки",
                        highlight = period.existStudentAnswer
                    )
                }
            }

            // Action Buttons (POST /survey & DELETE /survey/{id})
            val hasQuestionsForSurvey = state.questionTemplateGroups.isNotEmpty() || state.groups.isNotEmpty()
            if (hasQuestionsForSurvey && state.selectedPeriodId != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onOpenSurvey,
                        enabled = !state.isSaving,
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.studentSurveyId != null) "Изменить мою оценку" else "Оценить себя",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (state.studentSurveyId != null) {
                        OutlinedButton(
                            onClick = onRequestDelete,
                            enabled = !state.isSaving,
                            shape = PillShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Удалить",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroPillBadge(text: String, highlight: Boolean) {
    Surface(
        shape = PillShape,
        color = if (highlight) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun TeacherDeanonSection(
    teachers: List<SoftSkillsTeacherInfo>,
    selectedStaffId: Long?,
    overallTeacherAverage: Double?,
    onSelectTeacher: (Long?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonSearch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Деанон учителей (${teachers.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            if (teachers.isNotEmpty()) {
                Text(
                    text = "Нажмите для фильтра",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (teachers.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "В этом периоде нет учителей, оценивших навыки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Card 0: All Teachers Summary
                item(key = "teacher_all") {
                    val isSelected = selectedStaffId == null
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .width(210.dp)
                            .clickable { onSelectTeacher(null) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = overallTeacherAverage?.let { "${it.roundToInt()}%" } ?: "—",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Все учителя (сводка)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Сравнение и ответы по каждому из ${teachers.size} учит.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Individual Deanon Teacher Cards
                items(teachers, key = { it.staffId }) { teacher ->
                    val isSelected = selectedStaffId == teacher.staffId
                    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
                    val scoreColor = teacher.averageWeight
                        ?.let { semanticScoreColor(it.roundToInt(), isDark) }
                        ?: MaterialTheme.colorScheme.outline
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .width(248.dp)
                            .clickable { onSelectTeacher(teacher.staffId) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = PillShape,
                                    color = scoreColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = teacher.averageWeight?.let { "${it.roundToInt()}%" } ?: "Нет оценок",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = scoreColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = teacher.teacherFio,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = teacher.subjectsLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Оценок: ${teacher.answeredCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!teacher.error.isNullOrBlank()) {
                                Text(
                                    text = "Ошибка анкеты: ${teacher.error}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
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
private fun SkillGroupHeader(
    group: SoftSkillsGroupComparison,
    selectedStaffId: Long?
) {
    val teacherAvg = group.averageTeacherWeight(selectedStaffId)
    val studentAvg = group.averageStudentWeight()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${group.groupNumber}. ${group.groupName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Вопросов: ${group.questions.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = PillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = buildString {
                    append("Уч: ")
                    append(teacherAvg?.let { "${it.roundToInt()}%" } ?: "—")
                    append(" / Моя: ")
                    append(studentAvg?.let { "${it.roundToInt()}%" } ?: "—")
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun SkillQuestionCard(
    question: SoftSkillsQuestionComparison,
    selectedStaffId: Long?,
    showAllTeachersBreakdown: Boolean
) {
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val teacherWeight = question.teacherWeightFor(selectedStaffId)
    val teacherText = question.teacherAnswerTextFor(selectedStaffId)
    val studentWeight = question.studentWeight
    val studentText = question.studentAnswerText

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Question Header
            Text(
                text = "${question.questionNumber}. ${question.questionText}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Teacher Bar
            SkillProgressRow(
                roleLabel = if (selectedStaffId != null) "Оценка учителя" else "Оценка учителей",
                answerLabel = teacherText ?: "Нет оценки",
                weight = teacherWeight,
                barColor = semanticScoreColor(teacherWeight ?: 0, isDark),
                deltaText = null
            )

            // Student Bar
            val delta = if (teacherWeight != null && studentWeight != null) studentWeight - teacherWeight else null
            val deltaLabel = when {
                delta == null -> null
                delta > 0 -> "+$delta% к учит."
                delta < 0 -> "$delta% к учит."
                else -> "Совпадает"
            }
            SkillProgressRow(
                roleLabel = "Моя оценка",
                answerLabel = studentText ?: "Не заполнено",
                weight = studentWeight,
                barColor = MaterialTheme.colorScheme.primary,
                deltaText = deltaLabel
            )

            // Per-Teacher Deanon Breakdown (R_inner = 20 - 8 = 12.dp concentric!)
            if (showAllTeachersBreakdown && question.teacherEntries.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Ответы по каждому учителю",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        question.teacherEntries.forEach { entry ->
                            val isGraded = entry.answerWeight > 0
                            val entryColor = if (isGraded) {
                                semanticScoreColor(entry.answerWeight, isDark)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${entry.teacherFio} (${entry.subjectsLabel})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.answerText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = PillShape,
                                    color = if (isGraded) {
                                        entryColor.copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    }
                                ) {
                                    Text(
                                        text = if (isGraded) "${entry.answerWeight}%" else "—",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = entryColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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

@Composable
private fun SkillProgressRow(
    roleLabel: String,
    answerLabel: String,
    weight: Int?,
    barColor: Color,
    deltaText: String?
) {
    val targetProgress = ((weight ?: 0).coerceIn(0, 100)) / 100f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
        label = "skill_bar"
    )

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = answerLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (weight != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!deltaText.isNullOrBlank()) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = if (weight != null) "$roleLabel • $weight%" else roleLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(PillShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
        ) {
            if (weight != null && animatedProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress.coerceAtLeast(0.06f))
                        .clip(PillShape)
                        .background(barColor)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelfEvaluationModalSheet(
    state: SoftSkillsUiState,
    errorText: String?,
    onDismiss: () -> Unit,
    onSubmit: (Map<Long, Long>) -> Unit
) {
    val options = remember(state.answerOptions) {
        state.answerOptions.ifEmpty {
            listOf(
                SoftSkillsAnswerOptionDTO(1L, "Мне сложно так делать", 25),
                SoftSkillsAnswerOptionDTO(2L, "Я стараюсь так делать, но у меня редко получается", 50),
                SoftSkillsAnswerOptionDTO(3L, "Часто мне это удается", 75),
                SoftSkillsAnswerOptionDTO(4L, "Я всегда так делаю", 100),
                SoftSkillsAnswerOptionDTO(5L, "Затрудняюсь ответить", 0)
            )
        }.sortedBy { it.answerWeight }
    }

    val allQuestions = remember(state.groups) {
        state.groups.flatMap { it.questions }
    }

    val selectedMap = remember(state.selectedPeriodId) {
        mutableStateMapOf<Long, Long>().apply {
            allQuestions.forEach { q ->
                val initial = q.studentAnswerId?.takeIf { it > 0L }
                if (initial != null) put(q.questionId, initial)
            }
        }
    }

    PlatformModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        shape = ExpressiveBottomSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Самооценка • ${state.selectedPeriod?.periodName.orEmpty()}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Отвечено: ${selectedMap.size} из ${allQuestions.size} • POST /api/soft_skills/v1/survey",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (state.selectedPeriod?.isCurrent == false) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Период завершён (is_current = false): сервер МЭШ может запрещать изменение самооценки за прошлый период.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (!errorText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.groups.forEach { grp ->
                    Text(
                        text = "${grp.groupNumber}. ${grp.groupName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    grp.questions.forEach { q ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${q.questionNumber}. ${q.questionText}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                val currentAnsId = selectedMap[q.questionId]
                                val currentOpt = currentAnsId?.let { id ->
                                    options.firstOrNull { it.answerId == id }
                                }
                                M3ConnectedButtonGroup(
                                    items = options,
                                    selectedItem = currentOpt,
                                    onItemSelected = { opt -> selectedMap[q.questionId] = opt.answerId },
                                    label = { "${it.answerWeight}%" },
                                    scrollable = false,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = currentOpt?.answer.orEmpty().ifBlank { "Не заполнено" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onSubmit(selectedMap.toMap()) },
                enabled = !state.isSaving && selectedMap.isNotEmpty(),
                shape = PillShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (state.isSaving) "Отправка..." else "Сохранить самооценку",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun semanticScoreColor(weight: Int, isDark: Boolean): Color {
    return when {
        weight >= 75 -> if (isDark) ScoreGreenDark else ScoreGreenLight
        weight >= 40 -> if (isDark) ScoreBlueDark else ScoreBlueLight
        weight >= 20 -> if (isDark) ScoreOrangeDark else ScoreOrangeLight
        else -> if (isDark) ScoreRedDark else ScoreRedLight
    }
}

@Preview
@Composable
fun SoftSkillsDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.surface) {
            SoftSkillsScreenContent(
                state = SoftSkillsDataMapper.buildDemoState(),
                isRefreshing = false,
                onRefresh = {},
                onSelectAcademicYear = {},
                onSelectPeriod = {},
                onSelectTeacher = {},
                onSaveSurvey = { _, _ -> },
                onDeleteSurvey = {}
            )
        }
    }
}

@Preview
@Composable
fun SoftSkillsLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.surface) {
            SoftSkillsScreenContent(
                state = SoftSkillsDataMapper.buildDemoState(),
                isRefreshing = false,
                onRefresh = {},
                onSelectAcademicYear = {},
                onSelectPeriod = {},
                onSelectTeacher = {},
                onSaveSurvey = { _, _ -> },
                onDeleteSurvey = {}
            )
        }
    }
}
