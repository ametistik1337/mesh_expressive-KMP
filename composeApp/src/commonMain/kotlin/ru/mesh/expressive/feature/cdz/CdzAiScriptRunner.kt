@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package ru.mesh.expressive.feature.cdz

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import ru.mesh.expressive.data.remote.meshJson
import kotlin.uuid.Uuid

enum class CdzPromptMode {
    NORMAL,
    SCRIPT,
}

data class CdzExtractedExport(
    val imagesArray: JsonArray,
    val imageTagsByTask: Map<Int, List<String>>,
    val failedLinks: List<String> = emptyList(),
)

data class CdzAiParseResult(
    val answersByTaskId: Map<Long, JsonObject>,
    val totalInScript: Int,
    val warnings: List<String>,
    val error: String? = null,
)

/** Собирает список всех изображений из вопросов, вариантов и таблиц-сеток ЦДЗ. */
internal fun collectCdzImages(tasks: List<CdzTask>): CdzExtractedExport {
    val imageObjs = mutableListOf<JsonObject>()
    val seenImageUrls = linkedSetOf<String>()
    val tagsByTask = LinkedHashMap<Int, MutableList<String>>()

    fun addImage(taskNumber: Int, url: String, tag: String) {
        if (url.isBlank()) return
        val fullUrl = cdzAbsoluteUrl(url)
        if (fullUrl.isBlank()) return
        tagsByTask.getOrPut(taskNumber) { mutableListOf() }.add("$tag ($fullUrl)")
        if (!seenImageUrls.add(fullUrl)) return
        imageObjs += buildJsonObject {
            put("url", fullUrl)
            put("tag", tag)
        }
    }

    tasks.forEachIndexed { idx, task ->
        val taskNumber = idx + 1
        for (bIdx in 0 until task.question.size) {
            val block = task.question.optJSONObject(bIdx) ?: continue
            collectBlockImages(block, taskNumber, ::addImage)
            val content = block.optJSONArray("content")
            if (content != null) {
                for (pIdx in 0 until content.size) {
                    val part = content.optJSONObject(pIdx) ?: continue
                    collectBlockImages(part, taskNumber, ::addImage)
                }
            }
        }
        parseOptions(task.answer).forEachIndexed { oIdx, opt ->
            if (opt.imageUrl.isNotBlank()) {
                val desc = opt.description.ifBlank { opt.label().ifBlank { "Вариант ${indexToLetter(oIdx)}" } }
                addImage(taskNumber, opt.imageUrl, "Задание $taskNumber, вариант ${indexToLetter(oIdx)}: $desc")
            }
        }
        parseGrid(task.answer)?.let { grid ->
            grid.rows.forEach { r ->
                grid.columns.forEach { c ->
                    val cell = grid.cell(r, c)
                    if (cell != null && cell.imageUrl.isNotBlank()) {
                        val desc = cell.imageDescription.ifBlank { "Ячейка $r,$c" }
                        addImage(taskNumber, cell.imageUrl, "Задание $taskNumber ($r,$c): $desc")
                    }
                }
            }
        }
    }

    return CdzExtractedExport(
        imagesArray = buildJsonArray { imageObjs.forEach { add(it) } },
        imageTagsByTask = tagsByTask,
    )
}

/** Генерирует промпт для ИИ (обычный или JSON-DSL для автозаполнения). */
internal fun buildCdzPromptText(
    title: String,
    tasks: List<CdzTask>,
    mode: CdzPromptMode,
    copiedImagesCount: Int,
    failedImageLinks: List<String>,
    imageTagsByTask: Map<Int, List<String>>,
): String {
    val sb = StringBuilder()
    when (mode) {
        CdzPromptMode.NORMAL -> {
            sb.append("Реши следующие задания из ЦДЗ (тема: ")
            sb.append(title.ifBlank { "ЦДЗ" })
            sb.append("). Дай понятные, точные ответы по каждому номеру.\n\n")
        }
        CdzPromptMode.SCRIPT -> {
            sb.append("Реши задания из ЦДЗ (тема: ")
            sb.append(title.ifBlank { "ЦДЗ" })
            sb.append(") и верни JSON со СВОИМИ РЕШЁННЫМИ ОТВЕТАМИ для автозаполнения.\n")
            sb.append("Никаких заглушек: сначала прочитай вопрос и варианты каждого задания, затем вычисли правильный ответ и запиши его в поле \"answer\".\n")
            sb.append("Выводи только валидный JSON (можно внутри ```json ... ```).\n\n")
            sb.append("СТРУКТУРА JSON:\n")
            sb.append("{\n")
            sb.append("  \"answers\": [\n")
            sb.append("    { \"task\": <номер_задания>, \"answer\": <вычисленный_ответ> }\n")
            sb.append("  ]\n")
            sb.append("}\n\n")
            sb.append("ТИПЫ ПОЛЯ \"answer\":\n")
            sb.append("- single: строка с одной буквой верного варианта (например \"<буква>\")\n")
            sb.append("- multiple: массив букв всех верных вариантов (например [\"<буква1>\", \"<буква2>\"])\n")
            sb.append("- number: число (например 42 или 3.14)\n")
            sb.append("- number/interval: строка интервала (например \"[x; y)\")\n")
            sb.append("- string / free: строка с текстом ответа\n")
            sb.append("- order / order/multiple: массив букв в нужном порядке (или {\"G1\": [...], \"G2\": [...]})\n")
            sb.append("- match: объект {\"<буква_слева>\": \"<номер_справа>\", ...}\n")
            sb.append("- groups: объект {\"G1\": [\"<буква>\", ...], \"G2\": [...]}\n")
            sb.append("- inline / gap (выбор в тексте): объект {\"<номер_пропуска>\": \"<буква>\", ...}\n")
            sb.append("- gap/text/input (ввод в пропуски): объект {\"<номер_пропуска>\": \"<текст>\", ...}\n")
            sb.append("- table / grid: объект {\"<строка>,<столбец>\": \"<ответ_или_буква>\", ...}\n\n")
        }
    }

    if (copiedImagesCount > 0) {
        sb.append("[ВНИМАНИЕ: К этому сообщению прикреплены изображения ($copiedImagesCount шт.) из заданий, соотнеси их по меткам к номерам заданий.]\n\n")
    }
    if (failedImageLinks.isNotEmpty()) {
        sb.append("Ссылки на изображения, которые не удалось прикрепить автоматически:\n")
        failedImageLinks.forEach { sb.append("- ").append(it).append('\n') }
        sb.append('\n')
    }

    sb.append("=== ЗАДАНИЯ ===\n\n")

    tasks.forEachIndexed { idx, task ->
        val taskNumber = idx + 1
        sb.append("Задание $taskNumber [${shortTypeHint(task.type)}]:\n")

        val questionText = extractQuestionText(task)
        if (questionText.isNotBlank()) {
            sb.append(questionText).append('\n')
        }

        imageTagsByTask[taskNumber]?.forEach { tag ->
            sb.append("  [Изображение: ").append(tag).append("]\n")
        }

        val parsedOptions = parseOptions(task.answer)
        when {
            task.type == "answer/match" ||
                task.type == "answer/match/timeline" ||
                task.type == "answer/match/rebus" -> {
                val left = parsedOptions.filter { it.source }
                val right = parsedOptions.filterNot { it.source }
                sb.append("  Левый столбец:\n")
                left.forEachIndexed { i, opt ->
                    sb.append("    ").append(indexToLetter(i)).append(") ").append(optionDesc(opt)).append('\n')
                }
                sb.append("  Правый столбец:\n")
                right.forEachIndexed { i, opt ->
                    sb.append("    ").append(i + 1).append(") ").append(optionDesc(opt)).append('\n')
                }
                if (mode == CdzPromptMode.SCRIPT) {
                    val lastLeft = if (left.isNotEmpty()) indexToLetter(left.lastIndex) else "a"
                    val maxRight = right.size.coerceAtLeast(1)
                    sb.append("  Тип answer: словарь вида {\"<буква a..$lastLeft>\": \"<номер 1..$maxRight>\", ...}\n")
                }
            }
            task.type == "answer/groups" -> {
                val groups = parsedOptions.filter { it.isGroup }
                val items = parsedOptions.filterNot { it.isGroup }
                sb.append("  Группы:\n")
                groups.forEachIndexed { i, opt ->
                    sb.append("    G").append(i + 1).append(": ").append(optionDesc(opt)).append('\n')
                }
                sb.append("  Элементы:\n")
                items.forEachIndexed { i, opt ->
                    sb.append("    ").append(indexToLetter(i)).append(") ").append(optionDesc(opt)).append('\n')
                }
                if (mode == CdzPromptMode.SCRIPT) {
                    val lastItem = if (items.isNotEmpty()) indexToLetter(items.lastIndex) else "a"
                    val gList = groups.indices.joinToString(", ") { "\"G${it + 1}\": [\"<буквы a..$lastItem>\"]" }
                    sb.append("  Тип answer: словарь {$gList}\n")
                }
            }
            isInlineChoice(task.type) -> {
                val gaps = parseInlineChoices(task.answer)
                if (gaps.isNotEmpty()) {
                    gaps.forEachIndexed { gIdx, choice ->
                        sb.append("  Пропуск ").append(gIdx + 1).append(": ")
                        val optsLine = choice.options.mapIndexed { oIdx, opt ->
                            "${indexToLetter(oIdx)}) ${optionDesc(opt)}"
                        }.joinToString(" | ")
                        sb.append(optsLine).append('\n')
                    }
                    if (mode == CdzPromptMode.SCRIPT) {
                        val gHints = gaps.indices.joinToString(", ") { "\"${it + 1}\": \"<буква>\"" }
                        sb.append("  Тип answer: словарь {$gHints}\n")
                    }
                } else if (parsedOptions.isNotEmpty()) {
                    sb.append("  Варианты:\n")
                    parsedOptions.forEachIndexed { i, opt ->
                        sb.append("    ").append(indexToLetter(i)).append(") ").append(optionDesc(opt)).append('\n')
                    }
                }
            }
            isGapTextInput(task.type) -> {
                val gaps = parseGapTextInputs(task.answer)
                sb.append("  Пропуски для ввода: ").append(gaps.size).append(" шт.\n")
                if (mode == CdzPromptMode.SCRIPT && gaps.isNotEmpty()) {
                    val gHints = gaps.indices.joinToString(", ") { "\"${it + 1}\": \"<текст>\"" }
                    sb.append("  Тип answer: словарь {$gHints}\n")
                }
            }
            task.type == "answer/order/multiple" -> {
                val groups = parseOrderMultiple(task.answer)
                groups.forEachIndexed { gIdx, group ->
                    sb.append("  Цепочка G").append(gIdx + 1).append(": ")
                    val optsLine = group.options.mapIndexed { oIdx, opt ->
                        "${indexToLetter(oIdx)}) ${optionDesc(opt)}"
                    }.joinToString(" | ")
                    sb.append(optsLine).append('\n')
                }
                if (mode == CdzPromptMode.SCRIPT && groups.isNotEmpty()) {
                    val gHints = groups.indices.joinToString(", ") { gIdx ->
                        val lastL = indexToLetter(groups[gIdx].options.lastIndex.coerceAtLeast(0))
                        "\"G${gIdx + 1}\": [\"<буквы a..$lastL>\"]"
                    }
                    sb.append("  Тип answer: словарь {$gHints}\n")
                }
            }
            task.type == "answer/table" -> {
                parseTable(task.answer)?.let { table ->
                    sb.append("  Таблица (координаты строка,столбец от 0):\n")
                    val inputCoords = mutableListOf<String>()
                    for (r in 0 until table.rows) {
                        val cols = mutableListOf<String>()
                        for (c in 0 until table.columns) {
                            if (table.isInput(r, c)) {
                                val coord = "$r,$c"
                                inputCoords += coord
                                cols += "[ввод $coord]"
                            } else {
                                cols += table.value(r, c).ifBlank { "-" }
                            }
                        }
                        sb.append("    ").append(cols.joinToString(" | ")).append('\n')
                    }
                    if (mode == CdzPromptMode.SCRIPT && inputCoords.isNotEmpty()) {
                        sb.append("  Тип answer: словарь {${inputCoords.joinToString(", ") { "\"$it\": \"<ответ>\"" }}}\n")
                    }
                }
            }
            task.type == "answer/grid" -> {
                parseGrid(task.answer)?.let { grid ->
                    sb.append("  Сетка:\n")
                    val formatHints = mutableListOf<String>()
                    grid.rows.forEach { r ->
                        val rowStr = grid.columns.joinToString(" | ") { c ->
                            val cell = grid.cell(r, c)
                            when {
                                cell == null -> "-"
                                cell.input -> {
                                    val coord = "$r,$c"
                                    if (cell.options.isNotEmpty()) {
                                        val optsStr = cell.options.mapIndexed { i, o ->
                                            "${indexToLetter(i)}) ${optionDesc(o)}"
                                        }.joinToString(", ")
                                        val lastOpt = indexToLetter(cell.options.lastIndex)
                                        formatHints += "\"$coord\": ${if (cell.multiple) "[\"<буквы a..$lastOpt>\"]" else "\"<буква a..$lastOpt>\""}"
                                        "[выбор $coord: $optsStr]"
                                    } else {
                                        formatHints += "\"$coord\": \"<текст>\""
                                        "[ввод $coord]"
                                    }
                                }
                                cell.imageUrl.isNotBlank() && cell.text.isBlank() -> "[фото $r,$c]"
                                else -> cell.text.ifBlank { "-" }
                            }
                        }
                        sb.append("    ").append(rowStr).append('\n')
                    }
                    if (mode == CdzPromptMode.SCRIPT && formatHints.isNotEmpty()) {
                        sb.append("  Тип answer: словарь {${formatHints.joinToString(", ")}}\n")
                    }
                }
            }
            parsedOptions.isNotEmpty() -> {
                sb.append("  Варианты:\n")
                parsedOptions.forEachIndexed { i, opt ->
                    sb.append("    ").append(indexToLetter(i)).append(") ").append(optionDesc(opt)).append('\n')
                }
                if (mode == CdzPromptMode.SCRIPT) {
                    val lastLetter = indexToLetter(parsedOptions.lastIndex)
                    val hint = when (task.type) {
                        "answer/multiple" -> "массив из верных букв (диапазон a..$lastLetter)"
                        "answer/order" -> "массив всех букв a..$lastLetter в правильном порядке"
                        else -> "одна верная буква из диапазона a..$lastLetter"
                    }
                    sb.append("  Тип answer: $hint\n")
                }
            }
            else -> {
                if (mode == CdzPromptMode.SCRIPT) {
                    val hint = when (task.type) {
                        "answer/number" -> "одно число (int/float)"
                        "answer/number/interval" -> "строка интервала (например \"[x; y)\")"
                        else -> "строка с ответом"
                    }
                    sb.append("  Тип answer (ввод): $hint\n")
                }
            }
        }
        sb.append('\n')
    }

    return sb.toString().trim()
}

/** Разбирает сгенерированный нейросетью JSON-скрипт и переводит ответы в нативный формат API МЭШ. */
internal fun parseAiScriptResponse(rawScript: String, tasks: List<CdzTask>): CdzAiParseResult {
    val jsonText = extractJsonPayload(rawScript)
    if (jsonText.isNullOrBlank()) {
        return CdzAiParseResult(
            answersByTaskId = emptyMap(),
            totalInScript = 0,
            warnings = emptyList(),
            error = "В тексте не найден валидный JSON. Проверьте формат ответа нейросети.",
        )
    }

    val entries = parseScriptEntries(jsonText)
    if (entries == null) {
        return CdzAiParseResult(
            answersByTaskId = emptyMap(),
            totalInScript = 0,
            warnings = emptyList(),
            error = "Не удалось прочитать JSON-структуру. Ожидается {\"answers\": [{\"task\": 1, \"answer\": ...}]}.",
        )
    }

    val result = LinkedHashMap<Long, JsonObject>()
    val warnings = mutableListOf<String>()

    entries.forEach { (taskNum, rawValue) ->
        if (taskNum !in 1..tasks.size) {
            warnings += "Задание $taskNum: такого номера нет в тесте"
            return@forEach
        }
        val task = tasks[taskNum - 1]
        if (rawValue == null || rawValue is JsonNull) {
            warnings += "Задание $taskNum: пустой ответ"
            return@forEach
        }
        val (built, errorMsg) = convertTaskAnswer(taskNum, task, rawValue)
        if (built != null && hasAnswer(built)) {
            result[task.id] = built
        } else {
            warnings += errorMsg ?: "Задание $taskNum: не удалось распознать ответ"
        }
    }

    if (result.isEmpty() && warnings.isEmpty()) {
        return CdzAiParseResult(
            answersByTaskId = emptyMap(),
            totalInScript = 0,
            warnings = emptyList(),
            error = "В скрипте не найдено ни одного ответа.",
        )
    }

    return CdzAiParseResult(
        answersByTaskId = result,
        totalInScript = entries.size,
        warnings = warnings,
    )
}

private fun parseScriptEntries(jsonText: String): List<Pair<Int, JsonElement?>>? {
    val trimmed = jsonText.trim()
    val items = mutableListOf<Pair<Int, JsonElement?>>()
    val element = runCatching { meshJson.parseToJsonElement(trimmed) }.getOrNull() ?: return null

    if (element is JsonArray) {
        for (i in 0 until element.size) {
            val obj = element.optJSONObject(i) ?: continue
            val num = extractTaskNumber(obj) ?: (i + 1)
            val ans = obj["answer"] ?: obj["value"] ?: obj["ans"]
            items += num to ans
        }
        return items
    }

    if (element is JsonObject) {
        val arr = element.optJSONArray("answers")
            ?: element.optJSONArray("tasks")
            ?: element.optJSONArray("solutions")
        if (arr != null) {
            for (i in 0 until arr.size) {
                val entry = arr.optJSONObject(i) ?: continue
                val num = extractTaskNumber(entry) ?: (i + 1)
                val ans = entry["answer"] ?: entry["value"] ?: entry["ans"]
                items += num to ans
            }
            return items
        }

        var foundNumericKey = false
        element.forEach { (key, value) ->
            val num = key.trim().toIntOrNull()
            if (num != null) {
                foundNumericKey = true
                items += num to value
            }
        }
        if (foundNumericKey) {
            return items.sortedBy { it.first }
        }
    }

    return null
}

private fun extractTaskNumber(obj: JsonObject): Int? {
    val raw = obj["task"] ?: obj["number"] ?: obj["num"] ?: obj["index"]
    val prim = raw as? JsonPrimitive ?: return null
    return prim.intOrNull ?: prim.contentOrNull?.trim()?.toIntOrNull()
}

private fun extractJsonPayload(raw: String): String? {
    val fenced = Regex("```(?:json|javascript|typescript|ts|js)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        .findAll(raw)
        .map { it.groupValues[1].trim() }
        .firstOrNull { it.startsWith("{") || it.startsWith("[") }
    if (fenced != null) return fenced

    val startObj = raw.indexOf('{')
    val startArr = raw.indexOf('[')
    val start = when {
        startObj >= 0 && startArr >= 0 -> minOf(startObj, startArr)
        startObj >= 0 -> startObj
        startArr >= 0 -> startArr
        else -> return null
    }
    val openChar = raw[start]
    val closeChar = if (openChar == '{') '}' else ']'

    var depth = 0
    var inString = false
    var escaped = false
    for (i in start until raw.length) {
        val ch = raw[i]
        if (escaped) {
            escaped = false
            continue
        }
        if (ch == '\\' && inString) {
            escaped = true
            continue
        }
        if (ch == '"') {
            inString = !inString
            continue
        }
        if (!inString) {
            if (ch == openChar) depth++
            else if (ch == closeChar) {
                depth--
                if (depth == 0) {
                    return raw.substring(start, i + 1)
                }
            }
        }
    }
    return null
}

private fun convertTaskAnswer(
    taskNum: Int,
    task: CdzTask,
    raw: JsonElement,
): Pair<JsonObject?, String?> {
    val options = parseOptions(task.answer)
    return when {
        task.type == "answer/single" -> {
            val picked = when (raw) {
                is JsonArray -> if (raw.isNotEmpty()) raw[0] else null
                else -> raw
            }
            val opt = resolveOption(picked, options)
                ?: return null to "Задание $taskNum: вариант '${rawToString(picked)}' не найден"
            buildJsonObject {
                put("@answer_type", task.type)
                put("id", opt.id)
            } to null
        }
        task.type == "answer/multiple" -> {
            val arr = toItemList(raw)
            val ids = arr.mapNotNull { resolveOption(it, options)?.id }.distinct()
            if (ids.isEmpty()) {
                return null to "Задание $taskNum: ни один из вариантов не распознан"
            }
            buildJsonObject {
                put("@answer_type", task.type)
                put("ids", buildJsonArray { ids.forEach { add(it) } })
            } to null
        }
        task.type == "answer/free" -> {
            val text = rawToString(raw).trim()
            if (text.isBlank()) return null to "Задание $taskNum: пустой текстовый ответ"
            buildJsonObject {
                put("@answer_type", task.type)
                put("string", text)
                put("files", emptyJsonArray())
            } to null
        }
        task.type == "answer/number" -> {
            val parsedNum = parseFlexibleNumber(rawToString(raw))
                ?: return null to "Задание $taskNum: '${rawToString(raw).trim()}' не является числом"
            buildJsonObject {
                put("@answer_type", task.type)
                put("number", buildJsonArray {
                    if (parsedNum % 1.0 == 0.0) add(parsedNum.toLong()) else add(parsedNum)
                })
            } to null
        }
        task.type == "answer/number/interval" -> {
            val text = rawToString(raw).trim()
            if (text.isBlank()) return null to "Задание $taskNum: пустой интервал"
            buildJsonObject {
                put("@answer_type", task.type)
                put("number", text)
            } to null
        }
        task.type == "answer/string" -> {
            val text = when (raw) {
                is JsonArray -> (0 until raw.size).firstNotNullOfOrNull {
                    rawToString(raw[it]).trim().takeIf { s -> s.isNotEmpty() }
                }
                else -> rawToString(raw).trim().takeIf { it.isNotEmpty() }
            } ?: return null to "Задание $taskNum: пустой строковый ответ"
            buildJsonObject {
                put("@answer_type", task.type)
                put("string", buildJsonArray { add(text) })
                put("caseSensitive", false)
            } to null
        }
        task.type == "answer/string/multiple" -> {
            val strings = when (raw) {
                is JsonArray -> (0 until raw.size).mapNotNull {
                    rawToString(raw[it]).trim().takeIf { s -> s.isNotEmpty() }
                }
                else -> listOfNotNull(rawToString(raw).trim().takeIf { it.isNotEmpty() })
            }
            if (strings.isEmpty()) return null to "Задание $taskNum: пустой строковый ответ"
            val answersArr = buildJsonArray {
                strings.forEachIndexed { idx, s ->
                    add(buildJsonObject {
                        put("id", Uuid.random().toString())
                        put("strings", buildJsonArray { add(s) })
                        put("num", idx)
                        put("group", 0)
                    })
                }
            }
            buildJsonObject {
                put("@answer_type", task.type)
                put("answers", answersArr)
                put("case_sensitive", false)
                put("with_order", false)
            } to null
        }
        task.type == "answer/order" -> {
            val items = toItemList(raw)
            val resolved = items.mapNotNull { resolveOption(it, options)?.id }.distinct().toMutableList()
            if (resolved.isEmpty()) {
                return null to "Задание $taskNum: не удалось распознать порядок элементов"
            }
            options.forEach { opt ->
                if (opt.id !in resolved) resolved += opt.id
            }
            buildJsonObject {
                put("@answer_type", task.type)
                put("ids_order", buildJsonArray { resolved.forEach { add(it) } })
            } to null
        }
        task.type == "answer/match" ||
            task.type == "answer/match/timeline" ||
            task.type == "answer/match/rebus" -> {
            val left = options.filter { it.source }
            val right = options.filterNot { it.source }
            val obj = toMatchObject(raw, left)
                ?: return null to "Задание $taskNum: для сопоставления ожидается JSON-объект {\"a\": \"1\"}"
            val pairs = LinkedHashMap<String, String>()
            obj.forEach { (leftKey, rightVal) ->
                val leftOpt = resolveOption(JsonPrimitive(leftKey), left) ?: return@forEach
                val rightOpt = resolveOption(rightVal, right) ?: return@forEach
                pairs[leftOpt.id] = rightOpt.id
            }
            if (pairs.isEmpty()) {
                return null to "Задание $taskNum: не удалось сопоставить ни одну пару"
            }
            val baseMatch = matchAnswer(pairs)
            buildJsonObject {
                baseMatch.forEach { (k, v) -> put(k, v) }
                put("@answer_type", task.type)
            } to null
        }
        task.type == "answer/groups" -> {
            val groups = options.filter { it.isGroup }
            val items = options.filterNot { it.isGroup }
            val obj = raw as? JsonObject
                ?: return null to "Задание $taskNum: для групп ожидается JSON-объект {\"G1\": [\"a\"]}"
            val groupEntries = mutableListOf<JsonObject>()
            obj.forEach { (gKey, gVal) ->
                val groupOpt = resolveGroup(gKey, groups) ?: return@forEach
                val assigned = toItemList(gVal)
                    .mapNotNull { resolveOption(it, items)?.id }
                    .distinct()
                if (assigned.isNotEmpty()) {
                    groupEntries += buildJsonObject {
                        put("group_id", groupOpt.id)
                        put("options_ids", buildJsonArray { assigned.forEach { add(it) } })
                    }
                }
            }
            if (groupEntries.isEmpty()) {
                return null to "Задание $taskNum: не распознано ни одной группы"
            }
            buildJsonObject {
                put("@answer_type", task.type)
                put("groups", buildJsonArray { groupEntries.forEach { add(it) } })
            } to null
        }
        isInlineChoice(task.type) -> {
            val gaps = parseInlineChoices(task.answer)
            if (gaps.isEmpty()) return null to "Задание $taskNum: пропуски не найдены"
            val selections = mutableListOf<CdzInlineSelection>()
            when (raw) {
                is JsonObject -> {
                    raw.forEach { (k, v) ->
                        val gapIdx = k.trim().toIntOrNull()?.minus(1)
                        val gap = if (gapIdx != null && gapIdx in gaps.indices) gaps[gapIdx]
                        else gaps.firstOrNull { it.positionId == k }
                        if (gap != null) {
                            val opt = resolveOption(v, gap.options) ?: return@forEach
                            selections += CdzInlineSelection(gap.textId, gap.positionId, opt.id)
                        }
                    }
                }
                is JsonArray -> {
                    gaps.forEachIndexed { idx, gap ->
                        if (idx < raw.size) {
                            val opt = resolveOption(raw[idx], gap.options)
                            if (opt != null) {
                                selections += CdzInlineSelection(gap.textId, gap.positionId, opt.id)
                            }
                        }
                    }
                }
                else -> return null to "Задание $taskNum: для пропусков ожидается объект {\"1\": \"a\"} или массив"
            }
            if (selections.isEmpty()) {
                return null to "Задание $taskNum: не удалось сопоставить ответы к пропускам"
            }
            inlineAnswer(task.type, selections) to null
        }
        isGapTextInput(task.type) -> {
            val gaps = parseGapTextInputs(task.answer)
            if (gaps.isEmpty()) return null to "Задание $taskNum: пропуски для ввода не найдены"
            val entries = mutableListOf<Triple<String, String, String>>()
            when (raw) {
                is JsonObject -> {
                    raw.forEach { (k, v) ->
                        val gapIdx = k.trim().toIntOrNull()?.minus(1)
                        val gap = if (gapIdx != null && gapIdx in gaps.indices) gaps[gapIdx]
                        else gaps.firstOrNull { it.positionId == k }
                        if (gap != null) {
                            val text = rawToString(v).trim()
                            if (text.isNotEmpty()) {
                                entries += Triple(gap.textId, gap.positionId, text)
                            }
                        }
                    }
                }
                is JsonArray -> {
                    gaps.forEachIndexed { idx, gap ->
                        if (idx < raw.size) {
                            val text = rawToString(raw[idx]).trim()
                            if (text.isNotEmpty()) {
                                entries += Triple(gap.textId, gap.positionId, text)
                            }
                        }
                    }
                }
                else -> return null to "Задание $taskNum: для пропусков ввода ожидается объект {\"1\": \"текст\"} или массив"
            }
            if (entries.isEmpty()) {
                return null to "Задание $taskNum: ни один пропуск не заполнен"
            }
            gapTextInputAnswer(entries) to null
        }
        task.type == "answer/order/multiple" -> {
            val groups = parseOrderMultiple(task.answer)
            if (groups.isEmpty()) return null to "Задание $taskNum: цепочки не найдены"
            val obj = raw as? JsonObject
                ?: return null to "Задание $taskNum: ожидается объект {\"G1\": [\"a\", ...]}"
            val grouped = LinkedHashMap<String, List<String>>()
            groups.forEachIndexed { idx, group ->
                val rawList = obj["G${idx + 1}"] ?: obj["${idx + 1}"] ?: obj[group.groupId]
                val items = toItemList(rawList)
                val resolved = items.mapNotNull { resolveOption(it, group.options)?.id }.distinct().toMutableList()
                if (resolved.isNotEmpty()) {
                    group.options.forEach { opt ->
                        if (opt.id !in resolved) resolved += opt.id
                    }
                    grouped[group.groupId] = resolved
                }
            }
            if (grouped.isEmpty()) {
                return null to "Задание $taskNum: не распознано ни одной цепочки"
            }
            orderMultipleAnswer(grouped) to null
        }
        task.type == "answer/table" -> {
            val table = parseTable(task.answer)
                ?: return null to "Задание $taskNum: таблица не найдена"
            val values = LinkedHashMap<Pair<Int, Int>, String>()
            when (raw) {
                is JsonObject -> {
                    raw.forEach { (k, v) ->
                        val coord = parseCoordKey(k) ?: return@forEach
                        if (!table.isInput(coord.first, coord.second)) return@forEach
                        val text = rawToString(v).trim()
                        if (text.isNotEmpty()) values[coord] = text
                    }
                }
                is JsonArray -> {
                    for (i in 0 until raw.size) {
                        val cellObj = raw.optJSONObject(i) ?: continue
                        val r = cellObj.optInt("row", -1)
                        val c = cellObj.optInt("col", cellObj.optInt("column", -1))
                        if (r >= 0 && c >= 0 && table.isInput(r, c)) {
                            val text = rawToString(cellObj["value"] ?: cellObj["answer"]).trim()
                            if (text.isNotEmpty()) values[r to c] = text
                        }
                    }
                }
                else -> return null to "Задание $taskNum: для таблицы ожидается объект {\"r,c\": \"текст\"}"
            }
            if (values.isEmpty()) {
                return null to "Задание $taskNum: ни одна ячейка таблицы не заполнена"
            }
            tableAnswer(task.type, values) to null
        }
        task.type == "answer/grid" -> {
            val grid = parseGrid(task.answer)
                ?: return null to "Задание $taskNum: сетка не найдена"
            val obj = raw as? JsonObject
                ?: return null to "Задание $taskNum: для сетки ожидается JSON-объект {\"r,c\": ...}"
            val values = LinkedHashMap<Pair<Int, Int>, CdzGridValue>()
            obj.forEach { (k, v) ->
                val coord = parseCoordKey(k) ?: return@forEach
                val cell = grid.cell(coord.first, coord.second) ?: return@forEach
                if (!cell.input) return@forEach
                if (cell.options.isNotEmpty()) {
                    val pickedIds = toItemList(v).mapNotNull { resolveOption(it, cell.options)?.id }.distinct()
                    if (pickedIds.isNotEmpty()) {
                        values[coord] = CdzGridValue(optionIds = pickedIds)
                    }
                } else {
                    val text = rawToString(v).trim()
                    if (text.isNotEmpty()) {
                        values[coord] = CdzGridValue(manual = text)
                    }
                }
            }
            if (values.isEmpty()) {
                return null to "Задание $taskNum: ни одна ячейка сетки не заполнена"
            }
            gridAnswer(task.type, values, grid) to null
        }
        else -> null to "Задание $taskNum: тип '${task.type}' пока не поддерживается автозаполнением"
    }
}

private fun toItemList(raw: JsonElement?): List<JsonElement?> = when (raw) {
    null, is JsonNull -> emptyList()
    is JsonArray -> raw.toList()
    is JsonObject -> {
        val out = mutableListOf<JsonElement?>()
        raw.forEach { (k, v) ->
            val prim = v as? JsonPrimitive
            if (prim?.booleanOrNull == true || prim?.contentOrNull?.equals("true", ignoreCase = true) == true) {
                out += JsonPrimitive(k)
            }
        }
        out
    }
    is JsonPrimitive -> {
        if (!raw.isString) {
            listOf(raw)
        } else {
            val t = raw.content.trim()
            when {
                t.isEmpty() -> emptyList()
                t.startsWith("[") -> (runCatching { meshJson.parseToJsonElement(t) as? JsonArray }.getOrNull())?.toList()
                    ?: listOf(JsonPrimitive(t))
                t.contains(';') || t.contains('\n') -> t.split(Regex("[;\n]+")).map { it.trim() }.filter { it.isNotEmpty() }.map { JsonPrimitive(it) }
                t.contains(',') -> t.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { JsonPrimitive(it) }
                t.length in 2..6 && t.all { it in 'a'..'z' || it in 'A'..'Z' || it in 'а'..'я' || it in 'А'..'Я' } ->
                    t.map { JsonPrimitive(it.toString()) }
                else -> listOf(JsonPrimitive(t))
            }
        }
    }
}

private fun toMatchObject(raw: JsonElement?, leftOptions: List<CdzOption>): JsonObject? {
    when (raw) {
        is JsonObject -> return raw
        is JsonArray -> {
            val entries = linkedMapOf<String, JsonElement>()
            for (i in 0 until raw.size) {
                val item = raw[i]
                when (item) {
                    is JsonArray -> if (item.size >= 2) {
                        val k = rawToString(item[0])
                        if (k.isNotBlank()) entries[k] = item[1]
                    }
                    is JsonObject -> {
                        val l = item["left"] ?: item["source"] ?: item["key"]
                        val r = item["right"] ?: item["target"] ?: item["value"]
                        if (l != null && r != null) {
                            entries[rawToString(l)] = r
                        } else {
                            item.forEach { (k, v) -> entries[k] = v }
                        }
                    }
                    else -> {
                        val s = rawToString(item).trim()
                        val m = Regex("""^([A-Za-zА-Яа-я0-9]+)\s*(?:->|→|[-:=])\s*(.+)$""").find(s)
                        if (m != null) {
                            entries[m.groupValues[1].trim()] = JsonPrimitive(m.groupValues[2].trim())
                        } else if (i in leftOptions.indices && s.isNotBlank()) {
                            entries[leftOptions[i].id] = JsonPrimitive(s)
                        }
                    }
                }
            }
            if (entries.isEmpty()) return null
            return buildJsonObject { entries.forEach { (k, v) -> put(k, v) } }
        }
        is JsonPrimitive -> {
            val t = raw.content.trim()
            if (t.isBlank()) return null
            if (t.startsWith("{")) return runCatching { meshJson.parseToJsonElement(t) as? JsonObject }.getOrNull()
            if (t.startsWith("[")) return runCatching { meshJson.parseToJsonElement(t) as? JsonArray }.getOrNull()?.let { toMatchObject(it, leftOptions) }
            val entries = linkedMapOf<String, JsonElement>()
            t.split(Regex("[,;\n]+")).forEach { part ->
                val m = Regex("""^([A-Za-zА-Яа-я0-9]+)\s*(?:->|→|[-:=])\s*(.+)$""").find(part.trim())
                if (m != null) entries[m.groupValues[1].trim()] = JsonPrimitive(m.groupValues[2].trim())
            }
            if (entries.isEmpty()) return null
            return buildJsonObject { entries.forEach { (k, v) -> put(k, v) } }
        }
        else -> return null
    }
}

private fun parseFlexibleNumber(raw: String): Double? {
    var text = raw.trim()
        .replace('−', '-')
        .replace('–', '-')
        .replace('\u00A0', ' ')
        .replace(',', '.')
    if (text.isBlank()) return null
    text = text.replace(Regex("""^[A-Za-zА-Яа-я]+\s*=\s*"""), "").trim()
    val frac = Regex("""^(-?\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)$""").find(text)
    if (frac != null) {
        val num = frac.groupValues[1].toDoubleOrNull()
        val den = frac.groupValues[2].toDoubleOrNull()
        if (num != null && den != null && den != 0.0) return num / den
    }
    val compact = text.replace(" ", "")
    compact.toDoubleOrNull()?.let { return it }
    val numMatch = Regex("""-?\d+(?:\.\d+)?""").find(compact)
    return numMatch?.value?.toDoubleOrNull()
}

private fun rawToString(raw: JsonElement?): String = when (raw) {
    null, is JsonNull -> ""
    is JsonPrimitive -> {
        if (raw.isString) {
            raw.content
        } else {
            val d = raw.doubleOrNull
            if (d != null && d % 1.0 == 0.0) raw.longOrNull?.toString() ?: raw.content
            else raw.content
        }
    }
    is JsonArray -> (0 until raw.size).joinToString("; ") { rawToString(raw[it]) }
    is JsonObject -> raw.toString()
}

private fun normalizeOptionText(value: String): String =
    value.trim()
        .replace('\u00A0', ' ')
        .replace('−', '-')
        .replace('–', '-')
        .replace(Regex("""\s+"""), " ")

private fun resolveOption(raw: JsonElement?, options: List<CdzOption>): CdzOption? {
    if (raw == null || raw is JsonNull || options.isEmpty()) return null
    val rawText = rawToString(raw)
    val token = normalizeOptionText(rawText)
    if (token.isBlank()) return null

    options.firstOrNull { it.id == token }?.let { return it }
    options.firstOrNull { normalizeOptionText(it.label()).equals(token, ignoreCase = true) }?.let { return it }
    options.firstOrNull { normalizeOptionText(it.description).equals(token, ignoreCase = true) }?.let { return it }

    val cleanToken = token.trimEnd(')', '.', ':').trim().lowercase()
    letterToIndex(cleanToken)?.let { idx ->
        if (idx in options.indices) return options[idx]
    }
    val prefixMatch = Regex("""^([A-Za-zА-Яа-я]|\d+)[).:]\s*(.+)$""").find(token)
    if (prefixMatch != null) {
        val marker = prefixMatch.groupValues[1].lowercase()
        val body = normalizeOptionText(prefixMatch.groupValues[2])
        options.firstOrNull { normalizeOptionText(it.label()).equals(body, ignoreCase = true) }?.let { return it }
        letterToIndex(marker)?.let { idx -> if (idx in options.indices) return options[idx] }
        marker.toIntOrNull()?.let { n -> if (n - 1 in options.indices) return options[n - 1] }
    }

    if (raw is JsonPrimitive && !raw.isString) {
        val n = raw.intOrNull
        if (n != null && (n - 1) in options.indices) return options[n - 1]
    }
    cleanToken.toIntOrNull()?.let { n ->
        val idx = n - 1
        if (idx in options.indices) return options[idx]
    }

    return null
}

private fun resolveGroup(raw: String, groups: List<CdzOption>): CdzOption? {
    val t = raw.trim()
    if (t.isBlank() || groups.isEmpty()) return null
    groups.firstOrNull { it.id == t }?.let { return it }
    val clean = t.lowercase().removePrefix("g").trimEnd(')', '.', ':').trim()
    clean.toIntOrNull()?.let { num ->
        val idx = num - 1
        if (idx in groups.indices) return groups[idx]
    }
    letterToIndex(clean)?.let { idx ->
        if (idx in groups.indices) return groups[idx]
    }
    return groups.firstOrNull { it.label().trim().equals(t, ignoreCase = true) }
}

private fun parseCoordKey(key: String): Pair<Int, Int>? {
    val parts = key.trim().split(',', ';', ':', 'x', 'X')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (parts.size != 2) return null
    val r = parts[0].toIntOrNull() ?: return null
    val c = parts[1].toIntOrNull() ?: return null
    return r to c
}

private fun indexToLetter(index: Int): String {
    if (index < 26) return ('a' + index).toString()
    val first = ('a' + (index / 26) - 1)
    val second = ('a' + (index % 26))
    return "$first$second"
}

private fun letterToIndex(token: String): Int? {
    val ruMap = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
    if (token.length == 1) {
        val ch = token[0]
        if (ch in 'a'..'z') return ch - 'a'
        val ruIdx = ruMap.indexOf(ch)
        if (ruIdx >= 0) return ruIdx
    }
    if (token.length == 2 && token[0] in 'a'..'z' && token[1] in 'a'..'z') {
        return (token[0] - 'a' + 1) * 26 + (token[1] - 'a')
    }
    return null
}

private fun optionDesc(opt: CdzOption): String {
    val l = toAsciiMathScripts(opt.label())
    val d = toAsciiMathScripts(opt.description)
    return when {
        l.isNotBlank() -> l
        d.isNotBlank() -> "[Фото: $d]"
        opt.imageUrl.isNotBlank() -> "[Фото]"
        else -> "(пусто)"
    }
}

private val unicodeSuperscriptToAscii = mapOf(
    '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
    '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
    '⁺' to '+', '⁻' to '-', '⁼' to '=', '⁽' to '(', '⁾' to ')',
    'ᵃ' to 'a', 'ᵇ' to 'b', 'ᶜ' to 'c', 'ᵈ' to 'd', 'ᵉ' to 'e',
    'ᶠ' to 'f', 'ᵍ' to 'g', 'ʰ' to 'h', 'ⁱ' to 'i', 'ʲ' to 'j',
    'ᵏ' to 'k', 'ˡ' to 'l', 'ᵐ' to 'm', 'ⁿ' to 'n', 'ᵒ' to 'o',
    'ᵖ' to 'p', 'ʳ' to 'r', 'ˢ' to 's', 'ᵗ' to 't', 'ᵘ' to 'u',
    'ᵛ' to 'v', 'ʷ' to 'w', 'ˣ' to 'x', 'ʸ' to 'y', 'ᶻ' to 'z',
)

private val unicodeSubscriptToAscii = mapOf(
    '₀' to '0', '₁' to '1', '₂' to '2', '₃' to '3', '₄' to '4',
    '₅' to '5', '₆' to '6', '₇' to '7', '₈' to '8', '₉' to '9',
    '₊' to '+', '₋' to '-', '₌' to '=', '₍' to '(', '₎' to ')',
    'ₐ' to 'a', 'ₑ' to 'e', 'ₕ' to 'h', 'ᵢ' to 'i', 'ⱼ' to 'j',
    'ₖ' to 'k', 'ₗ' to 'l', 'ₘ' to 'm', 'ₙ' to 'n', 'ₒ' to 'o',
    'ₚ' to 'p', 'ᵣ' to 'r', 'ₛ' to 's', 'ₜ' to 't', 'ᵤ' to 'u',
    'ᵥ' to 'v', 'ₓ' to 'x',
)

private fun toAsciiMathScripts(text: String): String {
    if (text.isEmpty()) return text
    val out = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        when {
            ch in unicodeSuperscriptToAscii -> {
                val group = StringBuilder()
                while (i < text.length && text[i] in unicodeSuperscriptToAscii) {
                    group.append(unicodeSuperscriptToAscii[text[i]])
                    i++
                }
                out.append('^')
                if (group.length == 1) out.append(group) else out.append('{').append(group).append('}')
            }
            ch in unicodeSubscriptToAscii -> {
                val group = StringBuilder()
                while (i < text.length && text[i] in unicodeSubscriptToAscii) {
                    group.append(unicodeSubscriptToAscii[text[i]])
                    i++
                }
                out.append('_')
                if (group.length == 1) out.append(group) else out.append('{').append(group).append('}')
            }
            else -> {
                out.append(ch)
                i++
            }
        }
    }
    return out.toString()
}

private fun shortTypeHint(type: String): String = when (type) {
    "answer/single" -> "один выбор"
    "answer/multiple" -> "несколько вариантов"
    "answer/number" -> "число"
    "answer/number/interval" -> "числовой интервал"
    "answer/string" -> "краткий текст"
    "answer/string/multiple" -> "текстовые ответы"
    "answer/free" -> "развёрнутый ответ"
    "answer/order" -> "порядок"
    "answer/order/multiple" -> "порядок (несколько цепочек)"
    "answer/match" -> "соответствие"
    "answer/groups" -> "распределение по группам"
    "answer/inline/choice/single", "answer/gap/match/text" -> "пропуски в тексте"
    "answer/text/line_highlighting/match" -> "выделение в тексте"
    "answer/gap/text/input" -> "ввод в пропуски текста"
    "answer/table" -> "таблица"
    "answer/grid" -> "сетка"
    else -> type
}

private fun extractQuestionText(task: CdzTask): String {
    val parts = mutableListOf<String>()
    val inlineMarkers = when {
        isInlineChoice(task.type) -> parseInlineChoices(task.answer).map {
            CdzGapInput(positionId = it.positionId, textId = it.textId, position = it.position)
        }
        isGapTextInput(task.type) -> parseGapTextInputs(task.answer)
        else -> emptyList()
    }
    val markersByText = inlineMarkers.groupBy { it.textId }
    val globalGapNumbers = LinkedHashMap<String, Int>()
    inlineMarkers.forEachIndexed { idx, c -> globalGapNumbers[c.positionId] = idx + 1 }

    var fallbackInlineIndex = -1
    if (inlineMarkers.isNotEmpty()) {
        val hasDirectMatch = (0 until task.question.size).any { idx ->
            val b = task.question.optJSONObject(idx) ?: return@any false
            !markersByText[b.optString("text_id")].isNullOrEmpty()
        }
        if (!hasDirectMatch) {
            fallbackInlineIndex = (0 until task.question.size).firstOrNull { idx ->
                task.question.optJSONObject(idx)?.optString("text")?.isNotBlank() == true
            } ?: -1
        }
    }

    for (bIdx in 0 until task.question.size) {
        val block = task.question.optJSONObject(bIdx) ?: continue
        val blockMarkers = markersByText[block.optString("text_id")].orEmpty()
            .ifEmpty { if (bIdx == fallbackInlineIndex) inlineMarkers else emptyList() }
        extractBlockTextParts(block, blockMarkers, globalGapNumbers, parts)
    }
    return parts.joinToString("\n")
}

private fun collectBlockImages(
    block: JsonObject,
    taskNumber: Int,
    addImage: (Int, String, String) -> Unit,
) {
    if (cdzAtomicMediaType(block) == "image") {
        val imgUrl = block.optString("relative_url").ifBlank { block.optString("preview_url") }
        val desc = block.optString("description").trim().ifBlank { "Фото к заданию $taskNumber" }
        addImage(taskNumber, imgUrl, "Задание $taskNumber: $desc")
    }
}

private fun extractBlockTextParts(
    block: JsonObject,
    blockChoices: List<CdzGapInput>,
    gapNumbers: Map<String, Int>,
    out: MutableList<String>,
) {
    val type = block.optString("type").trim()
    val atomic = block.optString("atomic_type").trim()
    if (type == "content/atomic" || cdzAtomicMediaType(block).isNotBlank()) {
        if (cdzAtomicMediaType(block) == "video") {
            val desc = block.optString("description").trim()
            if (desc.isNotBlank()) out += "[Видео: $desc]"
        }
        return
    }
    if (type.startsWith("content/math") || atomic == "math") {
        val math = parseMathContent(block.optString("content").ifBlank { block.optString("text") }, asciiScripts = true)
        if (math.isNotBlank()) out += math
        return
    }
    if (type == "content/table" || block.has("table")) {
        block.optJSONObject("table")?.let { tbl ->
            val formatted = formatTableForPrompt(tbl)
            if (formatted.isNotBlank()) out += formatted
        }
        return
    }

    val rawText = block.optString("text")
    if (rawText.isNotBlank()) {
        val formatted = if (blockChoices.isNotEmpty()) {
            injectGapMarkers(rawText, blockChoices, gapNumbers).trim()
        } else {
            rawText.trim()
        }
        if (formatted.isNotBlank()) out += formatted
    }

    val contentArr = block.optJSONArray("content")
    if (contentArr != null) {
        for (pIdx in 0 until contentArr.size) {
            val part = contentArr.optJSONObject(pIdx) ?: continue
            extractBlockTextParts(part, emptyList(), gapNumbers, out)
        }
    } else if (rawText.isBlank()) {
        val strContent = block.optString("content").trim()
        if (strContent.isNotBlank() && !strContent.startsWith("[")) {
            out += strContent
        }
    }
}

private fun injectGapMarkers(
    text: String,
    choices: List<CdzGapInput>,
    gapNumbers: Map<String, Int>,
): String {
    val sorted = choices.sortedBy { it.position }
    val out = StringBuilder(text.length + sorted.size * 12)
    var cursor = 0
    sorted.forEach { choice ->
        val pos = choice.position.coerceIn(cursor, text.length)
        if (pos > cursor) {
            out.append(text, cursor, pos)
        }
        val num = gapNumbers[choice.positionId] ?: 1
        out.append(" [Пропуск ").append(num).append("] ")
        cursor = pos
    }
    if (cursor < text.length) {
        out.append(text, cursor, text.length)
    }
    return out.toString()
}

private fun formatTableForPrompt(table: JsonObject): String {
    val cells = table.optJSONObject("cells") ?: return ""
    var rows = table.optInt("rows", 0)
    var cols = table.optInt("columns", 0)
    for (rk in cells.keys) {
        val r = rk.toIntOrNull() ?: continue
        rows = maxOf(rows, r + 1)
        val rowObj = cells.optJSONObject(rk) ?: continue
        for (ck in rowObj.keys) {
            val c = ck.toIntOrNull() ?: continue
            cols = maxOf(cols, c + 1)
        }
    }
    if (rows <= 0 || cols <= 0) return ""
    val lines = mutableListOf<String>()
    for (r in 0 until rows) {
        val rowObj = cells.optJSONObject(r.toString())
        val rowVals = (0 until cols).map { c ->
            extractTableCellText(rowObj?.get(c.toString()))
        }
        if (rowVals.any { it.isNotBlank() }) {
            lines += "| " + rowVals.joinToString(" | ") + " |"
        }
    }
    return lines.joinToString("\n")
}

private fun extractTableCellText(value: JsonElement?): String = when (value) {
    null, is JsonNull -> ""
    is JsonArray -> (0 until value.size)
        .mapNotNull { idx -> extractTableCellText(value[idx]).takeIf { it.isNotBlank() } }
        .joinToString(" ")
    is JsonObject -> {
        val t = value.optString("type").trim()
        val a = value.optString("atomic_type").trim()
        if (t.startsWith("content/math") || a == "math") {
            parseMathContent(value.optString("content").ifBlank { value.optString("text") }, asciiScripts = true)
        } else {
            val contentArr = value.optJSONArray("content")
            if (contentArr != null && contentArr.isNotEmpty()) {
                extractTableCellText(contentArr).ifBlank { extractTableCellText(value["text"]) }
            } else {
                extractTableCellText(value["text"])
            }
        }
    }
    else -> rawToString(value)
}.replace(Regex("""\s+"""), " ").trim()
