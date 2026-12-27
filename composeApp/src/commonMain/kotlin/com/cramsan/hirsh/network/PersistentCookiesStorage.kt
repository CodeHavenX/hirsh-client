package com.cramsan.hirsh.network

import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.fillDefaults
import io.ktor.client.plugins.cookies.matches
import io.ktor.http.Cookie
import io.ktor.http.Url
import io.ktor.util.date.GMTDate
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val MILLIS_PER_SECOND = 1000L

/** Lets [com.cramsan.hirsh.repository.SessionRepository] forget the session cookie on sign-out. */
fun interface SessionCookies {
    suspend fun clear()
}

/**
 * The shared `HttpClient`'s cookie jar, saved to [store] so the backend's session cookie survives an
 * app restart. How long it stays *valid* is the backend's call (30 idle minutes today); a cookie
 * that has gone stale gets a 401 on the next launch, which clears it.
 *
 * A [store] failure never fails the request being made: the jar then just works from memory, as
 * Ktor's own default storage does.
 */
class PersistentCookiesStorage(
    private val store: SessionCookieStore,
    private val json: Json,
    private val clock: () -> Long = { getTimeMillis() },
) : CookiesStorage, SessionCookies {

    private val serializer = ListSerializer(Cookie.serializer())
    private val mutex = Mutex()

    /** Null until first read from [store]. */
    private var cookies: List<Cookie>? = null

    override suspend fun get(requestUrl: Url): List<Cookie> = mutex.withLock {
        load().filter { !it.isExpired() && it.matches(requestUrl) }
    }

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
        if (cookie.name.isBlank()) return
        mutex.withLock {
            val current = load()
            val added = cookie.fillDefaults(requestUrl).withAbsoluteExpiry()
            val updated = current.filterNot { it.isExpired() || it.name == added.name && it.matches(requestUrl) } +
                listOf(added).filterNot { it.isExpired() }
            if (updated != current) {
                cookies = updated
                ignoringStoreFailure { store.write(json.encodeToString(serializer, updated)) }
            }
        }
    }

    override suspend fun clear() = mutex.withLock {
        cookies = emptyList()
        ignoringStoreFailure { store.clear() }
        Unit
    }

    override fun close() = Unit

    private suspend fun load(): List<Cookie> = cookies
        ?: ignoringStoreFailure { store.read()?.let { json.decodeFromString(serializer, it) } }
            .orEmpty()
            .also { cookies = it }

    /** `Max-Age` counts from when the cookie arrived, which a later launch no longer knows. */
    private fun Cookie.withAbsoluteExpiry(): Cookie =
        maxAge?.let { copy(maxAge = null, expires = GMTDate(clock() + it * MILLIS_PER_SECOND)) } ?: this

    private fun Cookie.isExpired(): Boolean = expires?.let { it.timestamp <= clock() } ?: false

    private inline fun <T> ignoringStoreFailure(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
