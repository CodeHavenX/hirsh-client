package com.cramsan.hirsh.ui.screens.servicebeds

import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.repository.FakeFacilityRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private val SERVICE = ClinicalService("s1", "UHSMA", ServiceDetails("Psiquiatria", ServiceType.INPATIENT), active = true)
private val BED_01 = Bed("bed-01", "01", BedStatus.AVAILABLE)

@OptIn(ExperimentalCoroutinesApi::class)
class ServiceBedsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeFacilityRepository(listOf(SERVICE), mapOf("s1" to listOf(BED_01)))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.loadedViewModel(serviceId: String = "s1") = ServiceBedsViewModel(repository).also { viewModel ->
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.load(serviceId)
        advanceUntilIdle()
    }

    private fun TestScope.add(viewModel: ServiceBedsViewModel, numbers: String) {
        viewModel.openAddDialog()
        viewModel.onNumbersChange(numbers)
        viewModel.confirmAdd()
        advanceUntilIdle()
    }

    private val ServiceBedsViewModel.numbers get() = uiState.value.beds.map { it.number }

    @Test
    fun `it loads by itself, without the service list having been opened`() = runTest(dispatcher) {
        assertEquals(SERVICE, loadedViewModel().uiState.value.service)
        assertNull(loadedViewModel("unknown").uiState.value.service)

        repository.loadFailure = IllegalStateException("offline")
        assertEquals(LoadError.UNREACHABLE, loadedViewModel().uiState.value.loadError)
    }

    @Test
    fun `a range adds every bed and closes the dialog`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()

        add(viewModel, "02-04")

        assertEquals(listOf("01", "02", "03", "04"), viewModel.numbers)
        assertNull(viewModel.uiState.value.dialog)
    }

    @Test
    fun `nothing is added while the numbers have a problem`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        val problems = mapOf(
            "" to REQUIRED_TEXT,
            "12-01" to INVALID_RANGE_ERROR,
            "01-03" to "Ya existe en este servicio: 01",
            "x".repeat(21) to "Usa 20 caracteres como maximo",
        )

        for ((numbers, message) in problems) {
            add(viewModel, numbers)
            assertEquals(message, viewModel.uiState.value.dialog?.fieldError, numbers)
        }
        assertEquals(listOf("01"), viewModel.numbers)
    }

    @Test
    fun `a failure halfway leaves the missing beds ready to try again`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        repository.rejectedBed = "04" to ApiError.Unknown(null)

        add(viewModel, "02-05")

        assertEquals(listOf("01", "02", "03"), viewModel.numbers)
        val dialog = assertNotNull(viewModel.uiState.value.dialog)
        assertEquals("04, 05", dialog.numbers)
        assertEquals("Se agregaron 2 de 4 camas. Quedan las del campo", dialog.error)

        repository.rejectedBed = null
        viewModel.confirmAdd()
        advanceUntilIdle()
        assertEquals(listOf("01", "02", "03", "04", "05"), viewModel.numbers)
        assertNull(viewModel.uiState.value.dialog)
    }

    @Test
    fun `a bed someone else just added is named`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        repository.remoteBeds = mapOf("s1" to listOf(BED_01, Bed("other", "02", BedStatus.AVAILABLE)))
        repository.rejectedBed = "02" to ApiError.Conflict("other")

        add(viewModel, "02")

        assertEquals("Ya existe en este servicio: 02", viewModel.uiState.value.dialog?.fieldError)
        assertNull(viewModel.uiState.value.dialog?.error)
    }

    @Test
    fun `a status change shows at once and a refused one explains itself`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.setStatus(BED_01, BedStatus.MAINTENANCE)
        advanceUntilIdle()
        assertEquals(BedStatus.MAINTENANCE, viewModel.uiState.value.beds.single().status)

        // Someone was admitted into it after this list was loaded.
        repository.remoteBeds = mapOf("s1" to listOf(BED_01.copy(status = BedStatus.OCCUPIED)))
        repository.writeFailure = ApiError.Conflict("")
        viewModel.setStatus(BED_01, BedStatus.RESERVED)
        advanceUntilIdle()
        assertEquals(BED_CHANGED_ERROR, viewModel.uiState.value.error)
        assertEquals(BedStatus.OCCUPIED, viewModel.uiState.value.beds.single().status)
    }
}
