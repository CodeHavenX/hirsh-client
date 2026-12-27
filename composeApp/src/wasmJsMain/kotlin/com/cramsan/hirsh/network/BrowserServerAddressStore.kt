package com.cramsan.hirsh.network

import kotlinx.browser.localStorage

private const val KEY = "hiss-server-url"

/** Starts from the page's own server, and keeps the user's choice of another one in this browser. */
class BrowserServerAddressStore : ServerAddressStore {

    override fun managed(): String? = managedApiBaseUrl()

    // A browser set to block site data throws on any use of the storage, and what it throws is not an Exception.
    override fun saved(): String? = try {
        localStorage.getItem(KEY)
    } catch (e: Throwable) {
        null
    }

    override fun default(): String = defaultApiBaseUrl()

    /** Going back to the default forgets the choice, so that the page can later be moved to another address. */
    override suspend fun save(address: String) = try {
        if (address == default()) localStorage.removeItem(KEY) else localStorage.setItem(KEY, address)
    } catch (e: Throwable) {
        throw IllegalStateException("This browser doesn't let the page save anything", e)
    }
}
