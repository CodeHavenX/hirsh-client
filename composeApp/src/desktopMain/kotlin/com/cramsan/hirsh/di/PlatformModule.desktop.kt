package com.cramsan.hirsh.di

import com.cramsan.hirsh.network.DesktopServerAddressStore
import com.cramsan.hirsh.network.FileSessionCookieStore
import com.cramsan.hirsh.network.ServerAddressStore
import com.cramsan.hirsh.network.SessionCookieStore
import com.cramsan.hirsh.util.DownloadsFileSaver
import com.cramsan.hirsh.util.FileSaver
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.cio.CIO
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {
    single<HttpClientEngineFactory<*>> { CIO }
    // CIO has a real cookie jar via HttpCookies with no engine-specific config needed.
    single<HttpClientEngineTuning> { {} }
    single<ServerAddressStore> { DesktopServerAddressStore() }
    single<SessionCookieStore> { FileSessionCookieStore() }
    single<FileSaver> { DownloadsFileSaver() }
}
