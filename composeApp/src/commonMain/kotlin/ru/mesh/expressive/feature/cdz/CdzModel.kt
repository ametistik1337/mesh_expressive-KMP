package ru.mesh.expressive.feature.cdz

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/**
 * Чистая модель задания ЦДЗ.
 *
 * Парсинг отделён от экрана и сетевого клиента, поэтому его легко покрыть
 * тестами и переиспользовать в других режимах (просмотр результата, черновики).
 */
data class CdzTask(
    val id: Long,
    val group: Int,
    val order: Int,
    val type: String,
    val question: JsonArray,
    val answer: JsonObject,
    val serverAnswer: JsonObject?,
)

/**
 * Стилевой диапазон API (`text_styles`).
 *
 * Позиции приходят в UTF-16 координатах исходной строки. Диапазон намеренно
 * не меняет текст: формулы в API лежат обычными символами (`H2O`), а
 * `SUB`/`SUP` лишь говорят, как их показать.
 */
data class CdzTextSpan(
    val start: Int,
    val end: Int,
    val tokens: Set<String>,
)

/** Один вариант ответа: текст, картинка, видео и роль в сопоставлении. */
data class CdzOption(
    val id: String,
    val text: String,
    val imageUrl: String,
    val description: String,
    val source: Boolean,
    val groupId: String = "",
    val textSpans: List<CdzTextSpan> = emptyList(),
    val video: JsonObject? = null,
    /** Заголовок группы в `answer/groups` (`option_type/group`), а не элемент. */
    val isGroup: Boolean = false,
)

/**
 * Таблица `answer/table`.
 *
 * API хранит заголовки прямо в `answer.options[0].content[0].table.cells`
 * (строка `0` — заголовок столбцов), а типы ячеек — в `answer.cell_types`.
 * Поэтому таблицу нельзя разобрать как обычный список вариантов.
 */
data class CdzTable(
    val rows: Int,
    val columns: Int,
    val columnHeaders: Boolean,
    val rowHeaders: Boolean,
    val cells: Map<Pair<Int, Int>, String>,
    val inputCells: Set<Pair<Int, Int>>,
) {
    val headerRows: Int get() = if (columnHeaders) 1 else 0
    val headerColumns: Int get() = if (rowHeaders) 1 else 0

    fun value(row: Int, column: Int): String = cells[row to column].orEmpty()

    fun isInput(row: Int, column: Int): Boolean = row to column in inputCells
}

/**
 * Сетка `answer/grid` (таблица V2).
 *
 * В отличие от `answer/table`, каждая ячейка — самостоятельный объект с
 * координатами и вариантами ответа. Заголовки помечены `is_header`, а поля
 * ввода — `type=cell/input` и `input_type=cell-input/...`.
 */
data class CdzGridCell(
    val row: Int,
    val column: Int,
    val header: Boolean,
    val input: Boolean,
    val inputType: String,
    val text: String,
    val textSpans: List<CdzTextSpan>,
    val imageUrl: String,
    val imageDescription: String,
    val options: List<CdzOption>,
) {
    val manualInput: Boolean get() = input && options.isEmpty()
    val multiple: Boolean get() =
        inputType.contains("multi", ignoreCase = true) ||
            inputType.contains("multiple", ignoreCase = true)
}

data class CdzGrid(
    val rows: List<Int>,
    val columns: List<Int>,
    val cells: Map<Pair<Int, Int>, CdzGridCell>,
) {
    fun cell(row: Int, column: Int): CdzGridCell? = cells[row to column]
}

/** Значение одной ячейки `answer/grid`. */
data class CdzGridValue(
    val optionIds: List<String> = emptyList(),
    val manual: String = "",
)

/** Пропуск в тексте `answer/inline/choice/single`. */
data class CdzInlineChoice(
    val positionId: String,
    val textId: String,
    val position: Int,
    val options: List<CdzOption>,
)

/** Выбранный вариант для одного пропуска inline-задания. */
data class CdzInlineSelection(
    val textId: String,
    val positionId: String,
    val optionId: String,
)

/** Стабильный порядок заданий: группа, затем task_order внутри группы. */
fun parseTasks(attempt: JsonObject): List<CdzTask> {
    data class IndexedTask(
        val groupOrder: Int,
        val groupIndex: Int,
        val taskIndex: Int,
        val task: JsonObject,
    )

    val indexed = mutableListOf<IndexedTask>()
    val groups = attempt.optJSONArray("challenge_test_groups") ?: return emptyList()
    for (groupIndex in 0 until groups.size) {
        val group = groups.optJSONObject(groupIndex) ?: continue
        val groupOrder = group.optInt("test_group_num", groupIndex)
        val tasks = group.optJSONArray("challenge_tasks") ?: continue
        for (taskIndex in 0 until tasks.size) {
            val task = tasks.optJSONObject(taskIndex) ?: continue
            if (task.optLong("id") > 0L) {
                indexed += IndexedTask(groupOrder, groupIndex, taskIndex, task)
            }
        }
    }
    return indexed
        .sortedWith(
            compareBy(
                { it.groupOrder },
                { it.groupIndex },
                { it.task.optInt("task_order", it.taskIndex) },
                { it.taskIndex },
            )
        )
        .map { indexedTask ->
            val task = indexedTask.task
            val answer = task.optJSONObject("answer") ?: emptyJsonObject()
            CdzTask(
                id = task.optLong("id"),
                group = indexedTask.groupOrder,
                order = task.optInt("task_order", indexedTask.taskIndex),
                type = answerType(answer),
                question = task.optJSONArray("question_elements") ?: emptyJsonArray(),
                answer = answer,
                serverAnswer = task.optJSONObject("user_answer"),
            )
        }
}

/** Задание в уже завершённой попытке: результат, ответ ученика и фидбек. */
data class CdzResultTask(
    val id: Long,
    val group: Int,
    val order: Int,
    val question: JsonArray,
    val answer: JsonObject,
    val userAnswer: JsonObject?,
    val feedback: JsonObject?,
    val score: Double,
    val maxScore: Double,
    val status: String,
)

/** `attempt/{id}/result` -> задания в том же групповом порядке, что и при прохождении. */
fun parseResultTasks(result: JsonObject): List<CdzResultTask> {
    data class IndexedTask(
        val groupOrder: Int,
        val groupIndex: Int,
        val taskIndex: Int,
        val task: JsonObject,
    )

    val indexed = mutableListOf<IndexedTask>()
    val groups = result.optJSONArray("results") ?: return emptyList()
    for (groupIndex in 0 until groups.size) {
        val group = groups.optJSONObject(groupIndex) ?: continue
        val groupOrder = group.optInt("test_group_num", groupIndex)
        val tasks = group.optJSONArray("challenge_tasks") ?: continue
        for (taskIndex in 0 until tasks.size) {
            val task = tasks.optJSONObject(taskIndex) ?: continue
            if (task.optLong("id") > 0L) {
                indexed += IndexedTask(groupOrder, groupIndex, taskIndex, task)
            }
        }
    }
    return indexed
        .sortedWith(
            compareBy(
                { it.groupOrder },
                { it.groupIndex },
                { it.task.optInt("task_order", it.taskIndex) },
                { it.taskIndex },
            )
        )
        .map { indexedTask ->
            val task = indexedTask.task
            val answer = task.optJSONObject("answer") ?: emptyJsonObject()
            CdzResultTask(
                id = task.optLong("id"),
                group = indexedTask.groupOrder,
                order = task.optInt("task_order", indexedTask.taskIndex),
                question = task.optJSONArray("question_elements") ?: emptyJsonArray(),
                answer = answer,
                userAnswer = task.optJSONObject("user_answer"),
                feedback = task.optJSONObject("answer_feedback"),
                score = optionalDouble(task, "score"),
                maxScore = optionalDouble(task, "max_score"),
                status = task.optString("status").trim(),
            )
        }
}

private fun optionalDouble(json: JsonObject, key: String): Double =
    if (json.has(key) && !json.isNull(key)) json.optDouble(key, -1.0) else -1.0

/**
 * Задание считается тем же, если совпадают id, тип, условие и структура ответа.
 */
fun sameCdzTask(current: CdzTask, previous: CdzResultTask): Boolean {
    if (current.id != previous.id) return false
    if (current.type != answerType(previous.answer)) return false
    if (!jsonEquivalent(current.question, previous.question)) return false
    return sameCdzAnswer(current.answer, previous.answer)
}

/** Автоматически проверенный ответ без ожидания учителя. */
fun isCorrectCdzResult(task: CdzResultTask): Boolean =
    task.status != "AWAIT_FOR_REVIEW" &&
        task.feedback?.optString("correctness")?.trim()
            ?.equals("CORRECT", ignoreCase = true) == true

/**
 * Локальные ответы, которые можно подставить из прошлых попыток.
 */
fun prefillAnswers(
    tasks: List<CdzTask>,
    previous: List<CdzResultTask>,
    draft: Map<Long, JsonObject>,
    saved: Set<Long>,
): Map<Long, JsonObject> {
    val correct = previous.filter { isCorrectCdzResult(it) && hasVisibleAnswer(it.userAnswer) }
    val result = LinkedHashMap<Long, JsonObject>()
    tasks.forEach { task ->
        if (task.serverAnswer != null || task.id in saved) return@forEach
        if (hasAnswer(draft[task.id] ?: emptyJsonObject())) return@forEach
        val source = correct.firstOrNull { sameCdzTask(task, it) } ?: return@forEach
        val answer = source.userAnswer ?: return@forEach
        result[task.id] = answer
    }
    return result
}

private val cdzHiddenAnswerKeys = setOf(
    "right_answer",
    "correct_answer",
    "detail_correctness",
    "hideCorrectAnswer",
    "answer_feedback",
)

private fun sameCdzAnswer(first: JsonObject, second: JsonObject): Boolean {
    val firstKeys = first.keys.filterNot { it in cdzHiddenAnswerKeys }.toSet()
    val secondKeys = second.keys.filterNot { it in cdzHiddenAnswerKeys }.toSet()
    if (firstKeys != secondKeys) return false
    return firstKeys.all { key ->
        if (key == "options") {
            jsonEquivalentOptions(first.optJSONArray(key), second.optJSONArray(key))
        } else {
            jsonEquivalent(first[key], second[key])
        }
    }
}

/** Варианты ответа сравниваются как множество: их порядок сервер может менять. */
private fun jsonEquivalentOptions(first: JsonArray?, second: JsonArray?): Boolean {
    if (first == null || second == null) return first == null && second == null
    if (first.size != second.size) return false
    val remaining = second.toMutableList()
    for (item in first) {
        val match = remaining.indexOfFirst { jsonEquivalent(item, it) }
        if (match < 0) return false
        remaining.removeAt(match)
    }
    return true
}

private fun jsonEquivalent(first: JsonElement?, second: JsonElement?): Boolean {
    val firstNull = first == null || first is JsonNull
    val secondNull = second == null || second is JsonNull
    if (firstNull || secondNull) return firstNull && secondNull
    if (first is JsonObject && second is JsonObject) {
        val firstKeys = first.keys.filterNot { it in cdzHiddenAnswerKeys }.toSet()
        val secondKeys = second.keys.filterNot { it in cdzHiddenAnswerKeys }.toSet()
        if (firstKeys != secondKeys) return false
        return firstKeys.all { key -> jsonEquivalent(first[key], second[key]) }
    }
    if (first is JsonArray && second is JsonArray) {
        if (first.size != second.size) return false
        return first.indices.all { index ->
            jsonEquivalent(first[index], second[index])
        }
    }
    if (first is JsonPrimitive && second is JsonPrimitive) {
        val d1 = first.doubleOrNull
        val d2 = second.doubleOrNull
        if (d1 != null && d2 != null) return d1 == d2
    }
    return first == second
}

/** `answer.type`; в старых ответах встречается просто `type`. */
fun answerType(answer: JsonObject): String =
    answer.optString("answer.type").ifBlank { answer.optString("type") }.trim()

fun parseOptions(answer: JsonObject): List<CdzOption> {
    val options = answer.optJSONArray("options") ?: return emptyList()
    val result = mutableListOf<CdzOption>()
    for (i in 0 until options.size) {
        val option = options.optJSONObject(i) ?: continue
        val id = option.optString("id").trim()
        if (id.isBlank()) continue
        val content = option.optJSONArray("content")
        var image = ""
        var description = ""
        var video: JsonObject? = null
        val contentText = mutableListOf<String>()
        if (content != null) {
            for (j in 0 until content.size) {
                val item = content.optJSONObject(j) ?: continue
                val type = item.optString("type").trim()
                val atomic = item.optString("atomic_type").trim()
                val media = cdzAtomicMediaType(item)
                when {
                    media == "image" -> {
                        if (image.isBlank()) {
                            image = cdzAbsoluteUrl(
                                item.optString("relative_url")
                                    .ifBlank { item.optString("preview_url") }
                            )
                            description = item.optString("description").trim()
                        }
                    }
                    media == "video" -> {
                        video = item
                        if (description.isBlank()) {
                            description = item.optString("description").trim()
                        }
                    }
                    type.startsWith("content/math") || atomic == "math" -> {
                        parseMathContent(
                            item.optString("content").ifBlank { item.optString("text") }
                        ).takeIf { it.isNotBlank() }?.let(contentText::add)
                    }
                    type.startsWith("content/text") -> {
                        item.optString("text").trim()
                            .takeIf { it.isNotBlank() }?.let(contentText::add)
                    }
                    else -> {
                        item.optString("text").trim()
                            .takeIf { it.isNotBlank() }?.let(contentText::add)
                    }
                }
            }
        }
        val styled = trimmedStyledText(
            raw = option.optString("text").ifBlank { contentText.joinToString(" ") },
            styles = option.optJSONArray("text_styles"),
        )
        result += CdzOption(
            id = id,
            text = styled.text,
            imageUrl = image,
            description = description,
            source = option.optString("type") == "option_type/match/source" ||
                option.optString("type") == "option_type/match/timeline/date",
            groupId = option.optString("group_id").trim(),
            textSpans = styled.spans,
            video = video,
            isGroup = option.optString("type") == "option_type/group",
        )
    }
    return result
}

/**
 * `content/math` в API — простая LaTeX-подобная запись (`{Na_2S}`, `x^{2}`).
 */
fun parseMathContent(raw: String?, asciiScripts: Boolean = false): String {
    var text = raw?.trim().orEmpty()
    if (text.isBlank()) return ""

    val fraction = Regex("""\\[dt]?frac\s*\{([^{}]*)\}\s*\{([^{}]*)\}""")
    repeat(3) {
        text = fraction.replace(text) { match ->
            "${match.groupValues[1]}/${match.groupValues[2]}"
        }
    }
    text = Regex("""\\sqrt\s*\{([^{}]*)\}""").replace(text) { "√(${it.groupValues[1]})" }
    val wrapper = Regex(
        """\\(?:text|textrm|textbf|textit|mathrm|mathbf|mathit|mathsf|mathcal|operatorname|ce|pu|overline|underline|vec|hat|bar|widetilde)\s*\{([^{}]*)\}"""
    )
    repeat(3) { text = wrapper.replace(text) { it.groupValues[1] } }

    text = text
        .replace(Regex("""\\(?:qquad|quad)\b"""), " ")
        .replace(Regex("""\\(?:limits|nolimits|displaystyle|textstyle|scriptstyle|scriptscriptstyle)\b"""), "")
        .replace(Regex("""\\(?:left|right)\."""), "")
        .replace(Regex("""\\(?:left|right|big|Big|bigg|Bigg)\b"""), "")
        .replace(Regex("""\\[,;!]"""), " ")
        .replace("\\ ", " ")
    mathSymbols.forEach { (command, symbol) -> text = text.replace(command, symbol) }
    text = Regex("""\\([A-Za-z]+)""").replace(text) { match ->
        mathSymbols["\\${match.groupValues[1]}"] ?: match.groupValues[1]
    }

    val out = StringBuilder()
    var index = 0
    while (index < text.length) {
        val char = text[index]
        if (char == '_' || char == '^') {
            val superscript = char == '^'
            val next = text.getOrNull(index + 1)
            if (next == null) {
                index++
                continue
            }
            val body: String
            val end: Int
            if (next == '{') {
                val parsed = readMathGroup(text, index + 1)
                body = parsed.first
                end = parsed.second
            } else if (next == '\\') {
                val command = Regex("""^\\[A-Za-z]+""").find(text.substring(index + 1))
                body = command?.value.orEmpty()
                end = if (command == null) index + 2 else index + 1 + command.value.length
            } else {
                body = next.toString()
                end = index + 2
            }
            if (asciiScripts) {
                val cleanBody = body.trim()
                if (cleanBody.isNotEmpty()) {
                    out.append(if (superscript) '^' else '_')
                    if (cleanBody.length == 1) out.append(cleanBody) else out.append('{').append(cleanBody).append('}')
                }
            } else {
                out.append(mathScript(body, superscript))
            }
            index = end
        } else if (char == '{' || char == '}') {
            index++
        } else {
            out.append(char)
            index++
        }
    }
    return out.toString().replace(Regex("""\s+"""), " ").trim()
}

private fun readMathGroup(text: String, open: Int): Pair<String, Int> {
    var depth = 0
    val body = StringBuilder()
    var index = open
    while (index < text.length) {
        when (text[index]) {
            '{' -> {
                if (depth > 0) body.append('{')
                depth++
            }
            '}' -> {
                depth--
                if (depth == 0) return body.toString() to (index + 1)
                if (depth > 0) body.append('}')
            }
            else -> body.append(text[index])
        }
        index++
    }
    return body.toString() to text.length
}

private fun mathScript(body: String, superscript: Boolean): String {
    val table = if (superscript) mathSuperscript else mathSubscript
    val out = StringBuilder()
    body.forEach { char -> out.append(table[char] ?: char) }
    return out.toString()
}

private val mathSubscript = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
    'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
    'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
    'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
    'v' to 'ᵥ', 'x' to 'ₓ',
)

private val mathSuperscript = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
    'a' to 'ᵃ', 'b' to 'ᵇ', 'c' to 'ᶜ', 'd' to 'ᵈ', 'e' to 'ᵉ',
    'f' to 'ᶠ', 'g' to 'ᵍ', 'h' to 'ʰ', 'i' to 'ⁱ', 'j' to 'ʲ',
    'k' to 'ᵏ', 'l' to 'ˡ', 'm' to 'ᵐ', 'n' to 'ⁿ', 'o' to 'ᵒ',
    'p' to 'ᵖ', 'r' to 'ʳ', 's' to 'ˢ', 't' to 'ᵗ', 'u' to 'ᵘ',
    'v' to 'ᵛ', 'w' to 'ʷ', 'x' to 'ˣ', 'y' to 'ʸ', 'z' to 'ᶻ',
)

private val mathSymbols = mapOf(
    "\\cdot" to "·", "\\times" to "×", "\\div" to "÷",
    "\\pm" to "±", "\\approx" to "≈", "\\le" to "≤", "\\ge" to "≥",
    "\\ne" to "≠", "\\rightarrow" to "→", "\\to" to "→",
    "\\leftarrow" to "←", "\\rightleftharpoons" to "⇌",
    "\\uparrow" to "↑", "\\downarrow" to "↓", "\\infty" to "∞",
    "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ",
    "\\delta" to "δ", "\\Delta" to "Δ", "\\epsilon" to "ε",
    "\\varepsilon" to "ε", "\\lambda" to "λ", "\\mu" to "μ",
    "\\pi" to "π", "\\rho" to "ρ", "\\sigma" to "σ",
    "\\theta" to "θ", "\\varphi" to "φ", "\\phi" to "φ",
    "\\omega" to "ω", "\\Omega" to "Ω", "\\degree" to "°",
    "\\circ" to "°",
)

/** Тип атома: `image` или `video`. */
fun cdzAtomicMediaType(block: JsonObject): String {
    val type = block.optString("type").trim().lowercase()
    val atomic = block.optString("atomic_type").trim().lowercase()
    val contentType = block.optString("content_type").trim().lowercase()
    val url = block.optString("file_url")
        .ifBlank { block.optString("relative_url") }
        .ifBlank { block.optString("preview_url") }
        .ifBlank { block.optString("url") }
    if (contentType.startsWith("image")) return "image"
    if (contentType.startsWith("video")) return "video"
    if (atomic == "image" || type == "content/image" || looksLikeImage(url)) return "image"
    if (atomic == "video" || type == "content/video" || looksLikeVideo(url)) return "video"
    if (type == "content/atomic" && atomic.isBlank() && url.isNotBlank()) return "image"
    return ""
}

private fun looksLikeImage(value: String): Boolean {
    val lower = value.substringBefore('?').lowercase()
    return lower.endsWith(".png") ||
        lower.endsWith(".jpg") ||
        lower.endsWith(".jpeg") ||
        lower.endsWith(".webp") ||
        lower.endsWith(".gif") ||
        lower.endsWith(".bmp") ||
        lower.endsWith(".svg")
}

private fun looksLikeVideo(value: String): Boolean {
    val lower = value.substringBefore('?').lowercase()
    return lower.endsWith(".mp4") ||
        lower.endsWith(".m3u8") ||
        lower.endsWith(".webm") ||
        lower.endsWith(".mov") ||
        lower.contains("/video/")
}

/** Таблица из `answer/table`. */
fun parseTable(answer: JsonObject): CdzTable? {
    val table = findTable(answer) ?: return null
    val declaredRows = table.optInt("rows", 0)
    val declaredColumns = table.optInt("columns", 0)
    val rawCells = table.optJSONObject("cells") ?: return null

    var rows = declaredRows
    var columns = declaredColumns
    for (rowKey in rawCells.keys) {
        val row = rowKey.toIntOrNull() ?: continue
        rows = maxOf(rows, row + 1)
        val rowJson = rawCells.optJSONObject(rowKey) ?: continue
        for (colKey in rowJson.keys) {
            val column = colKey.toIntOrNull() ?: continue
            columns = maxOf(columns, column + 1)
        }
    }
    if (rows <= 0 || columns <= 0) return null

    val cells = linkedMapOf<Pair<Int, Int>, String>()
    for (row in 0 until rows) {
        val rowJson = rawCells.optJSONObject(row.toString()) ?: continue
        for (column in 0 until columns) {
            cells[row to column] = cellText(rowJson[column.toString()])
        }
    }

    val columnHeaders = table.optBoolean("columnHeaders", false)
    val rowHeaders = table.optBoolean("rowHeaders", false)
    val headerRows = if (columnHeaders) 1 else 0
    val headerColumns = if (rowHeaders) 1 else 0
    val cellTypes = answer.optJSONObject("cell_types")
    val input = linkedSetOf<Pair<Int, Int>>()
    for (row in headerRows until rows) {
        for (column in headerColumns until columns) {
            val type = cellTypes
                ?.optJSONObject(row.toString())
                ?.optString(column.toString())
                .orEmpty()
                .trim()
                .uppercase()
            if (cellTypes == null || type.isBlank() ||
                "INPUT" in type || "MANUAL" in type
            ) {
                input += row to column
            }
        }
    }

    return CdzTable(
        rows = rows,
        columns = columns,
        columnHeaders = columnHeaders,
        rowHeaders = rowHeaders,
        cells = cells,
        inputCells = input,
    )
}

/** Значения `cells` из `user_answer` или `right_answer` таблицы. */
fun parseTableValues(answer: JsonObject?): Map<Pair<Int, Int>, String> {
    val cells = answer?.optJSONObject("cells") ?: return emptyMap()
    val result = linkedMapOf<Pair<Int, Int>, String>()
    for (rowKey in cells.keys) {
        val row = rowKey.toIntOrNull() ?: continue
        val rowJson = cells.optJSONObject(rowKey) ?: continue
        for (columnKey in rowJson.keys) {
            val column = columnKey.toIntOrNull() ?: continue
            val text = cellText(rowJson[columnKey]).trim()
            if (text.isNotBlank()) result[row to column] = text
        }
    }
    return result
}

/** Тело ответа `answer/table` в формате сервера. */
fun tableAnswer(type: String, values: Map<Pair<Int, Int>, String>): JsonObject {
    val sorted = values.entries
        .filter { it.value.isNotBlank() }
        .sortedWith(compareBy({ it.key.first }, { it.key.second }))
    if (sorted.isEmpty()) return emptyJsonObject()

    val byRow = linkedMapOf<Int, MutableList<Pair<Int, String>>>()
    sorted.forEach { (key, text) ->
        byRow.getOrPut(key.first) { mutableListOf() }.add(key.second to text)
    }

    val cells = buildJsonObject {
        byRow.forEach { (rowIdx, cols) ->
            put(rowIdx.toString(), buildJsonObject {
                cols.forEach { (colIdx, text) ->
                    put(colIdx.toString(), buildJsonArray { add(text) })
                }
            })
        }
    }
    return buildJsonObject {
        put("@answer_type", type)
        put("cells", cells)
    }
}

/** Разбирает `answer/grid`. */
fun parseGrid(answer: JsonObject): CdzGrid? {
    val rawCells = answer.optJSONArray("cells") ?: return null
    val cells = linkedMapOf<Pair<Int, Int>, CdzGridCell>()
    val rowKeys = linkedSetOf<Int>()
    val columnKeys = linkedSetOf<Int>()

    for (index in 0 until rawCells.size) {
        val raw = rawCells.optJSONObject(index) ?: continue
        val row = raw.optInt("row", -1)
        val column = raw.optInt("column", -1)
        if (row < 0 || column < 0) continue

        val type = raw.optString("type").trim()
        val inputType = raw.optString("input_type").trim()
        val optionArray = raw.optJSONArray("options")
        val options = if (optionArray == null) {
            emptyList()
        } else {
            parseOptions(buildJsonObject { put("options", optionArray) })
        }
        val header = raw.optBoolean("is_header", false) ||
            (type == "cell/attachment" && inputType.isBlank() && options.isEmpty())
        val input = !header && (
            type == "cell/input" ||
                inputType.isNotBlank() ||
                options.isNotEmpty()
            )
        val styled = gridCellContent(raw)

        cells[row to column] = CdzGridCell(
            row = row,
            column = column,
            header = header,
            input = input,
            inputType = inputType,
            text = styled.text,
            textSpans = styled.spans,
            imageUrl = styled.imageUrl,
            imageDescription = styled.imageDescription,
            options = options,
        )
        rowKeys += row
        columnKeys += column
    }

    if (cells.isEmpty()) return null
    return CdzGrid(
        rows = rowKeys.sorted(),
        columns = columnKeys.sorted(),
        cells = cells,
    )
}

/** Заголовок/подпись ячейки сетки: текст, формулы и картинка. */
private fun gridCellContent(cell: JsonObject): StyledTextWithImage {
    val texts = mutableListOf<String>()
    val spans = mutableListOf<CdzTextSpan>()
    var imageUrl = ""
    var imageDescription = ""

    fun addText(raw: String, styles: JsonArray?) {
        val styled = trimmedStyledText(raw, styles)
        if (styled.text.isBlank()) return
        val offset = if (texts.isEmpty()) 0 else texts.sumOf { it.length + 1 }
        texts += styled.text
        spans += styled.spans.map { span ->
            span.copy(start = span.start + offset, end = span.end + offset)
        }
    }

    val content = cell.optJSONArray("content")
    if (content != null) {
        for (index in 0 until content.size) {
            val part = content.optJSONObject(index) ?: continue
            val type = part.optString("type").trim()
            val atomic = part.optString("atomic_type").trim()
            if (type.startsWith("content/math") || atomic == "math") {
                addText(
                    parseMathContent(
                        part.optString("content").ifBlank { part.optString("text") }
                    ),
                    null,
                )
                continue
            }
            if (cdzAtomicMediaType(part) == "image") {
                if (imageUrl.isBlank()) {
                    imageUrl = cdzAbsoluteUrl(
                        part.optString("relative_url")
                            .ifBlank { part.optString("preview_url") }
                    )
                    imageDescription = part.optString("description").trim()
                }
                continue
            }
            addText(part.optString("text"), part.optJSONArray("text_styles"))
        }
    }

    if (texts.isEmpty()) {
        addText(cell.optString("text"), cell.optJSONArray("text_styles"))
    }

    return StyledTextWithImage(
        text = texts.joinToString("\n"),
        spans = spans,
        imageUrl = imageUrl,
        imageDescription = imageDescription,
    )
}

private data class StyledTextWithImage(
    val text: String,
    val spans: List<CdzTextSpan>,
    val imageUrl: String,
    val imageDescription: String,
)

/** Значения ячеек из `user_answer` или `right_answer` сетки. */
fun parseGridValues(answer: JsonObject?): Map<Pair<Int, Int>, CdzGridValue> {
    val cells = answer?.optJSONArray("cells") ?: return emptyMap()
    val result = linkedMapOf<Pair<Int, Int>, CdzGridValue>()
    for (index in 0 until cells.size) {
        val cell = cells.optJSONObject(index) ?: continue
        val row = cell.optInt("row", index + 1)
        val column = cell.optInt("column", 1)
        if (row < 0 || column < 0) continue

        val optionIds = linkedSetOf<String>()
        cell.optString("option_id").trim()
            .takeIf { it.isNotBlank() }
            ?.let(optionIds::add)
        cell.optJSONArray("option_ids")?.let { ids ->
            for (idIndex in 0 until ids.size) {
                ids.optString(idIndex).trim()
                    .takeIf { it.isNotBlank() }
                    ?.let(optionIds::add)
            }
        }
        cell.optJSONArray("ids")?.let { ids ->
            for (idIndex in 0 until ids.size) {
                ids.optString(idIndex).trim()
                    .takeIf { it.isNotBlank() }
                    ?.let(optionIds::add)
            }
        }
        val manual = cellText(cell["answer"]).trim()
        if (optionIds.isEmpty() && manual.isBlank()) continue
        result[row to column] = CdzGridValue(optionIds.toList(), manual)
    }
    return result
}

/** Тело ответа `answer/grid` в формате сервера. */
fun gridAnswer(
    type: String,
    values: Map<Pair<Int, Int>, CdzGridValue>,
    grid: CdzGrid? = null,
): JsonObject {
    val sorted = values.entries
        .filter { it.value.optionIds.isNotEmpty() || it.value.manual.isNotBlank() }
        .sortedWith(compareBy({ it.key.first }, { it.key.second }))
    if (sorted.isEmpty()) return emptyJsonObject()

    val cells = buildJsonArray {
        sorted.forEach { (key, value) ->
            val cell = grid?.cell(key.first, key.second)
            val multi = cell?.multiple == true
            val inputType = cell?.inputType?.takeIf { it.isNotBlank() }
                ?: when {
                    multi -> "cell-input/multi-select"
                    value.optionIds.isNotEmpty() -> "cell-input/single-select"
                    else -> "cell-input/manual-input"
                }
            add(buildJsonObject {
                put("input_type", inputType)
                put("row", key.first)
                put("column", key.second)
                if (value.optionIds.isNotEmpty()) {
                    if (multi) {
                        put("option_ids", buildJsonArray {
                            value.optionIds.forEach { id -> add(id) }
                        })
                    } else {
                        put("option_id", value.optionIds.first())
                    }
                }
                if (value.manual.isNotBlank()) put("answer", value.manual)
            })
        }
    }
    return buildJsonObject {
        put("@answer_type", type)
        put("cells", cells)
    }
}

private fun findTable(answer: JsonObject): JsonObject? {
    answer.optJSONObject("table")?.let { return it }
    val options = answer.optJSONArray("options") ?: return null
    for (optionIndex in 0 until options.size) {
        val option = options.optJSONObject(optionIndex) ?: continue
        val content = option.optJSONArray("content") ?: continue
        for (partIndex in 0 until content.size) {
            val part = content.optJSONObject(partIndex) ?: continue
            part.optJSONObject("table")?.let { return it }
        }
    }
    return null
}

private fun cellText(value: JsonElement?): String = when (value) {
    null, is JsonNull -> ""
    is JsonArray -> value.indices
        .mapNotNull { index -> cellText(value[index]).takeIf { it.isNotBlank() } }
        .joinToString("\n")
    is JsonObject -> {
        val type = value.optString("type").trim()
        val atomic = value.optString("atomic_type").trim()
        if (type.startsWith("content/math") || atomic == "math") {
            parseMathContent(value.optString("content").ifBlank { value.optString("text") })
        } else {
            val contentArr = value.optJSONArray("content")
            if (contentArr != null && contentArr.isNotEmpty()) {
                val fromContent = cellText(contentArr)
                fromContent.ifBlank { cellText(value["text"]) }
            } else {
                cellText(value["text"])
            }
        }
    }
    is JsonPrimitive -> value.content
}.trim()

/** Относительные ссылки ЦДЗ. */
fun cdzAbsoluteUrl(raw: String?): String {
    val value = raw?.trim().orEmpty()
    if (value.isBlank()) return ""
    if (value.startsWith("//")) return "https:$value"
    if (value.startsWith("http://") || value.startsWith("https://")) return value
    return "https://uchebnik.mos.ru/${value.trimStart('/')}"
}

/** Границы текстовых блоков inline-задания. */
fun inlineTextBlockStarts(textLength: Int, positions: Iterable<Int>): List<Int> {
    val starts = mutableListOf(0)
    positions.asSequence()
        .filter { it in 0..textLength }
        .sorted()
        .forEach { position ->
            if (starts.last() != position) starts += position
        }
    if (starts.last() != textLength) starts += textLength
    return starts
}

/** Разбирает `text_styles` и обрезает диапазоны по границам текста. */
fun parseTextSpans(
    text: String,
    styles: JsonArray?,
    blockStarts: List<Int>? = null,
): List<CdzTextSpan> {
    if (text.isEmpty() || styles == null) return emptyList()
    val blocks = blockStarts
        ?.takeIf { it.size >= 2 && it.first() == 0 && it.last() == text.length }
    val result = mutableListOf<CdzTextSpan>()
    for (index in 0 until styles.size) {
        val style = styles.optJSONObject(index) ?: continue
        val rawStart = style.optInt("position", -1)
        if (rawStart < 0) continue

        val blockIndex = style.optInt("text_block_index", -1)
        val local = if (blockIndex >= 0 && blocks != null && blockIndex < blocks.lastIndex) {
            val blockStart = blocks[blockIndex]
            val blockEnd = blocks[blockIndex + 1]
            val start = blockStart + rawStart
            val end = blockStart + rawStart + style.optInt("offset", 0)
            if (start in blockStart..blockEnd && end >= start) start to end.coerceAtMost(blockEnd) else null
        } else {
            if (style.has("text_block_index") && blockIndex > 0) null
            else rawStart to rawStart + style.optInt("offset", 0)
        } ?: continue

        var start = local.first.coerceIn(0, text.length)
        var end = local.second.coerceAtLeast(start).coerceIn(0, text.length)
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start >= end) continue

        val tokens = linkedSetOf<String>()
        val content = style.optJSONArray("content")
        if (content != null) {
            for (tokenIndex in 0 until content.size) {
                content.optString(tokenIndex).trim()
                    .takeIf { it.isNotBlank() }
                    ?.uppercase()
                    ?.let(tokens::add)
            }
        } else {
            style.optString("content").trim()
                .takeIf { it.isNotBlank() }
                ?.uppercase()
                ?.let(tokens::add)
        }
        if (tokens.isNotEmpty()) result += CdzTextSpan(start, end, tokens)
    }
    return result
}

private data class StyledText(val text: String, val spans: List<CdzTextSpan>)

private fun trimmedStyledText(raw: String, styles: JsonArray?): StyledText {
    val first = raw.indexOfFirst { !it.isWhitespace() }
    if (first < 0) return StyledText("", emptyList())
    val last = raw.indexOfLast { !it.isWhitespace() }
    val text = raw.substring(first, last + 1)
    val spans = parseTextSpans(raw, styles).mapNotNull { span ->
        val start = (span.start - first).coerceIn(0, text.length)
        val end = (span.end - first).coerceIn(0, text.length)
        if (end > start) span.copy(start = start, end = end) else null
    }
    return StyledText(text, spans)
}

/** Пропуски `answer/inline/choice/single`, `answer/gap/match/text` и `answer/text/line_highlighting/match`. */
fun parseInlineChoices(answer: JsonObject): List<CdzInlineChoice> {
    val positions = answer.optJSONArray("text_position") ?: return emptyList()
    val type = answerType(answer)
    val sharedOptions = if (isGapMatchText(type) || type == "answer/text/line_highlighting/match") {
        parseOptions(answer)
    } else {
        emptyList()
    }
    val result = mutableListOf<CdzInlineChoice>()
    for (index in 0 until positions.size) {
        val position = positions.optJSONObject(index) ?: continue
        val positionId = position.optString("position_id").trim()
        val textId = position.optString("text_id").trim()
        val charPosition = position.optInt("position", -1)
        val options = parseOptions(position).ifEmpty { sharedOptions }
        if (positionId.isBlank() || textId.isBlank() || charPosition < 0 || options.isEmpty()) continue
        result += CdzInlineChoice(
            positionId = positionId,
            textId = textId,
            position = charPosition,
            options = options,
        )
    }
    return result
}

/** id вариантов inline-задания: position_id -> id. */
fun inlineSelections(answer: JsonObject): Map<String, String> {
    val positions = answer.optJSONArray("text_position_answer") ?: return emptyMap()
    val result = linkedMapOf<String, String>()
    for (index in 0 until positions.size) {
        val item = positions.optJSONObject(index) ?: continue
        val positionId = item.optString("position_id").trim()
        val optionId = item.optString("id").trim()
        if (positionId.isNotBlank() && optionId.isNotBlank()) result[positionId] = optionId
    }
    return result
}

/** Тело ответа `answer/inline/choice/single` в формате сервера. */
fun inlineAnswer(type: String, selections: List<CdzInlineSelection>): JsonObject {
    if (selections.isEmpty()) return emptyJsonObject()
    val positions = buildJsonArray {
        selections.forEach { selection ->
            add(buildJsonObject {
                put("text_id", selection.textId)
                put("position_id", selection.positionId)
                put("id", selection.optionId)
            })
        }
    }
    return buildJsonObject {
        put("@answer_type", type)
        put("text_position_answer", positions)
    }
}

/** true для типов, где ответ выбирается прямо в тексте задания. */
fun isInlineChoice(type: String): Boolean =
    type == "answer/inline/choice/single" ||
        isGapMatchText(type) ||
        type == "answer/text/line_highlighting/match"

/** `answer/gap/match/text` использует общий список вариантов и пропуски в тексте. */
fun isGapMatchText(type: String): Boolean =
    type == "answer/gap/match/text"

/** `answer/gap/text/input`: пропуски в тексте, в которые вводятся буквы или слова. */
fun isGapTextInput(type: String): Boolean =
    type == "answer/gap/text/input"

data class CdzGapInput(
    val positionId: String,
    val textId: String,
    val position: Int,
)

fun parseGapTextInputs(answer: JsonObject): List<CdzGapInput> {
    val positions = answer.optJSONArray("text_position") ?: return emptyList()
    val result = mutableListOf<CdzGapInput>()
    for (index in 0 until positions.size) {
        val pos = positions.optJSONObject(index) ?: continue
        val positionId = pos.optString("position_id").trim()
        val textId = pos.optString("text_id").trim()
        val charPos = pos.optInt("position", -1)
        if (positionId.isBlank() || textId.isBlank() || charPos < 0) continue
        result += CdzGapInput(positionId = positionId, textId = textId, position = charPos)
    }
    return result
}

fun gapTextInputSelections(answer: JsonObject?): LinkedHashMap<String, String> {
    val result = LinkedHashMap<String, String>()
    if (answer == null) return result
    val inputs = answer.optJSONArray("text_input_answer") ?: return result
    for (index in 0 until inputs.size) {
        val item = inputs.optJSONObject(index) ?: continue
        val positionId = item.optString("position_id").trim()
        val strings = item.optJSONArray("input_strings")
        val value = when {
            strings != null && strings.isNotEmpty() -> strings.optString(0)
            else -> item.optString("string")
        }
        if (positionId.isNotBlank() && value.isNotBlank()) {
            result[positionId] = value
        }
    }
    return result
}

fun gapTextInputAnswer(entries: List<Triple<String, String, String>>): JsonObject {
    val nonBlank = entries.filter { it.third.isNotBlank() }
    if (nonBlank.isEmpty()) return emptyJsonObject()
    val arr = buildJsonArray {
        nonBlank.forEach { (textId, positionId, value) ->
            add(buildJsonObject {
                put("text_id", textId)
                put("position_id", positionId)
                put("input_strings", buildJsonArray { add(value) })
            })
        }
    }
    return buildJsonObject {
        put("@answer_type", "answer/gap/text/input")
        put("text_input_answer", arr)
    }
}

data class CdzOrderGroup(
    val groupId: String,
    val options: List<CdzOption>,
)

fun parseOrderMultiple(answer: JsonObject): List<CdzOrderGroup> {
    val groups = answer.optJSONArray("group_options") ?: return emptyList()
    val result = mutableListOf<CdzOrderGroup>()
    for (i in 0 until groups.size) {
        val group = groups.optJSONObject(i) ?: continue
        val groupId = group.optString("order_group_id").trim()
        val options = parseOptions(group)
        if (groupId.isNotBlank() && options.isNotEmpty()) {
            result += CdzOrderGroup(groupId = groupId, options = options)
        }
    }
    return result
}

fun orderMultipleSelections(
    answer: JsonObject?,
    groups: List<CdzOrderGroup>,
): LinkedHashMap<String, List<String>> {
    val result = LinkedHashMap<String, List<String>>()
    val rawGroups = answer?.optJSONArray("grouped_options")
    val rawById = LinkedHashMap<String, List<String>>()
    if (rawGroups != null) {
        for (i in 0 until rawGroups.size) {
            val g = rawGroups.optJSONObject(i) ?: continue
            val id = g.optString("order_group_id").trim()
            val orderArr = g.optJSONArray("ids_order") ?: continue
            val ids = (0 until orderArr.size).map { orderArr.optString(it) }.filter { it.isNotBlank() }
            if (id.isNotBlank() && ids.isNotEmpty()) rawById[id] = ids
        }
    }
    groups.forEach { group ->
        val validIds = group.options.map { it.id }
        val savedIds = rawById[group.groupId].orEmpty().filter { it in validIds }
        val merged = (savedIds + validIds.filterNot { it in savedIds })
        result[group.groupId] = merged
    }
    return result
}

fun orderMultipleAnswer(grouped: Map<String, List<String>>): JsonObject {
    val nonEmpty = grouped.filterValues { it.isNotEmpty() }
    if (nonEmpty.isEmpty()) return emptyJsonObject()
    val arr = buildJsonArray {
        nonEmpty.forEach { (groupId, ids) ->
            add(buildJsonObject {
                put("order_group_id", groupId)
                put("ids_order", buildJsonArray { ids.forEach { add(it) } })
            })
        }
    }
    return buildJsonObject {
        put("@answer_type", "answer/order/multiple")
        put("grouped_options", arr)
    }
}

/** Пары из `answer.match` (source -> target). */
fun parseMatch(value: JsonObject?): LinkedHashMap<String, String> {
    val result = LinkedHashMap<String, String>()
    if (value == null) return result
    val match = value.optJSONObject("match") ?: return result
    for (source in match.keys) {
        val targets = match.optJSONArray(source) ?: continue
        val target = if (targets.isNotEmpty()) targets.optString(0) else ""
        if (source.isNotBlank() && target.isNotBlank()) result[source] = target
    }
    return result
}

/** Тело ответа `answer/match` в формате сервера. */
fun matchAnswer(pairs: Map<String, String>): JsonObject {
    val match = buildJsonObject {
        pairs.forEach { (source, target) ->
            put(source, buildJsonArray { add(target) })
        }
    }
    return buildJsonObject {
        put("@answer_type", "answer/match")
        put("match", match)
    }
}

/** id, выбранные в single/multiple. */
fun selectedOptionIds(answer: JsonObject): Set<String> {
    val ids = answer.optJSONArray("ids")
    if (ids != null) {
        return (0 until ids.size).map { ids.optString(it) }.filter { it.isNotBlank() }.toSet()
    }
    val id = answer.optString("id")
    return if (id.isBlank()) emptySet() else setOf(id)
}

/** Значение текстового ответа (string/number/free). */
fun textAnswer(answer: JsonObject): String {
    answer.optJSONArray("answers")?.let { answers ->
        val parts = (0 until answers.size).mapNotNull { i ->
            val strings = answers.optJSONObject(i)?.optJSONArray("strings") ?: return@mapNotNull null
            (0 until strings.size).firstNotNullOfOrNull { j ->
                strings.optString(j).takeIf { it.isNotBlank() }
            }
        }
        if (parts.isNotEmpty()) return parts.joinToString("; ")
    }
    answer.optJSONArray("string")?.let { array ->
        if (array.isNotEmpty()) return array.optString(0)
    }
    answer.optJSONArray("number")?.let { array ->
        if (array.isNotEmpty()) return array.optString(0)
    }
    val number = answer.optString("number")
    if (number.isNotBlank()) return number
    return answer.optString("string")
}

/** Порядок вариантов answer/order. */
fun orderIds(answer: JsonObject, options: List<CdzOption>): MutableList<String> {
    val saved = answer.optJSONArray("ids_order")
    val result = mutableListOf<String>()
    if (saved != null) {
        for (i in 0 until saved.size) {
            val id = saved.optString(i)
            if (id.isNotBlank() && options.any { it.id == id }) result += id
        }
    }
    options.forEach { option -> if (option.id !in result) result += option.id }
    return result
}

/** Есть ли в ответе содержательные данные (а не пустая оболочка типа). */
fun hasAnswer(answer: JsonObject): Boolean {
    if (answer.size <= 1) return false
    answer.optJSONObject("match")?.let { return it.isNotEmpty() }
    answer.optJSONArray("ids")?.let { return it.isNotEmpty() }
    answer.optJSONArray("ids_order")?.let { return it.isNotEmpty() }
    answer.optJSONArray("grouped_options")?.let { return it.isNotEmpty() }
    answer.optJSONArray("answers")?.let { answers ->
        for (i in 0 until answers.size) {
            val strings = answers.optJSONObject(i)?.optJSONArray("strings") ?: continue
            for (j in 0 until strings.size) {
                if (strings.optString(j).isNotBlank()) return true
            }
        }
        return false
    }
    answer.optJSONArray("text_position_answer")?.let { return it.isNotEmpty() }
    answer.optJSONArray("text_input_answer")?.let { inputs ->
        for (i in 0 until inputs.size) {
            val item = inputs.optJSONObject(i) ?: continue
            val strings = item.optJSONArray("input_strings")
            if (strings != null) {
                for (j in 0 until strings.size) {
                    if (strings.optString(j).isNotBlank()) return true
                }
            }
            if (item.optString("string").isNotBlank()) return true
        }
        return false
    }
    answer.optJSONArray("groups")?.let { groups ->
        for (i in 0 until groups.size) {
            val ids = groups.optJSONObject(i)?.optJSONArray("options_ids")
            if (ids != null && ids.isNotEmpty()) return true
        }
        return false
    }
    answer.optJSONArray("cells")?.let { cells ->
        for (i in 0 until cells.size) {
            val cell = cells.optJSONObject(i) ?: continue
            if (cell.optString("answer").isNotBlank()) return true
            if (cell.optString("option_id").isNotBlank()) return true
            cell.optJSONArray("option_ids")?.let { ids ->
                if (ids.isNotEmpty()) return true
            }
            cell.optJSONArray("ids")?.let { ids ->
                if (ids.isNotEmpty()) return true
            }
        }
        return false
    }
    answer.optJSONObject("cells")?.let {
        return parseTableValues(answer).isNotEmpty()
    }
    answer.optJSONArray("string")?.let { values ->
        for (i in 0 until values.size) {
            if (values.optString(i).isNotBlank()) return true
        }
        return false
    }
    answer.optJSONArray("number")?.let { values ->
        for (i in 0 until values.size) {
            if (values.optString(i).isNotBlank()) return true
        }
        return false
    }
    return (!answer.isNull("id") && answer.optString("id").isNotBlank()) ||
        (!answer.isNull("string") && answer.optString("string").isNotBlank()) ||
        (!answer.isNull("number") && answer.optString("number").isNotBlank())
}

/**
 * Есть ли в payload правильный ответ, который можно показать.
 */
fun hasVisibleAnswer(answer: JsonObject?): Boolean {
    if (answer == null || answer.isEmpty()) return false
    if (answer.has("id") && !answer.isNull("id") && answer.optString("id").isNotBlank()) return true
    answer.optJSONArray("ids")?.let { return it.isNotEmpty() }
    answer.optJSONArray("options_ids")?.let { return it.isNotEmpty() }
    answer.optJSONArray("position_ids")?.let { return it.isNotEmpty() }
    answer.optJSONObject("match")?.let { return it.isNotEmpty() }
    answer.optJSONObject("cells")?.let { return parseTableValues(answer).isNotEmpty() }
    answer.optJSONArray("cells")?.let { return hasAnswer(answer) }
    answer.optJSONArray("groups")?.let { return hasAnswer(answer) }
    answer.optJSONArray("ids_order")?.let { return it.isNotEmpty() }
    answer.optJSONArray("grouped_options")?.let { return it.isNotEmpty() }
    answer.optJSONArray("answers")?.let { answers ->
        for (i in 0 until answers.size) {
            val strings = answers.optJSONObject(i)?.optJSONArray("strings") ?: continue
            for (j in 0 until strings.size) {
                if (strings.optString(j).isNotBlank()) return true
            }
        }
        return false
    }
    answer.optJSONArray("text_position_answer")?.let { return it.isNotEmpty() }
    answer.optJSONArray("text_input_answer")?.let { return hasAnswer(answer) }
    answer.optJSONArray("string")?.let { array ->
        for (index in 0 until array.size) {
            if (array.optString(index).isNotBlank()) return true
        }
    }
    answer.optJSONArray("number")?.let { array ->
        for (index in 0 until array.size) {
            if (array.optString(index).isNotBlank()) return true
        }
    }
    if (answer.optString("string").isNotBlank()) return true
    if (answer.optString("number").isNotBlank()) return true
    return false
}
