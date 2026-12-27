package com.cramsan.hirsh.ui.screens.services

import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.repository.FakeFacilityRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.forms.REQUIRED_CHOICE
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import com.cramsan.hirsh.ui.forms.SERVER_REJECTED_VALUE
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val PSIQUIATRIA =
    ClinicalService("s1", "UHSMA", ServiceDetails("Psiquiatria", ServiceType.INPATIENT, "Pabellon 2", 8), active = true)

@OptIn(ExperimentalCoroutinesApi::class)
class ServicesViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeFacilityRepository(listOf(PSIQUIATRIA), mapOf("s1" to emptyList()))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.loadedViewModel() = ServicesViewModel(repository).also { viewModel ->
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.load()
        advanceUntilIdle()
    }

    private val ServicesViewModel.edit get() = assertIs<ServiceDialog.Edit>(uiState.value.dialog)

    @Test
    fun `loading ends with the services and a failure can be retried`() = runTest(dispatcher) {
        repository.loadFailure = IllegalStateException("offline")
        val viewModel = loadedViewModel()
        assertEquals(LoadError.UNREACHABLE, viewModel.uiState.value.loadError)

        repository.loadFailure = null
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(null, viewModel.uiState.value.loadError)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(listOf(PSIQUIATRIA), viewModel.uiState.value.services)
    }

    @Test
    fun `a new service is created with trimmed values and closes the dialog`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.openAddDialog()
        viewModel.onFormChange(ServiceForm(" Pediatria ", " PED ", ServiceType.INPATIENT, "", "12"))

        viewModel.confirmEdit()
        advanceUntilIdle()

        assertIs<ServiceDialog.None>(viewModel.uiState.value.dialog)
        val created = viewModel.uiState.value.services.last()
        assertEquals("PED", created.code)
        assertEquals(ServiceDetails("Pediatria", ServiceType.INPATIENT, "", 12), created.details)
    }

    @Test
    fun `each invalid field is marked and fixing one leaves the others`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.openAddDialog()
        viewModel.onFormChange(ServiceForm(bedCapacity = "muchas"))

        viewModel.confirmEdit()
        advanceUntilIdle()
        assertEquals(
            mapOf(
                ServiceField.NAME to REQUIRED_TEXT,
                ServiceField.CODE to REQUIRED_TEXT,
                ServiceField.TYPE to REQUIRED_CHOICE,
                ServiceField.BED_CAPACITY to INVALID_CAPACITY_ERROR,
            ),
            viewModel.edit.fieldErrors.messages,
        )

        viewModel.onFormChange(viewModel.edit.form.copy(name = "Pediatria"))
        advanceUntilIdle()
        assertEquals(setOf(ServiceField.CODE, ServiceField.TYPE, ServiceField.BED_CAPACITY), viewModel.edit.fieldErrors.messages.keys)
    }

    @Test
    fun `what the backend refuses is shown on its field`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.openAddDialog()
        viewModel.onFormChange(ServiceForm("Otra", "UHSMA", ServiceType.OTHER))
        val refusals = mapOf(
            ApiError.Conflict("") to mapOf(ServiceField.CODE to DUPLICATE_CODE_ERROR),
            ApiError.Validation(mapOf("physicalLocation" to "x")) to mapOf(ServiceField.LOCATION to SERVER_REJECTED_VALUE),
        )

        for ((error, expected) in refusals) {
            repository.writeFailure = error
            viewModel.confirmEdit()
            advanceUntilIdle()
            assertEquals(expected, viewModel.edit.fieldErrors.messages)
            assertEquals(null, viewModel.edit.error)
            assertFalse(viewModel.edit.isSaving)
        }

        repository.writeFailure = ApiError.Unknown(null)
        viewModel.confirmEdit()
        advanceUntilIdle()
        assertEquals("No se pudo crear el servicio", viewModel.edit.error)
    }

    @Test
    fun `editing starts from the saved values and can't clear the capacity`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.openEditDialog(PSIQUIATRIA)
        advanceUntilIdle()
        assertEquals(ServiceForm("Psiquiatria", "UHSMA", ServiceType.INPATIENT, "Pabellon 2", "8"), viewModel.edit.form)

        viewModel.onFormChange(viewModel.edit.form.copy(bedCapacity = ""))
        viewModel.confirmEdit()
        advanceUntilIdle()
        assertEquals(mapOf(ServiceField.BED_CAPACITY to CAPACITY_REMOVED_ERROR), viewModel.edit.fieldErrors.messages)

        viewModel.onFormChange(viewModel.edit.form.copy(bedCapacity = "10"))
        viewModel.confirmEdit()
        advanceUntilIdle()
        assertEquals("s1" to PSIQUIATRIA.details.copy(bedCapacity = 10), repository.updates.single())
    }

    @Test
    fun `a service is deactivated after confirming and reactivated directly`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        viewModel.openDeactivateDialog(PSIQUIATRIA)
        assertTrue(repository.remoteServices.single().active)

        viewModel.confirmDeactivate()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.services.single().active)
        assertIs<ServiceDialog.None>(viewModel.uiState.value.dialog)

        repository.writeFailure = ApiError.Unknown(null)
        viewModel.reactivate(PSIQUIATRIA)
        advanceUntilIdle()
        assertEquals("No se pudo reactivar el servicio", viewModel.uiState.value.error)

        repository.writeFailure = null
        viewModel.reactivate(PSIQUIATRIA)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.services.single().active)
        assertEquals(null, viewModel.uiState.value.error)
    }
}
