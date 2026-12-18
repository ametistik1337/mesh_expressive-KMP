@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package ru.mesh.expressive.feature.cdz

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import ru.mesh.expressive.ui.theme.PillShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.uuid.Uuid

/**
 * Выбор и отображение редактора ответа для типа задания ЦДЗ.
 */
@Composable
fun CdzAnswerContent(
    task: CdzTask,
    answer: JsonObject,
    onChanged: (JsonObject) -> Unit,
    modifier: Modifier = Modifier,
    onOpenInBrowser: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (task.type) {
            "answer/single",
            "answer/multiple" -> ChoiceAnswer(task, answer, onChanged)
            "answer/match" -> {
                val options = remember(task.answer) { parseOptions(task.answer) }
                CdzMatchAnswer(
                    taskId = task.id,
                    options = options,
                    initialMatch = parseMatch(answer),
                    onChanged = { links ->
                        onChanged(if (links.isEmpty()) emptyJsonObject() else matchAnswer(links))
                    },
                )
            }
            "answer/number" -> NumberAnswer(task, answer, onChanged)
            "answer/number/interval" -> TextAnswer(task, answer, onChanged, KeyboardType.Text)
            "answer/string",
            "answer/string/multiple",
            "answer/free" -> TextAnswer(task, answer, onChanged, KeyboardType.Text)
            "answer/order" -> OrderAnswer(task, answer, onChanged)
            "answer/order/multiple" -> OrderMultipleAnswer(task, answer, onChanged, onOpenInBrowser)
            "answer/groups" -> GroupsAnswer(task, answer, onChanged)
            "answer/table" -> CdzTableAnswer(task, answer, onChanged)
            "answer/grid" -> CdzGridAnswer(task, answer, onChanged)
            "answer/gap/text/input" -> CdzGapTextInputFields(task, answer, onChanged)
            "answer/inline/choice/single",
            "answer/gap/match/text",
            "answer/text/line_highlighting/match" -> Text(
                text = "Выберите варианты прямо в тексте задания",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> UnsupportedAnswer(task, answer, onChanged, onOpenInBrowser)
        }
    }
}

@Composable
private fun ChoiceAnswer(
    task: CdzTask,
    answer: JsonObject,
    onChanged: (JsonObject) -> Unit,
) {
    val options = remember(task.answer) { parseOptions(task.answer) }
    val selected = selectedOptionIds(answer)
    val multiple = task.type == "answer/multiple"
    val haptic = LocalHapticFeedback.current

    fun choose(id: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (multiple) {
            val ids = selected.toMutableSet()
            if (!ids.add(id)) ids.remove(id)
            onChanged(
                if (ids.isEmpty()) emptyJsonObject()
                else buildJsonObject {
                    put("@answer_type", task.type)
                    put("ids", ids.toJsonArray())
                }
            )
        } else {
            onChanged(buildJsonObject {
                put("@answer_type", task.type)
                put("id", id)
            })
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option.id in selected
            val shape = rememberSegmentedItemShape(
                index = index,
                count = options.size,
                selected = isSelected,
            )
            val container by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                animationSpec = CdzMotion.effectsFastColor(),
                label = "choiceContainer",
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                animationSpec = CdzMotion.effectsFastColor(),
                label = "choiceText",
            )

            Surface(
                shape = shape,
                color = container,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable { choose(option.id) },
            ) {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (multiple) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    } else {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CdzOptionMedia(option)
                        val label = option.label()
                        if (label.isNotBlank()) {
                            CdzRichText(
                                text = label,
                                spans = option.labelSpans(),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                ),
                                color = textColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class TextFieldMeta(
    val label: String,
    val hint: String,
    val icon: ImageVector,
    val minLines: Int,
)

@Composable
private fun NumberAnswer(
    task: CdzTask,
    answer: JsonObject,
    onChanged: (JsonObject) -> Unit,
) {
    var fieldValue by remember(task.id) {
        val initial = formatCdzNumberDisplay(textAnswer(answer))
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }

    LaunchedEffect(answer) {
        val nextRaw = textAnswer(answer)
        if (nextRaw.isBlank()) {
            if (parseCdzNumber(fieldValue.text) != null) {
                fieldValue = TextFieldValue("")
            }
            return@LaunchedEffect
        }
        val currentNum = parseCdzNumber(fieldValue.text)
        val nextNum = parseCdzNumber(nextRaw)
        if (currentNum == null || nextNum == null || currentNum != nextNum) {
            val formatted = formatCdzNumberDisplay(nextRaw)
            fieldValue = TextFieldValue(formatted, TextRange(formatted.length))
        }
    }

    fun applyValue(rawInput: TextFieldValue) {
        val normalized = normalizeCdzNumberInput(rawInput.text) ?: return
        val lengthDelta = normalized.length - rawInput.text.length
        val nextSelection = if (lengthDelta > 0) {
            // При автоподстановке ведущего нуля (например "." -> "0,") сдвигаем курсор после запятой.
            val shifted = (rawInput.selection.end + lengthDelta).coerceIn(0, normalized.length)
            TextRange(shifted)
        } else {
            val start = rawInput.selection.start.coerceIn(0, normalized.length)
            val end = rawInput.selection.end.coerceIn(0, normalized.length)
            TextRange(start, end)
        }
        fieldValue = TextFieldValue(normalized, nextSelection)
        val parsed = parseCdzNumber(normalized)
        if (parsed == null) {
            onChanged(emptyJsonObject())
            return
        }
        onChanged(
            buildJsonObject {
                put("@answer_type", task.type)
                put("number", buildJsonArray {
                    if (parsed % 1.0 == 0.0) add(parsed.toLong()) else add(parsed)
                })
            }
        )
    }

    TextField(
        value = fieldValue,
        onValueChange = ::applyValue,
        label = { Text("Числовой ответ") },
        supportingText = { Text("Например: 42 или -3,5 (точка заменяется на запятую)") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Pin,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        val text = fieldValue.text
                        val toggled = if (text.startsWith("-")) {
                            text.removePrefix("-")
                        } else {
                            "-$text"
                        }
                        applyValue(TextFieldValue(toggled, TextRange(toggled.length)))
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = "±",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (fieldValue.text.isNotEmpty()) {
                    IconButton(onClick = {
                        fieldValue = TextFieldValue("")
                        onChanged(emptyJsonObject())
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Очистить",
                        )
                    }
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done,
        ),
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TextAnswer(
    task: CdzTask,
    answer: JsonObject,
    onChanged: (JsonObject) -> Unit,
    keyboardType: KeyboardType,
) {
    var value by remember(task.id) { mutableStateOf(textAnswer(answer)) }
    val meta = remember(task.type) {
        when (task.type) {
            "answer/number" -> TextFieldMeta(
                label = "Числовой ответ",
                hint = "Например: 42 или 3.5",
                icon = Icons.Rounded.Pin,
                minLines = 1,
            )
            "answer/number/interval" -> TextFieldMeta(
                label = "Числовой интервал",
                hint = "Например: [1; 5) или (-∞; 0]",
                icon = Icons.Rounded.LinearScale,
                minLines = 1,
            )
            "answer/free" -> TextFieldMeta(
                label = "Развернутый ответ",
                hint = "Свободный текстовый ответ в нескольких строках",
                icon = Icons.Rounded.Notes,
                minLines = 3,
            )
            else -> TextFieldMeta(
                label = "Краткий ответ",
                hint = "Введите слово или фразу без учёта регистра",
                icon = Icons.Rounded.ShortText,
                minLines = 1,
            )
        }
    }

    LaunchedEffect(answer) {
        val next = textAnswer(answer)
        if (next.isNotBlank() && value.trim() != next.trim()) value = next
    }

    fun emit(next: String) {
        if (next.isBlank()) {
            onChanged(emptyJsonObject())
            return
        }
        val body = when (task.type) {
            "answer/free" -> buildJsonObject {
                put("@answer_type", task.type)
                put("string", next)
                put("files", emptyJsonArray())
            }
            "answer/number", "answer/number/interval" -> {
                if (task.type == "answer/number") {
                    val normalized = next.trim().replace(',', '.').replace(" ", "").replace("\u00A0", "")
                    val number = normalized.toDoubleOrNull()
                    if (number == null || !number.isFinite()) {
                        onChanged(emptyJsonObject())
                        return
                    }
                    buildJsonObject {
                        put("@answer_type", task.type)
                        put("number", buildJsonArray {
                            if (number % 1.0 == 0.0) add(number.toLong()) else add(number)
                        })
                    }
                } else {
                    buildJsonObject {
                        put("@answer_type", task.type)
                        put("number", next)
                    }
                }
            }
            "answer/string/multiple" -> {
                val ansObj = buildJsonObject {
                    put("id", Uuid.random().toString())
                    put("strings", buildJsonArray { add(next) })
                    put("num", 0)
                    put("group", 0)
                }
                buildJsonObject {
                    put("@answer_type", task.type)
                    put("answers", buildJsonArray { add(ansObj) })
                    put("case_sensitive", false)
                    put("with_order", false)
                }
            }
            else -> buildJsonObject {
                put("@answer_type", task.type)
                put("string", buildJsonArray { add(next) })
                put("caseSensitive", false)
            }
        }
        onChanged(body)
    }

    TextField(
        value = value,
        onValueChange = { next ->
            value = next
            emit(next.trim())
        },
        label = { Text(meta.label) },
        supportingText = { Text(meta.hint) },
        leadingIcon = {
            Icon(
                imageVector = meta.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(
                    onClick = {
                        value = ""
                        emit("")
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Очистить ответ",
                    )
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = false,
        minLines = meta.minLines,
        maxLines = 6,
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun OrderAnswer(
    task: CdzTask,
    answer: JsonObject,
    onChanged: (JsonObject) -> Unit,
) {
    val options = remember(task.answer) { parseOptions(task.answer) }
    var order by remember(task.id) { mutableStateOf<List<String>>(orderIds(answer, options)) }
    var draggingId by remember(task.id) { mutableStateOf<String?>(null) }
    var dragOffsetY by remember(task.id) { mutableFloatStateOf(0f) }
    val itemHeights = remember(task.id) { mutableStateMapOf<String, Int>() }
    val haptic = LocalHapticFeedback.current
    val spacingPx = with(LocalDensity.current) { 4.dp.toPx() }

    LaunchedEffect(answer, options) {
        val next = orderIds(answer, options)
        if (next != order && draggingId == null) order = next
    }

    fun commit(next: List<String>) {
        order = next
        onChanged(buildJsonObject {
            put("@answer_type", task.type)
            put("ids_order", next.toJsonArray())
        })
    }

    fun move(index: Int, delta: Int) {
        val target = index + delta
        if (target !in order.indices) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val next = order.toMutableList()
        val swap = next[index]
        next[index] = next[target]
        next[target] = swap
        commit(next)
    }

    val currentOrder by rememberUpdatedState(order)
    val currentCommit by rememberUpdatedState<(List<String>) -> Unit> { commit(it) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        order.forEachIndexed { index, id ->
            val option = options.firstOrNull { it.id == id } ?: return@forEachIndexed
            key(id) {
                val isDragging = draggingId == id
                val scale by animateFloatAsState(
                    targetValue = if (isDragging) 1.02f else 1f,
                    animationSpec = CdzMotion.spatialDefaultFloat(),
                    label = "orderDragScale",
                )
                val shape = rememberSegmentedItemShape(
                    index = index,
                    count = order.size,
                    selected = isDragging,
                    outerCorner = 20.dp,
                    innerCorner = 8.dp,
                    selectedCorner = 28.dp,
                )
                val container by animateColorAsState(
                    targetValue = if (isDragging) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    animationSpec = CdzMotion.effectsFastColor(),
                    label = "orderContainer",
                )
                val handleBg by animateColorAsState(
                    targetValue = if (isDragging) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    animationSpec = CdzMotion.effectsFastColor(),
                    label = "orderHandleBg",
                )
                val handleContent by animateColorAsState(
                    targetValue = if (isDragging) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    animationSpec = CdzMotion.effectsFastColor(),
                    label = "orderHandleContent",
                )

                Surface(
                    shape = shape,
                    color = container,
                    shadowElevation = if (isDragging) 8.dp else 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 10f else 0f)
                        .onSizeChanged { itemHeights[id] = it.height }
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = scale
                            scaleY = scale
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 56.dp)
                            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = handleBg,
                            contentColor = handleContent,
                            modifier = Modifier
                                .height(36.dp)
                                .pointerInput(id) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggingId = id
                                            dragOffsetY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount
                                            val list = currentOrder
                                            val curIdx = list.indexOf(id)
                                            if (curIdx < 0) return@detectVerticalDragGestures
                                            if (dragOffsetY > 0f && curIdx < list.lastIndex) {
                                                val nextId = list[curIdx + 1]
                                                val step = (itemHeights[nextId] ?: 140) + spacingPx
                                                if (dragOffsetY >= step * 0.5f) {
                                                    val next = list.toMutableList()
                                                    next[curIdx] = next[curIdx + 1]
                                                    next[curIdx + 1] = id
                                                    dragOffsetY -= step
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    currentCommit(next)
                                                }
                                            } else if (dragOffsetY < 0f && curIdx > 0) {
                                                val prevId = list[curIdx - 1]
                                                val step = (itemHeights[prevId] ?: 140) + spacingPx
                                                if (dragOffsetY <= -step * 0.5f) {
                                                    val next = list.toMutableList()
                                                    next[curIdx] = next[curIdx - 1]
                                                    next[curIdx - 1] = id
                                                    dragOffsetY += step
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    currentCommit(next)
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                        },
                                    )
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragIndicator,
                                    contentDescription = "Перетащить элемент ${index + 1}",
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CdzOptionMedia(option)
                            val label = option.label()
                            if (label.isNotBlank()) {
                                CdzRichText(
                                    text = label,
                                    spans = option.labelSpans(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        OrderConnectedControls(
                            canMoveUp = index > 0,
                            canMoveDown = index < order.lastIndex,
                            onMoveUp = { move(index, -1) },
                            onMoveDown = { move(index, 1) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderMultipleAnswer(
    task: CdzTask,
    answer: JsonObject,
    onChanged: (JsonObject) -> Unit,
    onOpenInBrowser: (() -> Unit)? = null,
) {
    val groups = remember(task.answer) { parseOrderMultiple(task.answer) }
    if (groups.isEmpty()) {
        UnsupportedAnswer(task, answer, onChanged, onOpenInBrowser)
        return
    }
    var grouped by remember(task.id) { mutableStateOf(orderMultipleSelections(answer, groups)) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(answer, groups) {
        val next = orderMultipleSelections(answer, groups)
        if (next != grouped) grouped = next
    }

    fun move(groupId: String, index: Int, delta: Int) {
        val current = grouped[groupId]?.toMutableList() ?: return
        val target = index + delta
        if (target !in current.indices) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val tmp = current[index]
        current[index] = current[target]
        current[target] = tmp
        val next = LinkedHashMap(grouped)
        next[groupId] = current
        grouped = next
        onChanged(orderMultipleAnswer(next))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        groups.forEachIndexed { gIdx, group ->
            val ids = grouped[group.groupId].orEmpty()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Цепочка ${gIdx + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    ids.forEachIndexed { idx, optId ->
                        val option = group.options.firstOrNull { it.id == optId } ?: return@forEachIndexed
                        Surface(
                            shape = rememberSegmentedItemShape(
                                index = idx,
                                count = ids.size,
                                selected = false,
                                outerCorner = 16.dp,
                                innerCorner = 6.dp,
                            ),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "${idx + 1}.",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = option.label(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                OrderConnectedControls(
                                    canMoveUp = idx > 0,
                                    canMoveDown = idx < ids.lastIndex,
                                    onMoveUp = { move(group.groupId, idx, -1) },
                                    onMoveDown = { move(group.groupId, idx, 1) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderConnectedControls(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val startShape = RoundedCornerShape(
        topStart = CornerSize(50),
        bottomStart = CornerSize(50),
        topEnd = CornerSize(6.dp),
        bottomEnd = CornerSize(6.dp),
    )
    val endShape = RoundedCornerShape(
        topStart = CornerSize(6.dp),
        bottomStart = CornerSize(6.dp),
        topEnd = CornerSize(50),
        bottomEnd = CornerSize(50),
    )

    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        ConnectedArrowButton(
            icon = Icons.Rounded.KeyboardArrowUp,
            contentDescription = "Выше",
            enabled = canMoveUp,
            shape = startShape,
            onClick = onMoveUp,
        )
        ConnectedArrowButton(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Ниже",
            enabled = canMoveDown,
            shape = endShape,
            onClick = onMoveDown,
        )
    }
}

@Composable
private fun ConnectedArrowButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val container by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
        },
        animationSpec = CdzMotion.effectsFastColor(),
        label = "orderBtnBg",
    )
    val tint by animateColorAsState(
        targetValue = if (enabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
        },
        animationSpec = CdzMotion.effectsFastColor(),
        label = "orderBtnTint",
    )
    Surface(
        shape = shape,
        color = container,
        modifier = Modifier
            .size(width = 40.dp, height = 40.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun GroupsAnswer(
    task: CdzTask,
    answer: JsonObject,
    onChanged: (JsonObject) -> Unit,
) {
    val options = remember(task.answer) { parseOptions(task.answer) }
    val groupHeaders = remember(options) { options.filter { it.isGroup } }
    val itemOptions = remember(options) { options.filterNot { it.isGroup } }
    val groups = if (groupHeaders.isEmpty()) {
        listOf("" to "")
    } else {
        groupHeaders.map { it.id to it.label() }
    }
    val haptic = LocalHapticFeedback.current

    fun selectionsFrom(value: JsonObject): Map<String, MutableSet<String>> {
        val selected = LinkedHashMap<String, MutableSet<String>>()
        val groupArray = value.optJSONArray("groups")
        if (groupArray != null) {
            for (i in 0 until groupArray.size) {
                val group = groupArray.optJSONObject(i) ?: continue
                val id = group.optString("group_id")
                val ids = group.optJSONArray("options_ids") ?: continue
                selected[id] = (0 until ids.size)
                    .map { ids.optString(it) }
                    .filter { it.isNotBlank() }
                    .toMutableSet()
            }
        }
        return selected
    }

    val initial = remember(task.id) { selectionsFrom(answer) }
    var selection by remember(task.id) {
        mutableStateOf<Map<String, MutableSet<String>>>(initial)
    }

    LaunchedEffect(answer) {
        val next = selectionsFrom(answer)
        if (next != selection) selection = next
    }

    fun commit() {
        val nonEmpty = selection.filterValues { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) {
            onChanged(emptyJsonObject())
            return
        }
        val out = buildJsonArray {
            nonEmpty.forEach { (groupId, ids) ->
                add(buildJsonObject {
                    put("group_id", groupId)
                    put("options_ids", ids.toJsonArray())
                })
            }
        }
        onChanged(buildJsonObject {
            put("@answer_type", task.type)
            put("groups", out)
        })
    }

    val groupLabelById = remember(groups) { groups.toMap() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        groups.forEachIndexed { groupIndex, group ->
            val groupId = group.first
            val groupLabel = group.second
            if (itemOptions.isEmpty()) return@forEachIndexed
            val selectedCount = selection[groupId]?.size ?: 0

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = groupLabel.ifBlank { "Группа ${groupIndex + 1}" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = if (selectedCount > 0) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Text(
                            text = if (selectedCount > 0) "$selectedCount выбр." else "Пусто",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            color = if (selectedCount > 0) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemOptions.forEachIndexed { itemIndex, option ->
                        val checked = selection[groupId]?.contains(option.id) == true
                        val assignedOtherGroup = if (!checked) {
                            selection.entries.firstOrNull { (otherId, ids) ->
                                otherId != groupId && option.id in ids
                            }?.key?.let { groupLabelById[it] }
                        } else {
                            null
                        }

                        val shape = rememberSegmentedItemShape(
                            index = itemIndex,
                            count = itemOptions.size,
                            selected = checked,
                        )
                        val container by animateColorAsState(
                            targetValue = if (checked) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            animationSpec = CdzMotion.effectsFastColor(),
                            label = "groupContainer",
                        )
                        val textColor by animateColorAsState(
                            targetValue = when {
                                checked -> MaterialTheme.colorScheme.onPrimaryContainer
                                assignedOtherGroup != null -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            animationSpec = CdzMotion.effectsFastColor(),
                            label = "groupText",
                        )

                        Surface(
                            shape = shape,
                            color = container,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = selection.mapValues { (_, ids) -> ids.toMutableSet() }
                                        .toMutableMap()
                                    next.values.forEach { ids -> ids.remove(option.id) }
                                    if (!checked) {
                                        next.getOrPut(groupId) { mutableSetOf() }.add(option.id)
                                    }
                                    selection = next
                                    commit()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 52.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary,
                                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                        uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    CdzOptionMedia(option)
                                    val label = option.label()
                                    if (label.isNotBlank()) {
                                        CdzRichText(
                                            text = label,
                                            spans = option.labelSpans(),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                                            ),
                                            color = textColor,
                                        )
                                    }
                                    if (!assignedOtherGroup.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f),
                                        ) {
                                            Text(
                                                text = "В группе: $assignedOtherGroup",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
}

@Composable
private fun UnsupportedAnswer(
    task: CdzTask,
    @Suppress("UNUSED_PARAMETER") answer: JsonObject,
    @Suppress("UNUSED_PARAMETER") onChanged: (JsonObject) -> Unit,
    onOpenInBrowser: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Неподдерживаемый интерактивный тип",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Формат «${task.type}» нельзя отправить как текст — откройте задание во встроенном браузере.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onOpenInBrowser != null) {
                FilledTonalButton(
                    onClick = onOpenInBrowser,
                    shape = PillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Открыть во встроенном браузере",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CdzOptionMedia(option: CdzOption) {
    CdzRemoteImage(option.imageUrl, option.description)
    if (option.video != null) {
        Text(
            text = "Видео в варианте — откройте во встроенном браузере",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun CdzOption.label(): String =
    text.ifBlank {
        description.ifBlank {
            if (imageUrl.isNotBlank() || video != null) "" else "Вариант"
        }
    }

private fun CdzOption.labelSpans(): List<CdzTextSpan> =
    if (text.isNotBlank()) textSpans else emptyList()

private fun Collection<String>.toJsonArray(): JsonArray = buildJsonArray {
    forEach { add(it) }
}

internal fun normalizeCdzNumberInput(raw: String): String? {
    val compact = raw
        .replace('−', '-')
        .replace('–', '-')
        .replace(" ", "")
        .replace("\u00A0", "")
    if (compact.isEmpty()) return ""

    val builder = StringBuilder()
    var hasSeparator = false
    for (ch in compact) {
        when {
            ch in '0'..'9' -> builder.append(ch)
            ch == '-' && builder.isEmpty() -> builder.append('-')
            ch == '.' || ch == ',' -> {
                if (hasSeparator) return null
                hasSeparator = true
                if (builder.isEmpty() || (builder.length == 1 && builder[0] == '-')) {
                    builder.append("0,")
                } else {
                    builder.append(',')
                }
            }
            else -> return null
        }
    }
    return builder.toString()
        .replace(Regex("^(-?)0+,"), "$10,")
        .replace(Regex("^(-?)0([1-9]+)"), "$1$2")
}

internal fun parseCdzNumber(raw: String): Double? {
    val normalized = raw
        .trim()
        .replace('−', '-')
        .replace('–', '-')
        .replace(',', '.')
        .replace(" ", "")
        .replace("\u00A0", "")
    if (normalized.isEmpty() || normalized == "-" || normalized.endsWith(".")) {
        return null
    }
    val value = normalized.toDoubleOrNull() ?: return null
    if (!value.isFinite()) return null
    return if (value == 0.0) 0.0 else value
}

internal fun formatCdzNumberDisplay(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return trimmed
        .replace('.', ',')
        .replace(Regex("^(-?)0+,"), "$10,")
        .replace(Regex("^(-?)0([1-9]+)"), "$1$2")
}
