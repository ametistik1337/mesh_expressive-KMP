package ru.mesh.expressive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.mesh.expressive.data.model.PrivacyMaskCategory
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.components.privacyCategoryBlur
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import ru.mesh.expressive.ui.viewmodel.RatingPeriodMode
import ru.mesh.expressive.ui.platform.formatDecimal
import ru.mesh.expressive.util.ProfileNameFormatter

@Composable
fun RatingScreen(viewModel: MeshMainViewModel) {
    val rating by viewModel.ratingInfo.collectAsState()
    val academicRanks by viewModel.academicClassRanks.collectAsState()
    val semesterAcademicRanks by viewModel.semesterAcademicRanks.collectAsState()
    val classmates by viewModel.classmates.collectAsState()
    val profile by viewModel.studentProfile.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    val subjectSummaries by viewModel.subjectSummaries.collectAsState()
    val selectedRatingSubjectId by viewModel.selectedRatingSubjectId.collectAsState()
    val subjectAcademicRanks by viewModel.subjectAcademicRanks.collectAsState()
    val isSubjectRankLoading by viewModel.isSubjectRankLoading.collectAsState()
    val ratingPeriodMode by viewModel.ratingPeriodMode.collectAsState()
    val fiveColorThreshold by viewModel.fiveColorThreshold.collectAsState()
    var showGpaInfoDialog by remember { mutableStateOf(false) }

    val rawRanks = remember(selectedRatingSubjectId, ratingPeriodMode, subjectAcademicRanks, semesterAcademicRanks, academicRanks) {
        when {
            selectedRatingSubjectId != null -> subjectAcademicRanks
            ratingPeriodMode == RatingPeriodMode.SEMESTER && semesterAcademicRanks.isNotEmpty() -> semesterAcademicRanks
            else -> academicRanks
        }
    }

    val currentRanks = remember(rawRanks, ratingPeriodMode) {
        if (ratingPeriodMode == RatingPeriodMode.MONTH) {
            rawRanks
                .filter { it.averageMark30 > 0.0 || it.rankPlace30 > 0 }
                .map { item ->
                    item.copy(
                        rankPlace = item.rankPlace30,
                        averageMark = item.averageMark30,
                        rankStatus = item.rankStatus30
                    )
                }
                .sortedWith(
                    compareBy<ru.mesh.expressive.data.model.AcademicClassRankItem> {
                        if (it.rankPlace > 0) it.rankPlace else Int.MAX_VALUE
                    }.thenByDescending { it.averageMark }
                )
        } else {
            rawRanks
        }
    }

    val unratedStudents = androidx.compose.runtime.remember(classmates, currentRanks) {
        val ratedPids = currentRanks.map { it.profileId }.filter { it > 0 }.toSet()
        val ratedGamifs = currentRanks.map { it.gamificationId }.filter { it.isNotBlank() }.toSet()
        classmates.filter { it.profileId !in ratedPids && it.gamificationId !in ratedGamifs && !it.isCurrentUser }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (academicRanks.isEmpty()) {
            viewModel.refreshData()
        }
    }

    ExpressivePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refreshData() },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
        ) {
            // 1. Hero Rating Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveHeroShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    val myRankItem = currentRanks.find { it.isCurrentUser }
                    val effectiveClassRank = myRankItem?.rankPlace?.takeIf { it > 0 }
                        ?: if (selectedRatingSubjectId == null) rating.classRank else 0
                    val effectiveAvg = when (ratingPeriodMode) {
                        RatingPeriodMode.MONTH -> myRankItem?.averageMark?.takeIf { it > 0.0 } ?: myRankItem?.averageMark30?.takeIf { it > 0.0 } ?: 0.0
                        else -> myRankItem?.averageMark?.takeIf { it > 0.0 } ?: (rating.score / 20.0).takeIf { it > 0.0 } ?: 0.0
                    }
                    val effectiveRankChange = if (myRankItem != null) {
                        if (myRankItem.rankStatus.equals("up", ignoreCase = true)) 1
                        else if (myRankItem.rankStatus.equals("down", ignoreCase = true)) -1
                        else 0
                    } else {
                        if (selectedRatingSubjectId == null) rating.rankChange else 0
                    }
                    val totalRanked = currentRanks.size.takeIf { it > 0 }
                        ?: if (selectedRatingSubjectId == null) rating.totalInClass else 0

                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedRatingSubjectId != null) {
                                        "Рейтинг по предмету • ${ratingPeriodMode.title}"
                                    } else {
                                        "Рейтинг учащегося • ${ratingPeriodMode.title}"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = if (effectiveClassRank > 0) "$effectiveClassRank место в классе" else "Рейтинг не рассчитан",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Всего в рейтинге класса: $totalRanked учеников",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(M3Cookie7Shape(7))
                                    .background(StarGold),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = Color(0xFF1E1B16),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        if (effectiveClassRank > 0) {
                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val avgMarkFormatted = if (effectiveAvg > 0.0) formatDecimal(effectiveAvg, 2) else "—"
                                Surface(
                                    shape = PillShape,
                                    color = ScoreGreenContainer,
                                    modifier = Modifier.clickable { showGpaInfoDialog = true }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "Средний балл: $avgMarkFormatted",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ScoreGreen
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = "О сервере МЭШ",
                                            tint = ScoreGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    val statusText = if (effectiveRankChange > 0) "Динамика: ▲" else if (effectiveRankChange < 0) "Динамика: ▼" else "Динамика: —"
                                    val statusColor = if (effectiveRankChange > 0) ScoreGreen else if (effectiveRankChange < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    Text(
                                        text = statusText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1.5. Rating Period Selector (Год / Полугодие / Месяц)
            item {
                M3ConnectedButtonGroup(
                    items = RatingPeriodMode.entries,
                    selectedItem = ratingPeriodMode,
                    onItemSelected = { viewModel.selectRatingPeriodMode(it) },
                    label = { it.title },
                    scrollable = false,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 2. Subject Filter Row
            if (subjectSummaries.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text(
                            text = "Фильтр по предмету",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedRatingSubjectId == null,
                                    onClick = { viewModel.selectRatingSubject(null) },
                                    label = { Text("Все предметы") },
                                    shape = PillShape
                                )
                            }
                            itemsIndexed(
                                subjectSummaries,
                                key = { idx, subj -> "${idx}_${subj.subjectId}_${subj.subject}" }
                            ) { _, subj ->
                                FilterChip(
                                    selected = subj.subjectId > 0L && selectedRatingSubjectId == subj.subjectId,
                                    onClick = { viewModel.selectRatingSubject(subj.subjectId) },
                                    label = { Text(subj.subject) },
                                    shape = PillShape
                                )
                            }
                        }
                    }
                }
            }

            // 3. Leaderboard List
            if (isSubjectRankLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(36.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp
                        )
                    }
                }
            } else if (currentRanks.isEmpty()) {
                item {
                    if (selectedRatingSubjectId != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveCardShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Пока нет оценок",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "По выбранному предмету за этот период ещё не выставлено оценок ни одному ученику класса.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else if (isRefreshing) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(36.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp
                            )
                        }
                    } else {
                        ExpressiveEmptyState(
                            title = "Рейтинг не сформирован",
                            subtitle = "Сервер МЭШ ещё не рассчитал рейтинг успеваемости для вашего класса",
                            icon = Icons.Rounded.EmojiEvents
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val activeSubjName = subjectSummaries.find { it.subjectId == selectedRatingSubjectId }?.subject
                        Text(
                            text = if (activeSubjName != null) "Рейтинг: $activeSubjName" else "Места в классе (Общий)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "${currentRanks.size} учеников",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val hasAnonymousPeersOnly = currentRanks.any { !it.isCurrentUser } &&
                    currentRanks.filter { !it.isCurrentUser }.all {
                        it.displayName.isBlank() ||
                            it.displayName.startsWith("Ученик ") ||
                            it.displayName == "Одноклассник"
                    }
                if (hasAnonymousPeersOnly) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveCardShape,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Имена одноклассников недоступны: сервер вашего региона не передаёт данные профиля учеников.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                itemsIndexed(currentRanks) { index, rankItem ->
                    val isMe = rankItem.isCurrentUser
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = when (rankItem.rankPlace) {
                                        1 -> StarGold
                                        2 -> Color(0xFFC0C0C0)
                                        3 -> Color(0xFFCD7F32)
                                        else -> if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${rankItem.rankPlace}",
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                rankItem.rankPlace in 1..2 -> Color(0xFF1E1B16)
                                                rankItem.rankPlace == 3 || isMe -> Color.White
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    val myName = ProfileNameFormatter.fullName(profile.lastName, profile.firstName)
                                    Text(
                                        text = if (isMe) (if (myName.isNotBlank()) "$myName (Вы)" else "Вы") else rankItem.displayName.ifBlank { "Ученик ${index + 1}" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isMe) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = if (isMe) {
                                            Modifier.privacyCategoryBlur(
                                                category = PrivacyMaskCategory.NAME,
                                                shape = RoundedCornerShape(6.dp),
                                                blurRadius = 9.dp
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    if (rankItem.gamificationId.isNotBlank()) {
                                        Text(
                                            text = "ID: ${rankItem.gamificationId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMe) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val statusIcon = when (rankItem.rankStatus.lowercase()) {
                                            "up" -> Icons.Rounded.ArrowUpward
                                            "down" -> Icons.Rounded.ArrowDownward
                                            else -> Icons.Rounded.Remove
                                        }
                                        val statusColor = when (rankItem.rankStatus.lowercase()) {
                                            "up" -> ScoreGreen
                                            "down" -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        }
                                        Icon(
                                            imageVector = statusIcon,
                                            contentDescription = null,
                                            tint = statusColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = when (rankItem.rankStatus.lowercase()) {
                                                "up" -> "Поднялся"
                                                "down" -> "Опустился"
                                                else -> "Без изменений"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = statusColor
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = PillShape,
                                color = if (rankItem.averageMark >= fiveColorThreshold.toDouble()) ScoreGreenContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = if (isMe) {
                                    Modifier.privacyCategoryBlur(
                                        category = PrivacyMaskCategory.MARKS,
                                        shape = PillShape,
                                        blurRadius = 8.dp
                                    )
                                } else {
                                    Modifier
                                }
                            ) {
                                val markFormatted = formatDecimal(rankItem.averageMark, 2)
                                Text(
                                    text = markFormatted,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (rankItem.averageMark >= fiveColorThreshold.toDouble()) ScoreGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (unratedStudents.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Пока без оценок в четверти",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${unratedStudents.size} уч.",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    items(unratedStudents, key = { it.profileId }) { cm ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveCardShape,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "—",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column {
                                        Text(
                                            text = "${cm.firstName} ${cm.lastName}".trim(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "ID: ${cm.gamificationId} • Не аттестован(а)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                        )
                                    }
                                }

                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ) {
                                    Text(
                                        text = "—",
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGpaInfoDialog) {
        AlertDialog(
            onDismissRequest = { showGpaInfoDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Обновление данных МЭШ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Рейтинг и средний балл учащегося подтягиваются напрямую с серверов МЭШ без локальных расчётов.\n\nИз-за особенностей инфраструктуры МЭШ эти показатели обновляются централизованно достаточно редко и нестабильно (как правило, один раз в сутки ночью). Свежие оценки, выставленные учителями в течение дня, учитываются сервером с задержкой.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showGpaInfoDialog = false },
                    shape = PillShape
                ) {
                    Text("Понятно")
                }
            },
            shape = ExpressiveCardShape,
        )
    }
}
