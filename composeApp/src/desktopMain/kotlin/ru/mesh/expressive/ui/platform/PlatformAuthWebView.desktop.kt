package ru.mesh.expressive.ui.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.mesh.expressive.ui.theme.PillShape

@Composable
actual fun PlatformAuthWebView(
    url: String,
    onDeepLinkCaptured: (String) -> Unit,
    onError: (String) -> Unit,
    onOpenExternalBrowser: () -> Unit
) {
    var pastedRedirect by remember { mutableStateOf("") }
    LaunchedEffect(url) {
        if (url.isNotBlank()) {
            openExternalUrl(url)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.OpenInBrowser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = "Вход через системный браузер",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = "На Linux/Windows авторизация открывается в вашем браузере. Если после входа браузер не перенаправил автоматически, вставьте адрес перенаправления (dnevnik-mes://..., diary-po://..., gosuslugi-school://... или dnevnik-myschool://...) ниже.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = {
                    openExternalUrl(url)
                },
                shape = PillShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Открыть в браузере")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = pastedRedirect,
                onValueChange = { pastedRedirect = it },
                label = { Text("Ссылка перенаправления (если нужно)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val trimmed = pastedRedirect.trim()
                    if (trimmed.isNotBlank()) onDeepLinkCaptured(trimmed)
                },
                enabled = pastedRedirect.isNotBlank(),
                shape = PillShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Завершить вход по ссылке")
            }
        }
    }
}
