package com.cramsan.hirsh.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private val hissCookie = headersOf(HttpHeaders.SetCookie, "XSRF-TOKEN=abc; Path=/")

class KtorServerProbeTest {

    private suspend fun check(origin: String, handler: MockRequestHandler) = KtorServerProbe(MockEngine(handler)).check(origin)

    @Test
    fun `a 401 that hands out the CSRF cookie is a HISS backend`() = runTest {
        val result = check("https://hiss.local") { request ->
            assertEquals("https://hiss.local/api/v1/auth/me", request.url.toString())
            respond("", HttpStatusCode.Unauthorized, hissCookie)
        }

        assertEquals(ProbeResult.Found("https://hiss.local"), result)
    }

    @Test
    fun `any other answer is some other server`() = runTest {
        assertEquals(ProbeResult.NotHiss, check("https://x") { respond("<html>", HttpStatusCode.OK) })
        assertEquals(ProbeResult.NotHiss, check("https://x") { respond("", HttpStatusCode.Unauthorized) })
        assertEquals(ProbeResult.NotHiss, check("https://x") { respond("", HttpStatusCode.NotFound, hissCookie) })
    }

    @Test
    fun `a failed connection is unreachable`() = runTest {
        assertEquals(ProbeResult.Unreachable, check("https://x") { error("connection refused") })
    }

    @Test
    fun `a redirect to https ends up on the https server`() = runTest {
        val result = check("http://hiss.local") { request ->
            if (request.url.protocol.name == "http") {
                respond("", HttpStatusCode.MovedPermanently, headersOf(HttpHeaders.Location, "https://hiss.local/api/v1/auth/me"))
            } else {
                respond("", HttpStatusCode.Unauthorized, hissCookie)
            }
        }

        assertEquals(ProbeResult.Found("https://hiss.local"), result)
    }
}
