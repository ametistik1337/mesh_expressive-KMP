package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.PlatformModalBottomSheet
import ru.mesh.expressive.ui.components.ExpressiveIconButton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.expressiveBounceClick
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import ru.mesh.expressive.ui.platform.showPlatformToast
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.mesh.expressive.data.model.ClassmateItem
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassmatesScreen(viewModel: MeshMainViewModel) {
    val classmates by viewModel.classmates.collectAsState()
    val isClassmatesLoading by viewModel.isClassmatesLoading.collectAsState()
    val profile by viewModel.studentProfile.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedClassmateForModal by remember { mutableStateOf<ClassmateItem?>(null) }

    val filteredList = remember(classmates, searchQuery) {
        if (searchQuery.isBlank()) {
            classmates
        } else {
            classmates.filter {
                "${it.firstName} ${it.lastName}".contains(searchQuery, ignoreCase = true) ||
                it.gamificationId.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val birthdayClassmates = remember(classmates) {
        classmates.filter { it.isBirthdayToday }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
        ) {
            // 1. Class Header Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveHeroShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(M3Cookie7Shape(7))
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    val safeClassName = (profile.className as String?).orEmpty()
                                    val safeSchoolName = (profile.schoolName as String?).orEmpty()
                                    Text(
                                        text = if (safeClassName.isNotBlank()) "Класс $safeClassName" else "Мой класс",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    if (safeSchoolName.isNotBlank()) {
                                        Text(
                                            text = safeSchoolName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "${classmates.size} уч.",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (classmates.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            val clipboardManager = LocalClipboardManager.current
                            Button(
                                onClick = {
                                    val sortedList = classmates.sortedBy {
                                        "${it.lastName} ${it.firstName}".trim().lowercase()
                                    }
                                    val text = buildString {
                                        appendLine("Список класса ${profile.className} (${sortedList.size} уч.):")
                                        sortedList.forEachIndexed { index, cm ->
                                            val fullName = "${cm.lastName} ${cm.firstName}".trim()
                                            appendLine("${index + 1}. $fullName")
                                        }
                                    }
                                    clipboardManager.setText(AnnotatedString(text))
                                    showPlatformToast("Список класса (${sortedList.size} уч.) скопирован в буфер обмена")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = PillShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Скопировать список класса (А-Я)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // 2. Birthday Notification if any
            if (birthdayClassmates.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cake,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Сегодня день рождения!",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = birthdayClassmates.joinToString { "${it.firstName} ${it.lastName}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Search Field
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Поиск одноклассника...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            ExpressiveIconButton(tooltipText = "Очистить", onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Очистить")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = PillShape,
                    singleLine = true
                )
            }

            // 4. Classmates List
            if (filteredList.isEmpty()) {
                item {
                    val subtitleText = when {
                        searchQuery.isNotEmpty() -> "Никого не найдено по запросу '$searchQuery'"
                        isClassmatesLoading || isRefreshing -> "Список одноклассников загружается..."
                        else -> "Список одноклассников недоступен (сервис рейтинга класса отключён в регионе или школе)"
                    }
                    ExpressiveEmptyState(
                        title = if (isClassmatesLoading || isRefreshing) "Загрузка..." else "Здесь ничего нет",
                        subtitle = subtitleText,
                        icon = Icons.Rounded.PeopleOutline
                    )
                }
            } else {
                itemsIndexed(
                    filteredList,
                    key = { index, cm -> "${cm.profileId}_${cm.contingentGuid}_$index" }
                ) { _, classmate ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ExpressiveCardShape)
                            .clickable { selectedClassmateForModal = classmate },
                        shape = ExpressiveCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = if (classmate.isCurrentUser)
                                MaterialTheme.colorScheme.primaryContainer
                            else
                                MaterialTheme.colorScheme.surfaceContainerLow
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
                                Column {
                                    Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                        Text(
                                            text = if (classmate.isCurrentUser) "${classmate.firstName} ${classmate.lastName} (Вы)" else "${classmate.firstName} ${classmate.lastName}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = if (classmate.isCurrentUser) FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (classmate.isCurrentUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (classmate.isBirthdayToday) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.Cake,
                                                contentDescription = null,
                                                tint = StarGold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "ID: ${classmate.gamificationId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (classmate.isCurrentUser) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (classmate.isCurrentUser) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedClassmateForModal != null) {
        ClassmateDetailBottomSheet(
            classmate = selectedClassmateForModal!!,
            onDismiss = { selectedClassmateForModal = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassmateDetailBottomSheet(
    classmate: ClassmateItem,
    onDismiss: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current

    PlatformModalBottomSheet(
        onDismissRequest = onDismiss,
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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = if (classmate.isCurrentUser) M3Cookie7Shape(points = 8) else CircleShape,
                    color = if (classmate.isCurrentUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = if (classmate.isCurrentUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = "${classmate.firstName} ${classmate.lastName}${if (classmate.isCurrentUser) " (Вы)" else ""}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Идентификаторы профиля",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(10.dp))

            val idSegCount = if (classmate.profileId > 0) 3 else 2
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // 1. Person ID (GUID)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = expressiveSheetSegmentShape(0, idSegCount),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Person ID (GUID)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = classmate.contingentGuid.ifBlank { "Не указан" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (classmate.contingentGuid.isNotBlank()) {
                        ExpressiveIconButton(tooltipText = "Копировать Person ID", onClick = {
                                clipboardManager.setText(AnnotatedString(classmate.contingentGuid))
                                showPlatformToast("Person ID скопирован")
                            }
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Копировать Person ID",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // 2. Gamification ID
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = expressiveSheetSegmentShape(1, idSegCount),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gamification ID",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = classmate.gamificationId.ifBlank { "Не указан" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (classmate.gamificationId.isNotBlank()) {
                        ExpressiveIconButton(tooltipText = "Копировать Gamification ID", onClick = {
                                clipboardManager.setText(AnnotatedString(classmate.gamificationId))
                                showPlatformToast("Gamification ID скопирован")
                            }
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Копировать Gamification ID",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (classmate.profileId > 0) {
                // 3. Profile ID
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = expressiveSheetSegmentShape(2, idSegCount),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Profile ID",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${classmate.profileId}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        ExpressiveIconButton(tooltipText = "Копировать Profile ID", onClick = {
                                clipboardManager.setText(AnnotatedString("${classmate.profileId}"))
                                showPlatformToast("Profile ID скопирован")
                            }
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Копировать Profile ID",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
