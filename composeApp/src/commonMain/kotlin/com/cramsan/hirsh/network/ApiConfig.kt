package com.cramsan.hirsh.network

/**
 * The backend HISS service (`hirsh`, a separate repo) as run locally via `./gradlew bootRun` on
 * port 8080 -- see that repo's README. This is the development address: an installed desktop app
 * asks for its server or gets it from an administrator (see [ServerAddressStore]), and a deployed
 * web build is told through its page (see `ApiBaseUrl.wasmJs.kt`).
 *
 * Local web development also targets it directly rather than through a dev-server proxy, which is
 * why the backend must allow that dev server's own origin, `http://localhost:3000`, via its
 * `CORS_ALLOWED_ORIGIN` (HISS-671). Android and iOS have nothing else yet (HISS-672).
 */
object ApiConfig {
    const val BASE_URL = "http://localhost:8080"
}
