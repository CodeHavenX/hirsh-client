package com.cramsan.hirsh.network

import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.cookies.cookies
import io.ktor.client.plugins.cookies.get
import io.ktor.http.HttpMethod
import io.ktor.http.parseClientCookiesHeader

internal const val XSRF_TOKEN_COOKIE = "XSRF-TOKEN"
private const val XSRF_TOKEN_HEADER = "X-XSRF-TOKEN"

/** The browser's own cookies for this page, as in `document.cookie`. Only the web app has them. */
fun interface PageCookies {
    fun read(): String
}

class XsrfHeaderConfig {
    /** Null where the client keeps its own cookie jar, which is everywhere but in a browser. */
    var pageCookies: PageCookies? = null
}

/**
 * Sets [XSRF_TOKEN_HEADER] from the [XSRF_TOKEN_COOKIE] cookie on every mutating request, per the
 * backend's CSRF double-submit-cookie scheme -- Ktor's [io.ktor.client.plugins.cookies.HttpCookies]
 * plugin sends the cookie itself automatically, but doesn't mirror it into this separate header.
 *
 * In a browser that plugin's jar is always empty, because pages can't read `Set-Cookie`; there the
 * token comes from [PageCookies] instead.
 *
 * No explicit login exemption: before a successful login there's no [XSRF_TOKEN_COOKIE] cookie in
 * the jar yet (login's own response is what hands it out), so the lookup below is naturally absent
 * and no header gets set -- login is exempted by the cookie's absence, not a hardcoded endpoint
 * path this client has no other reason to know about.
 */
val XsrfHeaderPlugin = createClientPlugin("XsrfHeaderPlugin", ::XsrfHeaderConfig) {
    val httpClient = client
    val pageCookies = pluginConfig.pageCookies
    onRequest { request, _ ->
        if (request.method != HttpMethod.Get) {
            val token = if (pageCookies != null) {
                parseClientCookiesHeader(pageCookies.read())[XSRF_TOKEN_COOKIE]
            } else {
                httpClient.cookies(request.url.build())[XSRF_TOKEN_COOKIE]?.value
            }
            token?.let { request.headers.append(XSRF_TOKEN_HEADER, it) }
        }
    }
}
