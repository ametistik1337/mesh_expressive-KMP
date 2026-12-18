package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.PlatformModalBottomSheet
import ru.mesh.expressive.ui.components.ExpressiveIconButton

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import ru.mesh.expressive.ui.components.Button
import ru.mesh.expressive.ui.components.OutlinedButton
import ru.mesh.expressive.ui.components.TextButton
import ru.mesh.expressive.ui.components.IconButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.ktor.http.Url
import kotlinx.coroutines.launch
import ru.mesh.expressive.ui.components.M3CircularWavyLoader
import ru.mesh.expressive.ui.platform.PlatformAuthWebView
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

enum class AuthScreenState {
    WELCOME_LANDING, WEBVIEW_LOGIN, OAUTH_WAITING, MANUAL_TOKEN, QR_LOGIN
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    viewModel: MeshMainViewModel,
    onAuthSuccess: () -> Unit
) {
    var screenState by rememberSaveable { mutableStateOf(AuthScreenState.WELCOME_LANDING) }
    var manualToken by remember { mutableStateOf("") }
    var showHowItWorksDialog by remember { mutableStateOf(false) }

    val isOAuthLoading by viewModel.isOAuthLoading.collectAsState()
    val oAuthError by viewModel.oAuthError.collectAsState()
    val authWebViewUrl by viewModel.authWebViewUrl.collectAsState()
    val selectedRegion by viewModel.selectedRegion.collectAsState()
    val pendingAuthQrLogin by viewModel.pendingAuthQrLogin.collectAsState()
    var lastUseEsia by rememberSaveable { mutableStateOf(true) }
    var showRegionPicker by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose {
            viewModel.resetOAuthState()
        }
    }

    LaunchedEffect(pendingAuthQrLogin, selectedRegion.supportsQrLogin) {
        if (pendingAuthQrLogin) {
            if (selectedRegion.supportsQrLogin) {
                screenState = AuthScreenState.QR_LOGIN
            }
            viewModel.consumePendingAuthQrLogin()
        }
    }

    Scaffold(
        topBar = {
            if (screenState != AuthScreenState.WELCOME_LANDING || viewModel.sessionManager.isLoggedIn) {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (screenState) {
                                AuthScreenState.WEBVIEW_LOGIN,
                                AuthScreenState.OAUTH_WAITING -> if (selectedRegion.usesMosRuOAuth) "Вход через mos.ru" else "Вход: ${selectedRegion.shortName}"
                                AuthScreenState.MANUAL_TOKEN -> "Импорт токена"
                                AuthScreenState.QR_LOGIN -> "Вход по QR-ссылке"
                                else -> "Вход в МЭШ"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        ExpressiveIconButton(tooltipText = "Назад", onClick = {
                            if (screenState != AuthScreenState.WELCOME_LANDING) {
                                viewModel.resetOAuthState()
                                screenState = AuthScreenState.WELCOME_LANDING
                            } else {
                                onAuthSuccess()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                        }
                    },
                    actions = {
                        if (screenState == AuthScreenState.WEBVIEW_LOGIN) {
                            ExpressiveIconButton(tooltipText = "Открыть в браузере", onClick = {
                                screenState = AuthScreenState.OAUTH_WAITING
                                viewModel.startOAuthLogin(useEsia = lastUseEsia)
                            }) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Открыть в браузере")
                            }
                        }
                        ExpressiveIconButton(tooltipText = "Инструкция", onClick = { showHowItWorksDialog = true }) {
                            Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = "Инструкция")
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            AnimatedContent(
                targetState = screenState,
                transitionSpec = {
                    (fadeIn(animationSpec = spring(dampingRatio = 1f, stiffness = 1600f)) +
                        slideInHorizontally(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 12 }) togetherWith
                        fadeOut(animationSpec = spring(dampingRatio = 1f, stiffness = 1600f))
                },
                label = "AuthScreenStateAnimation"
            ) { targetState ->
                when (targetState) {
                    AuthScreenState.WELCOME_LANDING -> {
                        WelcomeLandingView(
                            selectedRegion = selectedRegion,
                            onSelectRegionClick = { showRegionPicker = true },
                            onLoginPrimaryClick = {
                                lastUseEsia = true
                                if (selectedRegion.isGosuslugiProvider) {
                                    screenState = AuthScreenState.WEBVIEW_LOGIN
                                    viewModel.prepareAuthWebViewUrl(useEsia = true)
                                } else {
                                    screenState = AuthScreenState.OAUTH_WAITING
                                    viewModel.startOAuthLogin(useEsia = true)
                                }
                            },
                            onLoginKauthClick = {
                                lastUseEsia = false
                                screenState = AuthScreenState.OAUTH_WAITING
                                viewModel.startOAuthLogin(useEsia = false)
                            },
                            onQrLoginClick = { screenState = AuthScreenState.QR_LOGIN },
                            onContinueDemoClick = onAuthSuccess
                        )
                    }

                    AuthScreenState.WEBVIEW_LOGIN -> {
                        InAppAuthWebView(
                            url = authWebViewUrl,
                            isLoading = isOAuthLoading,
                            error = oAuthError,
                            onDeepLinkCaptured = capture@{ uri ->
                                if (screenState != AuthScreenState.WEBVIEW_LOGIN) return@capture true
                                val accepted = viewModel.handleAuthDeepLink(uri, onSuccess = onAuthSuccess)
                                if (accepted) screenState = AuthScreenState.OAUTH_WAITING
                                accepted
                            },
                            onRetry = { viewModel.prepareAuthWebViewUrl(useEsia = lastUseEsia) },
                            onOpenExternalBrowser = {
                                screenState = AuthScreenState.OAUTH_WAITING
                                viewModel.startOAuthLogin(useEsia = lastUseEsia)
                            }
                        )
                    }

                    AuthScreenState.OAUTH_WAITING -> {
                        OAuthWaitingView(
                            isLoading = isOAuthLoading,
                            error = oAuthError,
                            showInAppWebViewOption = true,
                            onRetry = { viewModel.startOAuthLogin(useEsia = lastUseEsia) },
                            onOpenInAppWebView = {
                                viewModel.resetOAuthState()
                                screenState = AuthScreenState.WEBVIEW_LOGIN
                                viewModel.prepareAuthWebViewUrl(useEsia = lastUseEsia)
                            },
                            onCancel = {
                                viewModel.resetOAuthState()
                                screenState = AuthScreenState.WELCOME_LANDING
                            }
                        )
                    }

                    AuthScreenState.MANUAL_TOKEN -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Manual Input Section
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = ExpressiveCardShape,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "Ручной ввод токена",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Вставьте JWT токен (Bearer eyJ...) или auth_token вручную.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    OutlinedTextField(
                                        value = manualToken,
                                        onValueChange = { manualToken = it },
                                        label = { Text("Токен МЭШ (Bearer / JWT)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        minLines = 2,
                                        maxLines = 4
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Button(
                                        onClick = {
                                            if (manualToken.isNotBlank()) {
                                                coroutineScope.launch {
                                                    viewModel.saveAuthToken(manualToken.trim())
                                                    onAuthSuccess()
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = PillShape,
                                        enabled = manualToken.isNotBlank()
                                    ) {
                                        Text("Авторизоваться")
                                    }
                                }
                            }
                        }
                    }
                    AuthScreenState.QR_LOGIN -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            QrLoginPanel(
                                savedCookies = viewModel.sessionManager.authCookies,
                                onToken = { token, jar ->
                                    viewModel.completeQrLogin(token, jar)
                                    onAuthSuccess()
                                },
                                onError = { }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHowItWorksDialog) {
        AlertDialog(
            onDismissRequest = { showHowItWorksDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "Как работает вход?",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HowItWorksInfoItem(
                        number = "1",
                        title = "Официальный OAuth 2.0 PKCE",
                        description = "Вход происходит через системный браузер (Chrome Custom Tabs). Ваши пароли вводятся только на защищенной странице mos.ru."
                    )
                    HowItWorksInfoItem(
                        number = "2",
                        title = "Поддержка автозаполнения и биометрии",
                        description = "В браузере работают все ваши сохраненные пароли Google Chrome, ключи доступа (Passkeys) и двухфакторная аутентификация."
                    )
                    HowItWorksInfoItem(
                        number = "3",
                        title = "Мгновенный автоматический возврат",
                        description = "После подтверждения входа браузер автоматически передает код приложению и возвращает вас в дневник."
                    )
                    HowItWorksInfoItem(
                        number = "4",
                        title = "0 трекеров и открытость",
                        description = "Ключ сессии сохраняется строго локально на вашем устройстве. Никаких серверов-посредников, рекламы или слежки."
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showHowItWorksDialog = false },
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Понятно")
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
        )
    }

    if (showRegionPicker) {
        RegionPickerModalSheet(
            selectedRegion = selectedRegion,
            initialCustomUrl = viewModel.sessionManager.customRegionUrl ?: "",
            onSelectPreset = { rgn ->
                viewModel.selectRegion(rgn)
                showRegionPicker = false
            },
            onSelectCustom = { customUrl ->
                viewModel.selectRegion(ru.mesh.expressive.data.remote.RegionRegistry.REGION_CUSTOM, customUrl)
                showRegionPicker = false
            },
            onDismiss = { showRegionPicker = false }
        )
    }
}

@Composable
private fun OAuthWaitingView(
    @Suppress("UNUSED_PARAMETER") isLoading: Boolean,
    error: String?,
    showInAppWebViewOption: Boolean = false,
    onRetry: () -> Unit,
    onOpenInAppWebView: () -> Unit = {},
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (error == null) {
                    M3CircularWavyLoader(size = 56.dp, color = MaterialTheme.colorScheme.primary)

                    Text(
                        text = "Ожидание авторизации",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "В открывшемся окне браузера выполните вход на mos.ru. После завершения вы автоматически вернетесь в приложение.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )

                    Text(
                        text = "Ошибка авторизации",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = PillShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Text("Отмена", maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = onRetry,
                        shape = PillShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1.1f)
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (error != null) "Повторить" else "Открыть снова",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (showInAppWebViewOption) {
                    TextButton(
                        onClick = onOpenInAppWebView,
                        shape = PillShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (error != null) "Войти во встроенном окне" else "Не открывается? Войти во встроенном окне",
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HowItWorksInfoItem(
    number: String,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WelcomeLandingView(
    selectedRegion: ru.mesh.expressive.data.remote.RegionConfig,
    onSelectRegionClick: () -> Unit,
    onLoginPrimaryClick: () -> Unit,
    onLoginKauthClick: () -> Unit,
    onQrLoginClick: () -> Unit,
    onContinueDemoClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top: expressive tonal region selector
        val regionInteraction = remember { MutableInteractionSource() }
        val isRegionPressed by regionInteraction.collectIsPressedAsState()
        val regionScale by animateFloatAsState(
            targetValue = if (isRegionPressed) 0.975f else 1f,
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 1400f),
            label = "regionSelectorScale"
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = regionScale
                    scaleY = regionScale
                }
                .clip(PillShape)
                .clickable(
                    interactionSource = regionInteraction,
                    indication = LocalIndication.current,
                    onClick = onSelectRegionClick
                ),
            shape = PillShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selectedRegion.isCollege) Icons.Rounded.School else Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Регион или колледж",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                    )
                    Text(
                        text = selectedRegion.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                    Text(
                        text = selectedRegion.apiHost,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.UnfoldMore,
                    contentDescription = "Выбрать регион",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(22.dp)
                )
            }
        }

        // Center: compact hero emblem + title
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(M3Cookie7Shape(7))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(46.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Дневник МЭШ",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Material 3 Expressive клиент без трекеров и телеметрии",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Bottom: primary action buttons without scroll
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onLoginPrimaryClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (selectedRegion.usesMosRuOAuth) "Войти через mos.ru" else "Войти через Госуслуги (ЕСИА)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!selectedRegion.usesMosRuOAuth && !selectedRegion.isGosuslugiProvider) {
                OutlinedButton(
                    onClick = onLoginKauthClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = PillShape
                ) {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Логин региона (${selectedRegion.shortName})",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (selectedRegion.supportsQrLogin) {
                TextButton(
                    onClick = onQrLoginClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    shape = PillShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Rounded.QrCode2,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Войти по QR-ссылке",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }

            TextButton(
                onClick = onContinueDemoClick,
                modifier = Modifier.fillMaxWidth(),
                shape = PillShape
            ) {
                Text(
                    text = "Демо-режим",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WelcomeFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegionPickerModalSheet(
    selectedRegion: ru.mesh.expressive.data.remote.RegionConfig,
    initialCustomUrl: String,
    onSelectPreset: (Int) -> Unit,
    onSelectCustom: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    PlatformModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
        RegionPickerContent(
            selectedRegion = selectedRegion,
            initialCustomUrl = initialCustomUrl,
            onSelectPreset = onSelectPreset,
            onSelectCustom = onSelectCustom
        )
    }
}

@Composable
private fun RegionPickerContent(
    selectedRegion: ru.mesh.expressive.data.remote.RegionConfig,
    initialCustomUrl: String,
    onSelectPreset: (Int) -> Unit,
    onSelectCustom: (String) -> Unit,
    initialSearchQuery: String = ""
) {
    var searchQuery by remember { mutableStateOf(initialSearchQuery) }
    var showCustomInput by remember {
        mutableStateOf(selectedRegion.rgn == ru.mesh.expressive.data.remote.RegionRegistry.REGION_CUSTOM)
    }
    var customUrlText by remember { mutableStateOf(initialCustomUrl) }

    val filteredRegions = remember(searchQuery) {
        ru.mesh.expressive.data.remote.RegionRegistry.searchRegions(searchQuery)
    }
    val detectedCustomUrl = remember(searchQuery) {
        ru.mesh.expressive.data.remote.RegionRegistry.detectDomainFromQuery(searchQuery)
    }
    val detectedHost = remember(detectedCustomUrl) {
        detectedCustomUrl?.let { raw ->
            try { Url(raw).host } catch (_: Exception) { null }
        }
    }
    val hasExactPresetHostMatch = remember(detectedHost, filteredRegions) {
        detectedHost != null && filteredRegions.any {
            it.apiHost.equals(detectedHost, ignoreCase = true) ||
                it.portalHost.equals(detectedHost, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Выберите регион",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Москва (МЭШ, Колледж МЭШ) или региональная система ФГИС «Моя школа»",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Регион, код или домен", maxLines = 1) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Очистить поиск")
                    }
                }
            },
            singleLine = true,
            shape = PillShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (detectedCustomUrl != null && detectedHost != null && !hasExactPresetHostMatch) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ExpressiveCardShape)
                    .clickable { onSelectCustom(detectedCustomUrl) },
                shape = ExpressiveCardShape,
                color = MaterialTheme.colorScheme.tertiaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Определён домен: $detectedHost",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Подключить $detectedCustomUrl",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(filteredRegions, key = { _, it -> it.rgn }) { idx, region ->
                val isSelected = selectedRegion.rgn == region.rgn && !showCustomInput
                val hostLabel = if (region.portalHost != region.apiHost) {
                    "${region.apiHost} • ${region.portalHost}"
                } else {
                    region.apiHost
                }
                val segShape = expressiveSheetSegmentShape(idx, filteredRegions.size)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segShape)
                        .clickable { onSelectPreset(region.rgn) },
                    shape = segShape,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 36.dp, minHeight = 32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerLowest
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (region.isCollege) "СПО" else region.rgn.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = region.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = hostLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (filteredRegions.isEmpty() && detectedCustomUrl == null) {
                item(key = "empty_search") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Регион не найден",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Введите домен сервера ФГИС (например myschool.yanao.ru) в поиск выше или укажите его вручную ниже.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "custom_domain_toggle") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveCardShape)
                        .clickable { showCustomInput = !showCustomInput },
                    shape = ExpressiveCardShape,
                    color = if (showCustomInput) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Другой регион (свой домен)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (showCustomInput) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Указать адрес регионального сервера ФГИС вручную",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (showCustomInput) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (showCustomInput) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (showCustomInput) {
                item(key = "custom_domain_input") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customUrlText,
                            onValueChange = { customUrlText = it },
                            label = { Text("Адрес сервера (например myschool.yanao.ru)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = { onSelectCustom(customUrlText) },
                            enabled = ru.mesh.expressive.data.remote.RegionRegistry.normalizeBaseUrl(customUrlText) != null,
                            shape = PillShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Применить сервер")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InAppAuthWebView(
    url: String?,
    isLoading: Boolean,
    error: String?,
    onDeepLinkCaptured: (String) -> Boolean,
    onRetry: () -> Unit,
    onOpenExternalBrowser: () -> Unit
) {
    var webViewError by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        val displayError = error ?: webViewError
        when {
            displayError != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = {
                        webViewError = null
                        onRetry()
                    }, shape = PillShape) {
                        Text("Повторить")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onOpenExternalBrowser) {
                        Text("Открыть в браузере")
                    }
                }
            }

            url.isNullOrBlank() || isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    M3CircularWavyLoader(size = 56.dp, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Подготовка страницы входа...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            else -> {
                PlatformAuthWebView(
                    url = url,
                    onDeepLinkCaptured = { uri ->
                        if (!onDeepLinkCaptured(uri)) {
                            webViewError = "Ссылка возврата не совпадает с текущей попыткой входа."
                        }
                    },
                    onError = { webViewError = it },
                    onOpenExternalBrowser = onOpenExternalBrowser
                )
            }
        }
    }
}

@Preview
@Composable
private fun AuthWelcomeMoscowPreview() {
    MeshExpressiveTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            WelcomeLandingView(
                selectedRegion = ru.mesh.expressive.data.remote.RegionRegistry.MOSCOW,
                onSelectRegionClick = {},
                onLoginPrimaryClick = {},
                onLoginKauthClick = {},
                onQrLoginClick = {},
                onContinueDemoClick = {}
            )
        }
    }
}

@Preview
@Composable
private fun AuthWelcomeRegionPreview() {
    MeshExpressiveTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            WelcomeLandingView(
                selectedRegion = ru.mesh.expressive.data.remote.RegionRegistry.PRESET_REGIONS[1],
                onSelectRegionClick = {},
                onLoginPrimaryClick = {},
                onLoginKauthClick = {},
                onQrLoginClick = {},
                onContinueDemoClick = {}
            )
        }
    }
}

@Preview
@Composable
private fun RegionPickerSheetPreview() {
    MeshExpressiveTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            RegionPickerContent(
                selectedRegion = ru.mesh.expressive.data.remote.RegionRegistry.MOSCOW,
                initialCustomUrl = "",
                onSelectPreset = {},
                onSelectCustom = {}
            )
        }
    }
}
