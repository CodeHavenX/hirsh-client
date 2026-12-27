package com.cramsan.hirsh.repository

import com.cramsan.hirsh.network.FixedServerAddressStore
import com.cramsan.hirsh.network.ServerAddressStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private class FakeStore(val managed: String? = null, var saved: String? = null, val default: String? = null) : ServerAddressStore {
    override fun managed() = managed
    override fun saved() = saved
    override fun default() = default
    override suspend fun save(address: String) {
        saved = address
    }
}

class ServerRepositoryTest {

    private var cookieClears = 0

    private fun repository(store: ServerAddressStore) = ServerRepository(store, { cookieClears++ })

    @Test
    fun `the administrator's address wins and can't be changed`() {
        val repository = repository(FakeStore(managed = "https://it.local/", saved = "https://mine", default = "http://localhost:8080"))

        assertEquals(Server("https://it.local", canChange = false), repository.server.value)
        assertEquals(Server("https://web", canChange = false), repository(FixedServerAddressStore("https://web")).server.value)
    }

    @Test
    fun `then the user's own choice, then the default, then nothing`() {
        assertEquals(Server("https://mine", true), repository(FakeStore(saved = "https://mine", default = "http://d")).server.value)
        assertEquals(Server("http://d", true), repository(FakeStore(default = "http://d")).server.value)
        assertNull(repository(FakeStore()).server.value)
    }

    @Test
    fun `an unusable administrator's address is skipped`() {
        assertEquals("https://mine", repository(FakeStore(managed = "hiss local", saved = "https://mine")).server.value?.origin)
    }

    @Test
    fun `choosing a server saves it and drops the old session, but only when it changes`() = runTest {
        val store = FakeStore(saved = "https://old")
        val repository = repository(store)

        repository.use("https://old")
        assertEquals(0, cookieClears)

        repository.use("https://new")
        assertEquals("https://new", store.saved)
        assertEquals(Server("https://new", canChange = true), repository.server.value)
        assertEquals(1, cookieClears)
    }
}
