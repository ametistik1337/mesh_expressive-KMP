package ru.mesh.expressive.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.FilledTonalButton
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import ru.mesh.expressive.data.model.*
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.components.M3WavyProgressIndicator
import ru.mesh.expressive.ui.components.expressiveBounceClick
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import ru.mesh.expressive.ui.components.PlatformBackHandler
import ru.mesh.expressive.ui.platform.formatDecimal
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

private enum class PortfolioSubTab(val title: String) {
    STUDY("Учёба"),
    OLYMPIADS("Олимпиады"),
    ACHIEVEMENTS("Достижения"),
    EXAMS("ГИА и ЕГЭ")
}

private enum class EntityDetailsTab(val title: String) {
    RESULTS("Результаты"),
    GENERAL("Общие сведения"),
    FILES("Файлы"),
    REWARDS("Награды")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioScreen(
    viewModel: MeshMainViewModel,
    initialTabIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val achievements by viewModel.portfolioAchievements.collectAsState()
    val diagnostics by viewModel.portfolioDiagnostics.collectAsState()
    val govExams by viewModel.govExams.collectAsState()
    val profile by viewModel.studentProfile.collectAsState()
    val detailDto by viewModel.selectedPortfolioDetail.collectAsState()
    val isDetailLoading by viewModel.isPortfolioDetailLoading.collectAsState()

    var activeTab by remember(initialTabIndex) {
        mutableStateOf(PortfolioSubTab.entries.getOrElse(initialTabIndex) { PortfolioSubTab.STUDY })
    }
    var selectedItem by remember { mutableStateOf<PortfolioAchievementItem?>(null) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val validDiagnostics = remember(diagnostics) {
        diagnostics.filter { it.id > 0L || it.percent > 0.0 || it.resultMark > 0 }
    }
    val olympiads = remember(achievements) {
        achievements.filter { it.isOlympiad }
    }
    val otherAchievements = remember(achievements) {
        achievements.filter { !it.isOlympiad }
    }

    // Полноэкранный просмотр олимпиады / достижения (прозрачный фон, чтобы не перекрывать SnowfallOverlay)
    if (selectedItem != null) {
        PlatformBackHandler {
            selectedItem = null
            viewModel.clearPortfolioItemDetail()
        }
        PortfolioEntityDetailsFullScreen(
            item = selectedItem!!,
            detail = detailDto,
            isLoading = isDetailLoading,
            contingentGuid = profile.contingentGuid,
            viewModel = viewModel,
            onBack = {
                selectedItem = null
                viewModel.clearPortfolioItemDetail()
            }
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            M3ConnectedButtonGroup(
                items = PortfolioSubTab.entries,
                selectedItem = activeTab,
                onItemSelected = { activeTab = it },
                label = { it.title },
                showCheckmark = true,
                scrollable = true
            )
        }

        ExpressivePullToRefreshBox(
            isRefreshing = isManualRefreshing,
            onRefresh = {
                if (!isManualRefreshing) {
                    scope.launch {
                        isManualRefreshing = true
                        try {
                            withTimeoutOrNull(8000L) {
                                viewModel.refreshPortfolioSuspend()
                            }
                        } finally {
                            isManualRefreshing = false
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when (activeTab) {
                PortfolioSubTab.STUDY -> PortfolioStudyCombinedTab(
                    olympiads = olympiads,
                    diagnostics = validDiagnostics,
                    govExams = govExams,
                    onOpenOlympiad = { item ->
                        selectedItem = item
                        val rawId = if (item.id > 10_000_000L) item.id - 10_000_000L else item.id
                        viewModel.loadPortfolioItemDetail(item.entityType.ifBlank { "study" }, rawId)
                    },
                    onOpenAllOlympiads = { activeTab = PortfolioSubTab.OLYMPIADS },
                    onOpenAllExams = { activeTab = PortfolioSubTab.EXAMS }
                )
                PortfolioSubTab.OLYMPIADS -> PortfolioOlympiadsTab(
                    olympiads = olympiads,
                    onItemClick = { item ->
                        selectedItem = item
                        val rawId = if (item.id > 10_000_000L) item.id - 10_000_000L else item.id
                        viewModel.loadPortfolioItemDetail(item.entityType.ifBlank { "study" }, rawId)
                    }
                )
                PortfolioSubTab.ACHIEVEMENTS -> PortfolioAchievementsListTab(
                    achievements = otherAchievements.ifEmpty { achievements },
                    onItemClick = { item ->
                        selectedItem = item
                        val rawId = if (item.id > 10_000_000L) item.id - 10_000_000L else item.id
                        viewModel.loadPortfolioItemDetail(item.entityType.ifBlank { "event" }, rawId)
                    }
                )
                PortfolioSubTab.EXAMS -> ExamsScreen(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun PortfolioStudyCombinedTab(
    olympiads: List<PortfolioAchievementItem>,
    diagnostics: List<PortfolioDiagnosticItem>,
    govExams: List<GovExamItem>,
    onOpenOlympiad: (PortfolioAchievementItem) -> Unit,
    onOpenAllOlympiads: () -> Unit,
    onOpenAllExams: () -> Unit
) {
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (diagnostics.isNotEmpty()) {
            item {
                StudySectionHeader(title = "Независимые диагностики", badge = "${diagnostics.size}")
            }
            items(diagnostics) { diag ->
                DiagnosticRatingCard(diag = diag, isDark = isDark)
            }
        }

        item {
            StudySectionHeader(
                title = "Олимпиады",
                badge = if (olympiads.isNotEmpty()) "${olympiads.size}" else null,
                actionText = if (olympiads.size > 3) "Все" else null,
                onActionClick = onOpenAllOlympiads
            )
        }
        if (olympiads.isEmpty()) {
            item {
                Surface(
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Участия во ВсОШ, МОШ и других олимпиадах появятся здесь",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(olympiads.take(4), key = { "study_ol_${it.id}" }) { item ->
                PortfolioAchievementCard(item = item, onClick = { onOpenOlympiad(item) })
            }
        }

        item {
            StudySectionHeader(
                title = "ГИА и Экзамены",
                actionText = "Открыть",
                onActionClick = onOpenAllExams
            )
        }
        if (govExams.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .expressiveBounceClick(onClick = onOpenAllExams),
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.School,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Экзамены, подготовка и рейтинг",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Тренировка ЕГЭ/ОГЭ и готовность по предметам",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
        } else {
            items(govExams.take(3), key = { "study_ex_${it.id}_${it.examsId}" }) { exam ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .expressiveBounceClick(onClick = onOpenAllExams),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exam.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${exam.tagLabel} • ${exam.date}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(shape = PillShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                text = exam.percentMarkValue?.let { "$it%" } ?: exam.normalizedMarkValue.ifBlank { "—" },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudySectionHeader(
    title: String,
    badge: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!badge.isNullOrBlank()) {
                Surface(shape = PillShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
        if (!actionText.isNullOrBlank() && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(actionText, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DiagnosticRatingCard(diag: PortfolioDiagnosticItem, isDark: Boolean) {
    val pct = (diag.percent / 100.0).toFloat().coerceIn(0f, 1f)
    val color = when {
        diag.percent >= 80.0 -> if (isDark) ScoreGreenDark else ScoreGreenLight
        diag.percent >= 50.0 -> if (isDark) ScoreOrangeDark else ScoreOrangeLight
        else -> if (isDark) ScoreRedDark else ScoreRedLight
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = diag.subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val sub = listOfNotNull(
                        diag.learningYear.takeIf { it.isNotBlank() },
                        diag.level.takeIf { it.isNotBlank() },
                        if (diag.resultMark > 0) "${diag.resultMark} из ${formatScore(diag.maxResult)} б." else null
                    ).joinToString(" • ")
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(shape = PillShape, color = color.copy(alpha = 0.14f)) {
                    Text(
                        text = "${formatDecimal(diag.percent, 0)}%",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = color,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { pct },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(PillShape),
                color = color,
                trackColor = color.copy(alpha = 0.16f)
            )

            val scopes = listOfNotNull(
                diag.classPlace?.takeIf { it > 0 }?.let { "Класс: $it место" },
                diag.schoolPlace?.takeIf { it > 0 }?.let { "Школа: $it место" },
                diag.regionPlace?.takeIf { it > 0 }?.let { "Москва: $it место" },
                diag.classBetterThan?.takeIf { it > 0.0 }?.let { "Лучше ${formatDecimal(it, 0)}%" }
            )
            if (scopes.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    scopes.forEach { label ->
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortfolioOlympiadsTab(
    olympiads: List<PortfolioAchievementItem>,
    onItemClick: (PortfolioAchievementItem) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("Все") }
    val filters = remember(olympiads) {
        val levels = olympiads.map { it.level }.filter { it.isNotBlank() }.distinct()
        listOf("Все", "С наградой") + levels
    }

    val filtered = remember(olympiads, selectedFilter) {
        when (selectedFilter) {
            "Все" -> olympiads
            "С наградой" -> olympiads.filter { it.rewardName.isNotBlank() }
            else -> olympiads.filter { it.level.equals(selectedFilter, ignoreCase = true) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (olympiads.isNotEmpty()) {
            item {
                PortfolioHeroCard(
                    title = "Олимпиады и конкурсы",
                    subtitle = "${olympiads.size} участий • ${olympiads.count { it.rewardName.isNotBlank() }} с наградами",
                    progress = if (olympiads.isNotEmpty()) {
                        olympiads.count { it.rewardName.isNotBlank() || it.score != null }.toFloat() / olympiads.size.toFloat()
                    } else 0f
                )
            }

            if (filters.size > 2) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filters.forEach { f ->
                            val isSelected = selectedFilter == f
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedFilter = f },
                                label = { Text(f, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                shape = PillShape
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ExpressiveEmptyState(
                    title = "Олимпиад пока нет",
                    subtitle = "После участия во ВсОШ, МОШ или других олимпиадах карточки и баллы появятся здесь",
                    icon = Icons.Rounded.MilitaryTech
                )
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                PortfolioAchievementCard(item = item, onClick = { onItemClick(item) })
            }
        }
    }
}

@Composable
private fun PortfolioAchievementsListTab(
    achievements: List<PortfolioAchievementItem>,
    onItemClick: (PortfolioAchievementItem) -> Unit
) {
    var selectedCategory by remember { mutableStateOf("Все") }
    val categories = remember(achievements) {
        val dynamic = achievements.map { it.category }.filter { it.isNotBlank() }.distinct()
        (listOf("Все", "Наука", "Спорт", "Творчество", "Культура", "Гражданская активность") + dynamic).distinct()
    }

    val filteredList = remember(achievements, selectedCategory) {
        if (selectedCategory == "Все") achievements
        else achievements.filter { it.category.contains(selectedCategory, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    val isSelected = selectedCategory == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                        shape = PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        if (filteredList.isEmpty()) {
            item {
                ExpressiveEmptyState(
                    title = "Достижений в этой категории пока нет",
                    subtitle = "Потяните вниз для обновления данных портфолио",
                    icon = Icons.Rounded.EmojiEvents
                )
            }
        } else {
            items(filteredList, key = { it.id }) { item ->
                PortfolioAchievementCard(item = item, onClick = { onItemClick(item) })
            }
        }
    }
}

/**
 * Полноэкранная карточка олимпиады / достижения (реплика PortfolioEntityDetailsScreen из МЭШ 3.90.16)
 * Без непрозрачного фона — чтобы SnowfallOverlay оставался видимым.
 */
@Composable
private fun PortfolioEntityDetailsFullScreen(
    item: PortfolioAchievementItem,
    detail: PortfolioItemDetailDTO?,
    isLoading: Boolean,
    contingentGuid: String,
    viewModel: MeshMainViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    var downloadingFileId by remember { mutableStateOf<Long?>(null) }
    var toursExpanded by remember { mutableStateOf(true) }

    val effectiveTitle = detail?.name?.takeIf { it.isNotBlank() } ?: item.title
    val effectiveStages = remember(detail, item) {
        val fromDetail = detail?.olympiadResult.orEmpty().map {
            OlympiadStageResult(
                name = it.nameContest?.takeIf { n -> n.isNotBlank() } ?: "Этап",
                score = it.contestScore ?: 0.0,
                maxScore = it.maxContestScore ?: 0.0
            )
        }
        fromDetail.ifEmpty { item.olympiadResults }
    }
    val effectiveFiles = remember(detail, item) {
        val fromDetail = detail?.fileReferences.orEmpty()
            .filter { it.deleted != true && it.id > 0L }
            .map { PortfolioFileAttachment(it.id, it.name.ifBlank { "Документ_${it.id}.pdf" }) }
        (fromDetail + item.files).distinctBy { it.id }
    }

    val hasResults = effectiveStages.isNotEmpty() ||
        (item.score != null && item.maxScore != null && item.maxScore > 0.0) ||
        (detail?.maxScore != null && detail.maxScore > 0.0) ||
        (detail?.result ?: item.resultText).isNotBlank()

    // Не показываем пустые вкладки-заглушки с одной надписью
    val availableTabs = remember(hasResults, effectiveFiles, item.rewardName) {
        buildList {
            if (hasResults) add(EntityDetailsTab.RESULTS)
            add(EntityDetailsTab.GENERAL)
            if (effectiveFiles.isNotEmpty()) add(EntityDetailsTab.FILES)
            if (item.rewardName.isNotBlank()) add(EntityDetailsTab.REWARDS)
        }
    }
    var selectedTab by remember(availableTabs) {
        mutableStateOf(availableTabs.first())
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (item.isOlympiad) "Олимпиада" else item.type.ifBlank { "Достижение" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (item.isVerified) {
                Surface(
                    shape = PillShape,
                    color = (if (isDark) ScoreGreenDark else ScoreGreenLight).copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = if (isDark) ScoreGreenDark else ScoreGreenLight,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "МЭШ",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) ScoreGreenDark else ScoreGreenLight
                        )
                    }
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = effectiveTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (availableTabs.size > 1) {
                item {
                    M3ConnectedButtonGroup(
                        items = availableTabs,
                        selectedItem = selectedTab,
                        onItemSelected = { selectedTab = it },
                        label = { it.title },
                        showCheckmark = true,
                        scrollable = true
                    )
                }
            }

            when (selectedTab) {
                EntityDetailsTab.RESULTS -> {
                    if (item.rewardName.isNotBlank()) {
                        item {
                            RewardAccentCard(item = item, rewardNumber = detail?.rewardNumber ?: item.rewardNumber)
                        }
                    }
                    item {
                        val lastStage = effectiveStages.lastOrNull()
                        val curScore = lastStage?.score ?: item.score
                        val maxScore = lastStage?.maxScore?.takeIf { it > 0.0 } ?: detail?.maxScore ?: item.maxScore
                        val ratio = if (curScore != null && maxScore != null && maxScore > 0.0) {
                            (curScore / maxScore).toFloat().coerceIn(0f, 1f)
                        } else 0f

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveHeroShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Итоговые баллы и рейтинг",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = when {
                                        curScore != null && maxScore != null && maxScore > 0.0 ->
                                            "${formatScore(curScore)} из ${formatScore(maxScore)}"
                                        detail?.result?.isNotBlank() == true -> detail.result
                                        item.resultText.isNotBlank() -> item.resultText
                                        else -> "Результаты обрабатываются"
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (maxScore != null && maxScore > 0.0 && curScore != null) {
                                    M3WavyProgressIndicator(
                                        progress = ratio,
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                                    )
                                    Text(
                                        text = "Выполнено на ${formatDecimal((ratio * 100f).toDouble(), 1)}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    if (effectiveStages.isNotEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = ExpressiveCardShape,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { toursExpanded = !toursExpanded },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Результаты по всем турам",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = if (toursExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null
                                        )
                                    }
                                    AnimatedVisibility(visible = toursExpanded) {
                                        Column(
                                            modifier = Modifier.padding(top = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            effectiveStages.forEach { st ->
                                                val r = if (st.maxScore > 0.0) (st.score / st.maxScore).toFloat().coerceIn(0f, 1f) else 0f
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = st.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = if (st.maxScore > 0.0) "${formatScore(st.score)} из ${formatScore(st.maxScore)}" else formatScore(st.score),
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        if (st.maxScore > 0.0) {
                                                            Text(
                                                                text = "${(r * 100).toInt()}%",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                    if (st.maxScore > 0.0) {
                                                        LinearProgressIndicator(
                                                            progress = { r },
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(7.dp)
                                                                .clip(PillShape)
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

                EntityDetailsTab.GENERAL -> {
                    if (item.rewardName.isNotBlank()) {
                        item {
                            RewardAccentCard(item = item, rewardNumber = detail?.rewardNumber ?: item.rewardNumber)
                        }
                    }
                    val fields = buildList {
                        detail?.entityName?.takeIf { it.isNotBlank() }?.let { add("Мероприятие" to it) }
                        item.date.takeIf { it.isNotBlank() }?.let { add("Дата" to formatAchievementDate(it)) }
                        (detail?.rewardNumber ?: item.rewardNumber).takeIf { it.isNotBlank() }?.let { add("Номер награды" to it) }
                        (detail?.description ?: item.description).takeIf { it.isNotBlank() }?.let { add("Описание" to it) }
                        detail?.source?.value?.takeIf { it.isNotBlank() }?.let { add("Кто добавил" to it) }
                        (detail?.startDate ?: item.date).takeIf { it.isNotBlank() }?.let { add("Дата начала" to formatAchievementDate(it)) }
                        (detail?.endDate ?: item.endDate).takeIf { it.isNotBlank() }?.let { add("Дата окончания" to formatAchievementDate(it)) }
                        (detail?.subcategory ?: item.subcategory).takeIf { it.isNotBlank() }?.let { add("Подкатегория" to it) }
                        (detail?.level ?: item.level).takeIf { it.isNotBlank() }?.let { add("Уровень" to it) }
                        detail?.levelOlympiad?.takeIf { it.isNotBlank() }?.let { add("Уровень олимпиады" to it) }
                        (detail?.profile ?: item.profile).takeIf { it.isNotBlank() }?.let { add("Профиль олимпиады" to it) }
                        (detail?.disciplines ?: item.subjects.joinToString(", ")).takeIf { it.isNotBlank() }?.let { add("Предмет" to it) }
                        (detail?.format ?: item.format).takeIf { it.isNotBlank() }?.let { add("Формат" to it) }
                        (detail?.location ?: item.location).takeIf { it.isNotBlank() }?.let { add("Место проведения" to it) }
                        (detail?.stageEvent ?: item.stageEvent).takeIf { it.isNotBlank() }?.let { add("Этап" to it) }
                        (detail?.organizators ?: item.organization).takeIf { it.isNotBlank() }?.let { add("Организатор" to it) }
                        detail?.participantNumber?.takeIf { it.isNotBlank() }?.let { add("Номер участника" to it) }
                        (detail?.result ?: item.resultText).takeIf { it.isNotBlank() }?.let { add("Результат" to it) }
                    }
                    if (fields.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                fields.forEachIndexed { idx, (k, v) ->
                                    val topR = if (idx == 0) 20.dp else 6.dp
                                    val botR = if (idx == fields.lastIndex) 20.dp else 6.dp
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = topR,
                                            topEnd = topR,
                                            bottomStart = botR,
                                            bottomEnd = botR
                                        ),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                            Text(
                                                text = k,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            ru.mesh.expressive.ui.components.LinkifiedText(
                                                text = v,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                EntityDetailsTab.FILES -> {
                    items(effectiveFiles, key = { it.id }) { file ->
                        val isBusy = downloadingFileId == file.id
                        FilledTonalButton(
                            onClick = {
                                if (isBusy) return@FilledTonalButton
                                downloadingFileId = file.id
                                scope.launch {
                                    val guid = contingentGuid.ifBlank { "3473f068-8ec0-47a1-920a-a18e75d6c389" }
                                    val url = ru.mesh.expressive.data.remote.RegionRegistry.rewriteUrl(
                                        "https://school.mos.ru/api/portfolio/app/attachment?id=${file.id}&personId=$guid"
                                    )
                                    viewModel.downloadAttachment(url, file.name, openAfterDownload = true)
                                    downloadingFileId = null
                                }
                            },
                            shape = PillShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                EntityDetailsTab.REWARDS -> {
                    item {
                        RewardAccentCard(item = item, rewardNumber = detail?.rewardNumber ?: item.rewardNumber)
                    }
                }
            }
        }
    }
}

@Composable
private fun RewardAccentCard(item: PortfolioAchievementItem, rewardNumber: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        colors = CardDefaults.cardColors(containerColor = StarGoldContainer)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(StarGold),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFF1E1B16))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.rewardName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF3E2723)
                )
                val sub = listOfNotNull(
                    item.level.takeIf { it.isNotBlank() },
                    rewardNumber.takeIf { it.isNotBlank() }?.let { "№ $it" }
                ).joinToString(" • ")
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF5D4037)
                    )
                }
            }
        }
    }
}

@Composable
private fun PortfolioHeroCard(
    title: String,
    subtitle: String,
    progress: Float
) {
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
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(M3Cookie7Shape(7))
                        .background(StarGold),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MilitaryTech,
                        contentDescription = null,
                        tint = Color(0xFF1E1B16),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            M3WavyProgressIndicator(
                progress = progress,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
            )
        }
    }
}

@Composable
fun PortfolioAchievementCard(
    item: PortfolioAchievementItem,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val categoryColor = when {
        item.isOlympiad || item.category.contains("наука", ignoreCase = true) -> StarGold
        item.category.contains("спорт", ignoreCase = true) -> if (isDark) ScoreGreenDark else ScoreGreenLight
        item.category.contains("культур", ignoreCase = true) || item.category.contains("творч", ignoreCase = true) -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .expressiveBounceClick(onClick = onClick),
        shape = ExpressiveCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = PillShape,
                        color = categoryColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = if (item.isOlympiad) "Олимпиада" else item.category,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = categoryColor
                        )
                    }

                    if (item.level.isNotBlank()) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = item.level,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (item.isVerified) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Подтверждено МЭШ",
                            tint = if (isDark) ScoreGreenDark else ScoreGreenLight,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Подробнее",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            val metaParts = listOfNotNull(
                item.stageEvent.takeIf { it.isNotBlank() },
                item.subjects.takeIf { it.isNotEmpty() }?.joinToString(", "),
                item.organization.takeIf { it.isNotBlank() }
            )
            if (metaParts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.rewardName.isNotBlank()) {
                        Surface(shape = PillShape, color = StarGold.copy(alpha = 0.16f)) {
                            Text(
                                text = item.rewardName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) StarGold else Color(0xFFB26A00),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (item.score != null && item.maxScore != null && item.maxScore > 0.0) {
                        Surface(shape = PillShape, color = MaterialTheme.colorScheme.primaryContainer) {
                            Text(
                                text = "${formatScore(item.score)} / ${formatScore(item.maxScore)} б.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (item.files.isNotEmpty()) {
                        Surface(shape = PillShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("${item.files.size}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (item.date.isNotBlank()) {
                    Text(
                        text = formatAchievementDate(item.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            }
        }
    }
}

private fun formatScore(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString()
    else formatDecimal(value, 1)
}

private fun formatAchievementDate(isoDate: String): String {
    return try {
        val clean = isoDate.substringBefore("T")
        val date = LocalDate.parse(clean)
        val monthName = when (date.month) {
            Month.JANUARY -> "января"
            Month.FEBRUARY -> "февраля"
            Month.MARCH -> "марта"
            Month.APRIL -> "апреля"
            Month.MAY -> "мая"
            Month.JUNE -> "июня"
            Month.JULY -> "июля"
            Month.AUGUST -> "августа"
            Month.SEPTEMBER -> "сентября"
            Month.OCTOBER -> "октября"
            Month.NOVEMBER -> "ноября"
            Month.DECEMBER -> "декабря"
            else -> ""
        }
        "${date.dayOfMonth} $monthName ${date.year}"
    } catch (_: Exception) {
        isoDate
    }
}
