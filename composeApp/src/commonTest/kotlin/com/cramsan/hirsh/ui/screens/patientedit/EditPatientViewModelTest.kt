package com.cramsan.hirsh.ui.screens.patientedit

import com.cramsan.hirsh.ui.components.AllergyField
import com.cramsan.hirsh.ui.forms.INVALID_PHONE
import com.cramsan.hirsh.ui.forms.REQUIRED_CHOICE
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import com.cramsan.hirsh.ui.components.LoadError
import app.cash.turbine.test
import com.cramsan.hirsh.model.Allergy
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.DocumentType
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.Severity
import com.cramsan.hirsh.model.Sex
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.PatientRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val existingPatient = Patient(
    id = "07c98942-3654-4034-b960-f3265814e214",
    medicalRecordNumber = "HC-00142",
    documentType = DocumentType.NID,
    documentNumber = "45678901",
    firstName = "Maria",
    lastName = "Gonzalez",
    secondLastName = "Huerta",
    fullName = "Maria Gonzalez Huerta",
    birthDate = "14/03/1989",
    phone = "987-654-321",
    bloodType = "O+",
    allergies = listOf(Allergy("a1", AllergyType.MEDICATION, "Penicilina", Severity.SEVERE)),
    sex = Sex.FEMALE,
)

private class FakePatientRepository(patients: List<Patient> = listOf(existingPatient)) : PatientRepository {
    /** When set, every read throws it -- what a failed network call looks like to a ViewModel. */
    var failure: Throwable? = null
    private val _patients = MutableStateFlow(patients)
    override val patients: StateFlow<List<Patient>> = _patients.asStateFlow()
    override suspend fun search(text: String): List<Patient> = error("not used here")
    override suspend fun refresh() {
        failure?.let { throw it }
    }
    override fun getPatient(id: String): Flow<Patient?> = flow {
        failure?.let { throw it }
        emitAll(patients.map { list -> list.find { it.id == id } })
    }

    var lastUpdate: Pair<String, Patient>? = null
        private set

    /** What the last save said it started from. */
    var lastOriginal: Patient? = null
        private set

    /** The severity and observations the last allergy change asked for; null leaves one as it is. */
    var lastAllergyChange: Pair<Severity?, String?>? = null
        private set

    /** Simulates a concurrent edit landing between this test's `load()` and `save()`. */
    fun bumpJpaVersion(id: String) {
        _patients.update { list -> list.map { if (it.id == id) it.copy(jpaVersion = it.jpaVersion + 1) else it } }
    }

    override suspend fun updatePatient(id: String, original: Patient, newValues: Patient) {
        val current = _patients.value.find { it.id == id }
        if (current != null && current.jpaVersion != newValues.jpaVersion) {
            throw ApiException(ApiError.Conflict(id))
        }
        lastUpdate = id to newValues
        lastOriginal = original
        _patients.update { list -> list.map { if (it.id == id) newValues else it } }
    }

    override suspend fun addPatient(
        medicalRecordNumber: String,
        firstName: String,
        lastName: String,
        secondLastName: String,
        documentType: DocumentType,
        documentNumber: String,
        birthDate: String,
        phone: String,
        sex: Sex,
        bloodType: String,
    ): Patient = error("not used by EditPatientViewModel")

    /** When set, every allergy call throws this instead of succeeding. */
    var allergyFailure: ApiException? = null
    var allergyCalls = 0
        private set
    private var nextAllergyId = 1

    override suspend fun addAllergy(
        patientId: String,
        allergyType: AllergyType,
        description: String,
        severity: Severity?,
        observations: String,
    ): Allergy {
        allergyCalls++
        allergyFailure?.let { throw it }
        val allergy = Allergy("allergy-${nextAllergyId++}", allergyType, description, severity, observations)
        updateAllergies(patientId) { listOf(allergy) + it }
        return allergy
    }

    override suspend fun updateAllergy(patientId: String, allergyId: String, severity: Severity?, observations: String?): Allergy {
        allergyCalls++
        allergyFailure?.let { throw it }
        val current = _patients.value.first { it.id == patientId }.allergies.first { it.id == allergyId }
        lastAllergyChange = severity to observations
        val updated = current.copy(severity = severity ?: current.severity, observations = observations ?: current.observations)
        updateAllergies(patientId) { list -> list.map { if (it.id == allergyId) updated else it } }
        return updated
    }

    override suspend fun deleteAllergy(patientId: String, allergyId: String) {
        allergyCalls++
        allergyFailure?.let { throw it }
        updateAllergies(patientId) { list -> list.filterNot { it.id == allergyId } }
    }

    private fun updateAllergies(patientId: String, transform: (List<Allergy>) -> List<Allergy>) {
        _patients.update { list -> list.map { if (it.id == patientId) it.copy(allergies = transform(it.allergies)) else it } }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class EditPatientViewModelTest {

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
    fun `load pre-fills all form fields from the existing patient`() = runTest(dispatcher) {
        val viewModel = EditPatientViewModel(FakePatientRepository())

        viewModel.uiState.test {
            assertEquals(EditPatientUiState(), awaitItem())
            viewModel.load(existingPatient.id)
            val state = awaitItem()
            assertEquals(existingPatient, state.patient)
            assertEquals(existingPatient.firstName, state.firstName)
            assertEquals(existingPatient.lastName, state.lastName)
            assertEquals(existingPatient.secondLastName, state.secondLastName)
            assertEquals(existingPatient.documentNumber, state.documentNumber)
            assertEquals(existingPatient.birthDate, state.birthDate)
            assertEquals(existingPatient.phone, state.phone)
            assertEquals(existingPatient.sex, state.sex)
            assertEquals(existingPatient.bloodType, state.bloodType)
            assertEquals(existingPatient.allergies, state.allergies)
            assertEquals(false, state.isLoading)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `load for an unknown patient id leaves patient null and sets an error`() = runTest(dispatcher) {
        val viewModel = EditPatientViewModel(FakePatientRepository(emptyList()))

        viewModel.uiState.test {
            awaitItem()
            viewModel.load("does-not-exist")
            val state = awaitItem()
            assertNull(state.patient)
            assertEquals(false, state.isLoading)
            assertEquals("Paciente no encontrado", state.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `save blocks with a validation error when a required field is blank`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = EditPatientViewModel(repository)

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(existingPatient.id)
            awaitItem()
            viewModel.onFirstNameChange("")
            awaitItem()
            viewModel.save()
            val state = awaitItem()
            assertEquals(mapOf(EditField.FIRST_NAME to REQUIRED_TEXT), state.fieldErrors.messages)
            assertEquals(false, state.saved)
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(repository.lastUpdate)
    }

    @Test
    fun `save writes the edited fields through updatePatient`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = EditPatientViewModel(repository)

        viewModel.uiState.test {
            awaitItem()
            viewModel.load(existingPatient.id)
            awaitItem()
            viewModel.onPhoneChange("999-999-999")
            awaitItem()
            viewModel.save()
            awaitItem() // isSaving = true
            val done = awaitItem()
            assertEquals(true, done.saved)
            cancelAndIgnoreRemainingEvents()
        }

        val update = repository.lastUpdate
        assertEquals("07c98942-3654-4034-b960-f3265814e214", update?.first)
        assertEquals("999-999-999", update?.second?.phone)
        assertEquals(existingPatient, repository.lastOriginal, "only what differs from what was loaded may be saved")
    }

    @Test
    fun `save preserves id and never carries allergy changes -- those are saved separately, immediately`() =
        runTest(dispatcher) {
            val repository = FakePatientRepository()
            val viewModel = EditPatientViewModel(repository)

            viewModel.uiState.test {
                awaitItem()
                viewModel.load(existingPatient.id)
                awaitItem()
                viewModel.onPhoneChange("999-999-999")
                awaitItem()
                viewModel.save()
                awaitItem()
                awaitItem()
                cancelAndIgnoreRemainingEvents()
            }

            val update = repository.lastUpdate
            assertEquals(existingPatient.id, update?.second?.id)
            assertEquals(existingPatient.allergies, update?.second?.allergies)
        }

    @Test
    fun `save against a stale jpaVersion surfaces a distinct conflict message, not the generic one`() =
        runTest(dispatcher) {
            val repository = FakePatientRepository(listOf(existingPatient))
            val viewModel = EditPatientViewModel(repository)

            viewModel.uiState.test {
                awaitItem()
                viewModel.load(existingPatient.id)
                awaitItem()
                viewModel.onPhoneChange("999-999-999")
                awaitItem()

                // Someone else's edit lands between this load and this save, bumping the stored
                // version out from under the form's in-flight copy of it.
                repository.bumpJpaVersion(existingPatient.id)

                viewModel.save()
                awaitItem() // isSaving = true
                val done = awaitItem()
                assertEquals(false, done.saved)
                assertEquals(
                    "Otro usuario actualizo este paciente mientras editabas. Recarga la pagina para ver los " +
                        "cambios recientes.",
                    done.error,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `save ignores a second call while one is already in flight`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = EditPatientViewModel(repository)

        viewModel.load(existingPatient.id)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.save()
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(repository.lastUpdate != null)
    }

    // --- allergies (HISS-623) ---------------------------------------------------------------

    /** Loads [existingPatient] and settles, so each allergy test starts from a populated form. */
    private fun loadedViewModel(repository: FakePatientRepository = FakePatientRepository()): EditPatientViewModel {
        val viewModel = EditPatientViewModel(repository)
        viewModel.load(existingPatient.id)
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel
    }

    @Test
    fun `adding an allergy saves it immediately and prepends it, without touching the demographic save`() =
        runTest(dispatcher) {
            val repository = FakePatientRepository()
            val viewModel = loadedViewModel(repository)

            viewModel.onStartAddAllergy()
            viewModel.onAllergyTypeChange(AllergyType.FOOD)
            viewModel.onAllergyDescriptionChange("Mariscos")
            viewModel.onAllergySeverityChange(Severity.MODERATE)
            viewModel.saveAllergyDraft()
            dispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf("Mariscos", "Penicilina"), state.allergies.map { it.description })
            assertEquals(Severity.MODERATE, state.allergies.first().severity)
            assertNull(state.allergyDraft, "the form closes once saved")
            assertEquals(false, state.isAllergyBusy)
            assertNull(repository.lastUpdate, "an allergy change must never go through updatePatient")
        }

    @Test
    fun `saving demographics after adding an allergy keeps the new allergy`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = loadedViewModel(repository)

        viewModel.onStartAddAllergy()
        viewModel.onAllergyTypeChange(AllergyType.FOOD)
        viewModel.onAllergyDescriptionChange("Mariscos")
        viewModel.saveAllergyDraft()
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onPhoneChange("999-999-999")
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("Mariscos", "Penicilina"), repository.lastUpdate?.second?.allergies?.map { it.description })
        assertEquals(
            listOf("Mariscos", "Penicilina"),
            repository.patients.value.single { it.id == existingPatient.id }.allergies.map { it.description },
            "a demographic save must not revert an allergy already saved on its own",
        )
    }

    @Test
    fun `adding an allergy without a type or description is blocked before any call`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = loadedViewModel(repository)

        viewModel.onStartAddAllergy()
        viewModel.onAllergyDescriptionChange("Mariscos")
        viewModel.saveAllergyDraft()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(mapOf(AllergyField.TYPE to REQUIRED_CHOICE), viewModel.uiState.value.allergyDraft?.errors?.messages)
        assertEquals(0, repository.allergyCalls)

        viewModel.onAllergyTypeChange(AllergyType.FOOD)
        viewModel.onAllergyDescriptionChange("   ")
        viewModel.saveAllergyDraft()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(0, repository.allergyCalls)
    }

    @Test
    fun `editing an allergy only changes severity and observations, never the agent`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        val penicilina = viewModel.uiState.value.allergies.single()

        viewModel.onStartEditAllergy(penicilina)
        viewModel.onAllergyTypeChange(AllergyType.FOOD)
        viewModel.onAllergyDescriptionChange("Otra cosa")
        viewModel.onAllergySeverityChange(Severity.MILD)
        viewModel.onAllergyObservationsChange("Revisado por alergologia")
        viewModel.saveAllergyDraft()
        dispatcher.scheduler.advanceUntilIdle()

        val updated = viewModel.uiState.value.allergies.single()
        assertEquals(AllergyType.MEDICATION, updated.allergyType)
        assertEquals("Penicilina", updated.description)
        assertEquals(Severity.MILD, updated.severity)
        assertEquals("Revisado por alergologia", updated.observations)
    }

    @Test
    fun `only what was changed of an allergy is saved`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = loadedViewModel(repository)
        fun save(change: EditPatientViewModel.() -> Unit) {
            viewModel.onStartEditAllergy(viewModel.uiState.value.allergies.single())
            viewModel.change()
            viewModel.saveAllergyDraft()
            dispatcher.scheduler.advanceUntilIdle()
            assertNull(viewModel.uiState.value.allergyDraft)
        }

        save { onAllergyObservationsChange("Urticaria") }
        assertEquals(null to "Urticaria", repository.lastAllergyChange)
        save { onAllergySeverityChange(Severity.MILD) }
        assertEquals(Severity.MILD to null, repository.lastAllergyChange)
        save { onAllergyObservationsChange("") }
        assertEquals(null to "", repository.lastAllergyChange)
        save { }
        assertEquals(3, repository.allergyCalls, "saving no change asks nothing")
    }

    @Test
    fun `editing records the loaded severity so a graded allergy isn't offered a reset to ungraded`() =
        runTest(dispatcher) {
            val viewModel = loadedViewModel()

            viewModel.onStartEditAllergy(viewModel.uiState.value.allergies.single())

            assertEquals(Severity.SEVERE, viewModel.uiState.value.allergyDraft?.originalSeverity)
        }

    @Test
    fun `removing an allergy asks for confirmation first, then deletes it`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = loadedViewModel(repository)
        val penicilina = viewModel.uiState.value.allergies.single()

        viewModel.onRequestDeleteAllergy(penicilina)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(penicilina.id, viewModel.uiState.value.confirmingDeleteId)
        assertEquals(0, repository.allergyCalls, "requesting removal alone must not delete anything")

        viewModel.confirmDeleteAllergy()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList(), viewModel.uiState.value.allergies)
        assertNull(viewModel.uiState.value.confirmingDeleteId)
    }

    @Test
    fun `cancelling a removal keeps the allergy`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = loadedViewModel(repository)

        viewModel.onRequestDeleteAllergy(viewModel.uiState.value.allergies.single())
        viewModel.onCancelDeleteAllergy()
        viewModel.confirmDeleteAllergy()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.allergies.size)
        assertEquals(0, repository.allergyCalls)
    }

    @Test
    fun `a failed allergy save keeps the draft open and the list unchanged`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = loadedViewModel(repository)
        repository.allergyFailure = ApiException(ApiError.Unknown("boom"))

        viewModel.onStartAddAllergy()
        viewModel.onAllergyTypeChange(AllergyType.FOOD)
        viewModel.onAllergyDescriptionChange("Mariscos")
        viewModel.saveAllergyDraft()
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("No se pudo guardar la alergia", state.allergyError)
        assertEquals("Mariscos", state.allergyDraft?.description, "nothing typed is lost on failure")
        assertEquals(listOf("Penicilina"), state.allergies.map { it.description })
        assertEquals(false, state.isAllergyBusy)
    }

    @Test
    fun `removing an allergy someone else already removed surfaces a distinct not-found message`() =
        runTest(dispatcher) {
            val repository = FakePatientRepository()
            val viewModel = loadedViewModel(repository)
            repository.allergyFailure = ApiException(ApiError.NotFound("a1"))

            viewModel.onRequestDeleteAllergy(viewModel.uiState.value.allergies.single())
            viewModel.confirmDeleteAllergy()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(
                "Esta alergia ya no existe. Recarga la pagina para ver la lista actual.",
                viewModel.uiState.value.allergyError,
            )
        }

    @Test
    fun `an allergy save is ignored while another allergy call is already in flight`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = loadedViewModel(repository)

        viewModel.onStartAddAllergy()
        viewModel.onAllergyTypeChange(AllergyType.FOOD)
        viewModel.onAllergyDescriptionChange("Mariscos")
        viewModel.saveAllergyDraft()
        viewModel.saveAllergyDraft()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, repository.allergyCalls)
    }

    @Test
    fun `a failed read shows a load error instead of crashing`() = runTest(dispatcher) {
        val patients = FakePatientRepository().apply { failure = ApiException(ApiError.Forbidden) }
        val viewModel = EditPatientViewModel(patients)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.load(existingPatient.id)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LoadError.FORBIDDEN, state.loadError)
        assertEquals(false, state.isLoading)
    }

    @Test
    fun `retry loads again after a failure`() = runTest(dispatcher) {
        val patients = FakePatientRepository().apply { failure = RuntimeException("Connection refused") }
        val viewModel = EditPatientViewModel(patients)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.load(existingPatient.id)
        advanceUntilIdle()
        assertEquals(LoadError.UNREACHABLE, viewModel.uiState.value.loadError)

        patients.failure = null
        viewModel.retry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.loadError)
        assertEquals(existingPatient, state.patient)
    }

    @Test
    fun `an old phone is only checked once it changes`() = runTest(dispatcher) {
        val repository = FakePatientRepository(listOf(existingPatient.copy(phone = "sin telefono")))
        val viewModel = loadedViewModel(repository)
        viewModel.onFirstNameChange("Mariana")
        viewModel.save()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals("Mariana", repository.lastUpdate?.second?.firstName)

        val other = loadedViewModel(FakePatientRepository())
        other.onPhoneChange("sin telefono")
        other.save()
        assertEquals(INVALID_PHONE, other.uiState.value.fieldErrors[EditField.PHONE])
    }

    @Test
    fun `there is something to lose while a field differs from the patient, until it is saved`() = runTest(dispatcher) {
        val viewModel = EditPatientViewModel(FakePatientRepository())
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
        viewModel.load(existingPatient.id)
        advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onPhoneChange("999-999-999")
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)
        viewModel.onPhoneChange(existingPatient.phone)
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onBloodTypeChange("AB-")
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)
        viewModel.save()
        advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `an allergy form counts as something to lose once changed, and not once saved`() = runTest(dispatcher) {
        val viewModel = EditPatientViewModel(FakePatientRepository())
        viewModel.load(existingPatient.id)
        advanceUntilIdle()

        viewModel.onStartEditAllergy(existingPatient.allergies.single())
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
        viewModel.onAllergySeverityChange(Severity.MILD)
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)
        viewModel.saveAllergyDraft()
        advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onStartAddAllergy()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
        viewModel.onAllergyObservationsChange("Erupcion")
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)
        viewModel.onCancelAllergyDraft()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
    }
}
