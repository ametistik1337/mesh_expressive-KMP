package ru.mesh.expressive.ui.components

import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.collectAsState
import ru.mesh.expressive.ui.theme.ExpressiveBottomSheetShape
import ru.mesh.expressive.ui.theme.expressiveSheetSegmentShape
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MenuOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ru.mesh.expressive.data.model.DashboardBlockType
import ru.mesh.expressive.ui.theme.AppFontPreferences
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import ru.mesh.expressive.ui.viewmodel.MainTab
import kotlin.math.roundToInt

private val ExpressiveSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 700f)

@Composable
private fun AppearanceCardHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentIcon: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (accentIcon) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHighest
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accentIcon) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AccentColorPickerCard(
    selectedAccentId: String,
    customArgb: Int,
    wallpaperAccentArgb: Int? = null,
    wallpaperPath: String? = null,
    presets: List<Triple<String, String, Color>>,
    onSelectAccent: (String, Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val themeReveal = LocalThemeReveal.current
    var showCustomDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppearanceCardHeader(
            icon = Icons.Rounded.Palette,
            title = "Акцентный цвет",
            subtitle = "Динамическая палитра Monet или свой оттенок",
            accentIcon = true
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "MONET") {
                val isSelected = selectedAccentId == "MONET"
                val corner by animateDpAsState(
                    targetValue = if (isSelected) 14.dp else 22.dp,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
                    label = "monet_corner"
                )
                val innerRadius = corner.coerceAtLeast(4.dp)
                val innerShape = RoundedCornerShape(innerRadius)
                val ringShape = RoundedCornerShape((innerRadius + 3.dp))
                AccentSwatchItem(
                    label = "Monet",
                    selected = isSelected,
                    ringShape = ringShape,
                    onClickWithOrigin = { origin ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (themeReveal != null) {
                            themeReveal.reveal(origin) { onSelectAccent("MONET", null) }
                        } else {
                            onSelectAccent("MONET", null)
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(innerShape)
                            .background(
                                Brush.sweepGradient(
                                    colors = listOf(
                                        Color(0xFF8AB4F8),
                                        Color(0xFFC58AF9),
                                        Color(0xFFF28B82),
                                        Color(0xFFFDD663),
                                        Color(0xFF81C995),
                                        Color(0xFF8AB4F8)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.AutoAwesome,
                                contentDescription = "Monet",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (wallpaperAccentArgb != null) {
                item(key = "WALLPAPER") {
                    val isSelected = selectedAccentId == "WALLPAPER"
                    val wpColor = Color(wallpaperAccentArgb)
                    val corner by animateDpAsState(
                        targetValue = if (isSelected) 14.dp else 22.dp,
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
                        label = "wallpaper_corner"
                    )
                    val innerRadius = corner.coerceAtLeast(4.dp)
                    val innerShape = RoundedCornerShape(innerRadius)
                    val ringShape = RoundedCornerShape(innerRadius + 3.dp)
                    AccentSwatchItem(
                        label = "Обои",
                        selected = isSelected,
                        ringShape = ringShape,
                        onClickWithOrigin = { origin ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (themeReveal != null) {
                                themeReveal.reveal(origin) { onSelectAccent("WALLPAPER", null) }
                            } else {
                                onSelectAccent("WALLPAPER", null)
                            }
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(innerShape)
                                .background(wpColor)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), innerShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!wallpaperPath.isNullOrBlank()) {
                                coil3.compose.AsyncImage(
                                    model = wallpaperPath,
                                    contentDescription = "Из обоев",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(wpColor.copy(alpha = 0.25f))
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Wallpaper,
                                    contentDescription = "Из обоев",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(
                items = presets,
                key = { it.first }
            ) { (id, name, color) ->
                val isSelected = selectedAccentId == id
                val checkTint = if (color.luminance() > 0.5f) Color.Black else Color.White
                val cornerRadius by animateDpAsState(
                    targetValue = if (isSelected) 14.dp else 22.dp,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
                    label = "preset_corner_$id"
                )
                val innerRadius = cornerRadius.coerceAtLeast(4.dp)
                val swatchShape = RoundedCornerShape(innerRadius)
                val ringShape = RoundedCornerShape(innerRadius + 3.dp)
                AccentSwatchItem(
                    label = name,
                    selected = isSelected,
                    ringShape = ringShape,
                    onClickWithOrigin = { origin ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (themeReveal != null) {
                            themeReveal.reveal(origin) { onSelectAccent(id, null) }
                        } else {
                            onSelectAccent(id, null)
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(swatchShape)
                            .background(color),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isSelected,
                            enter = fadeIn(animationSpec = ExpressiveSpring) + scaleIn(animationSpec = ExpressiveSpring),
                            exit = fadeOut(animationSpec = ExpressiveSpring) + scaleOut(animationSpec = ExpressiveSpring)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = name,
                                tint = checkTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            item(key = "CUSTOM") {
                val isSelected = selectedAccentId == "CUSTOM"
                val customColor = Color(customArgb)
                val iconTint = if (customColor.luminance() > 0.5f) Color.Black else Color.White
                val customCorner by animateDpAsState(
                    targetValue = if (isSelected) 14.dp else 22.dp,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
                    label = "custom_corner"
                )
                val innerRadius = customCorner.coerceAtLeast(4.dp)
                val customShape = RoundedCornerShape(innerRadius)
                val ringShape = RoundedCornerShape(innerRadius + 3.dp)
                AccentSwatchItem(
                    label = "Свой",
                    selected = isSelected,
                    ringShape = ringShape,
                    onClickWithOrigin = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showCustomDialog = true
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(customShape)
                            .background(customColor)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = customShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Colorize,
                            contentDescription = "Свой цвет",
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomColorPickerDialog(
            initialArgb = customArgb,
            onDismiss = { showCustomDialog = false },
            onConfirm = { newArgb ->
                showCustomDialog = false
                onSelectAccent("CUSTOM", newArgb)
            }
        )
    }
}

@Composable
private fun AccentSwatchItem(
    label: String,
    selected: Boolean,
    ringShape: Shape = CircleShape,
    onClickWithOrigin: (Offset?) -> Unit,
    swatchContent: @Composable () -> Unit
) {
    val ringColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
        label = "swatch_ring_color"
    )
    val ringPadding by animateDpAsState(
        targetValue = if (selected) 3.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
        label = "swatch_ring_padding"
    )
    var swatchCenter by remember { mutableStateOf<Offset?>(null) }

    Column(
        modifier = Modifier
            .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClickWithOrigin(swatchCenter) }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .onGloballyPositioned { coords ->
                    swatchCenter = coords.boundsInRoot().center
                }
                .border(
                    width = if (selected) 2.dp else 0.dp,
                    color = ringColor,
                    shape = ringShape
                )
                .padding(ringPadding.coerceAtLeast(0.dp)),
            contentAlignment = Alignment.Center
        ) {
            swatchContent()
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CustomColorPickerDialog(
    initialArgb: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val initialHsv = remember(initialArgb) {
        argbToHsv(initialArgb)
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceAtLeast(0.2f)) }
    var value by remember { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.3f)) }

    val currentArgb = remember(hue, saturation, value) {
        Color.hsv(hue, saturation, value).toArgb()
    }
    val currentColor = Color(currentArgb)

    var hexInput by remember(currentArgb) {
        mutableStateOf("#" + (0xFFFFFF and currentArgb).toString(16).uppercase().padStart(6, '0'))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Свой акцентный цвет",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Выберите оттенок и насыщенность",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(currentColor)
                            .border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                    )
                }

                // Saturation / Value 2D box
                val huePureColor = remember(hue) {
                    Color.hsv(hue, 1f, 1f)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                saturation = (offset.x / size.width).coerceIn(0f, 1f)
                                value = (1f - offset.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width).coerceIn(0f, 1f)
                                value = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, huePureColor)
                            )
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black)
                            )
                        )
                        val cx = saturation * size.width
                        val cy = (1f - value) * size.height
                        drawCircle(
                            color = Color.White,
                            radius = 10.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.5f),
                            radius = 11.5.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }

                // Hue rainbow bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                hue = ((offset.x / size.width).coerceIn(0f, 1f) * 360f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                hue = ((change.position.x / size.width).coerceIn(0f, 1f) * 360f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val rainbowColors = listOf(
                            Color.Red,
                            Color.Yellow,
                            Color.Green,
                            Color.Cyan,
                            Color.Blue,
                            Color.Magenta,
                            Color.Red
                        )
                        drawRoundRect(
                            brush = Brush.horizontalGradient(rainbowColors),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                        )
                        val thumbX = (hue / 360f).coerceIn(0f, 1f) * size.width
                        drawCircle(
                            color = Color.White,
                            radius = 12.dp.toPx(),
                            center = Offset(thumbX.coerceIn(12.dp.toPx(), size.width - 12.dp.toPx()), size.height / 2f),
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                }

                // HEX input + preview
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase().take(7)
                        hexInput = cleaned
                        val normalized = if (cleaned.startsWith("#")) cleaned else "#$cleaned"
                        if (normalized.matches(Regex("^#[0-9A-F]{6}$"))) {
                            runCatching {
                                val parsed = ("FF" + normalized.removePrefix("#")).toLong(16).toInt()
                                val hsv = argbToHsv(parsed)
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                            }
                        }
                    },
                    label = { Text("HEX код (#RRGGBB)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Отмена")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(currentArgb) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Применить")
                    }
                }
            }
        }
    }
}

@Composable
fun DockStylePickerCard(
    dockStyle: String,
    rightAction: String,
    onSelectDockStyle: (String) -> Unit,
    onSelectRightAction: (String) -> Unit,
    modifier: Modifier = Modifier,
    searchPlacement: String = "DOCK",
    onSelectSearchPlacement: (String) -> Unit = {},
    eventsFeedPlacement: String = "HEADER_PROFILE_LEFT",
    onSelectEventsFeedPlacement: (String) -> Unit = {},
    menuStyle: String = "NEW",
    onSelectMenuStyle: (String) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val isDesktop = ru.mesh.expressive.ui.platform.isDesktopPlatform()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppearanceCardHeader(
            icon = Icons.Rounded.ViewCarousel,
            title = if (isDesktop) "Навигация и шапка" else "Стиль нижней панели",
            subtitle = if (isDesktop) "Поиск и лента событий в верхней панели" else "Форма навигационного дока и быстрая кнопка"
        )

        if (!isDesktop) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DockStylePreviewOption(
                    title = "Сегменты",
                    selected = dockStyle == "CONNECTED",
                    isCapsule = false,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectDockStyle("CONNECTED")
                    },
                    modifier = Modifier.weight(1f)
                )
                DockStylePreviewOption(
                    title = "Капсула",
                    selected = dockStyle == "CAPSULE",
                    isCapsule = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectDockStyle("CAPSULE")
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(
                visible = dockStyle == "CAPSULE",
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Боковая кнопка у капсулы",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val actionOptions = remember {
                        listOf(
                            "SETTINGS" to "Настройки",
                            "SEARCH" to "Поиск",
                            "DRAWER" to "Меню",
                            "NONE" to "Скрыть"
                        )
                    }
                    val selectedAction = actionOptions.find { it.first == rightAction } ?: actionOptions.first()
                    M3ConnectedButtonGroup(
                        items = actionOptions,
                        selectedItem = selectedAction,
                        onItemSelected = { onSelectRightAction(it.first) },
                        label = { it.second },
                        showCheckmark = true,
                        scrollable = true
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isDesktop) "Поиск в шапке" else "Поиск (в доке или шапке)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val searchOptions = remember(isDesktop) {
                if (isDesktop) {
                    listOf(
                        "DOCK" to "В шапке",
                        "HIDDEN" to "Скрыть"
                    )
                } else {
                    listOf(
                        "DOCK" to "В доке",
                        "HEADER_LEFT" to "Сверху слева",
                        "HEADER_RIGHT" to "Сверху справа",
                        "HIDDEN" to "Скрыть"
                    )
                }
            }
            val selectedSearch = if (isDesktop) {
                if (searchPlacement == "HIDDEN") searchOptions[1] else searchOptions[0]
            } else {
                searchOptions.find { it.first == searchPlacement } ?: searchOptions.first()
            }
            M3ConnectedButtonGroup(
                items = searchOptions,
                selectedItem = selectedSearch,
                onItemSelected = { onSelectSearchPlacement(it.first) },
                label = { it.second },
                showCheckmark = true,
                scrollable = true
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Стиль кнопки меню",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val menuStyleOptions = remember {
                listOf(
                    "NEW" to "Новый (верхнее меню)",
                    "OLD" to "Старый (боковое меню)"
                )
            }
            val selectedMenuStyle = menuStyleOptions.find { it.first == menuStyle } ?: menuStyleOptions.first()
            M3ConnectedButtonGroup(
                items = menuStyleOptions,
                selectedItem = selectedMenuStyle,
                onItemSelected = { onSelectMenuStyle(it.first) },
                label = { it.second },
                showCheckmark = true,
                scrollable = true
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Лента событий (расположение)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val isTopMenu = menuStyle != "OLD"
            val eventsOptions = remember(isDesktop, isTopMenu) {
                if (isDesktop) {
                    listOf(
                        "HEADER_PROFILE_LEFT" to "В шапке",
                        "DRAWER" to "В боковой панели",
                        "HIDDEN" to "Скрыть"
                    )
                } else {
                    listOf(
                        "HEADER_PROFILE_LEFT" to "Слева от профиля",
                        "HEADER_LEFT" to "Слева в шапке",
                        "DRAWER" to if (isTopMenu) "В верхнем меню" else "В боковом меню",
                        "HIDDEN" to "Скрыть"
                    )
                }
            }
            val selectedEvents = if (isDesktop && eventsFeedPlacement == "HEADER_LEFT") {
                eventsOptions.first()
            } else {
                eventsOptions.find { it.first == eventsFeedPlacement } ?: eventsOptions.first()
            }
            M3ConnectedButtonGroup(
                items = eventsOptions,
                selectedItem = selectedEvents,
                onItemSelected = { onSelectEventsFeedPlacement(it.first) },
                label = { it.second },
                showCheckmark = true,
                scrollable = true
            )
        }
    }
}

@Composable
private fun DockStylePreviewOption(
    title: String,
    selected: Boolean,
    isCapsule: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
        label = "dock_preview_border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
        label = "dock_preview_bg"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveSegColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val capsuleShellColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 96.dp),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Miniature schematic
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
            ) {
                val h = size.height
                val w = size.width
                if (!isCapsule) {
                    val count = 4
                    val gap = 2.dp.toPx()
                    val segW = (w - gap * (count - 1)) / count
                    val segH = 22.dp.toPx()
                    val top = (h - segH) / 2f
                    for (i in 0 until count) {
                        val left = i * (segW + gap)
                        val r = if (i == 0 || i == count - 1) 11.dp.toPx() else 5.dp.toPx()
                        drawRoundRect(
                            color = if (i == 0) primaryColor else inactiveSegColor,
                            topLeft = Offset(left, top),
                            size = Size(segW, segH),
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
                } else {
                    val actionSize = 24.dp.toPx()
                    val gap = 6.dp.toPx()
                    val pillW = w - actionSize - gap
                    val pillH = 24.dp.toPx()
                    val top = (h - pillH) / 2f
                    drawRoundRect(
                        color = capsuleShellColor,
                        topLeft = Offset(0f, top),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
                    )
                    val dotCount = 4
                    val dotSlot = pillW / dotCount
                    for (i in 0 until dotCount) {
                        val cx = dotSlot * (i + 0.5f)
                        drawCircle(
                            color = if (i == 0) primaryColor else inactiveSegColor,
                            radius = if (i == 0) 5.dp.toPx() else 3.5.dp.toPx(),
                            center = Offset(cx, top + pillH / 2f)
                        )
                    }
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.85f),
                        radius = actionSize / 2f,
                        center = Offset(w - actionSize / 2f, top + pillH / 2f)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun WallpaperSettingsCard(
    hasWallpaper: Boolean,
    dim: Float,
    blur: Float,
    translucentCards: Boolean,
    cardOpacity: Float,
    dockOpacity: Float = 1f,
    onPickWallpaper: () -> Unit,
    onRemoveWallpaper: () -> Unit,
    onDimChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    onToggleTranslucent: (Boolean) -> Unit,
    onCardOpacityChange: (Float) -> Unit,
    onDockOpacityChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppearanceCardHeader(
            icon = Icons.Rounded.Wallpaper,
            title = "Обои и прозрачность",
            subtitle = "Фоновое изображение, размытие и стекло карточек"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onPickWallpaper,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (hasWallpaper) "Изменить обои" else "Выбрать обои")
            }

            if (hasWallpaper) {
                OutlinedButton(
                    onClick = onRemoveWallpaper,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Удалить обои",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Удалить")
                }
            }
        }

        AnimatedVisibility(
            visible = hasWallpaper,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            LabeledExpressiveSlider(
                title = "Затемнение фона",
                valueText = "${(dim * 100).roundToInt()}%",
                value = dim,
                valueRange = 0f..0.85f,
                valueLabel = { "${(it * 100).roundToInt()}%" },
                onValueChange = onDimChange
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onToggleTranslucent(!translucentCards) }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Полупрозрачные карточки",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Карточки пропускают обои и фон экрана",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            ExpressiveSwitch(
                checked = translucentCards,
                onCheckedChange = onToggleTranslucent
            )
        }

        AnimatedVisibility(
            visible = translucentCards,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            LabeledExpressiveSlider(
                title = "Прозрачность всего",
                valueText = "${(cardOpacity * 100).roundToInt()}%",
                value = cardOpacity,
                valueRange = 0.35f..1f,
                valueLabel = { "${(it * 100).roundToInt()}%" },
                onValueChange = onCardOpacityChange
            )
        }

        LabeledExpressiveSlider(
            title = "Прозрачность дока",
            valueText = "${(dockOpacity * 100).roundToInt()}%",
            value = dockOpacity,
            valueRange = 0.35f..1f,
            valueLabel = { "${(it * 100).roundToInt()}%" },
            onValueChange = onDockOpacityChange
        )

        val isBlurEnabled = blur > 0.5f
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onBlurChange(if (isBlurEnabled) 0f else 12f) }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Блюр под карточками",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (isBlurEnabled) "Размытие под карточками: ${blur.roundToInt()} dp" else "Включить размытие фона под карточками",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            ExpressiveSwitch(
                checked = isBlurEnabled,
                onCheckedChange = { enabled -> onBlurChange(if (enabled) 12f else 0f) }
            )
        }

        AnimatedVisibility(
            visible = isBlurEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            LabeledExpressiveSlider(
                title = "Блюр под карточками",
                valueText = "${blur.roundToInt()} dp",
                value = blur,
                valueRange = 0f..25f,
                valueLabel = { "${it.roundToInt()}" },
                onValueChange = onBlurChange
            )
        }
    }
}

@Composable
fun SfProHeadingsToggleRow(
    modifier: Modifier = Modifier
) {
    val sfProHeadings by AppFontPreferences.sfProHeadings.collectAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { AppFontPreferences.setSfProHeadings(!sfProHeadings) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "SF Pro для заголовков",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Использовать SF Pro для заголовков поверх основного шрифта",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        ExpressiveSwitch(
            checked = sfProHeadings,
            onCheckedChange = { AppFontPreferences.setSfProHeadings(it) }
        )
    }
}

@Composable
private fun LabeledExpressiveSlider(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: (Float) -> String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        M3ExpressiveSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            valueLabel = valueLabel
        )
    }
}

@Composable
fun DockTabsEditorDialog(
    currentTabs: List<MainTab>,
    allAvailableTabs: List<MainTab>,
    tabLabel: (MainTab) -> String,
    tabIcon: (MainTab) -> ImageVector,
    onSave: (List<MainTab>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftTabs by remember(currentTabs) { mutableStateOf(currentTabs) }
    val inactiveTabs = remember(draftTabs, allAvailableTabs) {
        allAvailableTabs.filter { it !in draftTabs }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .heightIn(max = 620.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(
                        text = if (ru.mesh.expressive.ui.platform.isDesktopPlatform()) "Основные разделы панели" else "Вкладки нижней панели",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Выберите от 2 до 5 разделов и настройте их порядок",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "active_header") {
                        Text(
                            text = "В панели (${draftTabs.size}/5)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    itemsIndexed(
                        items = draftTabs,
                        key = { _, tab -> "active_${tab.name}" }
                    ) { index, tab ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = tabIcon(tab),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = tabLabel(tab),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val mutable = draftTabs.toMutableList()
                                            val moved = mutable.removeAt(index)
                                            mutable.add(index - 1, moved)
                                            draftTabs = mutable
                                        }
                                    },
                                    enabled = index > 0
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Выше"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < draftTabs.lastIndex) {
                                            val mutable = draftTabs.toMutableList()
                                            val moved = mutable.removeAt(index)
                                            mutable.add(index + 1, moved)
                                            draftTabs = mutable
                                        }
                                    },
                                    enabled = index < draftTabs.lastIndex
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Ниже"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (draftTabs.size > 2) {
                                            draftTabs = draftTabs.filter { it != tab }
                                        }
                                    },
                                    enabled = draftTabs.size > 2
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RemoveCircleOutline,
                                        contentDescription = "Убрать",
                                        tint = if (draftTabs.size > 2) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                    )
                                }
                            }
                        }
                    }

                    if (inactiveTabs.isNotEmpty()) {
                        item(key = "available_header") {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Доступные разделы",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }

                        items(
                            items = inactiveTabs,
                            key = { "inactive_${it.name}" }
                        ) { tab ->
                            val canAdd = draftTabs.size < 5
                            Surface(
                                onClick = {
                                    if (canAdd) {
                                        draftTabs = draftTabs + tab
                                    }
                                },
                                enabled = canAdd,
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = tabIcon(tab),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = tabLabel(tab),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.AddCircleOutline,
                                        contentDescription = "Добавить",
                                        tint = if (canAdd) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Сброс")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Отмена")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = { onSave(draftTabs) },
                        enabled = draftTabs.size in 2..5,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Сохранить")
                    }
                }
            }
        }
    }
}

@Composable
fun DrawerVisibilityDialog(
    visibleTabs: Set<MainTab>,
    allDrawerTabs: List<MainTab>,
    tabLabel: (MainTab) -> String,
    tabIcon: (MainTab) -> ImageVector,
    onToggleTab: (MainTab, Boolean) -> Unit,
    onDismiss: () -> Unit,
    menuStyle: String = "NEW",
    onSelectMenuStyle: (String) -> Unit = {}
) {
    val isTopMenu = menuStyle != "OLD"
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(
                        text = if (isTopMenu) "Разделы верхнего меню" else "Разделы бокового меню",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isTopMenu) {
                            "Настройте стиль меню и видимость плиток при вытягивании сверху"
                        } else {
                            "Включайте и отключайте отображение пунктов в меню"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Стиль меню",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val styleOptions = remember {
                        listOf(
                            "NEW" to "Новый (верхнее)",
                            "OLD" to "Старый (боковое)"
                        )
                    }
                    val selectedStyle = styleOptions.find { it.first == menuStyle } ?: styleOptions.first()
                    M3ConnectedButtonGroup(
                        items = styleOptions,
                        selectedItem = selectedStyle,
                        onItemSelected = { onSelectMenuStyle(it.first) },
                        label = { it.second },
                        showCheckmark = true
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allDrawerTabs.forEach { tab ->
                        val isLocked = tab == MainTab.SETTINGS
                        val isChecked = isLocked || (tab in visibleTabs)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable(enabled = !isLocked) {
                                        onToggleTab(tab, !isChecked)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = tabIcon(tab),
                                    contentDescription = null,
                                    tint = if (isChecked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tabLabel(tab),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (isLocked) {
                                        Text(
                                            text = "Всегда доступно",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isLocked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Заблокировано",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .size(18.dp)
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = isChecked,
                                    onCheckedChange = if (isLocked) null else { checked ->
                                        onToggleTab(tab, checked)
                                    },
                                    enabled = !isLocked
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Готово")
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun AccentColorPickerCardPreview() {
    val samplePresets = listOf(
        Triple("INDIGO", "Индиго", Color(0xFF3F51B5)),
        Triple("EMERALD", "Изумруд", Color(0xFF00897B)),
        Triple("RUBY", "Рубин", Color(0xFFD32F2F)),
        Triple("AMBER", "Янтарь", Color(0xFFFF8F00)),
        Triple("VIOLET", "Фиалка", Color(0xFF7B1FA2))
    )
    MeshExpressiveTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            AccentColorPickerCard(
                selectedAccentId = "EMERALD",
                customArgb = 0xFF6750A4.toInt(),
                presets = samplePresets,
                onSelectAccent = { _, _ -> },
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview
@Composable
private fun DockStylePickerCardPreview() {
    MeshExpressiveTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            DockStylePickerCard(
                dockStyle = "CAPSULE",
                rightAction = "SEARCH",
                onSelectDockStyle = {},
                onSelectRightAction = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Composable
fun AppIconPickerCard(
    modifier: Modifier = Modifier
) {
    val switcher = rememberPlatformAppIconSwitcher()
    if (!switcher.isSupported) return
    val showToast = rememberPlatformToast()
    val haptic = LocalHapticFeedback.current
    var activeIcon by remember { mutableStateOf(switcher.getActiveIcon()) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppearanceCardHeader(
            icon = Icons.Rounded.Apps,
            title = "Иконка приложения",
            subtitle = "Выберите значок для рабочего стола",
            accentIcon = true
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlatformAppIconOption.entries.chunked(2).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowOptions.forEach { option ->
                        val isSelected = activeIcon == option
                        val corner by animateDpAsState(
                            targetValue = if (isSelected) 20.dp else 16.dp,
                            animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
                            label = "icon_card_corner_${option.id}"
                        )
                        val containerColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                            },
                            label = "icon_card_bg_${option.id}"
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            label = "icon_card_border_${option.id}"
                        )



                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val changed = switcher.setAppIcon(option)
                                activeIcon = option
                                if (changed) {
                                    showToast("Иконка изменена на «${option.title}». Лаунчер обновит её через пару секунд")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(corner),
                            color = containerColor,
                            border = if (isSelected) BorderStroke(2.dp, borderColor) else null
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(56.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    switcher.IconPreview(
                                        option = option,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = option.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = option.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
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

fun buildAllDrawerTabs(
    isCollegeRegion: Boolean,
    isGosuslugiProvider: Boolean,
    includeMoskvenok: Boolean = true,
    region: ru.mesh.expressive.data.remote.RegionConfig? = null
): List<MainTab> = buildList {
    if (isCollegeRegion) {
        add(MainTab.STUDENT_CARD)
        add(MainTab.GRADEBOOK)
    }
    add(MainTab.MEALS)
    if (includeMoskvenok) add(MainTab.MOSKVENOK)
    add(MainTab.ATTENDANCE)
    add(MainTab.CLASSMATES)
    if (!isGosuslugiProvider) add(MainTab.CIRCLES)
    if (!isGosuslugiProvider) add(MainTab.SOFT_SKILLS)
    if (!isGosuslugiProvider) add(MainTab.WORKBOOK)
    add(MainTab.PORTFOLIO)
    add(MainTab.GIFTS)
    add(MainTab.RATING)
    add(MainTab.SETTINGS)
}.let { tabs ->
    if (region != null) tabs.filter { region.isDrawerTabSupported(it.name) } else tabs
}

data class ExpressivePopupMenuItem(
    val key: String,
    val title: String,
    val icon: ImageVector,
    val selected: Boolean = false
)

@Composable
fun ExpressiveContextMenuCard(
    items: List<ExpressivePopupMenuItem>,
    onItemClick: (ExpressivePopupMenuItem) -> Unit,
    menuWidth: androidx.compose.ui.unit.Dp = 248.dp,
    footer: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = Modifier
            .padding(top = 6.dp, start = 4.dp, end = 4.dp)
            .width(menuWidth),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items.forEachIndexed { idx, item ->
                val isSelected = item.selected
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = expressiveSheetSegmentShape(idx, items.size),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onItemClick(item)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            if (footer != null) {
                footer()
            }
        }
    }
}

@Composable
fun ExpressiveContextMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<ExpressivePopupMenuItem>,
    onItemClick: (ExpressivePopupMenuItem) -> Unit,
    alignment: Alignment = Alignment.TopStart,
    transformOrigin: androidx.compose.ui.graphics.TransformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f),
    menuWidth: androidx.compose.ui.unit.Dp = 248.dp,
    footer: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null
) {
    val visibleState = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    visibleState.targetState = expanded
    if (!visibleState.currentState && !visibleState.targetState) return

    androidx.compose.ui.window.Popup(
        alignment = alignment,
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(140)) +
                scaleIn(
                    initialScale = 0.88f,
                    transformOrigin = transformOrigin,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 600f)
                ),
            exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(110)) +
                scaleOut(
                    targetScale = 0.92f,
                    transformOrigin = transformOrigin,
                    animationSpec = androidx.compose.animation.core.tween(110)
                )
        ) {
            ExpressiveContextMenuCard(
                items = items,
                onItemClick = onItemClick,
                menuWidth = menuWidth,
                footer = footer
            )
        }
    }
}

@Composable
fun MenuButtonContextMenuBody(
    onOpenDashboardSections: () -> Unit,
    onOpenDockSettings: () -> Unit,
    onOpenDrawerSettings: () -> Unit,
    menuStyle: String = "NEW",
    onSelectMenuStyle: (String) -> Unit = {}
) {
    val isTopMenu = menuStyle != "OLD"
    val items = remember(isTopMenu) {
        listOf(
            ExpressivePopupMenuItem("dashboard", "Редактор главной", Icons.Rounded.DashboardCustomize),
            ExpressivePopupMenuItem("dock", "Настройка дока", Icons.Rounded.ViewCarousel),
            ExpressivePopupMenuItem(
                "menu",
                if (isTopMenu) "Верхнее меню" else "Боковое меню",
                Icons.Rounded.MenuOpen
            )
        )
    }
    ExpressiveContextMenuCard(
        items = items,
        onItemClick = { item ->
            when (item.key) {
                "dashboard" -> onOpenDashboardSections()
                "dock" -> onOpenDockSettings()
                else -> onOpenDrawerSettings()
            }
        },
        footer = {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Стиль меню",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val styleOptions = remember {
                        listOf(
                            "NEW" to "Новый",
                            "OLD" to "Старый"
                        )
                    }
                    val selected = styleOptions.find { it.first == menuStyle } ?: styleOptions.first()
                    M3ConnectedButtonGroup(
                        items = styleOptions,
                        selectedItem = selected,
                        onItemSelected = { onSelectMenuStyle(it.first) },
                        label = { it.second },
                        showCheckmark = true
                    )
                }
            }
        }
    )
}

@Composable
fun MenuButtonContextMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onOpenDashboardSections: () -> Unit,
    onOpenDockSettings: () -> Unit,
    onOpenDrawerSettings: () -> Unit,
    menuStyle: String = "NEW",
    onSelectMenuStyle: (String) -> Unit = {}
) {
    val isTopMenu = menuStyle != "OLD"
    val items = remember(isTopMenu) {
        listOf(
            ExpressivePopupMenuItem("dashboard", "Редактор главной", Icons.Rounded.DashboardCustomize),
            ExpressivePopupMenuItem("dock", "Настройка дока", Icons.Rounded.ViewCarousel),
            ExpressivePopupMenuItem(
                "menu",
                if (isTopMenu) "Верхнее меню" else "Боковое меню",
                Icons.Rounded.MenuOpen
            )
        )
    }
    ExpressiveContextMenuPopup(
        expanded = expanded,
        onDismiss = onDismiss,
        items = items,
        onItemClick = { item ->
            onDismiss()
            when (item.key) {
                "dashboard" -> onOpenDashboardSections()
                "dock" -> onOpenDockSettings()
                else -> onOpenDrawerSettings()
            }
        },
        footer = {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Стиль меню",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val styleOptions = remember {
                        listOf(
                            "NEW" to "Новый",
                            "OLD" to "Старый"
                        )
                    }
                    val selected = styleOptions.find { it.first == menuStyle } ?: styleOptions.first()
                    M3ConnectedButtonGroup(
                        items = styleOptions,
                        selectedItem = selected,
                        onItemSelected = { onSelectMenuStyle(it.first) },
                        label = { it.second },
                        showCheckmark = true
                    )
                }
            }
        }
    )
}

private fun argbToHsv(argb: Int): FloatArray {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val cMax = max(r, max(g, b))
    val cMin = min(r, min(g, b))
    val delta = cMax - cMin
    val h = when {
        delta == 0f -> 0f
        cMax == r -> 60f * (((g - b) / delta) % 6f)
        cMax == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (cMax == 0f) 0f else delta / cMax
    return floatArrayOf(h, s, cMax)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDisplaySettingsSheet(
    viewModel: MeshMainViewModel,
    onDismiss: () -> Unit
) {
    val showScheduleRoom by viewModel.showScheduleRoom.collectAsState()
    val widgetShowRoom by viewModel.widgetShowRoom.collectAsState()
    val showScheduleReplacement by viewModel.showScheduleReplacement.collectAsState()
    val showScheduleTeacher by viewModel.showScheduleTeacher.collectAsState()
    val showCollegeIcons by viewModel.showCollegeIcons.collectAsState()
    val mergeCollegePairs by viewModel.mergeCollegePairs.collectAsState()
    val isCompactSchedule by viewModel.isCompactSchedule.collectAsState()
    val hideEmptyScheduleDays by viewModel.hideEmptyScheduleDays.collectAsState()
    val hideExtraActivities by viewModel.hideExtraActivities.collectAsState()

    val rows = listOf(
        Triple("Номера кабинетов в расписании", "Показывать аудиторию на карточках уроков", Icons.Rounded.MeetingRoom),
        Triple("Номера кабинетов на виджетах", "Отображать кабинет в виджетах расписания", Icons.Rounded.Widgets),
        Triple("Имена учителей в расписании", "Показывать ФИО преподавателя на карточках уроков", Icons.Rounded.Person),
        Triple("Бейджи замен и отмен", "Подсвечивать замену учителя и отмену урока", Icons.Rounded.SwapHoriz),
        Triple("Объединять уроки в пары", "Группировать одинаковые подряд идущие уроки колледжа в пару", Icons.Rounded.MergeType),
        Triple("Иконки расписания колледжа", "Звёздочки и маркеры начала/числа пар на днях", Icons.Rounded.AutoAwesome),
        Triple("Компактный вид карточек", "Уменьшенные карточки уроков для плотного списка", Icons.Rounded.ViewAgenda),
        Triple("Скрывать пустые дни", "Убирать из недельной полоски дни без уроков", Icons.Rounded.EventBusy),
        Triple("Скрывать внеурочку", "Скрыть кружки и доп. образование (AE / EC)", Icons.Rounded.FilterListOff)
    )
    val states = listOf(
        showScheduleRoom to { v: Boolean -> viewModel.toggleShowScheduleRoom(v) },
        widgetShowRoom to { v: Boolean -> viewModel.toggleWidgetShowRoom(v) },
        showScheduleTeacher to { v: Boolean -> viewModel.toggleShowScheduleTeacher(v) },
        showScheduleReplacement to { v: Boolean -> viewModel.toggleShowScheduleReplacement(v) },
        mergeCollegePairs to { v: Boolean -> viewModel.toggleMergeCollegePairs(v) },
        showCollegeIcons to { v: Boolean -> viewModel.toggleShowCollegeIcons(v) },
        isCompactSchedule to { v: Boolean -> viewModel.toggleCompactSchedule(v) },
        hideEmptyScheduleDays to { v: Boolean -> viewModel.toggleHideEmptyScheduleDays(v) },
        hideExtraActivities to { v: Boolean -> viewModel.toggleHideExtraActivities(v) }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Отображение расписания",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Карточки уроков, виджеты и индикаторы",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            rows.forEachIndexed { idx, (title, subtitle, icon) ->
                val (checked, onToggle) = states[idx]
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = expressiveSheetSegmentShape(idx, rows.size),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(!checked) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = checked,
                            onCheckedChange = onToggle
                        )
                    }
                }
            }
        }
    }
}

