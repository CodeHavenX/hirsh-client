package com.cramsan.hirsh.network

import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URI
import kotlin.test.assertEquals

/** [KtorServerProbe] over the desktop app's own engine; the backend half skips when none is running. */
class KtorServerProbeRealBackendTest {

    private val probe = KtorServerProbe(CIO)

    @Test
    fun recognizesTheRealBackend() = runBlocking {
        val reachable = try {
            (URI("${ApiConfig.BASE_URL}/actuator/health").toURL().openConnection() as HttpURLConnection)
                .apply {
                    connectTimeout = 2000
                    readTimeout = 2000
                }
                .responseCode
            true
        } catch (e: IOException) {
            false
        }
        assumeTrue("No backend reachable at ${ApiConfig.BASE_URL}", reachable)

        assertEquals(ProbeResult.Found(ApiConfig.BASE_URL), probe.check(ApiConfig.BASE_URL))
        // What a bare "localhost:8080" tries first: TLS against a plain HTTP port.
        assertEquals(ProbeResult.Unreachable, probe.check(ApiConfig.BASE_URL.replace("http://", "https://")))
    }

    @Test
    fun aClosedPortIsUnreachable() = runBlocking {
        val freePort = ServerSocket(0).use { it.localPort }

        assertEquals(ProbeResult.Unreachable, probe.check("http://localhost:$freePort"))
    }
}
