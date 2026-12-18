package ru.mesh.expressive.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.FilledTonalButton
import ru.mesh.expressive.ui.components.FilledTonalIconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.data.model.PrivacyMaskCategory
import ru.mesh.expressive.data.remote.StudentCardDTO
import ru.mesh.expressive.data.remote.StudentCardQrDTO
import ru.mesh.expressive.data.remote.StudentCardSchoolDTO
import ru.mesh.expressive.ui.components.ExpressiveEmptyState
import ru.mesh.expressive.ui.components.ExpressivePullToRefreshBox
import ru.mesh.expressive.ui.components.M3CircularWavyLoader
import ru.mesh.expressive.ui.components.privacyCategoryBlur
import ru.mesh.expressive.ui.platform.decodeImageBitmap
import ru.mesh.expressive.ui.platform.openExternalUrl
import ru.mesh.expressive.ui.platform.showPlatformToast
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Composable
fun StudentCardScreen(
    viewModel: MeshMainViewModel,
    modifier: Modifier = Modifier
) {
    val card by viewModel.collegeStudentCard.collectAsState()
    val qr by viewModel.collegeStudentCardQr.collectAsState()
    val isLoading by viewModel.isCollegeStudentCardLoading.collectAsState()
    val isNotFound by viewModel.collegeStudentCardNotFound.collectAsState()
    val error by viewModel.collegeStudentCardError.collectAsState()
    var isManualRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (card == null && !isNotFound && !isLoading) {
            viewModel.loadCollegeStudentCard(forceRefresh = true)
        }
        if (qr == null) {
            viewModel.refreshCollegeStudentCardQr()
        }
    }

    StudentCardContent(
        card = card,
        qr = qr,
        isLoading = isLoading,
        isManualRefreshing = isManualRefreshing,
        isNotFound = isNotFound,
        error = error,
        onRefresh = {
            if (!isManualRefreshing) {
                scope.launch {
                    isManualRefreshing = true
                    try {
                        withTimeoutOrNull(8000L) {
                            viewModel.loadCollegeStudentCard(forceRefresh = true)
                            viewModel.refreshCollegeStudentCardQr()
                        }
                    } finally {
                        isManualRefreshing = false
                    }
                }
            }
        },
        onRefreshQr = { viewModel.refreshCollegeStudentCardQr() },
        modifier = modifier
    )
}

@Composable
fun StudentCardContent(
    card: StudentCardDTO?,
    qr: StudentCardQrDTO?,
    isLoading: Boolean,
    isManualRefreshing: Boolean,
    isNotFound: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onRefreshQr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current

    ExpressivePullToRefreshBox(
        isRefreshing = isManualRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        when {
            isLoading && card == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        M3CircularWavyLoader(
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Загрузка студенческого билета...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            isNotFound && card == null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 110.dp)
                ) {
                    item {
                        ExpressiveEmptyState(
                            icon = Icons.Rounded.Badge,
                            title = "Студенческий билет не найден",
                            subtitle = "Актуальный студенческий билет видят только действующие учащиеся"
                        )
                    }
                }
            }
            error != null && card == null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 110.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ExpressiveEmptyState(
                                icon = Icons.Rounded.CloudOff,
                                title = "Не удалось загрузить билет",
                                subtitle = error
                            )
                            Button(
                                onClick = onRefresh,
                                shape = PillShape
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Повторить")
                            }
                        }
                    }
                }
            }
            card != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 116.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        StudentCardHero(card = card)
                    }
                    item {
                        StudentCardQrSection(
                            qr = qr,
                            onRefreshQr = onRefreshQr,
                            onOpenVerifyUrl = { url ->
                                runCatching {
                                    openExternalUrl(url)
                                }
                            },
                            onCopyVerifyUrl = { url ->
                                clipboardManager.setText(AnnotatedString(url))
                                showPlatformToast("Ссылка проверки скопирована")
                            }
                        )
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "При предъявлении электронного студенческого билета может потребоваться удостоверение личности",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 110.dp)
                ) {
                    item {
                        ExpressiveEmptyState(
                            icon = Icons.Rounded.Badge,
                            title = "Нет данных студенческого",
                            subtitle = "Потяните вниз для обновления информации"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentCardHero(card: StudentCardDTO) {
    val fullName = remember(card) {
        listOfNotNull(
            card.lastName?.trim()?.takeIf { it.isNotBlank() },
            card.firstName?.trim()?.takeIf { it.isNotBlank() },
            card.middleName?.trim()?.takeIf { it.isNotBlank() }
        ).joinToString(" ")
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Badge,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = card.educationFormName?.takeIf { it.isNotBlank() } ?: "Студенческий билет",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                card.classLevelName?.takeIf { it.isNotBlank() }?.let { course ->
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.privacyCategoryBlur(
                            category = PrivacyMaskCategory.SCHOOL,
                            shape = PillShape,
                            blurRadius = 9.dp
                        )
                    ) {
                        Text(
                            text = course,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = fullName.ifBlank { "Студент" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.privacyCategoryBlur(
                        category = PrivacyMaskCategory.NAME,
                        shape = RoundedCornerShape(8.dp),
                        blurRadius = 11.dp
                    )
                )
                if (!card.studentCardNumber.isNullOrBlank()) {
                    Text(
                        text = "Билет №\u00A0${card.studentCardNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.privacyCategoryBlur(
                            category = PrivacyMaskCategory.SCHOOL,
                            shape = RoundedCornerShape(6.dp),
                            blurRadius = 9.dp
                        )
                    )
                }
            }

            if (!card.professionSpecialtyName.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = card.educationLevelName?.takeIf { it.isNotBlank() } ?: "Специальность",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = card.professionSpecialtyName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.privacyCategoryBlur(
                                category = PrivacyMaskCategory.SCHOOL,
                                shape = RoundedCornerShape(6.dp),
                                blurRadius = 9.dp
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudentCardMetaTile(
                    label = "Выдан",
                    value = formatStudentDate(card.studentCardIssueDate),
                    modifier = Modifier.weight(1f)
                )
                StudentCardMetaTile(
                    label = "Действует до",
                    value = formatStudentDate(card.studentCardValidUntil),
                    modifier = Modifier.weight(1f)
                )
            }

            val orderText = buildString {
                if (!card.enrollmentOrderNumber.isNullOrBlank()) {
                    append("№\u00A0${card.enrollmentOrderNumber}")
                }
                val orderDate = formatStudentDate(card.enrollmentOrderDate)
                if (orderDate != "—") {
                    if (isNotEmpty()) append(" от ")
                    append(orderDate)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!card.school?.name.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Образовательная организация",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = card.school!!.name!!,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.privacyCategoryBlur(
                                    category = PrivacyMaskCategory.SCHOOL,
                                    shape = RoundedCornerShape(6.dp),
                                    blurRadius = 9.dp
                                )
                            )
                            if (!card.school.founderName.isNullOrBlank()) {
                                Text(
                                    text = card.school.founderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (orderText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = if (card.school?.name.isNullOrBlank()) 16.dp else 6.dp,
                            topEnd = if (card.school?.name.isNullOrBlank()) 16.dp else 6.dp,
                            bottomStart = 16.dp,
                            bottomEnd = 16.dp
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Приказ о зачислении",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = orderText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentCardMetaTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun StudentCardQrSection(
    qr: StudentCardQrDTO?,
    onRefreshQr: () -> Unit,
    onOpenVerifyUrl: (String) -> Unit,
    onCopyVerifyUrl: (String) -> Unit
) {
    val bitmap = remember(qr?.qrCode) { decodeQrBitmap(qr?.qrCode) }
    var remainingSeconds by remember(qr?.expiresAt, qr?.ttlSeconds) {
        mutableIntStateOf(computeRemainingSeconds(qr?.expiresAt, qr?.ttlSeconds))
    }

    LaunchedEffect(qr?.expiresAt, qr?.ttlSeconds) {
        remainingSeconds = computeRemainingSeconds(qr?.expiresAt, qr?.ttlSeconds)
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds = computeRemainingSeconds(qr?.expiresAt, qr?.ttlSeconds)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)),
        shape = ExpressiveCardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "QR-код для проверки",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            qr == null -> "Генерация кода..."
                            remainingSeconds > 0 -> "Действителен ещё ${formatCountdown(remainingSeconds)}"
                            else -> "Срок действия кода истёк"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (remainingSeconds > 0 || qr == null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }

                FilledTonalIconButton(
                    onClick = onRefreshQr,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Обновить QR-код",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedContent(
                targetState = bitmap,
                transitionSpec = {
                    fadeIn(spring(dampingRatio = 1.0f, stiffness = 1600f)) togetherWith
                        fadeOut(spring(dampingRatio = 1.0f, stiffness = 1600f))
                },
                label = "qr_bitmap"
            ) { img ->
                if (img != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    ) {
                        Image(
                            bitmap = img,
                            contentDescription = "QR-код студенческого билета",
                            modifier = Modifier
                                .size(216.dp)
                                .padding(14.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(216.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(20.dp)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(56.dp)
                                )
                                Text(
                                    text = if (qr == null) "Нажмите обновить для генерации QR-кода" else "QR-ссылка готова",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            if (remainingSeconds <= 0 && qr != null) {
                Button(
                    onClick = onRefreshQr,
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Обновить QR-код")
                }
            }

            val verifyUrl = qr?.qrUrl?.takeIf { it.isNotBlank() }
            if (verifyUrl != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onCopyVerifyUrl(verifyUrl) },
                        shape = PillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ссылка", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onOpenVerifyUrl(verifyUrl) },
                        shape = PillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Проверить", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalEncodingApi::class)
private fun decodeQrBitmap(rawBase64: String?): ImageBitmap? {
    if (rawBase64.isNullOrBlank()) return null
    return try {
        val cleaned = rawBase64.substringAfter("base64,", rawBase64).trim()
        val bytes = Base64.Default.decode(cleaned)
        decodeImageBitmap(bytes)
    } catch (_: Exception) {
        null
    }
}

private fun computeRemainingSeconds(expiresAt: String?, ttlSeconds: Int?): Int {
    if (!expiresAt.isNullOrBlank()) {
        val expEpoch = runCatching { Instant.parse(expiresAt).epochSeconds }.getOrNull()
        if (expEpoch != null) {
            return (expEpoch - Clock.System.now().epochSeconds).toInt().coerceAtLeast(0)
        }
    }
    return (ttlSeconds ?: 0).coerceAtLeast(0)
}

private fun formatCountdown(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

private fun formatStudentDate(raw: String?): String {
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

private fun previewStudentCard() = StudentCardDTO(
    lastName = "Соколов",
    firstName = "Николай",
    middleName = "Михайлович",
    studentCardNumber = "49003712",
    studentCardIssueDate = "2025-08-25",
    studentCardValidUntil = "2027-07-30",
    educationFormName = "Очное",
    educationLevelName = "Среднее профессиональное образование",
    classLevelName = "2 курс",
    professionSpecialtyName = "Сетевое и системное администрирование",
    enrollmentOrderNumber = "47/од",
    enrollmentOrderDate = "2024-08-25",
    school = StudentCardSchoolDTO(
        name = "ГБПОУ Колледж связи и информационных технологий",
        founderName = "Департамент образования и науки города Москвы"
    )
)

@Preview
@Composable
fun StudentCardDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.surface) {
            StudentCardContent(
                card = previewStudentCard(),
                qr = StudentCardQrDTO(
                    qrUrl = "https://school.mos.ru/profeducation/family/web/v1/student-card/verify?token=demo",
                    ttlSeconds = 275
                ),
                isLoading = false,
                isManualRefreshing = false,
                isNotFound = false,
                error = null,
                onRefresh = {},
                onRefreshQr = {}
            )
        }
    }
}

@Preview
@Composable
fun StudentCardLightPreview() {
    MeshExpressiveTheme(darkTheme = false, accentId = "MONOCHROME") {
        Surface(color = MaterialTheme.colorScheme.surface) {
            StudentCardContent(
                card = previewStudentCard(),
                qr = StudentCardQrDTO(
                    qrUrl = "https://school.mos.ru/profeducation/family/web/v1/student-card/verify?token=demo",
                    ttlSeconds = 275
                ),
                isLoading = false,
                isManualRefreshing = false,
                isNotFound = false,
                error = null,
                onRefresh = {},
                onRefreshQr = {}
            )
        }
    }
}
