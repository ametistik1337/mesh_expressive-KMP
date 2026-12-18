package ru.mesh.expressive.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import ru.mesh.expressive.ui.components.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import ru.mesh.expressive.ui.components.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import ru.mesh.expressive.ui.components.PlatformModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.data.model.AeGroupItem
import ru.mesh.expressive.data.model.CircleAddress
import ru.mesh.expressive.data.model.CircleAgeRange
import ru.mesh.expressive.data.model.CircleDuration
import ru.mesh.expressive.data.model.CircleItem
import ru.mesh.expressive.data.model.CircleLearnSchedule
import ru.mesh.expressive.data.model.CircleOrganization
import ru.mesh.expressive.data.model.CirclePayment
import ru.mesh.expressive.data.model.CirclePlaceService
import ru.mesh.expressive.data.model.CircleResourceContact
import ru.mesh.expressive.data.model.CircleServiceClass
import ru.mesh.expressive.data.model.CircleSlot
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.platform.showPlatformToast
import ru.mesh.expressive.ui.theme.ExpressiveBottomSheetShape
import ru.mesh.expressive.ui.theme.ExpressiveCardShape
import ru.mesh.expressive.ui.theme.ExpressiveHeroShape
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

@Composable
fun CirclesScreen(viewModel: MeshMainViewModel) {
    val aeGroups by viewModel.aeGroups.collectAsState()
    val searchResults by viewModel.circleSearchResults.collectAsState()
    val isSearching by viewModel.isCircleSearching.collectAsState()
    val searchError by viewModel.circleSearchError.collectAsState()
    val pendingQuery by viewModel.pendingCircleSearchQuery.collectAsState()
    val pendingSelectId by viewModel.pendingCircleSelectId.collectAsState()

    CirclesContent(
        aeGroups = aeGroups,
        searchResults = searchResults,
        isSearching = isSearching,
        searchError = searchError,
        pendingQuery = pendingQuery,
        pendingSelectId = pendingSelectId,
        onClearPending = { viewModel.clearPendingCircleSearch() },
        onRefresh = { q ->
            if (q.isBlank()) viewModel.refreshCircles()
            else viewModel.searchCircles(q)
        },
        onSearch = { q -> viewModel.searchCircles(q) }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CirclesContent(
    aeGroups: List<AeGroupItem>,
    searchResults: List<CircleItem>,
    isSearching: Boolean,
    searchError: String?,
    pendingQuery: String? = null,
    pendingSelectId: Long? = null,
    onClearPending: () -> Unit = {},
    onRefresh: (String) -> Unit,
    onSearch: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Все") }
    var selectedCircle by remember { mutableStateOf<CircleItem?>(null) }
    var lastAutoQuery by remember { mutableStateOf<String?>(null) }

    val filters = remember { listOf("Все", "Мои", "Открыт набор", "Бесплатно") }
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(pendingQuery, pendingSelectId) {
        if (!pendingQuery.isNullOrBlank()) {
            query = pendingQuery
            lastAutoQuery = pendingQuery
            filter = "Все"
            onSearch(pendingQuery)
            onClearPending()
        } else if (pendingSelectId != null) {
            val found = searchResults.firstOrNull { it.serviceId == pendingSelectId }
            if (found != null) {
                selectedCircle = found
                onClearPending()
            }
        }
    }

    LaunchedEffect(pendingSelectId, searchResults) {
        if (pendingSelectId != null) {
            val found = searchResults.firstOrNull { it.serviceId == pendingSelectId }
            if (found != null) {
                selectedCircle = found
                onClearPending()
            }
        }
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed == lastAutoQuery) return@LaunchedEffect
        if (trimmed.isEmpty()) {
            if (lastAutoQuery != null) {
                lastAutoQuery = ""
                onSearch("")
            }
            return@LaunchedEffect
        }
        delay(420)
        lastAutoQuery = trimmed
        onSearch(trimmed)
    }

    val filteredCatalog = remember(searchResults, filter) {
        when (filter) {
            "Открыт набор" -> searchResults.filter { it.isOpen }
            "Бесплатно" -> searchResults.filter { it.typeFinancing != 2 && (it.payment?.sumPerPeriod ?: 0.0) <= 0.0 }
            else -> searchResults
        }
    }

    val filteredAeGroups = remember(aeGroups, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) aeGroups
        else aeGroups.filter {
            it.name.lowercase().contains(q) ||
                it.id.toString().contains(q) ||
                it.organizationName.lowercase().contains(q)
        }
    }

    val openCount = remember(searchResults) { searchResults.count { it.isOpen } }

    ExpressivePullToRefreshBox(
        isRefreshing = isSearching,
        onRefresh = { onRefresh(query.trim()) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
        ) {
            item(key = "circles_hero") {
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
                        Text(
                            text = "Кружки и секции",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Поиск программ дополнительного образования по названию или числовому ID",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Мои: ${aeGroups.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Explore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "В каталоге: ${searchResults.size} (открыто: $openCount)",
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

            item(key = "circles_search_bar") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Название или ID (например, 2598525)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        keyboard?.hide()
                                        lastAutoQuery = query.trim()
                                        onSearch(query.trim())
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        val cleanNumeric = query.trim().removePrefix("#").removePrefix("id:").removePrefix("ID:").trim()
                        if (cleanNumeric.toLongOrNull() != null) {
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                Text(
                                    text = "по ID",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    query = ""
                                    lastAutoQuery = ""
                                    onSearch("")
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Очистить",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "circles_filters") {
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
                        label = { it }
                    )
                }
            }

            if (isSearching) {
                item(key = "circles_loading") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    )
                }
            }

            if (!searchError.isNullOrBlank()) {
                item(key = "circles_error") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = searchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (filter == "Мои" || (filter == "Все" && filteredAeGroups.isNotEmpty())) {
                item(key = "hdr_my_circles") {
                    Text(
                        text = "Мои кружки (${filteredAeGroups.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
                if (filteredAeGroups.isEmpty() && filter == "Мои") {
                    item(key = "empty_my_circles") {
                        ExpressiveEmptyState(
                            title = "Активных кружков нет",
                            subtitle = "Вы пока не записаны на программы дополнительного образования",
                            icon = Icons.Rounded.Groups
                        )
                    }
                } else {
                    itemsIndexed(
                        items = filteredAeGroups,
                        key = { idx, g -> "my_ae_${idx}_${g.id}_${g.name}" }
                    ) { idx, group ->
                        AeGroupSegmentCard(
                            group = group,
                            indexInGroup = idx,
                            groupSize = filteredAeGroups.size,
                            onLookupId = {
                                if (group.id > 0L) {
                                    filter = "Все"
                                    query = group.id.toString()
                                    lastAutoQuery = group.id.toString()
                                    onSearch(group.id.toString())
                                }
                            }
                        )
                    }
                }
            }

            if (filter != "Мои") {
                item(key = "hdr_catalog") {
                    Text(
                        text = if (query.isBlank()) "Каталог программ (${filteredCatalog.size})"
                        else "Результаты поиска (${filteredCatalog.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }

                if (filteredCatalog.isEmpty() && !isSearching) {
                    item(key = "empty_catalog") {
                        ExpressiveEmptyState(
                            title = "Ничего не найдено",
                            subtitle = if (query.isBlank()) "Потяните вниз для обновления списка программ"
                            else "Попробуйте изменить название или проверьте ID кружка",
                            icon = Icons.Rounded.Search
                        )
                    }
                } else {
                    itemsIndexed(
                        items = filteredCatalog,
                        key = { idx, item -> "circle_${idx}_${item.serviceId}" }
                    ) { idx, item ->
                        CircleCatalogSegmentCard(
                            circle = item,
                            indexInGroup = idx,
                            groupSize = filteredCatalog.size,
                            onClick = { selectedCircle = item },
                            onCopyId = { id ->
                                clipboardManager.setText(AnnotatedString(id.toString()))
                                showPlatformToast("ID $id скопирован")
                            }
                        )
                    }
                }
            }
        }
    }

    selectedCircle?.let { active ->
        CircleDetailBottomSheet(
            circle = active,
            onDismiss = { selectedCircle = null },
            onCopyId = { id ->
                clipboardManager.setText(AnnotatedString(id.toString()))
                showPlatformToast("ID $id скопирован")
            }
        )
    }
}

@Composable
private fun AeGroupSegmentCard(
    group: AeGroupItem,
    indexInGroup: Int,
    groupSize: Int,
    onLookupId: () -> Unit
) {
    Surface(
        onClick = onLookupId,
        shape = expressiveSheetSegmentShape(indexInGroup, groupSize),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.9f, stiffness = 700f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (group.id > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "ID ${group.id}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (group.organizationName.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = group.organizationName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (group.scheduleText.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = group.scheduleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CircleCatalogSegmentCard(
    circle: CircleItem,
    indexInGroup: Int,
    groupSize: Int,
    onClick: () -> Unit,
    onCopyId: (Long) -> Unit
) {
    val title = circle.programmShortName?.takeIf { it.isNotBlank() }
        ?: circle.classificatorName?.takeIf { it.isNotBlank() }
        ?: "Программа #${circle.serviceId}"
    val isFree = circle.typeFinancing != 2 && (circle.payment?.sumPerPeriod ?: 0.0) <= 0.0
    val firstSchedule = circle.slots.firstOrNull()
        ?.serviceClass
        ?.learnSchedule
        ?.firstOrNull()
        ?.scheduleString
        ?.takeIf { it.isNotBlank() }
    val ageText = formatAgeRange(circle.ageMale, circle.ageFemale)
    val financeLabel = when {
        isFree -> "Бесплатно"
        !circle.financingDescription.isNullOrBlank() -> circle.financingDescription.replace("платно,", "Платно ·").trim()
        else -> "Платно"
    }

    Surface(
        onClick = onClick,
        shape = expressiveSheetSegmentShape(indexInGroup, groupSize),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.9f, stiffness = 700f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .clip(PillShape)
                        .clickable { onCopyId(circle.serviceId) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = circle.serviceId.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    shape = PillShape,
                    color = if (isFree) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = financeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isFree) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    shape = PillShape,
                    color = if (circle.isOpen) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = if (circle.isOpen) {
                            if (circle.availablePlaces > 0) "Открыт · мест: ${circle.availablePlaces}" else "Набор открыт"
                        } else {
                            "Набор закрыт"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (circle.isOpen) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            circle.classificatorName?.takeIf { it.isNotBlank() && it != title }?.let { cat ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = cat,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            circle.organization?.name?.takeIf { it.isNotBlank() }?.let { org ->
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = org,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            circle.placeService?.address?.fullAddress?.takeIf { it.isNotBlank() }?.let { addr ->
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = addr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val metaParts = buildList {
                if (ageText.isNotBlank()) add(ageText)
                circle.programmLevel?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (!firstSchedule.isNullOrBlank()) add(firstSchedule)
            }
            if (metaParts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CircleDetailBottomSheet(
    circle: CircleItem,
    onDismiss: () -> Unit,
    onCopyId: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val title = circle.programmShortName?.takeIf { it.isNotBlank() }
        ?: circle.classificatorName?.takeIf { it.isNotBlank() }
        ?: "Программа #${circle.serviceId}"
    val ageText = formatAgeRange(circle.ageMale, circle.ageFemale)
    val durationParts = buildList {
        circle.duration?.years?.takeIf { it > 0 }?.let { add("$it г.") }
        circle.duration?.months?.takeIf { it > 0 }?.let { add("$it мес.") }
        circle.duration?.weeks?.takeIf { it > 0 }?.let { add("$it нед.") }
    }.joinToString(" ")

    PlatformModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        shape = ExpressiveBottomSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "ID ${circle.serviceId}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (ageText.isNotBlank()) {
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = ageText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (durationParts.isNotBlank()) {
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessTime,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = durationParts,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            circle.programmService?.takeIf { it.isNotBlank() }?.let { about ->
                Text(
                    text = about,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            circle.financingDescription?.takeIf { it.isNotBlank() }?.let { fin ->
                Surface(
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(
                            text = "Стоимость и приём",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = fin.trim(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (circle.isOpen) "Открыт набор · свободных мест: ${circle.availablePlaces}" else "Набор закрыт",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val orgName = circle.organization?.name
            val addr = circle.placeService?.address?.fullAddress
            val contact = circle.contacts.firstOrNull()
            if (!orgName.isNullOrBlank() || !addr.isNullOrBlank() || contact != null) {
                Surface(
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Организация и контакты",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!orgName.isNullOrBlank()) {
                            Text(
                                text = orgName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (!addr.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.LocationOn, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(addr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        contact?.name?.takeIf { it.isNotBlank() }?.let { cName ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Person, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(cName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        contact?.phone?.takeIf { it.isNotBlank() }?.let { cPhone ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Phone, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(cPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (circle.slots.isNotEmpty()) {
                Surface(
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Группы и расписание (${circle.slots.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        circle.slots.take(6).forEachIndexed { idx, slot ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            val sc = slot.serviceClass
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = sc?.serviceClassName?.takeIf { it.isNotBlank() } ?: "Группа #${idx + 1}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                sc?.teacher?.takeIf { it.isNotBlank() }?.let { teacher ->
                                    Text(
                                        text = teacher,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                sc?.learnSchedule?.mapNotNull { it.scheduleString?.takeIf(String::isNotBlank) }
                                    ?.takeIf { it.isNotEmpty() }
                                    ?.let { scheds ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Rounded.Schedule, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text(
                                                text = scheds.joinToString("; "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                            }
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = { onCopyId(circle.serviceId) },
                modifier = Modifier.fillMaxWidth(),
                shape = PillShape,
                contentPadding = ButtonDefaults.ContentPadding
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Скопировать ID ${circle.serviceId}", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun formatAgeRange(male: CircleAgeRange?, female: CircleAgeRange?): String {
    val minAge = listOfNotNull(male?.minValue, female?.minValue).minOrNull()
    val maxAge = listOfNotNull(male?.maxValue, female?.maxValue).maxOrNull()
    return when {
        minAge != null && maxAge != null -> "$minAge–$maxAge лет"
        minAge != null -> "от $minAge лет"
        maxAge != null -> "до $maxAge лет"
        else -> ""
    }
}

private val previewSampleCircles = listOf(
    CircleItem(
        serviceId = 2598525L,
        isOpen = true,
        classificatorName = "WEB-дизайн и программирование",
        programmShortName = "Образовательный клуб «Матрёшка». Программирование",
        programmService = "Scratch развивает вычислительное мышление и навыки решения проблем.",
        programmLevel = "Базовый",
        typeFinancing = 2,
        financingDescription = "платно, 5 600,00 рублей за месяц",
        availablePlaces = 6,
        ageMale = CircleAgeRange(8, 10),
        ageFemale = CircleAgeRange(8, 10),
        contacts = listOf(CircleResourceContact(name = "Шубникова Алла Геннадиевна", phone = "+7 (977) 272-79-29")),
        organization = CircleOrganization(name = "ИП Шубникова А.Г."),
        placeService = CirclePlaceService(address = CircleAddress("Москва, ул. Логинова, д. 1, к. 2")),
        payment = CirclePayment(sumPerPeriod = 5600.0, sumPerLesson = 1400.0),
        duration = CircleDuration(months = 9),
        slots = listOf(
            CircleSlot(
                slotId = "1",
                volume = 3,
                volumeUsed = 0,
                serviceClass = CircleServiceClass(
                    serviceClassName = "ПРОГРАММИРОВАНИЕ (1 гр)",
                    teacher = "Шубникова Алла Геннадиевна",
                    learnSchedule = listOf(CircleLearnSchedule("вт: 15:40 - 16:40"))
                )
            )
        )
    ),
    CircleItem(
        serviceId = 2541980L,
        isOpen = true,
        classificatorName = "Компьютерные технологии",
        programmShortName = "Программирование на языке Python 9Т",
        programmLevel = "Ознакомительный",
        typeFinancing = 1,
        financingDescription = "бесплатно",
        availablePlaces = 3,
        ageMale = CircleAgeRange(13, 16),
        ageFemale = CircleAgeRange(13, 16),
        organization = CircleOrganization(name = "ГБОУ Школа № 1584"),
        placeService = CirclePlaceService(address = CircleAddress("Рублёвское шоссе, д. 24, к. 3")),
        slots = listOf(
            CircleSlot(
                slotId = "2",
                serviceClass = CircleServiceClass(
                    serviceClassName = "Группа 1. 9Т",
                    teacher = "Хасянов Дамир Рауфович",
                    learnSchedule = listOf(CircleLearnSchedule("чт: 15:30 - 16:15"))
                )
            )
        )
    )
)

@Preview
@Composable
fun CirclesLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.background) {
            CirclesContent(
                aeGroups = listOf(
                    AeGroupItem(
                        id = 104218L,
                        name = "Робототехника (профиль)",
                        organizationName = "ГБОУ Школа № 1584",
                        scheduleText = "ср 16:00 - 17:30"
                    )
                ),
                searchResults = previewSampleCircles,
                isSearching = false,
                searchError = null,
                onRefresh = {},
                onSearch = {}
            )
        }
    }
}

@Preview
@Composable
fun CirclesDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.background) {
            CirclesContent(
                aeGroups = listOf(
                    AeGroupItem(
                        id = 104218L,
                        name = "Робототехника (профиль)",
                        organizationName = "ГБОУ Школа № 1584",
                        scheduleText = "ср 16:00 - 17:30"
                    )
                ),
                searchResults = previewSampleCircles,
                isSearching = false,
                searchError = null,
                onRefresh = {},
                onSearch = {}
            )
        }
    }
}
