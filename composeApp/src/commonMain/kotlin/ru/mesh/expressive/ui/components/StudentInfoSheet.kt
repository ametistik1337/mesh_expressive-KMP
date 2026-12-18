package ru.mesh.expressive.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.local.TokenUtils
import ru.mesh.expressive.data.model.PrivacyMaskCategory
import ru.mesh.expressive.data.model.StudentPersonData
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.formatGenderLabel
import ru.mesh.expressive.data.model.formatPersonDate
import ru.mesh.expressive.data.model.formatSnils
import ru.mesh.expressive.data.model.parseStudentPersonData
import ru.mesh.expressive.data.remote.MeshExtendedNetworkClient
import ru.mesh.expressive.data.remote.RegionRegistry
import ru.mesh.expressive.ui.platform.showPlatformToast
import ru.mesh.expressive.ui.theme.ExpressiveBottomSheetShape
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape
import ru.mesh.expressive.util.ProfileNameFormatter

private data class StudentInfoRowData(
    val label: String,
    val value: String,
    val subtitle: String = "",
    val copyValue: String = value,
    val toastLabel: String = label,
    val isMonospace: Boolean = false,
    val isVerified: Boolean = false,
    val privacyCategory: PrivacyMaskCategory = PrivacyMaskCategory.NAME
)

private sealed interface StudentPersonDataState {
    data object Idle : StudentPersonDataState
    data object Loading : StudentPersonDataState
    data object UnsupportedRegion : StudentPersonDataState
    data class Loaded(val data: StudentPersonData) : StudentPersonDataState
    data class Error(val message: String) : StudentPersonDataState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentInfoSheet(
    profile: StudentProfile,
    sessionManager: SessionManager,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var refreshKey by remember { mutableIntStateOf(0) }
    var state by remember(profile.contingentGuid) {
        mutableStateOf<StudentPersonDataState>(StudentPersonDataState.Idle)
    }

    LaunchedEffect(profile.contingentGuid, refreshKey) {
        val region = RegionRegistry.currentRegion
        if (region.isGosuslugiProvider) {
            state = StudentPersonDataState.UnsupportedRegion
            return@LaunchedEffect
        }
        state = StudentPersonDataState.Loading
        state = fetchStudentPersonData(sessionManager = sessionManager, profile = profile)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = ExpressiveBottomSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        StudentInfoSheetContent(
            profile = profile,
            state = state,
            onRefresh = { refreshKey += 1 },
            onDismiss = onDismiss
        )
    }
}

private suspend fun fetchStudentPersonData(
    sessionManager: SessionManager,
    profile: StudentProfile
): StudentPersonDataState = withContext(Dispatchers.IO) {
    val rawToken = TokenUtils.normalizeRawToken(sessionManager.authToken)
    if (rawToken.isBlank()) {
        return@withContext StudentPersonDataState.Error("Нет активной сессии для загрузки данных")
    }
    val personGuid = profile.contingentGuid.trim()
        .ifBlank { TokenUtils.extractPersonGuid(rawToken).orEmpty() }
    if (personGuid.isBlank()) {
        return@withContext StudentPersonDataState.Error("Не найден идентификатор персоны")
    }
    val region = RegionRegistry.currentRegion
    try {
        val response = MeshExtendedNetworkClient.additionalServicesApi.getPersonData(
            token = "Bearer $rawToken",
            personId = personGuid,
            subsystem = region.mesSubsystem
        )
        when {
            response.isSuccessful -> {
                val parsed = parseStudentPersonData(response.body())
                if (parsed != null) {
                    StudentPersonDataState.Loaded(parsed)
                } else {
                    StudentPersonDataState.Error("Сервер вернул пустой ответ")
                }
            }
            response.code() == 401 -> StudentPersonDataState.Error("Сессия истекла — обновите вход")
            response.code() == 403 -> StudentPersonDataState.Error("Нет доступа к персональным данным")
            response.code() == 404 -> StudentPersonDataState.Error("Данные персоны не найдены")
            else -> StudentPersonDataState.Error("Ошибка загрузки (HTTP ${response.code()})")
        }
    } catch (_: Exception) {
        StudentPersonDataState.Error("Не удалось подключиться к серверу")
    }
}

@Composable
private fun StudentInfoSheetContent(
    profile: StudentProfile,
    state: StudentPersonDataState,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val personData = (state as? StudentPersonDataState.Loaded)?.data
    val display = ProfileNameFormatter.resolve(profile)

    val copyToClipboard: (String, String) -> Unit = { value, label ->
        clipboard.setText(AnnotatedString(value))
        showPlatformToast("$label скопирован")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .privacyCategoryBlur(
                        category = PrivacyMaskCategory.NAME,
                        shape = CircleShape,
                        blurRadius = 9.dp
                    )
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)),
                contentAlignment = Alignment.Center
            ) {
                if (!profile.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = profile.avatarUrl,
                        contentDescription = "Аватар",
                        modifier = Modifier.size(48.dp),
                        contentScale = ContentScale.Crop
                    )
                } else if (display.initials.isNotBlank()) {
                    Text(
                        text = display.initials,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Данные ученика",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOf(profile.className, profile.schoolName)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.privacyCategoryBlur(
                            category = PrivacyMaskCategory.SCHOOL,
                            shape = RoundedCornerShape(6.dp),
                            blurRadius = 8.dp
                        )
                    )
                }
            }

            if (state !is StudentPersonDataState.UnsupportedRegion) {
                FilledTonalIconButton(
                    onClick = onRefresh,
                    enabled = state !is StudentPersonDataState.Loading,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Обновить",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            FilledTonalIconButton(
                onClick = onDismiss,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Loading / Error / Info banner
        when (state) {
            is StudentPersonDataState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        M3CircularWavyLoader(
                            color = MaterialTheme.colorScheme.primary,
                            size = 24.dp
                        )
                        Text(
                            text = "Загрузка данных из МЭШ...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            is StudentPersonDataState.Error -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = onRefresh,
                            shape = PillShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Повтор", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            is StudentPersonDataState.UnsupportedRegion -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Для входа через Госуслуги доступны только базовые сведения профиля.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
            else -> Unit
        }

        // Section 1: Основное
        val mainRows = buildList {
            val fullName = personData?.fullName?.ifBlank { null }
                ?: listOf(profile.lastName, profile.firstName, profile.middleName)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
            if (fullName.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "ФИО",
                        value = fullName,
                        toastLabel = "ФИО",
                        privacyCategory = PrivacyMaskCategory.NAME
                    )
                )
            }
            val snilsFormatted = formatSnils(personData?.snils)
            if (snilsFormatted.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "СНИЛС",
                        value = snilsFormatted,
                        copyValue = snilsFormatted,
                        toastLabel = "СНИЛС",
                        isMonospace = true,
                        privacyCategory = PrivacyMaskCategory.NAME
                    )
                )
            }
            val birthDate = formatPersonDate(personData?.birthDate)
            if (birthDate.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "Дата рождения",
                        value = birthDate,
                        toastLabel = "Дата рождения",
                        isMonospace = true,
                        privacyCategory = PrivacyMaskCategory.NAME
                    )
                )
            }
            val gender = formatGenderLabel(personData?.genderId)
            if (gender.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "Пол",
                        value = gender,
                        copyValue = "",
                        privacyCategory = PrivacyMaskCategory.NAME
                    )
                )
            }
            if (!personData?.citizenship.isNullOrBlank()) {
                add(
                    StudentInfoRowData(
                        label = "Гражданство",
                        value = personData!!.citizenship,
                        copyValue = "",
                        privacyCategory = PrivacyMaskCategory.NAME
                    )
                )
            }
        }
        if (mainRows.isNotEmpty()) {
            StudentInfoSection(
                title = "Основное",
                icon = Icons.Rounded.Badge,
                rows = mainRows,
                onCopy = copyToClipboard
            )
        }

        // Section 2: Контакты
        val contactRows = personData?.contacts.orEmpty().map { contact ->
            val label = contact.typeName.ifBlank { "Контакт" }
            StudentInfoRowData(
                label = label,
                value = contact.value,
                toastLabel = label,
                isVerified = contact.isValidated,
                privacyCategory = PrivacyMaskCategory.NAME
            )
        }
        if (contactRows.isNotEmpty()) {
            StudentInfoSection(
                title = "Контакты",
                icon = Icons.Rounded.Phone,
                rows = contactRows,
                onCopy = copyToClipboard
            )
        }

        // Section 3: Документы
        val documentRows = personData?.documents.orEmpty().map { doc ->
            val label = doc.typeName.ifBlank { "Документ" }
            val meta = buildList {
                val issued = formatPersonDate(doc.issued)
                if (issued.isNotBlank()) add("выдан $issued")
                if (doc.issuer.isNotBlank()) add(doc.issuer)
                if (doc.subdivisionCode.isNotBlank()) add("код ${doc.subdivisionCode}")
                val exp = formatPersonDate(doc.expiration)
                if (exp.isNotBlank()) add("до $exp")
            }.joinToString(" • ")
            StudentInfoRowData(
                label = label,
                value = doc.formattedNumber,
                subtitle = meta,
                toastLabel = "Номер документа",
                isMonospace = true,
                isVerified = doc.isValidated,
                privacyCategory = PrivacyMaskCategory.NAME
            )
        }
        if (documentRows.isNotEmpty()) {
            StudentInfoSection(
                title = "Документы",
                icon = Icons.Rounded.Description,
                rows = documentRows,
                onCopy = copyToClipboard
            )
        }

        // Section 4: Адреса
        val addressRows = personData?.addresses.orEmpty().map { addr ->
            val label = addr.typeName.ifBlank { "Адрес" }
            StudentInfoRowData(
                label = label,
                value = addr.address,
                toastLabel = "Адрес",
                privacyCategory = PrivacyMaskCategory.NAME
            )
        }
        if (addressRows.isNotEmpty()) {
            StudentInfoSection(
                title = "Адреса",
                icon = Icons.Rounded.Home,
                rows = addressRows,
                onCopy = copyToClipboard
            )
        }

        // Section 5: Обучение
        val eduRows = buildList {
            if (profile.className.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "Класс / группа",
                        value = profile.className,
                        copyValue = "",
                        privacyCategory = PrivacyMaskCategory.SCHOOL
                    )
                )
            }
            if (profile.schoolName.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "Организация",
                        value = profile.schoolName,
                        copyValue = "",
                        privacyCategory = PrivacyMaskCategory.SCHOOL
                    )
                )
            }
            if (profile.professionSpecialtyName.isNotBlank()) {
                val specValue = if (profile.professionSpecialtyCode.isNotBlank()) {
                    "${profile.professionSpecialtyCode} ${profile.professionSpecialtyName}"
                } else {
                    profile.professionSpecialtyName
                }
                add(
                    StudentInfoRowData(
                        label = "Специальность",
                        value = specValue,
                        copyValue = "",
                        privacyCategory = PrivacyMaskCategory.SCHOOL
                    )
                )
            }
            if (profile.gradeBookNumber.isNotBlank()) {
                val meta = formatPersonDate(profile.gradeBookDate).takeIf { it.isNotBlank() }?.let { "от $it" }.orEmpty()
                add(
                    StudentInfoRowData(
                        label = "Зачётная книжка",
                        value = profile.gradeBookNumber,
                        subtitle = meta,
                        toastLabel = "Номер зачётки",
                        isMonospace = true,
                        privacyCategory = PrivacyMaskCategory.SCHOOL
                    )
                )
            }
            val primaryEdu = personData?.education.orEmpty()
                .distinctBy { listOf(it.className, it.educationForm, it.financingType, it.serviceType) }
                .firstOrNull { edu ->
                    edu.className.isNotBlank() &&
                        (profile.className.isBlank() || edu.className.equals(profile.className, ignoreCase = true))
                }
                ?: personData?.education.orEmpty().firstOrNull {
                    it.educationForm.isNotBlank() || it.financingType.isNotBlank()
                }
            if (primaryEdu != null) {
                val details = listOf(primaryEdu.educationForm, primaryEdu.financingType)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                if (details.isNotBlank()) {
                    add(
                        StudentInfoRowData(
                            label = "Форма обучения",
                            value = details,
                            copyValue = "",
                            privacyCategory = PrivacyMaskCategory.SCHOOL
                        )
                    )
                }
            }
        }
        if (eduRows.isNotEmpty()) {
            StudentInfoSection(
                title = "Обучение",
                icon = Icons.Rounded.School,
                rows = eduRows,
                onCopy = copyToClipboard
            )
        }

        // Section 6: Представители
        val agentRows = personData?.agents.orEmpty().map { agent ->
            StudentInfoRowData(
                label = agent.roleName.ifBlank { "Представитель" },
                value = agent.fullName,
                copyValue = "",
                privacyCategory = PrivacyMaskCategory.NAME
            )
        }
        if (agentRows.isNotEmpty()) {
            StudentInfoSection(
                title = "Представители",
                icon = Icons.Rounded.Person,
                rows = agentRows,
                onCopy = copyToClipboard
            )
        }

        // Section 7: Идентификаторы
        val idRows = buildList {
            if (profile.classUnitId > 0L) {
                add(
                    StudentInfoRowData(
                        label = "Class Unit ID",
                        value = profile.classUnitId.toString(),
                        toastLabel = "Class Unit ID",
                        isMonospace = true,
                        privacyCategory = PrivacyMaskCategory.SCHOOL
                    )
                )
            }
            if (profile.classUid.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "Class UID",
                        value = profile.classUid,
                        toastLabel = "Class UID",
                        isMonospace = true,
                        privacyCategory = PrivacyMaskCategory.SCHOOL
                    )
                )
            }
            val personGuid = personData?.personId?.ifBlank { null } ?: profile.contingentGuid
            if (personGuid.isNotBlank()) {
                add(
                    StudentInfoRowData(
                        label = "Contingent GUID",
                        value = personGuid,
                        toastLabel = "Contingent GUID",
                        isMonospace = true,
                        privacyCategory = PrivacyMaskCategory.NAME
                    )
                )
            }
        }
        if (idRows.isNotEmpty()) {
            StudentInfoSection(
                title = "Идентификаторы",
                icon = Icons.Rounded.Badge,
                rows = idRows,
                onCopy = copyToClipboard
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Button(
            onClick = onDismiss,
            shape = PillShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = "Закрыть",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun StudentInfoSection(
    title: String,
    icon: ImageVector,
    rows: List<StudentInfoRowData>,
    onCopy: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { index, row ->
                val shape = expressiveSheetSegmentShape(index = index, count = rows.size)
                val copyable = row.copyValue.isNotBlank()
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .then(
                            if (copyable) {
                                Modifier.clickable { onCopy(row.copyValue, row.toastLabel) }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (row.isVerified) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = "Подтверждено",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            Text(
                                text = row.value,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = if (row.isMonospace) FontFamily.Monospace else FontFamily.Default,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.privacyCategoryBlur(
                                    category = row.privacyCategory,
                                    shape = RoundedCornerShape(6.dp),
                                    blurRadius = 9.dp
                                )
                            )
                            if (row.subtitle.isNotBlank()) {
                                Text(
                                    text = row.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.privacyCategoryBlur(
                                        category = row.privacyCategory,
                                        shape = RoundedCornerShape(6.dp),
                                        blurRadius = 8.dp
                                    )
                                )
                            }
                        }

                        if (copyable) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Скопировать",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
