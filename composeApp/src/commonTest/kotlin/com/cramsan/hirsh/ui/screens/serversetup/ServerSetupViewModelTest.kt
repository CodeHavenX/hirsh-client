package com.cramsan.hirsh.ui.screens.serversetup

import com.cramsan.hirsh.network.ProbeResult
import com.cramsan.hirsh.network.ServerAddressStore
import com.cramsan.hirsh.repository.ServerRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeStore(var saved: String? = null, val failsToSave: Boolean = false) : ServerAddressStore {
    override fun managed(): String? = null
    override fun saved() = saved
    override fun default(): String? = null
    override suspend fun save(address: String) {
        if (failsToSave) error("disk full")
        saved = address
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ServerSetupViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val store = FakeStore()
    private val checked = mutableListOf<String>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** [servers] answer as given; any other address is unreachable. */
    private fun viewModel(vararg servers: Pair<String, ProbeResult>, store: FakeStore = this.store) =
        ServerSetupViewModel(ServerRepository(store, {})) { origin ->
            checked += origin
            servers.toMap()[origin] ?: ProbeResult.Unreachable
        }

    @Test
    fun `an https server is saved straight away`() = runTest(dispatcher) {
        val viewModel = viewModel("https://hiss.local" to ProbeResult.Found("https://hiss.local"))
        viewModel.onAddressChange("hiss.local")

        viewModel.connect()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.connected)
        assertEquals("https://hiss.local", store.saved)
        assertEquals(listOf("https://hiss.local"), checked)
    }

    @Test
    fun `a server without encryption is only saved once the user accepts`() = runTest(dispatcher) {
        val viewModel = viewModel("http://10.0.0.5" to ProbeResult.Found("http://10.0.0.5"))
        viewModel.onAddressChange("10.0.0.5")

        viewModel.connect()
        advanceUntilIdle()
        assertEquals("http://10.0.0.5", viewModel.uiState.value.unencryptedOrigin)
        assertNull(store.saved)

        viewModel.acceptUnencrypted()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.connected)
        assertEquals("http://10.0.0.5", store.saved)
    }

    @Test
    fun `editing the address withdraws the unencrypted offer`() = runTest(dispatcher) {
        val viewModel = viewModel("http://10.0.0.5" to ProbeResult.Found("http://10.0.0.5"))
        viewModel.onAddressChange("10.0.0.5")
        viewModel.connect()
        advanceUntilIdle()

        viewModel.onAddressChange("10.0.0.6")
        viewModel.acceptUnencrypted()
        advanceUntilIdle()

        assertNull(store.saved)
    }

    @Test
    fun `each failure says what is wrong and saves nothing`() = runTest(dispatcher) {
        val viewModel = viewModel("https://intranet" to ProbeResult.NotHiss)
        val expected = mapOf("" to INVALID_ADDRESS_ERROR, "intranet" to NOT_HISS_ERROR, "nowhere" to UNREACHABLE_ERROR)

        for ((address, message) in expected) {
            viewModel.onAddressChange(address)
            viewModel.connect()
            advanceUntilIdle()
            assertEquals(message, viewModel.uiState.value.error, address)
            assertFalse(viewModel.uiState.value.isChecking)
        }
        assertNull(store.saved)
    }

    @Test
    fun `a server the page can't use is only blamed when no other address was tried`() = runTest(dispatcher) {
        val offLimits = ProbeResult.OffLimits("http://hiss.local:3000")
        val viewModel = viewModel("https://hiss.local" to offLimits, "https://other" to offLimits, "http://other" to offLimits)

        viewModel.onAddressChange("hiss.local")
        viewModel.connect()
        advanceUntilIdle()
        assertEquals(UNREACHABLE_ERROR, viewModel.uiState.value.error)

        viewModel.onAddressChange("other")
        viewModel.connect()
        advanceUntilIdle()
        assertEquals(offLimitsError("http://hiss.local:3000"), viewModel.uiState.value.error)
        assertTrue("http://hiss.local," in viewModel.uiState.value.error.orEmpty())
    }

    @Test
    fun `a failed save is reported instead of pretending to connect`() = runTest(dispatcher) {
        val viewModel = viewModel("https://hiss.local" to ProbeResult.Found("https://hiss.local"), store = FakeStore(failsToSave = true))
        viewModel.onAddressChange("hiss.local")

        viewModel.connect()
        advanceUntilIdle()

        assertEquals(SAVE_ERROR, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.connected)
    }

    @Test
    fun `editing during a check abandons it`() = runTest(dispatcher) {
        val answer = CompletableDeferred<ProbeResult>()
        val viewModel = ServerSetupViewModel(ServerRepository(store, {})) { answer.await() }
        viewModel.onAddressChange("old")
        viewModel.connect()
        dispatcher.scheduler.runCurrent()

        viewModel.onAddressChange("new")
        answer.complete(ProbeResult.Found("https://old"))
        advanceUntilIdle()

        assertNull(store.saved)
        assertEquals(ServerSetupUiState(address = "new"), viewModel.uiState.value)
    }

    @Test
    fun `reopening starts from the current server, not from the last attempt`() = runTest(dispatcher) {
        val viewModel = viewModel("https://hiss.local" to ProbeResult.Found("https://hiss.local"))
        viewModel.onAddressChange("hiss.local")
        viewModel.connect()
        advanceUntilIdle()

        viewModel.open()

        assertEquals(ServerSetupUiState(address = "https://hiss.local"), viewModel.uiState.value)
    }
}
