package com.cramsan.hirsh.ui.screens.accesshistory

import com.cramsan.hirsh.model.AccessAction
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.model.AccessLogFilter
import com.cramsan.hirsh.model.AccessLogPage
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AccessLogRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.forms.INVALID_DATE_FORMAT
import com.cramsan.hirsh.ui.forms.NONEXISTENT_DATE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val entry = AccessLogEntry("e1", "user", AccessAction.RECORD_READ, "24 Sep 2026 · 11:05", null, patientId = "patient")

private class FakeAccessLogRepository(var failure: Exception? = null) : AccessLogRepository {
    val requests = mutableListOf<Pair<AccessLogFilter, Int>>()

    override fun getAccessLog(filter: AccessLogFilter, page: Int): Flow<AccessLogPage> = flow {
        requests += filter to page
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

    private fun TestScope.openPage(accessLog: AccessLogRepository): AccessHistoryViewModel {
        val viewModel = AccessHistoryViewModel(accessLog)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun `goes through the pages, up to the last one`() = runTest(dispatcher) {
        val accessLog = FakeAccessLogRepository()
        val viewModel = openPage(accessLog)
        assertFalse(viewModel.uiState.value.hasPrevious)

        viewModel.showPrevious()
        repeat(5) {
            viewModel.showNext()
            advanceUntilIdle()
        }

        assertEquals(listOf(0, 1, 2), accessLog.requests.map { it.second })
        assertTrue(viewModel.uiState.value.hasPrevious)
        assertFalse(viewModel.uiState.value.hasNext)

        viewModel.showPrevious()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.page)
    }

    @Test
    fun `a new filter keeps the others and starts from the first page`() = runTest(dispatcher) {
        val accessLog = FakeAccessLogRepository()
        val viewModel = openPage(accessLog)
        viewModel.showNext()
        advanceUntilIdle()

        viewModel.filterByPatient("patient")
        advanceUntilIdle()
        viewModel.filterByAction(AccessAction.LOGIN)
        advanceUntilIdle()
        assertEquals(AccessLogFilter(AccessAction.LOGIN, patientId = "patient") to 0, accessLog.requests.last())

        viewModel.filterByPatient(null)
        viewModel.filterByUser("user")
        advanceUntilIdle()
        assertEquals(AccessLogFilter(AccessAction.LOGIN, userId = "user") to 0, accessLog.requests.last())
    }

    @Test
    fun `a date filters once it is complete, and says what is wrong with it until then`() = runTest(dispatcher) {
        val accessLog = FakeAccessLogRepository()
        val viewModel = openPage(accessLog)

        viewModel.onFromChange("24/09")
        viewModel.onToChange("31/02/2026")
        advanceUntilIdle()
        assertEquals("24/09", viewModel.uiState.value.from)
        assertEquals(INVALID_DATE_FORMAT, viewModel.uiState.value.fromError)
        assertEquals(NONEXISTENT_DATE, viewModel.uiState.value.toError)
        assertEquals(1, accessLog.requests.size)

        viewModel.onFromChange("24/09/2026")
        viewModel.onToChange("")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.fromError)
        assertEquals(AccessLogFilter(from = LocalDate(2026, 9, 24)) to 0, accessLog.requests.last())
    }
}
