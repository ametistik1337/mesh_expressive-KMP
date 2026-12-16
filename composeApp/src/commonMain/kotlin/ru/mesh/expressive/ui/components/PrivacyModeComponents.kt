package ru.mesh.expressive.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.data.model.PrivacyMaskCategory
import ru.mesh.expressive.data.model.PrivacyModeConfig
import ru.mesh.expressive.data.model.PrivacyPreset
import ru.mesh.expressive.ui.theme.ExpressiveBottomSheetShape
import ru.mesh.expressive.ui.theme.ExpressiveCardShape
import ru.mesh.expressive.ui.theme.ExpressiveSheetCardShape
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import ru.mesh.expressive.ui.theme.PillShape
import ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape

val LocalPrivacyMode = staticCompositionLocalOf { PrivacyModeConfig() }
val LocalOpenPrivacyModeSheet = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Удобный модификатор для скрытия конкретной категории данных через LocalPrivacyMode.
 */
fun Modifier.privacyCategoryBlur(
    category: PrivacyMaskCategory,
    shape: Shape = RoundedCornerShape(10.dp),
    blurRadius: Dp = 11.dp
): Modifier = composed {
    val config = LocalPrivacyMode.current
    this.privacyBlur(
        masked = config.isCategoryMasked(category),
        shape = shape,
        blurRadius = blurRadius
    )
}

/**
 * Выразительный эффект размытия личных данных (M3 Expressive):
 * - Плавная пружинная анимация радиуса размытия и вуали.
 * - На платформах с аппаратным блюром (Android 12+, Desktop, iOS): размытие + полупрозрачная дымка с мягким переливом
 *   и тонкой внутренней обводкой в цветах темы.
 * - На Android 8–11 (API < 31): контент скрывается под матовой капсулой с аналогичным переливом,
 *   гарантируя приватность на всех версиях без изменения геометрии верстки.
 */
fun Modifier.privacyBlur(
    masked: Boolean,
    shape: Shape = RoundedCornerShape(10.dp),
    blurRadius: Dp = 11.dp
): Modifier = composed {
    val springEnabled = LocalSpringPhysicsEnabled.current
    val progress by animateFloatAsState(
        targetValue = if (masked) 1f else 0f,
        animationSpec = if (springEnabled) {
            spring(dampingRatio = 1.0f, stiffness = 1400f)
        } else {
            androidx.compose.animation.core.snap()
        },
        label = "privacyVeilAlpha"
    )
    val animatedBlur by animateDpAsState(
        targetValue = if (masked) blurRadius else 0.dp,
        animationSpec = if (springEnabled) {
            spring(dampingRatio = 0.9f, stiffness = 700f)
        } else {
            androidx.compose.animation.core.snap()
        },
        label = "privacyBlurRadius"
    )

    if (progress <= 0.005f && animatedBlur <= 0.1.dp) {
        return@composed this
    }

    val supportsNativeBlur = remember { supportsNativePrivacyBlur() }
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val primaryTint = MaterialTheme.colorScheme.primary
    val tertiaryTint = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    val shimmerPhase = if (progress > 0.01f) {
        val transition = rememberInfiniteTransition(label = "privacyShimmer")
        transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "privacyShimmerOffset"
        ).value
    } else {
        0f
    }

    val blurModifier = if (supportsNativeBlur && animatedBlur > 0.2.dp) {
        Modifier.blur(radius = animatedBlur, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    this
        .clip(shape)
        .drawWithContent {
            drawContent()

            val veilAlpha = if (supportsNativeBlur) 0.34f * progress else 0.94f * progress
            val primaryAlpha = if (supportsNativeBlur) 0.14f * progress else 0.22f * progress
            val tertiaryAlpha = if (supportsNativeBlur) 0.10f * progress else 0.16f * progress

            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        surfaceColor.copy(alpha = veilAlpha),
                        primaryTint.copy(alpha = primaryAlpha),
                        tertiaryTint.copy(alpha = tertiaryAlpha),
                        surfaceColor.copy(alpha = veilAlpha)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )

            if (size.width > 0f && size.height > 0f) {
                val bandWidth = (size.width * 0.55f).coerceAtLeast(24f)
                val centerX = size.width * shimmerPhase
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.18f * progress),
                            Color.Transparent
                        ),
                        start = Offset(centerX - bandWidth, 0f),
                        end = Offset(centerX + bandWidth, size.height)
                    )
                )
            }

            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
                outline = outline,
                brush = Brush.linearGradient(
                    colors = listOf(
                        primaryTint.copy(alpha = 0.20f * progress),
                        outlineColor.copy(alpha = 0.14f * progress)
                    )
                ),
                style = Stroke(width = 0.85.dp.toPx())
            )
        }
        .graphicsLayer {
            alpha = if (supportsNativeBlur) (1f - 0.30f * progress) else (1f - progress)
        }
        .then(blurModifier)
}

/**
 * Иконка выключения скрытого режима справа от кнопки меню при активном скрытии.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PrivacyModeQuickOffButton(
    visible: Boolean,
    floatingStyle: Boolean,
    onDisable: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandHorizontally(
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
            expandFrom = Alignment.Start
        ) + fadeIn(
            animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f)
        ) + scaleIn(
            initialScale = 0.72f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f)
        ),
        exit = shrinkHorizontally(
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
            shrinkTowards = Alignment.Start
        ) + fadeOut(
            animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f)
        ) + scaleOut(
            targetScale = 0.72f,
            animationSpec = spring(dampingRatio = 1.0f, stiffness = 1600f)
        )
    ) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = {
                PlainTooltip {
                    Text("Выключить режим скрытия (удерживайте для настройки)")
                }
            },
            state = rememberTooltipState()
        ) {
            if (floatingStyle) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(
                            8.dp,
                            CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.22f),
                            spotColor = Color.Black.copy(alpha = 0.22f)
                        )
                        .liveDockBackdropBlur(CircleShape)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            shape = CircleShape
                        )
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDisable()
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenSettings()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = "Выключить режим скрытия",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDisable()
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenSettings()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = "Выключить режим скрытия",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class PrivacyCategoryDescriptor(
    val category: PrivacyMaskCategory,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

private val PRIVACY_CATEGORY_ITEMS = listOf(
    PrivacyCategoryDescriptor(
        category = PrivacyMaskCategory.NAME,
        title = "Имя и аватар",
        subtitle = "Приветствие, ФИО, инициалы, фото и рейтинг",
        icon = Icons.Rounded.PersonOff
    ),
    PrivacyCategoryDescriptor(
        category = PrivacyMaskCategory.SCHOOL,
        title = "Школа и класс",
        subtitle = "Название школы, класс, группа и студ. билет",
        icon = Icons.Rounded.School
    ),
    PrivacyCategoryDescriptor(
        category = PrivacyMaskCategory.LESSONS,
        title = "Уроки",
        subtitle = "Предметы, расписание, кабинеты и учителя",
        icon = Icons.Rounded.Schedule
    ),
    PrivacyCategoryDescriptor(
        category = PrivacyMaskCategory.HOMEWORK,
        title = "Домашние задания",
        subtitle = "Тексты заданий и темы уроков",
        icon = Icons.AutoMirrored.Rounded.Assignment
    ),
    PrivacyCategoryDescriptor(
        category = PrivacyMaskCategory.MARKS,
        title = "Оценки",
        subtitle = "Отметки, точки, средний балл и итоги",
        icon = Icons.Rounded.Grade
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyModeBottomSheet(
    visible: Boolean,
    config: PrivacyModeConfig,
    onDismiss: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onToggleCategory: (PrivacyMaskCategory, Boolean) -> Unit,
    onSelectPreset: (PrivacyPreset) -> Unit
) {
    if (!visible) return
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
        PrivacyModeSheetContent(
            config = config,
            onSetEnabled = onSetEnabled,
            onToggleCategory = onToggleCategory,
            onSelectPreset = onSelectPreset,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun PrivacyModeSheetContent(
    config: PrivacyModeConfig,
    onSetEnabled: (Boolean) -> Unit,
    onToggleCategory: (PrivacyMaskCategory, Boolean) -> Unit,
    onSelectPreset: (PrivacyPreset) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val heroContainerColor by animateColorAsState(
        targetValue = if (config.isEnabled) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1200f),
        label = "privacyHeroBg"
    )
    val heroContentColor by animateColorAsState(
        targetValue = if (config.isEnabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1200f),
        label = "privacyHeroFg"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Главная Hero-карточка режима скрытия
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetEnabled(!config.isEnabled)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveSheetCardShape,
            color = heroContainerColor
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (config.isEnabled) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 1f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f)
                    },
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = config.isEnabled,
                            transitionSpec = {
                                (scaleIn(
                                    initialScale = 0.72f,
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f)
                                ) + fadeIn()) togetherWith (scaleOut(targetScale = 0.72f) + fadeOut())
                            },
                            label = "privacyHeroIcon"
                        ) { enabled ->
                            Icon(
                                imageVector = if (enabled) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = if (enabled) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Режим скрытия",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = heroContentColor
                    )
                    Text(
                        text = if (config.isEnabled) {
                            "Активен • скрыто категорий: ${config.selectedCategoryCount}"
                        } else {
                            "Безопасные скриншоты и показ экрана"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = heroContentColor.copy(alpha = 0.78f)
                    )
                }

                Switch(
                    checked = config.isEnabled,
                    onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSetEnabled(it)
                    }
                )
            }
        }

        // Живой мини-предпросмотр эффекта блюра скрытия
        CompositionLocalProvider(LocalPrivacyMode provides config) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveSheetCardShape,
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Александр С.",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.privacyCategoryBlur(PrivacyMaskCategory.NAME)
                        )
                        Text(
                            text = "10 «А» · Школа № 1535",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.privacyCategoryBlur(
                                category = PrivacyMaskCategory.SCHOOL,
                                shape = RoundedCornerShape(6.dp),
                                blurRadius = 9.dp
                            )
                        )
                    }
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f),
                        modifier = Modifier.privacyCategoryBlur(
                            category = PrivacyMaskCategory.MARKS,
                            shape = PillShape,
                            blurRadius = 10.dp
                        )
                    ) {
                        Text(
                            text = "4.85",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Быстрые пресеты (M3 Connected Button Group)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Быстрые наборы",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            M3ConnectedButtonGroup(
                items = listOf(
                    PrivacyPreset.PROFILE_ONLY,
                    PrivacyPreset.STUDY_ONLY,
                    PrivacyPreset.HIDE_ALL
                ),
                selectedItem = if (config.isEnabled) config.activePresetOrNull else null,
                onItemSelected = { preset -> onSelectPreset(preset) },
                label = { preset ->
                    when (preset) {
                        PrivacyPreset.PROFILE_ONLY -> "Профиль"
                        PrivacyPreset.STUDY_ONLY -> "Учёба"
                        PrivacyPreset.HIDE_ALL -> "Всё скрыть"
                    }
                },
                icon = { preset ->
                    when (preset) {
                        PrivacyPreset.PROFILE_ONLY -> Icons.Rounded.PersonOff
                        PrivacyPreset.STUDY_ONLY -> Icons.AutoMirrored.Rounded.MenuBook
                        PrivacyPreset.HIDE_ALL -> Icons.Rounded.Shield
                    }
                },
                useBackdropBlur = false,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Сегментированный список категорий
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Что скрывать",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
            )
            PRIVACY_CATEGORY_ITEMS.forEachIndexed { index, item ->
                val shape = expressiveSheetSegmentShape(index, PRIVACY_CATEGORY_ITEMS.size)
                val checked = config.isCategoryEnabled(item.category)
                val rowBg by animateColorAsState(
                    targetValue = if (config.isEnabled && checked) {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
                    },
                    animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
                    label = "privacyCatBg"
                )
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleCategory(item.category, !checked)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = shape,
                    color = rowBg
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (config.isEnabled && checked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f)
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = if (config.isEnabled && checked) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Switch(
                            checked = checked,
                            onCheckedChange = { next ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleCategory(item.category, next)
                            }
                        )
                    }
                }
            }
        }

        // Нижние действия
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (config.isEnabled) {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSetEnabled(false)
                        onDismiss()
                    },
                    shape = PillShape,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Text("Выключить", fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = onDismiss,
                shape = PillShape,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Text("Готово", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PrivacyPreviewSample(darkTheme: Boolean) {
    MeshExpressiveTheme(darkTheme = darkTheme, accentId = "MONOCHROME") {
        var config by remember {
            mutableStateOf(
                PrivacyModeConfig(
                    isEnabled = true,
                    hideName = true,
                    hideSchool = true,
                    hideLessons = false,
                    hideHomework = false,
                    hideMarks = true
                )
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
            shape = ExpressiveBottomSheetShape
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    PrivacyModeQuickOffButton(
                        visible = config.isEnabled,
                        floatingStyle = false,
                        onDisable = { config = config.withEnabled(false) },
                        onOpenSettings = {}
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Дневник МЭШ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                PrivacyModeSheetContent(
                    config = config,
                    onSetEnabled = { config = config.withEnabled(it) },
                    onToggleCategory = { cat, next -> config = config.withCategory(cat, next) },
                    onSelectPreset = { config = config.withPreset(it) },
                    onDismiss = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun PrivacyModeSheetDarkPreview() {
    PrivacyPreviewSample(darkTheme = true)
}

@Preview
@Composable
fun PrivacyModeSheetLightPreview() {
    PrivacyPreviewSample(darkTheme = false)
}

@Preview
@Composable
fun PrivacyBlurCardsDarkPreview() {
    PrivacyBlurCardsSample(darkTheme = true)
}

@Preview
@Composable
fun PrivacyBlurCardsLightPreview() {
    PrivacyBlurCardsSample(darkTheme = false)
}

@Composable
private fun PrivacyBlurCardsSample(darkTheme: Boolean) {
    MeshExpressiveTheme(darkTheme = darkTheme, accentId = "MONOCHROME") {
        val maskedConfig = PrivacyModeConfig(
            isEnabled = true,
            hideName = true,
            hideSchool = true,
            hideLessons = true,
            hideHomework = true,
            hideMarks = true
        )
        CompositionLocalProvider(LocalPrivacyMode provides maskedConfig) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                text = "Привет, Александр!",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.privacyCategoryBlur(PrivacyMaskCategory.NAME)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "10 «А» · ГБОУ Школа № 1535",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                modifier = Modifier.privacyCategoryBlur(
                                    category = PrivacyMaskCategory.SCHOOL,
                                    shape = RoundedCornerShape(6.dp),
                                    blurRadius = 9.dp
                                )
                            )
                        }
                    }
                    Surface(
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Профильная математика",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.privacyCategoryBlur(PrivacyMaskCategory.LESSONS)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "ДЗ: № 145–152, подготовиться к СР",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.privacyCategoryBlur(PrivacyMaskCategory.HOMEWORK)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.privacyCategoryBlur(
                                    category = PrivacyMaskCategory.MARKS,
                                    shape = RoundedCornerShape(12.dp)
                                )
                            ) {
                                Text(
                                    text = "5²",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
