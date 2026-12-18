package ru.mesh.expressive.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Refresh
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import ru.mesh.expressive.ui.components.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import ru.mesh.expressive.ui.platform.QrCodeCanvas
import ru.mesh.expressive.ui.viewmodel.MainTab
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

@Composable
fun MoskvenokScreen(viewModel: MeshMainViewModel) {
    val state by viewModel.moskvenokState.collectAsState()
    val canUseCard by viewModel.cookieSessionLogin.collectAsState()
    val snapshot = state.snapshot
    val error = state.error
    val payload = snapshot.barcodePayload
    var remainingMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(canUseCard) {
        if (canUseCard) viewModel.loadMoskvenok()
    }

    LaunchedEffect(payload, snapshot.validTimeMs) {
        val total = snapshot.validTimeMs
        if (total <= 0L || payload.isNullOrBlank()) {
            remainingMs = 0L
            return@LaunchedEffect
        }
        val startedAt = Clock.System.now().toEpochMilliseconds()
        while (true) {
            val left = (total - (Clock.System.now().toEpochMilliseconds() - startedAt)).coerceAtLeast(0L)
            remainingMs = left
            if (left <= 0L) break
            delay(250L)
        }
    }

    val expired = snapshot.validTimeMs > 0L && remainingMs <= 0L

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = ru.mesh.expressive.ui.platform.platformContentBottomPadding())
    ) {
        item {
            MoskvenokHeaderCard()
        }

        when {
            !canUseCard -> item {
                MoskvenokCookieOnlyCard(
                    onOpenAuth = { viewModel.openQrAuth() }
                )
            }

            state.isLoading && !snapshot.enabled && !snapshot.processing -> item {
                MoskvenokLoadingCard()
            }

            snapshot.processing -> item {
                LaunchedEffect(snapshot.processing) {
                    delay(5_000L)
                    if (!state.isLoading) {
                        viewModel.loadMoskvenok(forceRefresh = false)
                    }
                }
                MoskvenokProcessingCard(
                    isRefreshing = state.isLoading,
                    onRefresh = { viewModel.loadMoskvenok(forceRefresh = true) },
                    onOpenAuth = { viewModel.openQrAuth() }
                )
            }

            !snapshot.enabled -> item {
                MoskvenokEnableCard(
                    isEnabling = state.isEnabling,
                    error = error,
                    onEnable = { viewModel.enableMoskvenok() },
                    onRetry = { viewModel.loadMoskvenok(forceRefresh = true) }
                )
            }

            else -> {
                item {
                    MoskvenokQrCard(
                        docName = snapshot.docName,
                        payload = payload,
                        expired = expired,
                        validTimeMs = snapshot.validTimeMs,
                        remainingMs = remainingMs,
                        isRefreshing = state.isRefreshingQr,
                        onRefresh = { viewModel.refreshMoskvenokQr() }
                    )
                }
                if (snapshot.fields.isNotEmpty()) {
                    item {
                        MoskvenokFieldsCard(fields = snapshot.fields)
                    }
                }
                if (error != null) {
                    item {
                        MoskvenokErrorCard(
                            message = error,
                            onRetry = { viewModel.loadMoskvenok(forceRefresh = true) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoskvenokHeaderCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Badge,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Карта «Москвёнок»",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Школьный документ и QR-код для прохода",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun MoskvenokCookieOnlyCard(onOpenAuth: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Badge,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = "QR-карта недоступна",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "QR-код и карта «Москвёнок» работают только при входе по QR-ссылке. " +
                    "Веб-вход не создаёт сессию id.mos.ru, поэтому QR здесь " +
                    "не показываем.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = onOpenAuth,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Войти по QR-ссылке")
            }
        }
    }
}

@Composable
private fun MoskvenokLoadingCard() {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(modifier = Modifier.size(34.dp))
            Spacer(modifier = Modifier.height(14.dp))
            Text("Загружаем карту «Москвёнок»…", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun MoskvenokProcessingCard(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenAuth: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Сервер готовит документы. Если загрузка затянулась, обновите вход по QR.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            FilledTonalButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                shape = RoundedCornerShape(20.dp)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Проверить снова")
            }
            Spacer(modifier = Modifier.height(6.dp))
            androidx.compose.material3.TextButton(onClick = onOpenAuth) {
                Text("Переподключить QR-сессию")
            }
        }
    }
}

@Composable
private fun MoskvenokEnableCard(
    isEnabling: Boolean,
    error: String?,
    onEnable: () -> Unit,
    onRetry: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(modifier = Modifier.padding(22.dp)) {
            Text(
                text = "Карта ещё не подключена",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Подключим сервис «Москвёнок» в вашем профиле id.mos.ru. " +
                    "Остальные подключённые сервисы сохранятся — мы не заменяем список.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (error != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onEnable,
                enabled = !isEnabling,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                if (isEnabling) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isEnabling) "Подключаем…" else "Подключить карту")
            }
            Spacer(modifier = Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onRetry,
                enabled = !isEnabling,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text("Обновить состояние")
            }
        }
    }
}

@Composable
private fun MoskvenokQrCard(
    docName: String,
    payload: String?,
    expired: Boolean,
    validTimeMs: Long,
    remainingMs: Long,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = docName.ifBlank { "Москвёнок" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                if (!payload.isNullOrBlank()) {
                    QrCodeCanvas(
                        payload = payload,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .alpha(if (expired) 0.35f else 1f)
                    )
                } else {
                    Text(
                        text = "QR-код ещё не готов. Нажмите «Обновить QR».",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (validTimeMs > 0L) {
                Spacer(modifier = Modifier.height(14.dp))
                val progress = if (validTimeMs <= 0L) 0f else {
                    (remainingMs.toFloat() / validTimeMs.toFloat()).coerceIn(0f, 1f)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (expired) "QR-код истёк" else "Действует ещё ${formatClock(remainingMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (expired) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            FilledTonalButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                shape = RoundedCornerShape(20.dp)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Обновить QR")
            }
        }
    }
}

@Composable
private fun MoskvenokFieldsCard(fields: List<Pair<String, String>>) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Данные документа",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            fields.forEachIndexed { index, (label, value) ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = label.ifBlank { value },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (label.isNotBlank() && value.isNotBlank()) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoskvenokErrorCard(message: String, onRetry: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Не удалось обновить QR",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(onClick = onRetry, shape = RoundedCornerShape(20.dp)) {
                Text("Повторить")
            }
        }
    }
}

private fun formatClock(millis: Long): String {
    val total = (millis / 1000L).coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    val mm = minutes.toString().padStart(2, '0')
    val ss = seconds.toString().padStart(2, '0')
    return if (hours > 0L) "$hours:$mm:$ss" else "$minutes:$ss"
}
