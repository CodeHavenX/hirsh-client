package com.cramsan.hirsh.network

/**
 * Where [PersistentCookiesStorage] keeps its serialized cookies between launches. The value holds a
 * live session cookie, so each platform's implementation must keep it readable by this app's user
 * only -- see di/PlatformModule.<platform>.kt for the bindings.
 */
interface SessionCookieStore {
    suspend fun read(): String?
    suspend fun write(value: String)
    suspend fun clear()
}

/** For the web, where the browser itself keeps the cookies and hides them from the app. */
object NoOpSessionCookieStore : SessionCookieStore {
    override suspend fun read(): String? = null
    override suspend fun write(value: String) = Unit
    override suspend fun clear() = Unit
}
