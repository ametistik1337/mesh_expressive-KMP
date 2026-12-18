package ru.mesh.expressive.ui.screens

import kotlinx.datetime.toLocalDateTime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.ui.platform.showPlatformToast
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.mesh.expressive.data.model.HomeworkAttachmentItem
import ru.mesh.expressive.data.model.HomeworkItem
import ru.mesh.expressive.data.model.LessonMaterialItem
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressiveHomeworkSegmentCard
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.components.computeNextSchoolDayInfo
import ru.mesh.expressive.ui.components.matchesNextSchoolDay
import ru.mesh.expressive.ui.components.matchesToday
import ru.mesh.expressive.ui.components.searchHighlight
import ru.mesh.expressive.ui.theme.ExpressiveHeroShape
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import ru.mesh.expressive.util.DateUtils

private sealed interface HomeworkListEntry {
    val key: String

    data class Header(
        override val key: String,
        val title: String,
        val count: Int
    ) : HomeworkListEntry

    data class Item(
        override val key: String,
        val homework: HomeworkItem,
        val indexInGroup: Int,
        val groupSize: Int,
        val showDateBadge: Boolean
    ) : HomeworkListEntry
}

@Composable
fun HomeworkScreen(viewModel: MeshMainViewModel) {
    val homeworkList by viewModel.homeworkList.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val hideCompletedHomework by viewModel.hideCompletedHomework.collectAsState()
    val pendingHomeworkScrollId by viewModel.pendingHomeworkScrollId.collectAsState()
    val homeworkTabsOrder by viewModel.homeworkTabsOrder.collectAsState()
    val homeworkDefaultTab by viewModel.homeworkDefaultTab.collectAsState()

    HomeworkContent(
        homeworkList = homeworkList,
        isRefreshing = isRefreshing,
        hideCompletedHomework = hideCompletedHomework,
        pendingHomeworkScrollId = pendingHomeworkScrollId,
        onClearPendingScroll = { viewModel.clearPendingHomeworkScrollId() },
        onRefresh = { viewModel.refreshData() },
        onToggleHomework = { viewModel.toggleHomework(it) },
        onOpenHomeworkDetails = { viewModel.openHomeworkDetails(it) },
        filters = homeworkTabsOrder,
        initialFilter = homeworkDefaultTab
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeworkContent(
    homeworkList: List<HomeworkItem>,
    isRefreshing: Boolean,
    hideCompletedHomework: Boolean,
    pendingHomeworkScrollId: String? = null,
    onClearPendingScroll: () -> Unit = {},
    onRefresh: () -> Unit,
    onToggleHomework: (String) -> Unit,
    onOpenHomeworkDetails: (HomeworkItem) -> Unit,
    filters: List<String> = listOf("На сегодня", "На завтра", "Все", "Прошлые", "Активные", "с ЦДЗ"),
    initialFilter: String = "На завтра"
) {
    var filter by remember(initialFilter) { mutableStateOf(initialFilter) }
    val nextSchoolDayInfo = remember { computeNextSchoolDayInfo() }
    val todayIso = remember {
        kotlinx.datetime.Clock.System.now()
            .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
            .date.toString()
    }
    val clipboardManager = LocalClipboardManager.current
    var copiedTomorrow by remember { mutableStateOf(false) }

    LaunchedEffect(copiedTomorrow) {
        if (copiedTomorrow) {
            delay(1800)
            copiedTomorrow = false
        }
    }

    val tomorrowHomeworkList = remember(homeworkList, nextSchoolDayInfo) {
        homeworkList.filter { it.matchesNextSchoolDay(nextSchoolDayInfo) }
    }
    val todayPendingCount = remember(homeworkList) {
        homeworkList.count { !it.isDone && it.matchesToday() }
    }
    val tomorrowPendingCount = remember(tomorrowHomeworkList) {
        tomorrowHomeworkList.count { !it.isDone }
    }
    val cdzPendingCount = remember(homeworkList) {
        homeworkList.count { !it.isDone && it.hasDigitalTest }
    }

    val filteredList = remember(homeworkList, filter, nextSchoolDayInfo, hideCompletedHomework, todayIso) {
        val baseList = if (hideCompletedHomework) homeworkList.filter { !it.isDone } else homeworkList
        when (filter) {
            "На сегодня" -> baseList.filter { it.matchesToday() }
            "На завтра" -> baseList.filter { it.matchesNextSchoolDay(nextSchoolDayInfo) }
            "Прошлые" -> baseList.filter { hw ->
                val iso = hw.rawTargetDate.ifBlank { hw.rawDueDate }.substringBefore("T").trim()
                iso.isNotBlank() && iso < todayIso
            }
            "Активные" -> baseList.filter { !it.isDone }
            "с ЦДЗ" -> baseList.filter { it.hasDigitalTest }
            else -> baseList
        }
    }

    val entries = remember(filteredList, filter, todayIso) {
        if (filteredList.isEmpty()) {
            emptyList()
        } else if (filter == "На завтра" || filter == "На сегодня") {
            val active = filteredList.filter { !it.isDone }
            val done = filteredList.filter { it.isDone }
            buildList {
                if (active.isNotEmpty()) {
                    if (done.isNotEmpty()) {
                        add(HomeworkListEntry.Header("hdr_tomorrow_active", "К выполнению", active.size))
                    }
                    active.forEachIndexed { idx, hw ->
                        add(
                            HomeworkListEntry.Item(
                                key = "hw_a_${idx}_${hw.id.ifBlank { "empty" }}",
                                homework = hw,
                                indexInGroup = idx,
                                groupSize = active.size,
                                showDateBadge = false
                            )
                        )
                    }
                }
                if (done.isNotEmpty()) {
                    add(HomeworkListEntry.Header("hdr_tomorrow_done", "Выполнено", done.size))
                    done.forEachIndexed { idx, hw ->
                        add(
                            HomeworkListEntry.Item(
                                key = "hw_d_${idx}_${hw.id.ifBlank { "empty" }}",
                                homework = hw,
                                indexInGroup = idx,
                                groupSize = done.size,
                                showDateBadge = false
                            )
                        )
                    }
                }
            }
        } else {
            val grouped = filteredList.groupBy { hw ->
                val iso = hw.rawTargetDate.ifBlank { hw.rawDueDate }.substringBefore("T").trim()
                if (iso.isNotBlank()) {
                    iso
                } else {
                    hw.targetDate.ifBlank { hw.dueDate }.ifBlank { "no_date" }
                }
            }
            val isoRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
            val orderedGroups = if (filter == "Прошлые") {
                grouped.entries.sortedByDescending { it.key }
            } else {
                val (pastEntries, upcomingOrOther) = grouped.entries.partition { (key, _) ->
                    isoRegex.matches(key) && key < todayIso
                }
                val sortedUpcoming = upcomingOrOther.sortedBy { (key, _) ->
                    if (isoRegex.matches(key)) key else "9999-99-99"
                }
                val sortedPast = pastEntries.sortedByDescending { it.key }
                sortedUpcoming + sortedPast
            }
            buildList {
                orderedGroups.forEachIndexed { gIdx, (groupKey, rawItems) ->
                    val groupItems = rawItems.sortedWith(
                        compareBy<HomeworkItem> { it.isDone }.thenBy { it.subject }
                    )
                    val first = groupItems.first()
                    val iso = first.rawTargetDate.ifBlank { first.rawDueDate }.substringBefore("T").trim()
                    val headerTitle = when {
                        iso.isNotBlank() -> DateUtils.formatRelativeDate(iso)
                        groupKey == "no_date" -> "Без срока"
                        else -> groupKey
                    }
                    add(HomeworkListEntry.Header("hdr_${gIdx}_$groupKey", headerTitle, groupItems.size))
                    groupItems.forEachIndexed { idx, hw ->
                        add(
                            HomeworkListEntry.Item(
                                key = "hw_g_${gIdx}_${idx}_${hw.id.ifBlank { "empty" }}",
                                homework = hw,
                                indexInGroup = idx,
                                groupSize = groupItems.size,
                                showDateBadge = iso.isBlank()
                            )
                        )
                    }
                }
            }
        }
    }

    val listState = rememberLazyListState()
    var highlightedHomeworkId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingHomeworkScrollId, entries, filter) {
        val targetId = pendingHomeworkScrollId ?: return@LaunchedEffect
        val entryIdx = entries.indexOfFirst { it is HomeworkListEntry.Item && it.homework.id == targetId }
        if (entryIdx >= 0) {
            highlightedHomeworkId = targetId
            listState.animateScrollToItem(2 + entryIdx)
            onClearPendingScroll()
        } else if (filter != "Все") {
            filter = "Все"
        } else {
            onClearPendingScroll()
        }
    }

    LaunchedEffect(highlightedHomeworkId) {
        if (highlightedHomeworkId != null) {
            delay(1600)
            highlightedHomeworkId = null
        }
    }

    val pendingVisualDone = remember { mutableStateMapOf<String, Boolean>() }
    val toggleScope = rememberCoroutineScope()

    ExpressivePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
        ) {
            // 1. M3 Expressive Hero Overview Card
            item(key = "homework_hero") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    shape = ExpressiveHeroShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Домашние задания",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            if (tomorrowHomeworkList.isNotEmpty()) {
                                Surface(
                                    onClick = {
                                        val dateLabel = nextSchoolDayInfo.targetReadable.ifBlank { "завтра" }
                                        val formatted = buildString {
                                            appendLine("ДЗ на $dateLabel:")
                                            tomorrowHomeworkList.forEachIndexed { idx, hw ->
                                                val status = if (hw.isDone) "[выполнено] " else ""
                                                val desc = hw.description.trim().ifBlank { "Без описания" }
                                                appendLine("${idx + 1}. ${hw.subject}: $status$desc")
                                            }
                                        }.trimEnd()
                                        clipboardManager.setText(AnnotatedString(formatted))
                                        copiedTomorrow = true
                                        showPlatformToast("ДЗ на $dateLabel скопировано")
                                    },
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                ) {
                                    Box(
                                        modifier = Modifier.size(36.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (copiedTomorrow) Icons.Rounded.CheckCircleOutline else Icons.Rounded.ContentCopy,
                                            contentDescription = "Скопировать ДЗ на завтра",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (tomorrowPendingCount > 0 || cdzPendingCount > 0) {
                            Spacer(modifier = Modifier.height(12.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (tomorrowPendingCount > 0) {
                                    val tomorrowInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                    val (tomorrowShape, tomorrowPress) = ru.mesh.expressive.ui.components.rememberM3PressMorphShape(tomorrowInteraction, PillShape)
                                    Surface(
                                        onClick = { filter = "На завтра" },
                                        interactionSource = tomorrowInteraction,
                                        shape = tomorrowShape,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                        modifier = Modifier.graphicsLayer {
                                            val s = 1f - 0.03f * tomorrowPress.value.coerceIn(0f, 1.15f)
                                            scaleX = s
                                            scaleY = s
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Today,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "На завтра: $tomorrowPendingCount",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                if (cdzPendingCount > 0) {
                                    val cdzInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                    val (cdzShape, cdzPress) = ru.mesh.expressive.ui.components.rememberM3PressMorphShape(cdzInteraction, PillShape)
                                    Surface(
                                        onClick = { filter = "с ЦДЗ" },
                                        interactionSource = cdzInteraction,
                                        shape = cdzShape,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                        modifier = Modifier.graphicsLayer {
                                            val s = 1f - 0.03f * cdzPress.value.coerceIn(0f, 1.15f)
                                            scaleX = s
                                            scaleY = s
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FactCheck,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "ЦДЗ: $cdzPendingCount",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. M3 Connected Button Group Filters
            item(key = "homework_filters") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    M3ConnectedButtonGroup(
                        items = filters,
                        selectedItem = filter,
                        onItemSelected = { filter = it },
                        label = { it },
                        icon = { f ->
                            when (f) {
                                "На завтра" -> Icons.Rounded.Today
                                "Все" -> Icons.Rounded.Checklist
                                "Активные" -> Icons.Rounded.PendingActions
                                else -> Icons.Rounded.FactCheck
                            }
                        },
                        showCheckmark = true,
                        scrollable = true
                    )
                }
            }

            // 3. Empty State or Segmented Date-Grouped Lists
            if (entries.isEmpty()) {
                item(key = "homework_empty") {
                    val emptySubtitle = when (filter) {
                        "На завтра" -> "На ближайший учебный день заданий не найдено"
                        "Активные" -> "Все домашние задания выполнены"
                        "с ЦДЗ" -> "Заданий с ЦДЗ не найдено"
                        else -> "Домашние задания отсутствуют"
                    }
                    ExpressiveEmptyState(
                        title = "Здесь ничего нет",
                        subtitle = emptySubtitle,
                        icon = if (filter == "Активные") Icons.Rounded.CheckCircleOutline else Icons.Rounded.Inbox
                    )
                }
            } else {
                items(
                    items = entries,
                    key = { it.key },
                    contentType = { entry ->
                        when (entry) {
                            is HomeworkListEntry.Header -> "hw_header"
                            is HomeworkListEntry.Item -> "hw_item"
                        }
                    }
                ) { entry ->
                    when (entry) {
                        is HomeworkListEntry.Header -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 6.dp, start = 6.dp, end = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "${entry.count}",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        is HomeworkListEntry.Item -> {
                            val shape = expressiveSheetSegmentShape(entry.indexInGroup, entry.groupSize)
                            val highlightRadius = if (entry.groupSize == 1 || entry.indexInGroup == 0 || entry.indexInGroup == entry.groupSize - 1) 20.dp else 6.dp
                            val bottomSpacer = if (entry.indexInGroup == entry.groupSize - 1) 4.dp else 0.dp
                            val hw = entry.homework
                            val visualHw = pendingVisualDone[hw.id]?.let { hw.copy(isDone = it) } ?: hw
                            val shouldDelayListMove = filter == "На завтра" || filter == "Активные" || hideCompletedHomework
                            ExpressiveHomeworkSegmentCard(
                                homework = visualHw,
                                shape = shape,
                                onClick = { onOpenHomeworkDetails(hw) },
                                onToggle = {
                                    if (!shouldDelayListMove) {
                                        onToggleHomework(hw.id)
                                    } else if (hw.id !in pendingVisualDone) {
                                        pendingVisualDone[hw.id] = !hw.isDone
                                        toggleScope.launch {
                                            delay(340L)
                                            pendingVisualDone.remove(hw.id)
                                            onToggleHomework(hw.id)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .padding(bottom = bottomSpacer)
                                    .searchHighlight(highlightedHomeworkId == hw.id, cornerRadius = highlightRadius),
                                maxDescriptionLines = 3,
                                showDateBadge = entry.showDateBadge
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun previewHomeworkSample(): List<HomeworkItem> = listOf(
    HomeworkItem(
        id = "1",
        subject = "Алгебра и начала анализа",
        description = "Параграф 14, № 14.1 – 14.8 решить в тетради и пройти цифровой тест",
        targetDate = "Завтра",
        dueDate = "Завтра",
        rawTargetDate = "2026-11-30",
        rawDueDate = "2026-11-30",
        isDone = false,
        hasDigitalTest = true
    ),
    HomeworkItem(
        id = "2",
        subject = "Физика",
        description = "Подготовиться к лабораторной работе № 3: Закон сохранения импульса",
        targetDate = "Завтра",
        dueDate = "Завтра",
        rawTargetDate = "2026-11-30",
        rawDueDate = "2026-11-30",
        isDone = false,
        attachments = listOf(
            HomeworkAttachmentItem(name = "lab_3.pdf", url = "https://example.com/lab_3.pdf"),
            HomeworkAttachmentItem(name = "formulas.png", url = "https://example.com/formulas.png")
        )
    ),
    HomeworkItem(
        id = "3",
        subject = "Русский язык",
        description = "Упр. 142 (письменно), выписать сложноподчинённые предложения",
        targetDate = "Завтра",
        dueDate = "Завтра",
        rawTargetDate = "2026-11-30",
        rawDueDate = "2026-11-30",
        isDone = true
    ),
    HomeworkItem(
        id = "4",
        subject = "История России",
        description = "Подготовить сообщение по реформам первой половины XIX века",
        targetDate = "2 декабря",
        dueDate = "3 декабря",
        rawTargetDate = "2026-12-02",
        rawDueDate = "2026-12-03",
        isDone = false,
        teacherFiles = listOf(LessonMaterialItem(title = "Презентация.pptx", isFile = true))
    ),
    HomeworkItem(
        id = "5",
        subject = "Информатика",
        description = "Решить 5 задач на динамическое программирование в системе МЭШ",
        targetDate = "2 декабря",
        dueDate = "2 декабря",
        rawTargetDate = "2026-12-02",
        rawDueDate = "2026-12-02",
        isDone = false,
        hasDigitalTest = true
    )
)

@Preview
@Composable
fun HomeworkScreenPreviewLight() {
    MeshExpressiveTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            HomeworkContent(
                homeworkList = previewHomeworkSample(),
                isRefreshing = false,
                hideCompletedHomework = false,
                onRefresh = {},
                onToggleHomework = {},
                onOpenHomeworkDetails = {},
                initialFilter = "Все"
            )
        }
    }
}

@Preview
@Composable
fun HomeworkScreenPreviewDark() {
    MeshExpressiveTheme(darkTheme = true, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            HomeworkContent(
                homeworkList = previewHomeworkSample(),
                isRefreshing = false,
                hideCompletedHomework = false,
                onRefresh = {},
                onToggleHomework = {},
                onOpenHomeworkDetails = {},
                initialFilter = "Все"
            )
        }
    }
}
