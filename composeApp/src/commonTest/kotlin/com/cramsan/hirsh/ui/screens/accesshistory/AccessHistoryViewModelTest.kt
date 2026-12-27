package com.cramsan.hirsh.ui.screens.accesshistory

import com.cramsan.hirsh.model.AccessAction
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.model.AccessLogPage
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AccessLogRepository
import com.cramsan.hirsh.ui.components.LoadError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private val entry = AccessLogEntry("e1", "user", AccessAction.RECORD_READ, "24 Sep 2026 · 11:05", null, patientId = "patient")

private class FakeAccessLogRepository(var failure: Exception? = null) : AccessLogRepository {
    override fun getAccessLog(): Flow<AccessLogPage> = flow {
        failure?.let { throw it }
        emit(AccessLogPage(listOf(entry), totalEntries = 132))
    }

    override fun getPatientAccessLog(patientId: String): Flow<AccessLogPage> = error("not used by AccessHistoryViewModel")
}

@OptIn(ExperimentalCoroutinesApi::class)
class AccessHistoryViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `shows the accesses to every patient and how many there are`() = runTest(dispatcher) {
        val viewModel = AccessHistoryViewModel(FakeAccessLogRepository())
        backgroundScope.launch { viewModel.uiState.collect {} }
        assertEquals(AccessHistoryUiState(isLoading = true), viewModel.uiState.value)
        advanceUntilIdle()

        assertEquals(AccessHistoryUiState(isLoading = false, entries = listOf(entry), totalEntries = 132), viewModel.uiState.value)
    }

    @Test
    fun `a refusal is explained as such`() = runTest(dispatcher) {
        val viewModel = AccessHistoryViewModel(FakeAccessLogRepository(ApiException(ApiError.Forbidden)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(LoadError.FORBIDDEN, viewModel.uiState.value.loadError)
    }

    @Test
    fun `retry loads again after a failure`() = runTest(dispatcher) {
        val accessLog = FakeAccessLogRepository(RuntimeException("Connection refused"))
        val viewModel = AccessHistoryViewModel(accessLog)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(LoadError.UNREACHABLE, viewModel.uiState.value.loadError)

        accessLog.failure = null
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(listOf(entry), viewModel.uiState.value.entries)
    }
}
