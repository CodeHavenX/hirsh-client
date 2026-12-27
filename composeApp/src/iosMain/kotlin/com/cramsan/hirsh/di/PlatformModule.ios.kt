package com.cramsan.hirsh.di

import com.cramsan.hirsh.network.ApiConfig
import com.cramsan.hirsh.network.FixedServerAddressStore
import com.cramsan.hirsh.network.KeychainSessionCookieStore
import com.cramsan.hirsh.network.ServerAddressStore
import com.cramsan.hirsh.network.SessionCookieStore
import com.cramsan.hirsh.util.FileSaver
import com.cramsan.hirsh.util.UnsupportedFileSaver
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {
    single<HttpClientEngineFactory<*>> { Darwin }
    // Darwin has a real cookie jar via HttpCookies with no engine-specific config needed.
    single<HttpClientEngineTuning> { {} }
    single<ServerAddressStore> { FixedServerAddressStore(ApiConfig.BASE_URL) }
    single<SessionCookieStore> { KeychainSessionCookieStore() }
    single<FileSaver> { UnsupportedFileSaver() }
}
