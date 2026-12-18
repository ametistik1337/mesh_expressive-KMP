package ru.mesh.expressive.data.local

/** Небольшие операции над cookie-jar для протокольных запросов uchebnik. */
object CdzCookieJar {

    fun header(jar: Map<String, String>): String =
        jar.entries.joinToString("; ") { "${it.key}=${it.value}" }

    fun store(rawCookies: List<String>, jar: MutableMap<String, String>) {
        rawCookies.forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            val separator = pair.indexOf('=')
            if (separator <= 0) return@forEach
            val name = pair.substring(0, separator).trim()
            val value = pair.substring(separator + 1).trim()
            if (name.isNotBlank() && value.isNotBlank()) {
                jar[name] = value
            }
        }
    }

    fun hasSessionCookies(jar: Map<String, String>): Boolean =
        jar.entries.any { (key, value) ->
            key.equals("Session-Id-External", ignoreCase = true) && value.isNotBlank()
        }

    fun parseCookieHeaders(headers: Iterable<String?>): Map<String, String> {
        val merged = LinkedHashMap<String, String>()
        headers.forEach { raw ->
            if (raw.isNullOrBlank()) return@forEach
            raw.split(';').forEach { part ->
                val pair = part.trim()
                val separator = pair.indexOf('=')
                if (separator <= 0) return@forEach
                val name = pair.substring(0, separator).trim()
                val value = pair.substring(separator + 1).trim()
                if (name.isNotBlank() && value.isNotBlank()) {
                    merged[name] = value
                }
            }
        }
        return merged
    }

    fun hasSessionCookiesInAny(headers: Iterable<String?>): Boolean =
        hasSessionCookies(parseCookieHeaders(headers))
}
