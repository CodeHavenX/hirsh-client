package com.cramsan.hirsh.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val BASE = "http://localhost:8080"
private val url = Url("$BASE/api/v1/auth/login")

private class FakeStore(var value: String? = null, private val broken: Boolean = false) : SessionCookieStore {
    var writes = 0

    override suspend fun read(): String? = if (broken) error("broken") else value
    override suspend fun write(value: String) {
        if (broken) error("broken")
        writes++
        this.value = value
    }
    override suspend fun clear() {
        if (broken) error("broken")
        value = null
    }
}

class PersistentCookiesStorageTest {

    private var now = 1_000_000L

    /** A new storage over the same store is what a restarted app sees. */
    private fun launch(store: SessionCookieStore) = PersistentCookiesStorage(store, Json) { now }

    @Test
    fun `a restarted client sends the session cookie the last one received`() = runTest {
        val store = FakeStore()
        val login = MockEngine {
            respond("", headers = headersOf(HttpHeaders.SetCookie, "JSESSIONID=abc123; Path=/; HttpOnly; SameSite=Lax"))
        }
        HttpClient(login) { install(HttpCookies) { storage = launch(store) } }.post(url)

        val me = MockEngine { respondOk() }
        HttpClient(me) { install(HttpCookies) { storage = launch(store) } }.get("$BASE/api/v1/auth/me")

        assertEquals("JSESSIONID=abc123", me.requestHistory.single().headers[HttpHeaders.Cookie])
    }

    @Test
    fun `clear forgets the cookies now and after a restart`() = runTest {
        val store = FakeStore()
        val storage = launch(store)
        storage.addCookie(url, Cookie("JSESSIONID", "abc123", path = "/"))

        storage.clear()

        assertEquals(emptyList(), storage.get(url))
        assertNull(store.value)
    }

    @Test
    fun `the backend expiring a cookie removes it`() = runTest {
        val store = FakeStore()
        launch(store).addCookie(url, Cookie("JSESSIONID", "abc123", path = "/"))

        launch(store).addCookie(url, Cookie("JSESSIONID", "", maxAge = 0, path = "/"))

        assertEquals(emptyList(), launch(store).get(url))
    }

    @Test
    fun `max age keeps counting across a restart`() = runTest {
        val store = FakeStore()
        launch(store).addCookie(url, Cookie("JSESSIONID", "abc123", maxAge = 60, path = "/"))

        now += 59_000
        assertEquals("abc123", launch(store).get(url).single().value)
        now += 1_000
        assertEquals(emptyList(), launch(store).get(url))
    }

    @Test
    fun `receiving the same cookie again does not rewrite the store`() = runTest {
        val store = FakeStore()
        val storage = launch(store)

        repeat(2) { storage.addCookie(url, Cookie("JSESSIONID", "abc123", path = "/")) }

        assertEquals(1, store.writes)
    }

    @Test
    fun `cookies are not sent to another host`() = runTest {
        val storage = launch(FakeStore())
        storage.addCookie(url, Cookie("JSESSIONID", "abc123", path = "/"))

        assertEquals(emptyList(), storage.get(Url("http://example.com/")))
    }

    @Test
    fun `an unreadable store starts signed out`() = runTest {
        assertEquals(emptyList(), launch(FakeStore(value = "not json")).get(url))
    }

    @Test
    fun `a failing store still keeps cookies in memory`() = runTest {
        val storage = launch(FakeStore(broken = true))

        storage.addCookie(url, Cookie("JSESSIONID", "abc123", path = "/"))

        assertEquals("abc123", storage.get(url).single().value)
    }
}
