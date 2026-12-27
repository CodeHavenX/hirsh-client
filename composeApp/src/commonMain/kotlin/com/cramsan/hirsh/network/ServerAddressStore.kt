package com.cramsan.hirsh.network

/** Where each platform keeps the backend's address -- see di/PlatformModule.<platform>.kt for the bindings. */
interface ServerAddressStore {
    /** Set by whoever administers the device or deployment; the user can't change it. */
    fun managed(): String?

    /** Chosen by the user on the setup screen. */
    fun saved(): String?

    /** Used when nothing else is set; null asks the user. */
    fun default(): String?

    suspend fun save(address: String)
}

/** For platforms where the address isn't the user's to choose, like the web, which is served next to its backend. */
class FixedServerAddressStore(private val address: String) : ServerAddressStore {
    override fun managed(): String = address
    override fun saved(): String? = null
    override fun default(): String? = null
    override suspend fun save(address: String) = error("The server address can't be changed on this platform")
}
