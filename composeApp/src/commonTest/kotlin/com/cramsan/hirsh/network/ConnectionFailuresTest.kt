package com.cramsan.hirsh.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.request.get
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ConnectionFailuresTest {

    private fun clientFailingWith(failure: Throwable) =
        HttpClient(MockEngine { throw failure }) { installConnectionFailures() }

    @Test
    fun `a browser's failed connection can be caught as an exception`() = runTest {
        val failure = assertFailsWith<IOException> { clientFailingWith(Error("Fail to fetch")).get("http://hiss") }
        assertEquals("Fail to fetch", failure.message)
    }

    @Test
    fun `a real fault is left alone`() = runTest {
        assertFailsWith<NotImplementedError> { clientFailingWith(NotImplementedError()).get("http://hiss") }
    }

    @Test
    fun `checking a server's address survives a browser's failed connection`() = runTest {
        assertEquals(ProbeResult.Unreachable, KtorServerProbe(MockEngine { throw Error("Fail to fetch") }).check("http://hiss"))
    }
}
