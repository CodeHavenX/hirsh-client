package com.cramsan.hirsh.di

import com.cramsan.hirsh.network.BrowserPage
import com.cramsan.hirsh.network.BrowserServerAddressStore
import com.cramsan.hirsh.network.NoOpSessionCookieStore
import com.cramsan.hirsh.network.PageCookies
import com.cramsan.hirsh.network.ServerAddressStore
import com.cramsan.hirsh.network.SessionCookieStore
import com.cramsan.hirsh.util.BrowserFileSaver
import com.cramsan.hirsh.util.FileSaver
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.js.Js
import io.ktor.client.engine.js.JsClientEngineConfig
import kotlinx.browser.document
import kotlinx.browser.window
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.js.toJsString

/** Sets which requests the browser adds its cookies to, as in fetch's own `credentials` option. */
private fun HttpClientEngineConfig.credentials(mode: String) {
    // The cast is safe: the web app only ever uses the Js engine, just erased to the base
    // HttpClientEngineConfig where the shared code configures it.
    //
    // Requires Ktor 3.2+; JsClientEngineConfig.configureRequest doesn't exist before that.
    @Suppress("UNCHECKED_CAST")
    (this as JsClientEngineConfig).configureRequest {
        // Kotlin/Wasm's JS interop has no `dynamic` -- RequestInit.credentials is
        // JsAny?, not String, unlike the Kotlin/JS target's version of this same class.
        credentials = mode.toJsString()
    }
}

actual val platformModule: Module = module {
    single<HttpClientEngineFactory<*>> { Js }
    single<HttpClientEngineTuning> {
        {
            // Without this, the browser's fetch() call defaults `credentials` to
            // "same-origin", so JSESSIONID/XSRF-TOKEN are never sent or stored on a
            // cross-origin request (client and backend are different origins in local web dev
            // -- see defaultApiBaseUrl()) -- regardless of installing HttpCookies.
            credentials("include")
        }
    }
    single<ServerAddressStore> { BrowserServerAddressStore() }
    single<SessionCookieStore> { NoOpSessionCookieStore }
    single<PageCookies> { PageCookies { document.cookie } }
    single { BrowserPage(window.location.origin, withoutCookies = { credentials("omit") }) }
    single<FileSaver> { BrowserFileSaver() }
}
