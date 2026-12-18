package ru.mesh.expressive.data.remote

import kotlinx.datetime.Clock
import kotlin.concurrent.Volatile

/**
 * Защита от ложных срабатываний антифрода mos.ru / СУДИР:
 * 1. Единый стабильный мобильный User-Agent вместо смеси десктопного Linux Firefox 159/160,
 *    Android 13 Chrome 147 и okhttp/4.12.0 на одной сессии.
 * 2. Глобальный cooldown для автоматического CookieRefresh (чтобы не бить в login.mos.ru
 *    повторными сериями редиректов при отказе, капче или блокировке).
 * 3. Обработка HTTP 429 (Retry-After) и маркеров капчи/подозрительной активности.
 */
object MeshAntiFraudGuard {
    const val DEFAULT_COOKIE_REFRESH_COOLDOWN_MS = 15L * 60L * 1000L
    const val HARD_BLOCK_COOLDOWN_MS = 60L * 60L * 1000L
    const val DEFAULT_RATE_LIMIT_MS = 60L * 1000L
    const val MIN_RATE_LIMIT_MS = 30L * 1000L
    const val MAX_RATE_LIMIT_MS = 300L * 1000L
    const val ACCEPT_LANGUAGE_RU = "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7"

    val browserUserAgent: String by lazy {
        val release = runCatching { getOsVersionName() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "14"
        val model = runCatching { getDeviceModelName() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Pixel 8"
        "Mozilla/5.0 (Linux; Android $release; $model) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
    }

    private val suspiciousMarkers = listOf(
        "captcha",
        "smartcaptcha",
        "recaptcha",
        "подозрительн",
        "слишком много запрос",
        "too many requests",
        "доступ ограничен",
        "подтвердите, что вы не робот",
        "blocked"
    )

    @Volatile
    private var cookieRefreshBlockedUntilMs: Long = 0L

    @Volatile
    private var rateLimitedUntilMs: Long = 0L

    fun isSuspiciousOrBlocked(statusCode: Int, body: String?): Boolean {
        if (statusCode == 429) return true
        val sample = body?.take(8192)?.lowercase().orEmpty()
        if (sample.isEmpty()) return false
        return suspiciousMarkers.any { sample.contains(it) }
    }

    fun canAttemptCookieRefresh(nowMs: Long = Clock.System.now().toEpochMilliseconds()): Boolean =
        nowMs >= cookieRefreshBlockedUntilMs && nowMs >= rateLimitedUntilMs

    fun recordCookieRefreshFailure(
        nowMs: Long = Clock.System.now().toEpochMilliseconds(),
        hardBlock: Boolean = false
    ) {
        val duration = if (hardBlock) HARD_BLOCK_COOLDOWN_MS else DEFAULT_COOKIE_REFRESH_COOLDOWN_MS
        val target = nowMs + duration
        if (target > cookieRefreshBlockedUntilMs) {
            cookieRefreshBlockedUntilMs = target
        }
    }

    fun recordCookieRefreshSuccess() {
        cookieRefreshBlockedUntilMs = 0L
    }

    fun isRateLimited(nowMs: Long = Clock.System.now().toEpochMilliseconds()): Boolean =
        nowMs < rateLimitedUntilMs

    fun recordRateLimit(
        retryAfterHeader: String?,
        nowMs: Long = Clock.System.now().toEpochMilliseconds()
    ): Long {
        val seconds = retryAfterHeader?.trim()?.toLongOrNull()
        val durationMs = if (seconds != null && seconds > 0L) {
            (seconds * 1000L).coerceIn(MIN_RATE_LIMIT_MS, MAX_RATE_LIMIT_MS)
        } else {
            DEFAULT_RATE_LIMIT_MS
        }
        val target = nowMs + durationMs
        if (target > rateLimitedUntilMs) {
            rateLimitedUntilMs = target
        }
        return durationMs
    }

    internal fun resetForTests() {
        cookieRefreshBlockedUntilMs = 0L
        rateLimitedUntilMs = 0L
    }
}
