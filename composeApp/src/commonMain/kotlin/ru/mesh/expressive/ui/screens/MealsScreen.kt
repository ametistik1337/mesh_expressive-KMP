package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.PlatformModalBottomSheet
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.FilledTonalButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.mesh.expressive.ui.platform.formatDecimal
import ru.mesh.expressive.ui.platform.showPlatformToast
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealsScreen(viewModel: MeshMainViewModel) {
    val meals by viewModel.mealsBalance.collectAsState()
    val uriHandler = LocalUriHandler.current
    val clipboardManager = LocalClipboardManager.current
    var showTodayMenuSheet by remember { mutableStateOf(false) }
    val todayStr = remember {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
    }
    val menuList = meals.menuItems.orEmpty()
    val todayMenu = remember(menuList, todayStr) {
        menuList.filter { it.date.isBlank() || it.date == todayStr }.ifEmpty { menuList }
    }
    LaunchedEffect(Unit) {
        viewModel.refreshMealsMenu()
    }
    val copyCardId = {
        if (meals.cardId.isNotBlank()) {
            clipboardManager.setText(AnnotatedString(meals.cardId))
            showPlatformToast("Лицевой счёт скопирован")
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
    ) {
        // Hero Moskvionok Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveHeroShape,
                colors = CardDefaults.cardColors(
                    containerColor = MoskvionokBlueContainer
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Карта «Москвёнок»",
                                style = MaterialTheme.typography.labelLarge,
                                color = MoskvionokBlue
                            )
                            Text(
                                text = "${formatDecimal(meals.clientBalanceRub, 2)} ₽",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF01579B)
                            )
                        }

                        Icon(
                            imageVector = Icons.Rounded.CreditCard,
                            contentDescription = null,
                            tint = MoskvionokBlue,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = meals.cardId.isNotBlank()) { copyCardId() }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Лицевой счет: ${meals.cardId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF0277BD)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Копировать лицевой счёт",
                                tint = Color(0xFF0277BD),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Лимит: ${if (meals.dailyLimitRub != null && meals.dailyLimitRub!! > 0) "${meals.dailyLimitRub!!.toInt()} ₽/день" else "Не установлен"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0277BD)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            uriHandler.openUri("https://moskvenok.mos.ru/payment/")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MoskvionokBlue
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Пополнить через MosPay (СБП)")
                    }
                }
            }
        }

        // Canteen Status Section
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Restaurant,
                            contentDescription = null,
                            tint = if (meals.hotMealSubscribed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Горячее школьное питание",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (meals.hotMealSubscribed) "Комплексный обед подключен" else "Комплексный обед не подключен",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (meals.hotMealSubscribed) ScoreGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = PillShape,
                        color = if (meals.hotMealSubscribed) ScoreGreenContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (meals.hotMealSubscribed) "Активно" else "Не активно",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (meals.hotMealSubscribed) ScoreGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Заказанные обеды (предзаказы)
        val preorders = meals.preorders.orEmpty()
        if (preorders.isNotEmpty()) {
            item {
                Text(
                    text = "Заказанные обеды",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(preorders, key = { "${it.id}_${it.date}_${it.title}" }) { preorder ->
                val dateFmt = if (preorder.date.length >= 10) {
                    "${preorder.date.substring(8, 10)}.${preorder.date.substring(5, 7)}"
                } else {
                    preorder.date
                }
                val statusLabel = when (preorder.status) {
                    1 -> "Собран"
                    2 -> "Загружен"
                    3 -> "Выдан"
                    else -> "Заказан"
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (dateFmt.isNotBlank()) "$dateFmt • ${preorder.title}" else preorder.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = if (preorder.priceRub > 0.0) {
                                        "$statusLabel • ${preorder.priceRub.toInt()} ₽"
                                    } else {
                                        statusLabel
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        if (preorder.dishes.isNotEmpty()) {
                            Text(
                                text = preorder.dishes.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Кнопка меню питания на сегодня
        item {
            FilledTonalButton(
                onClick = { showTodayMenuSheet = true },
                modifier = Modifier.fillMaxWidth(),
                shape = PillShape,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestaurantMenu,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (todayMenu.isNotEmpty()) {
                        "Меню столовой на сегодня (${todayMenu.size})"
                    } else {
                        "Меню столовой на сегодня"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Transactions History
        item {
            Text(
                text = "История питания и покупок",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (meals.transactions.isEmpty()) {
            item {
                ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                    title = "Здесь ничего нет",
                    subtitle = "История покупок и операций пуста",
                    icon = Icons.Rounded.Restaurant
                )
            }
        } else {
            items(meals.transactions) { tx ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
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
                            Text(
                                text = tx.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (tx.items.size > 1 || (tx.items.size == 1 && tx.items.first().amount > 1)) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    tx.items.forEach { item ->
                                        val qtyPrefix = if (item.amount > 1) "${item.amount} × " else ""
                                        val unitPrice = item.priceRub?.takeIf { it > 0.0 }?.let { p ->
                                            val totalItem = p * item.amount.coerceAtLeast(1)
                                            if (item.amount > 1) {
                                                " (${formatDecimal(p, 2)} ₽/шт · ${formatDecimal(totalItem, 2)} ₽)"
                                            } else {
                                                " (${formatDecimal(p, 2)} ₽)"
                                            }
                                        }.orEmpty()
                                        Text(
                                            text = "$qtyPrefix${item.name}$unitPrice",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = tx.timestamp,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = when {
                                tx.isPreferential || tx.amountRub <= 0.0 -> "Льгота"
                                tx.isDebit -> "-${formatDecimal(tx.amountRub, 2)} ₽"
                                else -> "+${formatDecimal(tx.amountRub, 2)} ₽"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (tx.isPreferential || tx.amountRub <= 0.0 || !tx.isDebit) ScoreGreen else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    if (showTodayMenuSheet) {
        PlatformModalBottomSheet(
            onDismissRequest = { showTodayMenuSheet = false },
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
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.RestaurantMenu,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Меню столовой на сегодня",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Комплексные обеды и буфет",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (todayMenu.isEmpty()) {
                    ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                        title = "Меню не найдено",
                        subtitle = "На сегодня столовая ещё не опубликовала меню",
                        icon = Icons.Rounded.Restaurant
                    )
                } else {
                    var menuFilter by remember { mutableStateOf("ALL") }
                    var menuQuery by remember { mutableStateOf("") }
                    val hasBuffet = remember(todayMenu) {
                        todayMenu.any { it.category.equals("Буфет", ignoreCase = true) }
                    }
                    val hasCanteen = remember(todayMenu) {
                        todayMenu.any { !it.category.equals("Буфет", ignoreCase = true) }
                    }

                    if (hasBuffet && hasCanteen) {
                        ru.mesh.expressive.ui.components.M3ConnectedButtonGroup(
                            items = listOf("ALL", "CANTEEN", "BUFFET"),
                            selectedItem = menuFilter,
                            onItemSelected = { menuFilter = it },
                            label = {
                                when (it) {
                                    "CANTEEN" -> "Столовая"
                                    "BUFFET" -> "Буфет"
                                    else -> "Всё"
                                }
                            },
                            scrollable = false
                        )
                    }

                    val totalDishes = remember(todayMenu) { todayMenu.sumOf { it.dishes.size } }
                    if (totalDishes > 15) {
                        OutlinedTextField(
                            value = menuQuery,
                            onValueChange = { menuQuery = it },
                            placeholder = { Text("Поиск по блюдам и напиткам") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val q = menuQuery.trim()
                    val filteredMenu = remember(todayMenu, menuFilter, q) {
                        todayMenu.mapNotNull { item ->
                            val isBuffet = item.category.equals("Буфет", ignoreCase = true)
                            val matchesFilter = when (menuFilter) {
                                "CANTEEN" -> !isBuffet
                                "BUFFET" -> isBuffet
                                else -> true
                            }
                            if (!matchesFilter) return@mapNotNull null
                            if (q.isBlank()) {
                                item
                            } else {
                                val titleMatch = item.title.contains(q, ignoreCase = true) ||
                                    item.category.contains(q, ignoreCase = true)
                                val matchedDishes = item.dishes.filter { it.contains(q, ignoreCase = true) }
                                when {
                                    matchedDishes.isNotEmpty() -> item.copy(dishes = matchedDishes)
                                    titleMatch -> item
                                    else -> null
                                }
                            }
                        }
                    }

                    if (filteredMenu.isEmpty()) {
                        ru.mesh.expressive.ui.components.ExpressiveEmptyState(
                            title = "Ничего не найдено",
                            subtitle = "Попробуйте изменить фильтр или запрос",
                            icon = Icons.Rounded.Search
                        )
                    } else {
                        filteredMenu.forEach { menu ->
                            val isLargeList = menu.dishes.size > 8 && q.isBlank()
                            var expanded by remember(menu.category, menu.title, q) {
                                mutableStateOf(!isLargeList)
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (menu.dishes.size > 8) {
                                            Modifier.clickable { expanded = !expanded }
                                        } else {
                                            Modifier
                                        }
                                    ),
                                shape = ExpressiveCardShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = PillShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = if (menu.dishes.size > 8) "${menu.category} · ${menu.dishes.size}" else menu.category,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            menu.priceRub?.let { price ->
                                                Text(
                                                    text = "${formatDecimal(price, 0)} ₽",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (menu.dishes.size > 8) {
                                                Icon(
                                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    if (menu.title.isNotBlank() && !menu.title.equals(menu.category, ignoreCase = true)) {
                                        Text(
                                            text = menu.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (expanded && menu.dishes.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            menu.dishes.forEach { dish ->
                                                Text(
                                                    text = "• $dish",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    } else if (!expanded && menu.dishes.isNotEmpty()) {
                                        Text(
                                            text = "Нажмите, чтобы показать ${menu.dishes.size} поз.",
                                            style = MaterialTheme.typography.bodySmall,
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
    }
}
