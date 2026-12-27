package com.cramsan.hirsh.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineConfig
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

    /** The browser wouldn't let the page at [pageOrigin] use a server there; see [BrowserPage]. */
    data class OffLimits(val pageOrigin: String) : ProbeResult
}

fun interface ServerProbe {
    suspend fun check(origin: String): ProbeResult
}

/**
 * The page the web app runs in. The session cookie is `SameSite=Lax` and the CSRF one can only be
 * read by pages on its own host, so a page can only work with a server on the same scheme and host.
 * On any other, signing in or every later save would fail. The port may differ.
 *
 * [withoutCookies] makes the browser leave its cookies out of a request.
 */
class BrowserPage(val origin: String, val withoutCookies: HttpClientEngineConfig.() -> Unit)

private const val PROBE_TIMEOUT_MS = 5_000L

/**
 * Asks for the signed-in user without a session. A HISS backend refuses with a 401 and hands out its
 * CSRF cookie, which tells it apart from any other server that happens to answer. Uses its own
 * client, so checking an address never touches the app's cookies.
 *
 * Browsers hide `Set-Cookie`, so on a [page] the 401 has to be enough.
 */
class KtorServerProbe(
    private val page: BrowserPage?,
    private val createClient: (HttpClientConfig<*>.() -> Unit) -> HttpClient,
) : ServerProbe {

    constructor(engineFactory: HttpClientEngineFactory<*>, page: BrowserPage? = null) : this(page, { HttpClient(engineFactory, it) })
    constructor(engine: HttpClientEngine, page: BrowserPage? = null) : this(page, { HttpClient(engine, it) })

    override suspend fun check(origin: String): ProbeResult {
        if (page != null && !isSameHost(origin, page.origin)) return ProbeResult.OffLimits(page.origin)
        val client = createClient {
            page?.let { engine(it.withoutCookies) }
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
        status == HttpStatusCode.Unauthorized && (page != null || setCookie().any { it.name == XSRF_TOKEN_COOKIE })
}
