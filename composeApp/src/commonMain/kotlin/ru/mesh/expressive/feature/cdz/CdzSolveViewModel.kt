package ru.mesh.expressive.feature.cdz

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import ru.mesh.expressive.data.ai.AiEndpointStore
import ru.mesh.expressive.data.local.CdzLocalResultCache
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.remote.meshJson
import ru.mesh.expressive.data.repository.CdzFizikonClient
import ru.mesh.expressive.data.repository.CdzInvalidLaunchLinkException
import ru.mesh.expressive.data.repository.CdzSolveClient
import ru.mesh.expressive.data.repository.CdzSolveException
import ru.mesh.expressive.util.RegionDiagnosticsLog
import ru.mesh.expressive.ui.platform.PlatformDownloadResult
import ru.mesh.expressive.ui.platform.platformDownloadFile
import kotlin.random.Random

enum class CdzPhase { Loading, Choice, Game }

data class CdzSolveResult(val score: Int, val max: Int)

/** Завершённая попытка для списка истории. */
data class CdzHistoryEntry(
    val attemptId: Long,
    val number: Int,
    val startedAt: String,
    val completedAt: String,
    val score: Double,
    val maxScore: Double,
)

/**
 * Состояние нативного прохождения ЦДЗ.
 */
class CdzSolveViewModel(
    private val sessionManager: SessionManager,
    private val startUrl: String,
    private val refreshLaunchUrl: (suspend () -> String?)? = null,
    private val materialUuid: String? = null,
    private val homeworkEntryId: Long? = null,
) : ViewModel() {

    private var activeStartUrl: String = startUrl

    var phase by mutableStateOf(CdzPhase.Loading)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    var attemptCount by mutableIntStateOf(0)
        private set
    var allowedTries by mutableIntStateOf(0)
        private set
    var lastAttemptId by mutableStateOf<String?>(null)
        private set
    var attemptError by mutableStateOf<String?>(null)
        private set

    var historyVisible by mutableStateOf(false)
        private set
    var historyLoading by mutableStateOf(false)
        private set
    var historyAttempts by mutableStateOf<List<CdzHistoryEntry>>(emptyList())
        private set
    var historyError by mutableStateOf<String?>(null)
        private set

    var tasks by mutableStateOf<List<CdzTask>>(emptyList())
        private set
    var attemptId by mutableLongStateOf(0L)
        private set
    var current by mutableIntStateOf(0)
        private set

    var saved by mutableStateOf<Set<Long>>(emptySet())
        private set
    var draft by mutableStateOf<Map<Long, JsonObject>>(emptyMap())
        private set

    var result by mutableStateOf<CdzSolveResult?>(null)
        private set

    /** Настройки ИИ читаются экраном ЦДЗ для кнопки молнии. */
    val aiEndpoints = AiEndpointStore(sessionManager)

    private var client: CdzSolveClient? = null
    private var fizikonClient: CdzFizikonClient? = null
    private var challenge = ""
    private var attemptStartedAt = ""
    private val maxPrefillAttempts = 10

    val total: Int get() = tasks.size
    val challengeCode: String get() = challenge
    val pageUrl: String get() = client?.pageUrl.orEmpty()
    val currentTask: CdzTask? get() = tasks.getOrNull(current)
    val currentAnswer: JsonObject get() = currentTask?.let { answerOf(it.id) } ?: emptyJsonObject()
    val solvedCount: Int get() = tasks.count { isDone(it.id) }
    val hasUnsaved: Boolean get() = tasks.any { isAnswered(it.id) && it.id !in saved }

    var delayedSendStatus by mutableStateOf<String?>(null)
        private set
    var autoSolveDurationMinutes by mutableIntStateOf(0)
        private set
    var autoFinishRemainingSec by mutableLongStateOf(0L)
        private set
    var autoFinishActive by mutableStateOf(false)
        private set
    private var autoFinishJob: Job? = null

    init {
        autoSolveDurationMinutes = sessionManager.getCdzRaw(KEY_AUTO_SOLVE_DURATION_MIN)
            ?.toIntOrNull()?.coerceIn(0, 60) ?: 0
        openChallenge()
    }

    fun setAutoSolveDuration(minutes: Int) {
        val clamped = minutes.coerceIn(0, 60)
        autoSolveDurationMinutes = clamped
        sessionManager.putCdzRaw(KEY_AUTO_SOLVE_DURATION_MIN, clamped.toString())
    }

    fun answerOf(taskId: Long): JsonObject = draft[taskId] ?: emptyJsonObject()
    fun isAnswered(taskId: Long): Boolean = hasAnswer(answerOf(taskId))
    fun isSaved(taskId: Long): Boolean = taskId in saved
    fun isDone(taskId: Long): Boolean = isSaved(taskId) && isAnswered(taskId)

    fun openChallenge() {
        val shouldRefreshLink = error != null && refreshLaunchUrl != null
        phase = CdzPhase.Loading
        error = null
        attemptError = null
        allowedTries = 0
        viewModelScope.launch {
            busy = true
            try {
                if (shouldRefreshLink) {
                    val refreshed = runCatching { refreshLaunchUrl?.invoke() }.getOrNull()
                    if (!refreshed.isNullOrBlank()) {
                        activeStartUrl = refreshed
                    }
                }
                val currentStartUrl = activeStartUrl
                val derivedPage = CdzSolveClient.derivePageUrl(currentStartUrl)
                val derivedChallenge = CdzSolveClient.challengeOf(currentStartUrl)
                    ?: derivedPage?.let { CdzSolveClient.challengeOf(it) }
                val fizikonTarget = derivedPage ?: currentStartUrl
                if (derivedChallenge == null && CdzFizikonClient.isFizikonUrl(fizikonTarget)) {
                    val fiz = CdzFizikonClient.open(sessionManager, fizikonTarget)
                    fizikonClient = fiz
                    client = null
                    challenge = "fizikon_${fiz.sessionId}"
                    attemptId = fiz.sessionId
                    tasks = fiz.tasks
                    current = 0
                    restoreDraft()
                    phase = CdzPhase.Game
                    return@launch
                }
                val created = CdzSolveClient.create(sessionManager, currentStartUrl)
                val id = CdzSolveClient.challengeOf(created.pageUrl)
                    ?: throw CdzSolveException("В ссылке запуска нет задания ЦДЗ.")
                fizikonClient = null
                challenge = id
                client = created
                created.ensureSession()
                loadAttempts()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Не удалось открыть ЦДЗ нативно."
            } finally {
                busy = false
            }
        }
    }

    /** Скачивает видео из условия ЦДЗ. */
    fun downloadTaskMedia(block: JsonObject) {
        viewModelScope.launch {
            message = null
            try {
                val direct = cdzDirectVideoUrl(block)
                val resolved = direct.ifBlank {
                    val api = client
                    cdzMediaIdCandidates(block).firstNotNullOfOrNull { id ->
                        api?.materialMetadata(id)?.let(::cdzVideoUrlFromMetadata)
                    }.orEmpty()
                }
                if (resolved.isBlank()) {
                    message = "Не удалось получить ссылку на видео."
                    return@launch
                }
                message = when (
                    val dlResult = platformDownloadFile(
                        url = resolved,
                        suggestedFileName = cdzVideoDownloadName(block, resolved),
                        sessionManager = sessionManager,
                        openAfterDownload = false,
                    )
                ) {
                    is PlatformDownloadResult.Success -> "Видео сохранено: ${dlResult.fileName}"
                    is PlatformDownloadResult.Error -> "Не удалось скачать видео: ${dlResult.message}"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = "Не удалось скачать видео: ${failure.message ?: "ошибка сети"}"
            }
        }
    }

    private suspend fun loadAttempts() {
        val api = client ?: return
        val info = api.challengeInfo(challenge)
        attemptCount = maxOf(info.optInt("number_of_attempt", 0), readLocalAttempts().size)
        allowedTries = info.optInt("allowed_tries", 0).coerceAtLeast(0)
        lastAttemptId = info.optString("last_attempt_id")
            .takeIf { it.isNotBlank() && it != "null" }
        phase = CdzPhase.Choice
    }

    /** Старт и продолжение — один серверный вызов, только по кнопке. */
    fun beginAttempt() {
        if (busy) return
        val api = client ?: return
        error = null
        attemptError = null
        viewModelScope.launch {
            busy = true
            try {
                val attempt = if (refreshLaunchUrl != null) {
                    try {
                        api.startAttempt(challenge, allowEmptyFallback = false)
                    } catch (linkErr: CdzInvalidLaunchLinkException) {
                        val freshUrl = runCatching { refreshLaunchUrl.invoke() }.getOrNull()
                        val freshClient = freshUrl
                            ?.takeIf { it.isNotBlank() }
                            ?.let { url ->
                                runCatching {
                                    CdzSolveClient.create(sessionManager, url).also {
                                        it.ensureSession()
                                    }
                                }.getOrNull()
                            }
                        if (freshClient != null && freshUrl != null) {
                            val freshId = CdzSolveClient.challengeOf(freshClient.pageUrl) ?: challenge
                            activeStartUrl = freshUrl
                            client = freshClient
                            challenge = freshId
                            freshClient.startAttempt(freshId, allowEmptyFallback = true)
                        } else {
                            api.startAttempt(challenge, allowEmptyFallback = true)
                        }
                    }
                } else {
                    api.startAttempt(challenge, allowEmptyFallback = true)
                }
                attemptId = attempt.optLong("challenge_attempt_id")
                attemptStartedAt = attempt.optString("challenge_attempt_started_at")
                val parsed = parseTasks(attempt)
                if (parsed.isEmpty()) throw CdzSolveException("В попытке нет заданий.")
                tasks = parsed
                current = 0
                restoreDraft()
                phase = CdzPhase.Game
                val startedAttemptId = attemptId
                viewModelScope.launch { prefillFromPreviousAttempts(parsed, startedAttemptId) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                RegionDiagnosticsLog.log(
                    "CDZ_SOLVE",
                    "beginAttempt failed ($challenge): ${failure::class.simpleName}: ${failure.message?.take(220)}"
                )
                val errText = failure.message ?: "Не удалось начать попытку."
                attemptError = errText
                message = errText
            } finally {
                busy = false
            }
        }
    }

    fun selectTask(index: Int) {
        if (index in tasks.indices) current = index
    }

    fun updateAnswer(taskId: Long, answer: JsonObject) {
        draft = if (!hasAnswer(answer)) {
            draft - taskId
        } else {
            draft + (taskId to answer)
        }
        if (taskId in saved) saved = saved - taskId
        persistDraft()
    }

    fun saveCurrent() {
        val task = currentTask ?: return
        if (!isAnswered(task.id)) {
            val materializedOrder = when (task.type) {
                "answer/order" -> {
                    val ids = orderIds(answerOf(task.id), parseOptions(task.answer))
                    if (ids.isEmpty()) null else buildJsonObject {
                        put("@answer_type", task.type)
                        put("ids_order", JsonArray(ids.map { JsonPrimitive(it) }))
                    }
                }
                "answer/order/multiple" -> {
                    val groups = parseOrderMultiple(task.answer)
                    if (groups.isEmpty()) null else orderMultipleAnswer(orderMultipleSelections(answerOf(task.id), groups))
                }
                else -> null
            }
            if (materializedOrder != null && hasAnswer(materializedOrder)) {
                updateAnswer(task.id, materializedOrder)
            } else {
                message = "Выберите ответ или введите текст"
                return
            }
        }
        if (busy) return
        val api = client
        val fiz = fizikonClient
        if (api == null && fiz == null) return
        val answer = answerOf(task.id)
        viewModelScope.launch {
            busy = true
            try {
                if (fiz != null) {
                    fiz.sendAnswer(task.id, answer)
                } else {
                    api!!.sendAnswer(task.id, attemptId, answer)
                }
                saved = saved + task.id
                persistDraft()
                message = "Ответ сохранён на сервере"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = failure.message ?: "Не удалось сохранить ответ."
            } finally {
                busy = false
            }
        }
    }

    suspend fun applyAndSaveAiScriptAnswers(
        rawScript: String,
        targetTasks: List<CdzTask> = tasks,
        delayPerTaskSec: Int = 0,
    ): CdzAiBatchSaveReport {
        val api = client
        val fiz = fizikonClient
        if (api == null && fiz == null) {
            return CdzAiBatchSaveReport(
                savedCount = 0,
                totalAttempted = 0,
                warnings = emptyList(),
                fatalError = "Клиент ЦДЗ ещё не инициализирован.",
            )
        }
        if (phase != CdzPhase.Game || attemptId <= 0L || tasks.isEmpty()) {
            return CdzAiBatchSaveReport(
                savedCount = 0,
                totalAttempted = 0,
                warnings = emptyList(),
                fatalError = "Сначала начните или откройте попытку.",
            )
        }
        if (busy) {
            return CdzAiBatchSaveReport(
                savedCount = 0,
                totalAttempted = 0,
                warnings = emptyList(),
                fatalError = "Дождитесь завершения текущего запроса.",
            )
        }

        val parsed = parseAiScriptResponse(rawScript, targetTasks)
        if (parsed.error != null) {
            return CdzAiBatchSaveReport(
                savedCount = 0,
                totalAttempted = parsed.totalInScript,
                warnings = parsed.warnings,
                fatalError = parsed.error,
            )
        }

        val warnings = parsed.warnings.toMutableList()
        val updatedDraft = draft.toMutableMap()
        val updatedSaved = saved.toMutableSet()
        var savedCount = 0
        val taskNumberById = tasks.mapIndexed { idx, task -> task.id to (idx + 1) }.toMap()

        busy = true
        try {
            val entries = parsed.answersByTaskId.entries.toList()
            val totalToSend = entries.size
            entries.forEachIndexed { idx, (taskId, answerJson) ->
                if (delayPerTaskSec > 0) {
                    val baseSec = if (idx == 0) (delayPerTaskSec / 2).coerceIn(4, 10) else delayPerTaskSec
                    val jitter = (baseSec * 0.25).toInt().coerceAtLeast(1)
                    val waitSec = (baseSec + Random.nextInt(-jitter, jitter + 1)).coerceAtLeast(3)
                    for (rem in waitSec downTo 1) {
                        delayedSendStatus = "Задание ${idx + 1} из $totalToSend · отправка через ${rem}с"
                        delay(1000L)
                    }
                    delayedSendStatus = "Сохранение ${idx + 1} из $totalToSend..."
                }
                updatedDraft[taskId] = answerJson
                try {
                    if (fiz != null) {
                        fiz.sendAnswer(taskId, answerJson)
                    } else {
                        api!!.sendAnswer(taskId, attemptId, answerJson)
                    }
                    updatedSaved += taskId
                    savedCount++
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    updatedSaved -= taskId
                    val num = taskNumberById[taskId] ?: taskId
                    warnings += "Задание $num: не удалось сохранить (${failure.message ?: "ошибка сети"})"
                }
            }
            draft = updatedDraft
            saved = updatedSaved
            persistDraft()
        } finally {
            delayedSendStatus = null
            busy = false
        }

        return CdzAiBatchSaveReport(
            savedCount = savedCount,
            totalAttempted = parsed.answersByTaskId.size,
            warnings = warnings,
        )
    }

    fun startAutoFinishIn(hours: Int, minutes: Int, seconds: Int) {
        val totalSec = (hours.coerceAtLeast(0) * 3600L) +
            (minutes.coerceAtLeast(0) * 60L) +
            seconds.coerceAtLeast(0).toLong()
        if (totalSec <= 0L) {
            message = "Укажите время больше 0 секунд"
            return
        }
        launchAutoFinishCountdown(totalSec)
    }

    fun startAutoFinishAtTime(hourOfDay: Int, minute: Int, second: Int) {
        val tz = TimeZone.currentSystemDefault()
        val nowInstant = Clock.System.now()
        val nowLocal = nowInstant.toLocalDateTime(tz)
        var targetDate = nowLocal.date
        var targetLocal = LocalDateTime(
            year = targetDate.year,
            monthNumber = targetDate.monthNumber,
            dayOfMonth = targetDate.dayOfMonth,
            hour = hourOfDay.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            second = second.coerceIn(0, 59),
            nanosecond = 0,
        )
        var targetInstant = targetLocal.toInstant(tz)
        if (targetInstant <= nowInstant) {
            targetDate = targetDate.plus(1, DateTimeUnit.DAY)
            targetLocal = LocalDateTime(
                year = targetDate.year,
                monthNumber = targetDate.monthNumber,
                dayOfMonth = targetDate.dayOfMonth,
                hour = hourOfDay.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                second = second.coerceIn(0, 59),
                nanosecond = 0,
            )
            targetInstant = targetLocal.toInstant(tz)
        }
        val diffSec = (targetInstant - nowInstant).inWholeSeconds.coerceAtLeast(1L)
        launchAutoFinishCountdown(diffSec)
    }

    private fun launchAutoFinishCountdown(totalSec: Long) {
        autoFinishJob?.cancel()
        autoFinishRemainingSec = totalSec
        autoFinishActive = true
        autoFinishJob = viewModelScope.launch {
            var rem = totalSec
            while (rem > 0L) {
                autoFinishRemainingSec = rem
                delay(1000L)
                rem--
            }
            autoFinishRemainingSec = 0L
            autoFinishActive = false
            if (phase == CdzPhase.Game && !busy) {
                finishAttempt()
            }
        }
    }

    fun cancelAutoFinish() {
        autoFinishJob?.cancel()
        autoFinishJob = null
        autoFinishRemainingSec = 0L
        autoFinishActive = false
    }

    override fun onCleared() {
        autoFinishJob?.cancel()
        super.onCleared()
    }

    fun showHistory() {
        historyVisible = true
        if (historyLoading) return
        val api = client ?: return
        historyLoading = true
        historyError = null
        historyAttempts = historyEntriesFor(readLocalAttempts())
        viewModelScope.launch {
            try {
                val history = api.attemptHistory(challenge)
                val apiAttempts = history.optJSONArray("attempts")
                val remote = mutableListOf<JsonObject>()
                if (apiAttempts != null) {
                    for (i in 0 until apiAttempts.size) {
                        apiAttempts.optJSONObject(i)?.let { remote += it }
                    }
                }
                val merged = mergeAttempts(remote)
                writeLocalAttempts(merged)
                historyAttempts = historyEntriesFor(merged)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val local = readLocalAttempts()
                if (local.isEmpty()) {
                    historyError = failure.message ?: "Не удалось загрузить историю."
                } else {
                    historyAttempts = historyEntriesFor(local)
                }
            } finally {
                historyLoading = false
            }
        }
    }

    fun dismissHistory() {
        historyVisible = false
    }

    fun finishAttempt() {
        if (busy) return
        val api = client
        val fiz = fizikonClient
        if (api == null && fiz == null) return
        viewModelScope.launch {
            busy = true
            try {
                if (fiz != null) {
                    val summary = fiz.completeAttempt()
                    result = CdzSolveResult(
                        score = summary.optInt("raw", -1),
                        max = summary.optInt("max", -1),
                    )
                    return@launch
                }
                api!!.completeAttempt(challenge)
                storeLocalAttempt(
                    buildJsonObject {
                        put("attempt_id", attemptId)
                        put("attempt_num", readLocalAttempts().size + 1)
                        put("start_attempt", attemptStartedAt)
                        put("complete_attempt", "")
                        put("got_score", -1)
                        put("max_score", -1)
                    }
                )
                attemptCount = maxOf(attemptCount, readLocalAttempts().size)
                lastAttemptId = null
                val raw = try {
                    api.attemptResult(challenge, attemptId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyJsonObject()
                }
                val info = raw.optJSONObject("attempt_info")
                if (info != null) storeLocalAttempt(info)
                val score = info?.optInt("got_score", -1) ?: -1
                val max = info?.optInt("max_score", -1) ?: -1
                CdzLocalResultCache.record(
                    sessionManager = sessionManager,
                    materialUuid = materialUuid,
                    homeworkEntryId = homeworkEntryId,
                    challengeId = challenge.takeIf { it.isNotBlank() }
                        ?: CdzSolveClient.challengeOf(activeStartUrl),
                    attemptId = attemptId,
                    score = score,
                    maxScore = max,
                )
                result = CdzSolveResult(score = score, max = max)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = failure.message ?: "Не удалось завершить попытку."
            } finally {
                busy = false
            }
        }
    }

    fun dismissResult() {
        result = null
    }

    fun consumeMessage() {
        message = null
    }

    private suspend fun prefillFromPreviousAttempts(parsed: List<CdzTask>, targetAttemptId: Long) {
        val api = client ?: return
        if (attemptId != targetAttemptId) return
        if (lastAttemptId == targetAttemptId.toString()) return
        if (attemptCount <= 0 && readLocalAttempts().isEmpty()) return

        val ids = linkedSetOf<Long>()
        readLocalAttempts().asReversed().forEach { item ->
            attemptIdOf(item).takeIf { it > 0L }?.let(ids::add)
        }
        lastAttemptId?.toLongOrNull()?.takeIf { it > 0L }?.let(ids::add)
        val history = try {
            api.attemptHistory(challenge)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        history?.optJSONArray("attempts")?.let { attempts ->
            for (index in 0 until attempts.size) {
                attempts.optJSONObject(index)?.let { item ->
                    attemptIdOf(item).takeIf { it > 0L }?.let(ids::add)
                }
            }
        }
        ids.remove(targetAttemptId)
        if (ids.isEmpty()) return

        val previous = mutableListOf<CdzResultTask>()
        for (id in ids.sortedDescending().take(maxPrefillAttempts)) {
            val raw = try {
                api.attemptResult(challenge, id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                continue
            }
            previous += parseResultTasks(raw)
            val pending = parsed.count { task ->
                task.serverAnswer == null && task.id !in saved &&
                    !hasAnswer(draft[task.id] ?: emptyJsonObject())
            }
            if (pending == 0) break
            if (prefillAnswers(parsed, previous, draft, saved).size >= pending) break
        }

        val prefills = prefillAnswers(parsed, previous, draft, saved)
        if (prefills.isEmpty()) return
        if (attemptId != targetAttemptId) return

        var applied = 0
        var failed = 0
        busy = true
        try {
            prefills.forEach { (taskId, answer) ->
                if (attemptId != targetAttemptId) return@forEach
                if (taskId in saved || hasAnswer(draft[taskId] ?: emptyJsonObject())) {
                    return@forEach
                }
                try {
                    api.sendAnswer(taskId, targetAttemptId, answer)
                    if (!hasAnswer(draft[taskId] ?: emptyJsonObject())) {
                        draft = draft + (taskId to answer)
                        saved = saved + taskId
                        applied++
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed++
                }
            }
        } finally {
            persistDraft()
            busy = false
        }

        message = when {
            applied > 0 && failed > 0 ->
                "Ответы из прошлой попытки сохранены на сервере: $applied. Не удалось: $failed."
            applied > 0 ->
                "Ответы из прошлой попытки сохранены на сервере: $applied."
            failed > 0 ->
                "Не удалось сохранить ответы из прошлой попытки: $failed."
            else -> null
        }
    }

    private fun scopeKey(): String = sessionManager.personId.toString()

    private fun historyKey(): String = "cdz_history_${scopeKey()}_$challenge"

    private fun attemptIdOf(item: JsonObject): Long = item.optLong("attempt_id", 0L)

    private fun readLocalAttempts(): List<JsonObject> {
        val raw = sessionManager.getCdzRaw(historyKey()).orEmpty()
        if (raw.isBlank()) return emptyList()
        val array = runCatching { meshJson.parseToJsonElement(raw) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return (0 until array.size).mapNotNull { array.optJSONObject(it) }
    }

    private fun writeLocalAttempts(attempts: List<JsonObject>) {
        val array = buildJsonArray { attempts.forEach { add(it) } }
        sessionManager.putCdzRaw(historyKey(), meshJson.encodeToString(array))
    }

    private fun storeLocalAttempt(info: JsonObject) {
        val id = attemptIdOf(info)
        if (id <= 0L) return
        val attempts = readLocalAttempts().toMutableList()
        val index = attempts.indexOfFirst { attemptIdOf(it) == id }
        if (index >= 0) attempts[index] = info else attempts += info
        writeLocalAttempts(attempts)
    }

    private fun mergeAttempts(remote: List<JsonObject>): List<JsonObject> {
        val merged = mutableListOf<JsonObject>()
        val seen = mutableSetOf<Long>()
        remote.forEach { item ->
            val id = attemptIdOf(item)
            if (id == 0L || seen.add(id)) merged += item
        }
        readLocalAttempts().forEach { item ->
            val id = attemptIdOf(item)
            if (id == 0L || seen.add(id)) merged += item
        }
        return merged
    }

    private fun historyEntriesFor(attempts: List<JsonObject>): List<CdzHistoryEntry> =
        attempts.mapNotNull { item ->
            val id = attemptIdOf(item)
            if (id <= 0L) return@mapNotNull null
            CdzHistoryEntry(
                attemptId = id,
                number = item.optInt("attempt_num", 0),
                startedAt = item.optString("start_attempt"),
                completedAt = item.optString("complete_attempt"),
                score = item.optDouble("got_score", -1.0),
                maxScore = item.optDouble("max_score", -1.0),
            )
        }

    private fun draftKey(): String =
        "cdz_draft_${scopeKey()}_${challenge}_$attemptId"

    private fun restoreDraft() {
        val raw = sessionManager.getCdzRaw(draftKey()).orEmpty()
        val local = if (raw.isBlank()) {
            emptyJsonObject()
        } else {
            runCatching { meshJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: emptyJsonObject()
        }
        val localSaved = sessionManager.getCdzRaw("${draftKey()}_saved")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }
            .toSet()

        val answers = LinkedHashMap<Long, JsonObject>()
        val savedIds = linkedSetOf<Long>()
        tasks.forEach { task ->
            val localAnswer = local.optJSONObject(task.id.toString())
            when {
                localAnswer != null -> {
                    answers[task.id] = localAnswer
                    if (task.id in localSaved) savedIds += task.id
                }
                task.serverAnswer != null -> {
                    answers[task.id] = task.serverAnswer
                    savedIds += task.id
                }
            }
        }
        draft = answers
        saved = savedIds
    }

    private fun persistDraft() {
        val json = buildJsonObject {
            draft.forEach { (taskId, answer) -> put(taskId.toString(), answer) }
        }
        sessionManager.putCdzRaw(draftKey(), meshJson.encodeToString(json))
        sessionManager.putCdzRaw("${draftKey()}_saved", saved.joinToString(","))
    }

    companion object {
        private const val KEY_AUTO_SOLVE_DURATION_MIN = "cdz_auto_solve_duration_min"
    }
}

data class CdzAiBatchSaveReport(
    val savedCount: Int,
    val totalAttempted: Int,
    val warnings: List<String>,
    val fatalError: String? = null,
)
