package com.cramsan.hirsh.repository

import com.cramsan.hirsh.network.ServerAddressStore
import com.cramsan.hirsh.network.SessionCookies
import com.cramsan.hirsh.network.serverOrigin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The backend this app talks to. [canChange] is false when an administrator set it. */
data class Server(val origin: String, val canChange: Boolean)

/**
 * Which backend to use: the administrator's address if there is one, else the one the user chose,
 * else the platform's default. An address that isn't a valid URL is skipped, so a typo in the
 * administrator's file leads to the setup screen rather than to a broken app.
 */
class ServerRepository(
    private val store: ServerAddressStore,
    private val sessionCookies: SessionCookies,
) {
    private val _server = MutableStateFlow(initialServer())

    /** Null until the user has chosen one. */
    val server: StateFlow<Server?> = _server.asStateFlow()

    private fun initialServer(): Server? {
        store.managed()?.let(::serverOrigin)?.let { return Server(it, canChange = false) }
        return (store.saved()?.let(::serverOrigin) ?: store.default())?.let { Server(it, canChange = true) }
    }

    /** Saves [origin] and switches to it. The old server's session means nothing to the new one, so it's dropped. */
    suspend fun use(origin: String) {
        store.save(origin)
        if (origin != _server.value?.origin) sessionCookies.clear()
        _server.value = Server(origin, canChange = true)
    }
}
