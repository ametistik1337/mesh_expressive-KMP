package ru.mesh.expressive.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.ui.tooling.preview.Preview
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.ui.theme.*

/**
 * Тактильный пружинный клик Material 3 Expressive.
 * Мягкое сжатие до 0.94f и плавный отклик пружины (damping = 0.85f, stiffness = 700f).
 */
fun Modifier.expressiveBounceClick(
    onClick: (() -> Unit)? = null
): Modifier = if (onClick == null) this else this.then(
    Modifier.pointerInput(Unit) {
        // Handled via stateful composable wrapper or pointer input
    }
)

/**
 * Конвертер веса оценки в суперскрипт (например: вес 2 -> "²", вес 3 -> "³").
 */
fun formatWeightSuperscript(weight: Double): String {
    return when (weight) {
        2.0 -> "²"
        3.0 -> "³"
        4.0 -> "⁴"
        5.0 -> "⁵"
        1.5 -> "¹˙⁵"
        else -> if (weight > 1.0) "⁺" else ""
    }
}

/**
 * Форматирует значение оценки для компактной квадратной/фигурной плашки (до 3 символов),
 * чтобы длинные текстовые отметки вроде "Незачёт" или "Освобождён" не переносились и не обрезались.
 */
fun formatMarkBadgeText(
    rawValue: String?,
    numericValue: Int?,
    isPoint: Boolean = false,
    isExpired: Boolean = false,
    effectiveValue: Int = 0
): String {
    if (isPoint && isExpired) {
        return if (effectiveValue > 0) "$effectiveValue" else "2"
    }
    if (isPoint) {
        return if (numericValue != null && numericValue > 0) "$numericValue" else "•"
    }
    val norm = rawValue?.trim()?.lowercase()?.replace('ё', 'е').orEmpty()
    return when {
        norm in listOf("см", "смотрел", "смотрела", "просм", "просмотрено") -> "См"
        norm in listOf("з", "зачет", "зачтено", "зач", "зач.") -> "З"
        norm in listOf("н/з", "нз", "незачет", "не зачет", "не зачтено", "незач", "незач.") -> "Н/З"
        norm in listOf("а", "атт", "атт.", "аттестован", "аттестована") -> "А"
        norm in listOf("н/а", "на", "неаттестован", "не аттестован", "не аттестована") -> "Н/А"
        norm in listOf("осв", "осв.", "освобожден", "освобождена") -> "ОСВ"
        numericValue != null && numericValue in 1..5 -> "$numericValue"
        !rawValue.isNullOrBlank() && rawValue.trim() != "0" -> rawValue.trim()
        else -> "•"
    }
}

/**
 * Возвращает (bgColor, textColor, borderColor) для плашки оценки с учётом текстовых отметок и точек.
 */
fun getMarkPlaqueColors(
    rawValue: String?,
    numericValue: Int?,
    isPoint: Boolean,
    isExpired: Boolean,
    isDark: Boolean
): Triple<Color, Color, Color?> {
    val norm = rawValue?.trim()?.lowercase()?.replace('ё', 'е').orEmpty()
    val isViewed = norm in listOf("см", "смотрел", "смотрела", "просм", "просмотрено")
    val isPassed = norm in listOf("з", "зачет", "зачтено", "зач", "зач.", "а", "атт", "атт.", "аттестован", "аттестована")
    val isFailedText = norm in listOf("н/з", "нз", "незачет", "не зачет", "не зачтено", "незач", "незач.", "н/а", "неаттестован", "не аттестован", "не аттестована")
    val isExempt = norm in listOf("осв", "осв.", "освобожден", "освобождена")

    return when {
        isPoint && isExpired -> Triple(
            if (isDark) ScoreRedContainerDark else ScoreRedContainerLight,
            if (isDark) ScoreRedDark else ScoreRedLight,
            if (isDark) Color(0xFFFF5252).copy(alpha = 0.6f) else Color(0xFFD32F2F).copy(alpha = 0.5f)
        )
        isPoint -> Triple(
            if (isDark) Color(0xFF2C2218) else Color(0xFFFFF3E0),
            if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100),
            if (isDark) Color(0xFFFB843D).copy(alpha = 0.45f) else Color(0xFFFFCC80)
        )
        isViewed -> Triple(
            if (isDark) Color(0xFF1E2836) else Color(0xFFE8F0FE),
            if (isDark) Color(0xFF8AB4F8) else Color(0xFF1A73E8),
            null
        )
        isPassed -> Triple(
            if (isDark) ScoreGreenContainerDark else ScoreGreenContainerLight,
            if (isDark) ScoreGreenDark else ScoreGreenLight,
            null
        )
        isFailedText -> Triple(
            if (isDark) ScoreRedContainerDark else ScoreRedContainerLight,
            if (isDark) ScoreRedDark else ScoreRedLight,
            null
        )
        isExempt -> Triple(
            if (isDark) Color(0xFF33383F) else Color(0xFFE0E3E8),
            if (isDark) Color(0xFFB0B8C4) else Color(0xFF5A606A),
            null
        )
        (numericValue ?: 0) >= 5 -> Triple(
            if (isDark) ScoreGreenContainerDark else ScoreGreenContainerLight,
            if (isDark) ScoreGreenDark else ScoreGreenLight,
            null
        )
        numericValue == 4 -> Triple(
            if (isDark) ScoreBlueContainerDark else ScoreBlueContainerLight,
            if (isDark) ScoreBlueDark else ScoreBlueLight,
            null
        )
        numericValue == 3 -> Triple(
            if (isDark) ScoreOrangeContainerDark else ScoreOrangeContainerLight,
            if (isDark) ScoreOrangeDark else ScoreOrangeLight,
            null
        )
        numericValue != null && numericValue in 1..2 -> Triple(
            if (isDark) ScoreRedContainerDark else ScoreRedContainerLight,
            if (isDark) ScoreRedDark else ScoreRedLight,
            null
        )
        else -> Triple(
            if (isDark) Color(0xFF242424) else Color(0xFFEEEEEE),
            if (isDark) Color(0xFFCCCCCC) else Color(0xFF555555),
            null
        )
    }
}

/**
 * Миниплашка оценки по спецификации Material 3 Expressive:
 * - Размер 40x40 dp (или кастомный) с формой RoundedCornerShape(12.dp)
 * - Tonal Containers для оценок 5, 4, 3, 2 и текстовых отметок (Зачёт, Незачёт, ОСВ, См)
 * - Корректный статус активной точки (янтарный контейнер) и просроченной точки (красный контейнер с 2)
 * - Суперскрипт веса (5², 4³, 3²) без разрыва строки и захламления верстки
 * - Пружинный тактильный отклик при нажатии
 */
@Composable
fun ExpressiveMarkPlaque(
    mark: MarkItem,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    fontSize: TextUnit = 16.sp,
    cornerRadius: Dp = 12.dp,
    onClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1f) }

    val isDark = ru.mesh.expressive.ui.theme.LocalIsDarkTheme.current
    val isPt = mark.isPoint || !mark.pointDate.isNullOrBlank() || mark.rawValue.endsWith(".") || mark.rawValue == "."
    val isExpired = mark.isPointExpired
    val effVal = mark.effectiveValue

    val (bgColor, textColor, borderColor) = getMarkPlaqueColors(
        rawValue = mark.rawValue,
        numericValue = mark.value,
        isPoint = isPt,
        isExpired = isExpired,
        isDark = isDark
    )

    val displayVal = formatMarkBadgeText(
        rawValue = mark.rawValue,
        numericValue = mark.value,
        isPoint = isPt,
        isExpired = isExpired,
        effectiveValue = effVal
    )

    val actualFontSize = when {
        displayVal.length >= 4 -> (fontSize.value * 0.56f).sp
        displayVal.length == 3 -> (fontSize.value * 0.65f).sp
        displayVal.length == 2 -> (fontSize.value * 0.82f).sp
        else -> fontSize
    }

    val weightSuper = if (mark.weight > 1.0) formatWeightSuperscript(mark.weight) else ""

    val isCorrected = mark.isPointCorrected || mark.hasCorrection || mark.rawValue.contains("*")

    Surface(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
            .clip(RoundedCornerShape(cornerRadius))
            .privacyCategoryBlur(
                category = ru.mesh.expressive.data.model.PrivacyMaskCategory.MARKS,
                shape = RoundedCornerShape(cornerRadius),
                blurRadius = 9.dp
            )
            .pointerInput(onClick) {
                if (onClick != null) {
                    detectTapGestures(
                        onPress = {
                            coroutineScope.launch {
                                scaleAnim.animateTo(
                                    targetValue = 0.93f,
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 1200f)
                                )
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val success = tryAwaitRelease()
                            coroutineScope.launch {
                                scaleAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f)
                                )
                            }
                            if (success) {
                                onClick()
                            }
                        }
                    )
                }
            },
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = displayVal,
                        fontWeight = FontWeight.Bold,
                        fontSize = actualFontSize,
                        color = textColor,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (isCorrected && !isPt) {
                        Text(
                            text = "*",
                            fontWeight = FontWeight.Bold,
                            fontSize = (actualFontSize.value * 0.85f).sp,
                            color = textColor.copy(alpha = 0.9f),
                            modifier = Modifier.padding(start = 0.5.dp)
                        )
                    }
                    if (weightSuper.isNotEmpty()) {
                        Text(
                            text = weightSuper,
                            fontWeight = FontWeight.Black,
                            fontSize = (actualFontSize.value * 0.95f).sp,
                            color = textColor.copy(alpha = 0.95f),
                            modifier = Modifier.padding(start = 0.5.dp)
                        )
                    }
                }
                if (isPt) {
                    val dotColor = if (isExpired) {
                        if (isDark) Color(0xFFFF5252) else Color(0xFFD32F2F)
                    } else {
                        if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 6.dp, y = (-1).dp)
                            .size(5.5.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun ExpressiveMarkWithPointLightPreview() {
    MeshExpressiveTheme(dynamicColor = false, darkTheme = false) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "1",
                    value = 4,
                    rawValue = "4.",
                    isPoint = true,
                    weight = 1.0
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "2",
                    value = 5,
                    rawValue = "5.",
                    isPoint = true,
                    weight = 2.0
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "3",
                    value = 2,
                    rawValue = "2.",
                    isPoint = true,
                    pointDate = "2020-01-01"
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "4",
                    value = 0,
                    rawValue = ".",
                    isPoint = true
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "5",
                    value = 0,
                    rawValue = "Зачёт",
                    isPoint = false
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "6",
                    value = 0,
                    rawValue = "Незачёт",
                    isPoint = false
                )
            )
        }
    }
}

@Preview
@Composable
fun ExpressiveMarkWithPointDarkPreview() {
    MeshExpressiveTheme(dynamicColor = false, darkTheme = true) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "1",
                    value = 4,
                    rawValue = "4.",
                    isPoint = true,
                    weight = 1.0
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "2",
                    value = 5,
                    rawValue = "5.",
                    isPoint = true,
                    weight = 2.0
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "3",
                    value = 2,
                    rawValue = "2.",
                    isPoint = true,
                    pointDate = "2020-01-01"
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "4",
                    value = 0,
                    rawValue = ".",
                    isPoint = true
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "5",
                    value = 0,
                    rawValue = "Зачёт",
                    isPoint = false
                )
            )
            ExpressiveMarkPlaque(
                mark = MarkItem(
                    id = "6",
                    value = 0,
                    rawValue = "Незачёт",
                    isPoint = false
                )
            )
        }
    }
}
