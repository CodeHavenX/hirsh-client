package com.cramsan.hirsh.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.HttpStatusCode
import io.ktor.http.setCookie
import kotlinx.coroutines.CancellationException

sealed interface ProbeResult {
    /** [origin] is where the server really is, after any redirect such as HTTP to HTTPS. */
    data class Found(val origin: String) : ProbeResult

    /** Something answered, but it isn't a HISS backend. */
    data object NotHiss : ProbeResult
    data object Unreachable : ProbeResult
}

fun interface ServerProbe {
    suspend fun check(origin: String): ProbeResult
}

private const val PROBE_TIMEOUT_MS = 5_000L

/**
 * Asks for the signed-in user without a session. A HISS backend refuses with a 401 and hands out its
 * CSRF cookie, which tells it apart from any other server that happens to answer. Uses its own
 * client, so checking an address never touches the app's cookies.
 */
class KtorServerProbe(private val createClient: (HttpClientConfig<*>.() -> Unit) -> HttpClient) : ServerProbe {

    constructor(engineFactory: HttpClientEngineFactory<*>) : this({ HttpClient(engineFactory, it) })
    constructor(engine: HttpClientEngine) : this({ HttpClient(engine, it) })

    override suspend fun check(origin: String): ProbeResult {
        val client = createClient {
            installConnectionFailures()
            install(HttpTimeout) {
                requestTimeoutMillis = PROBE_TIMEOUT_MS
                connectTimeoutMillis = PROBE_TIMEOUT_MS
            }
        }
        return try {
            val response = client.get("$origin/api/v1/auth/me")
            val reached = serverOrigin(response.request.url.toString())
            if (reached != null && response.isFromHiss()) ProbeResult.Found(reached) else ProbeResult.NotHiss
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProbeResult.Unreachable
        } finally {
            client.close()
        }
    }

    private fun HttpResponse.isFromHiss() =
        status == HttpStatusCode.Unauthorized && setCookie().any { it.name == XSRF_TOKEN_COOKIE }
}
