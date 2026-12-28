package com.cramsan.hirsh.ui.screens.patientregister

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
import com.cramsan.hirsh.repository.assembleFullName
import com.cramsan.hirsh.ui.components.AllergyField
import com.cramsan.hirsh.ui.forms.FUTURE_BIRTH_DATE
import com.cramsan.hirsh.ui.forms.INVALID_DATE_FORMAT
import com.cramsan.hirsh.ui.forms.INVALID_DNI
import com.cramsan.hirsh.ui.forms.INVALID_PHONE
import com.cramsan.hirsh.ui.forms.REQUIRED_CHOICE
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import com.cramsan.hirsh.ui.forms.SERVER_REJECTED_VALUE
import com.cramsan.hirsh.util.Clock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val existingPatient = Patient(
    id = "07c98942-3654-4034-b960-f3265814e214",
    medicalRecordNumber = "HC-00142",
    documentType = DocumentType.NID,
    documentNumber = "45678901",
    fullName = "Maria Gonzalez Huerta",
    birthDate = "14/03/1989",
    phone = "987-654-321",
    bloodType = "O+",
    allergies = listOf(Allergy("allergy_Penicilina", AllergyType.OTHER, "Penicilina", null)),
    sex = Sex.FEMALE,
)

private class FakePatientRepository(patients: List<Patient> = listOf(existingPatient)) : PatientRepository {
    private val _patients = MutableStateFlow(patients)
    override val patients: StateFlow<List<Patient>> = _patients.asStateFlow()

    /** Patients the server has and [patients] misses. */
    var unlisted: List<Patient> = emptyList()
    var searchFailure: Exception? = null

    /** While set, the server doesn't answer until it completes. */
    var searchGate: CompletableDeferred<Unit>? = null
    val searches = mutableListOf<String>()

    /** Like the backend, matches each name on its own and never the whole name. */
    override suspend fun search(text: String): List<Patient> {
        searches += text
        searchGate?.await()
        searchFailure?.let { throw it }
        return (patients.value + unlisted).filter { patient ->
            (patient.fullName.split(" ") + patient.documentNumber + patient.medicalRecordNumber).any { it.contains(text, ignoreCase = true) }
        }
    }
    override suspend fun refresh() = Unit
    override fun getPatient(id: String): Flow<Patient?> = patients.map { list -> list.find { it.id == id } }

    override suspend fun updatePatient(id: String, original: Patient, newValues: Patient) {
        _patients.update { list -> list.map { if (it.id == id) newValues else it } }
    }

    var addPatientFailure: ApiError? = null
    var addPatientCalls = 0
        private set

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
    ): Patient {
        addPatientCalls++
        addPatientFailure?.let { throw ApiException(it) }
        val created = Patient(
            id = "new-patient-id",
            medicalRecordNumber = medicalRecordNumber,
            documentType = documentType,
            documentNumber = documentNumber,
            firstName = firstName,
            lastName = lastName,
            secondLastName = secondLastName,
            fullName = assembleFullName(firstName, lastName, secondLastName),
            birthDate = birthDate,
            phone = phone,
            bloodType = bloodType,
            allergies = emptyList(),
            sex = sex,
        )
        _patients.update { list -> list + created }
        return created
    }

    override suspend fun addAllergy(
        patientId: String,
        allergyType: AllergyType,
        description: String,
        severity: Severity?,
        observations: String,
    ): Allergy {
        if (description in failingDescriptions) error("simulated failure for $description")
        addAllergyCalls += AddAllergyCall(patientId, allergyType, description, severity, observations)
        return Allergy("server-${addAllergyCalls.size}", allergyType, description, severity, observations)
    }

    data class AddAllergyCall(
        val patientId: String,
        val allergyType: AllergyType,
        val description: String,
        val severity: Severity?,
        val observations: String,
    )

    /** Successful calls only, in the order they were made. */
    val addAllergyCalls = mutableListOf<AddAllergyCall>()

    /** addAllergy throws for any description in here -- clear it to let a retry through. */
    val failingDescriptions = mutableSetOf<String>()

    override suspend fun updateAllergy(patientId: String, allergyId: String, severity: Severity?, observations: String?): Allergy =
        error("not used by this test")

    override suspend fun deleteAllergy(patientId: String, allergyId: String) = error("not used by this test")
}

private object FixedClock : Clock {
    override fun now(): Instant = Instant.parse("2026-06-18T15:00:00Z")
}

@OptIn(ExperimentalCoroutinesApi::class)
class RegisterPatientViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun fillRequiredFields(viewModel: RegisterPatientViewModel) {
        viewModel.onMedicalRecordNumberChange("HC-2027-000001")
        viewModel.onFirstNameChange("Nuevo")
        viewModel.onLastNameChange("Paciente")
        viewModel.onNationalIdChange("11223344")
        viewModel.onDateOfBirthChange("01/01/2000")
        viewModel.onPhoneChange("999-999-999")
        viewModel.onSexChange(Sex.MALE)
    }

    @Test
    fun `register blocks save when a required field is blank`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        viewModel.onFirstNameChange("")

        viewModel.uiState.test {
            skipItems(1)
            viewModel.register()
            val state = awaitItem()
            assertEquals(mapOf(RegisterField.FIRST_NAME to REQUIRED_TEXT), state.fieldErrors.messages)
            assertNull(state.registeredPatientId)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, repository.addPatientCalls)
    }

    @Test
    fun `register blocks save when sex is not selected`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        viewModel.onMedicalRecordNumberChange("HC-2027-000001")
        viewModel.onFirstNameChange("Nuevo")
        viewModel.onLastNameChange("Paciente")
        viewModel.onNationalIdChange("11223344")
        viewModel.onDateOfBirthChange("01/01/2000")
        viewModel.onPhoneChange("999-999-999")

        viewModel.register()

        assertEquals(0, repository.addPatientCalls)
    }

    @Test
    fun `register succeeds with all required fields and blank optional fields`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)

        viewModel.uiState.test {
            skipItems(1)
            viewModel.register()
            val saving = awaitItem()
            assertEquals(true, saving.isSaving)
            val done = awaitItem()
            assertEquals(false, done.isSaving)
            assertEquals("new-patient-id", done.registeredPatientId)
            assertNull(done.error)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(1, repository.addPatientCalls)
    }

    @Test
    fun `register ignores a second call while a save is already in flight`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)

        viewModel.register()
        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, repository.addPatientCalls)
    }

    @Test
    fun `checkDuplicate flags a name substring match`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onFirstNameChange("gonzalez")

        viewModel.uiState.test {
            skipItems(1)
            viewModel.checkDuplicate()
            assertEquals(existingPatient, awaitItem().duplicateWarning)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `checkDuplicate flags an exact national id match`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onNationalIdChange("45678901")

        viewModel.uiState.test {
            skipItems(1)
            viewModel.checkDuplicate()
            assertEquals(existingPatient, awaitItem().duplicateWarning)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `checkDuplicate clears a previously-set warning when nothing matches anymore`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onFirstNameChange("gonzalez")
        viewModel.checkDuplicate()

        viewModel.uiState.test {
            assertEquals(existingPatient, awaitItem().duplicateWarning)
            viewModel.onFirstNameChange("Someone Else Entirely")
            awaitItem()
            viewModel.checkDuplicate()
            assertNull(awaitItem().duplicateWarning)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `checkDuplicate finds on the server who the loaded list misses`() = runTest(dispatcher) {
        val edits = listOf<(RegisterPatientViewModel) -> Unit>(
            { it.onNationalIdChange(" 45678901 ") },
            { it.onMedicalRecordNumberChange("HC-00142") },
            { it.onLastNameChange("gonzalez") },
            { it.onFirstNameChange("Maria"); it.onLastNameChange("Gonzalez Huerta") },
        )
        edits.forEachIndexed { index, edit ->
            val repository = FakePatientRepository(patients = emptyList()).apply { unlisted = listOf(existingPatient) }
            val viewModel = RegisterPatientViewModel(repository, FixedClock)
            edit(viewModel)
            viewModel.checkDuplicate()
            advanceUntilIdle()
            assertEquals(existingPatient, viewModel.uiState.value.duplicateWarning, "edit $index")
        }
    }

    @Test
    fun `an exact document or record number wins over a name`() = runTest(dispatcher) {
        val namesake = existingPatient.copy(id = "namesake", medicalRecordNumber = "HC-9", documentNumber = "11111111")
        val byDocument = FakePatientRepository(listOf(namesake)).apply { unlisted = listOf(existingPatient) }
        val viewModel = RegisterPatientViewModel(byDocument, FixedClock)
        viewModel.onFirstNameChange("Maria")
        viewModel.onNationalIdChange("45678901")

        viewModel.checkDuplicate()
        assertEquals(namesake, viewModel.uiState.value.duplicateWarning, "the loaded list answers at once")
        advanceUntilIdle()
        assertEquals(existingPatient, viewModel.uiState.value.duplicateWarning)

        val byRecord = RegisterPatientViewModel(FakePatientRepository(listOf(namesake, existingPatient)), FixedClock)
        byRecord.onFirstNameChange("Maria")
        byRecord.onMedicalRecordNumberChange("HC-00142")
        byRecord.checkDuplicate()
        assertEquals(existingPatient, byRecord.uiState.value.duplicateWarning)
    }

    @Test
    fun `a partial document or record number is no duplicate`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onNationalIdChange("4567")
        viewModel.onMedicalRecordNumberChange("HC-001")
        viewModel.checkDuplicate()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.duplicateWarning)
    }

    @Test
    fun `a late answer is dropped once what it was asked for has changed`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repository = FakePatientRepository(patients = emptyList()).apply {
            unlisted = listOf(existingPatient)
            searchGate = gate
        }
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        viewModel.onNationalIdChange("45678901")
        viewModel.checkDuplicate()
        runCurrent()
        viewModel.onNationalIdChange("45678902")
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("45678901"), repository.searches)
        assertNull(viewModel.uiState.value.duplicateWarning)
    }

    @Test
    fun `the patient just registered is not a duplicate of themselves`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repository = FakePatientRepository().apply {
            searchGate = gate
            failingDescriptions += "Penicilina"
        }
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        addLocalAllergy(viewModel, AllergyType.MEDICATION, "Penicilina")
        viewModel.checkDuplicate()
        runCurrent()
        viewModel.register()
        advanceUntilIdle()
        gate.complete(Unit)
        // The fields lose the focus as the form is locked.
        viewModel.checkDuplicate()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isLocked)
        assertNull(viewModel.uiState.value.duplicateWarning)
    }

    @Test
    fun `registering is still possible when the server can't be asked for duplicates`() = runTest(dispatcher) {
        val repository = FakePatientRepository().apply { searchFailure = RuntimeException("Connection refused") }
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        viewModel.checkDuplicate()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.duplicateWarning)
        assertNull(viewModel.uiState.value.error)

        viewModel.register()
        advanceUntilIdle()
        assertEquals("new-patient-id", viewModel.uiState.value.registeredPatientId)
    }

    private fun addLocalAllergy(
        viewModel: RegisterPatientViewModel,
        type: AllergyType,
        description: String,
        severity: Severity? = null,
        observations: String = "",
    ) {
        viewModel.onStartAddAllergy()
        viewModel.onAllergyTypeChange(type)
        viewModel.onAllergyDescriptionChange(description)
        viewModel.onAllergySeverityChange(severity)
        viewModel.onAllergyObservationsChange(observations)
        viewModel.saveAllergyDraft()
    }

    @Test
    fun `adding, editing and removing allergies only changes local state`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)

        addLocalAllergy(viewModel, AllergyType.MEDICATION, "Penicilina", Severity.SEVERE)
        addLocalAllergy(viewModel, AllergyType.FOOD, "Mariscos")
        assertEquals(listOf("Penicilina", "Mariscos"), viewModel.uiState.value.allergies.map { it.description })
        assertNull(viewModel.uiState.value.allergyDraft)

        // Not saved yet, so even the type/agent can be corrected in place.
        val shellfish = viewModel.uiState.value.allergies[1]
        viewModel.onStartEditAllergy(shellfish)
        viewModel.onAllergyTypeChange(AllergyType.ENVIRONMENTAL)
        viewModel.onAllergyDescriptionChange("Polen")
        viewModel.saveAllergyDraft()
        val edited = viewModel.uiState.value.allergies[1]
        assertEquals(shellfish.id, edited.id)
        assertEquals(AllergyType.ENVIRONMENTAL, edited.allergyType)
        assertEquals("Polen", edited.description)

        viewModel.onRequestDeleteAllergy(viewModel.uiState.value.allergies[0])
        viewModel.confirmDeleteAllergy()
        assertEquals(listOf("Polen"), viewModel.uiState.value.allergies.map { it.description })

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, repository.addPatientCalls)
        assertTrue(repository.addAllergyCalls.isEmpty())
    }

    @Test
    fun `saveAllergyDraft requires a type and a description`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onStartAddAllergy()
        viewModel.onAllergyDescriptionChange("Penicilina")

        viewModel.saveAllergyDraft()

        assertEquals(mapOf(AllergyField.TYPE to REQUIRED_CHOICE), viewModel.uiState.value.allergyDraft?.errors?.messages)
        assertTrue(viewModel.uiState.value.allergies.isEmpty())
        assertEquals("Penicilina", viewModel.uiState.value.allergyDraft?.description)
    }

    @Test
    fun `register posts each allergy against the created patient, then navigates`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        addLocalAllergy(viewModel, AllergyType.MEDICATION, "Penicilina", Severity.SEVERE, "Rash")
        addLocalAllergy(viewModel, AllergyType.FOOD, "Mariscos")

        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, repository.addPatientCalls)
        // Last entered goes first: the record lists newest first, so it shows them in entry order.
        assertEquals(
            listOf(
                FakePatientRepository.AddAllergyCall("new-patient-id", AllergyType.FOOD, "Mariscos", null, ""),
                FakePatientRepository.AddAllergyCall("new-patient-id", AllergyType.MEDICATION, "Penicilina", Severity.SEVERE, "Rash"),
            ),
            repository.addAllergyCalls,
        )
        assertEquals("new-patient-id", viewModel.uiState.value.registeredPatientId)
    }

    @Test
    fun `register makes no allergy calls when none were entered`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)

        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(repository.addAllergyCalls.isEmpty())
        assertEquals("new-patient-id", viewModel.uiState.value.registeredPatientId)
    }

    @Test
    fun `a failed allergy keeps the user on the form with only the failed entries`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        repository.failingDescriptions += "Mariscos"
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        addLocalAllergy(viewModel, AllergyType.MEDICATION, "Penicilina")
        addLocalAllergy(viewModel, AllergyType.FOOD, "Mariscos")

        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.registeredPatientId, "must not navigate away while an allergy is unsaved")
        assertEquals("new-patient-id", state.createdPatientId)
        assertTrue(state.isLocked)
        assertEquals(listOf("Mariscos"), state.allergies.map { it.description })
        assertEquals("Paciente registrado, pero no se pudieron guardar 1 alergia(s)", state.error)
        assertEquals(listOf("Penicilina"), repository.addAllergyCalls.map { it.description })

        // The patient already exists: registering again must not create a second one.
        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, repository.addPatientCalls)
    }

    @Test
    fun `retryAllergies resends only the failed entries, then navigates`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        repository.failingDescriptions += "Mariscos"
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        addLocalAllergy(viewModel, AllergyType.MEDICATION, "Penicilina")
        addLocalAllergy(viewModel, AllergyType.FOOD, "Mariscos")
        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()

        repository.failingDescriptions.clear()
        viewModel.retryAllergies()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("Penicilina", "Mariscos"), repository.addAllergyCalls.map { it.description })
        assertEquals("new-patient-id", viewModel.uiState.value.registeredPatientId)
        assertEquals(1, repository.addPatientCalls)
    }

    @Test
    fun `goToRecord leaves for the created patient without resending anything`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        repository.failingDescriptions += "Mariscos"
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        addLocalAllergy(viewModel, AllergyType.FOOD, "Mariscos")
        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.goToRecord()

        assertEquals("new-patient-id", viewModel.uiState.value.registeredPatientId)
        assertTrue(repository.addAllergyCalls.isEmpty())
    }

    @Test
    fun `register reports every invalid field at once, in screen order`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onNationalIdChange("1234")
        viewModel.onDateOfBirthChange("1990-05-12")
        viewModel.onPhoneChange("no tiene")

        viewModel.register()

        val errors = viewModel.uiState.value.fieldErrors
        assertEquals(
            listOf(
                RegisterField.MEDICAL_RECORD_NUMBER to REQUIRED_TEXT,
                RegisterField.FIRST_NAME to REQUIRED_TEXT,
                RegisterField.LAST_NAME to REQUIRED_TEXT,
                RegisterField.DOCUMENT_NUMBER to INVALID_DNI,
                RegisterField.BIRTH_DATE to INVALID_DATE_FORMAT,
                RegisterField.PHONE to INVALID_PHONE,
                RegisterField.SEX to REQUIRED_CHOICE,
            ),
            errors.messages.toList(),
        )
        assertEquals(RegisterField.MEDICAL_RECORD_NUMBER, errors.firstInvalid)
    }

    @Test
    fun `editing a field clears only its own error`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        fillRequiredFields(viewModel)
        viewModel.onPhoneChange("")
        viewModel.onNationalIdChange("")
        viewModel.register()

        viewModel.onPhoneChange("9")

        assertEquals(setOf(RegisterField.DOCUMENT_NUMBER), viewModel.uiState.value.fieldErrors.messages.keys)
    }

    @Test
    fun `a future birth date is refused before any call`() = runTest(dispatcher) {
        val repository = FakePatientRepository()
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        viewModel.onDateOfBirthChange("01/01/2027")

        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(FUTURE_BIRTH_DATE, viewModel.uiState.value.fieldErrors[RegisterField.BIRTH_DATE])
        assertEquals(0, repository.addPatientCalls)
    }

    private fun registerRefusedWith(failure: ApiError, documentNumber: String, recordNumber: String): RegisterPatientUiState {
        val viewModel = RegisterPatientViewModel(FakePatientRepository().apply { addPatientFailure = failure }, FixedClock)
        fillRequiredFields(viewModel)
        viewModel.onNationalIdChange(documentNumber)
        viewModel.onMedicalRecordNumberChange(recordNumber)
        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.uiState.value
    }

    @Test
    fun `a duplicate marks the DNI or the record number and offers the existing patient`() = runTest(dispatcher) {
        val conflict = ApiError.Conflict(existingPatient.id)

        val byDni = registerRefusedWith(conflict, existingPatient.documentNumber, "HC-NEW")
        assertEquals(mapOf(RegisterField.DOCUMENT_NUMBER to DUPLICATE_DNI), byDni.fieldErrors.messages)
        assertEquals(existingPatient, byDni.duplicateWarning)
        assertNull(byDni.error)

        val byRecord = registerRefusedWith(conflict, "11223344", existingPatient.medicalRecordNumber)
        assertEquals(mapOf(RegisterField.MEDICAL_RECORD_NUMBER to DUPLICATE_RECORD_NUMBER), byRecord.fieldErrors.messages)
    }

    @Test
    fun `a duplicate that can't be looked up still gets a general message`() = runTest(dispatcher) {
        val state = registerRefusedWith(ApiError.Conflict(""), "11223344", "HC-NEW")

        assertTrue(state.fieldErrors.isEmpty)
        assertEquals("Ya existe un paciente con ese DNI o N° de historia clinica", state.error)
        assertEquals(false, state.isSaving)
    }

    @Test
    fun `fields the backend refuses are marked, with a general message only for unknown ones`() = runTest(dispatcher) {
        val known = registerRefusedWith(ApiError.Validation(mapOf("phone" to "bad")), "11223344", "HC-NEW")
        assertEquals(mapOf(RegisterField.PHONE to SERVER_REJECTED_VALUE), known.fieldErrors.messages)
        assertNull(known.error)

        val unknown = registerRefusedWith(ApiError.Validation(mapOf("address" to "bad")), "11223344", "HC-NEW")
        assertEquals("No se pudo registrar el paciente", unknown.error)
    }

    @Test
    fun `there is something to lose from the first field until the patient is registered`() = runTest(dispatcher) {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)

        fillRequiredFields(viewModel)
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)

        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `emptying what was typed leaves nothing to lose`() {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onFirstNameChange("Nuevo")
        viewModel.onFirstNameChange("")

        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `an allergy counts as something to lose, added or still being typed, but not its empty form`() {
        val viewModel = RegisterPatientViewModel(FakePatientRepository(), FixedClock)
        viewModel.onStartAddAllergy()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onAllergyDescriptionChange("Penicilina")
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onAllergyTypeChange(AllergyType.MEDICATION)
        viewModel.saveAllergyDraft()
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)

        viewModel.onRequestDeleteAllergy(viewModel.uiState.value.allergies.single())
        viewModel.confirmDeleteAllergy()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `allergies that failed to save can still be lost once the patient exists`() = runTest(dispatcher) {
        val repository = FakePatientRepository().apply { failingDescriptions += "Penicilina" }
        val viewModel = RegisterPatientViewModel(repository, FixedClock)
        fillRequiredFields(viewModel)
        viewModel.onStartAddAllergy()
        viewModel.onAllergyTypeChange(AllergyType.MEDICATION)
        viewModel.onAllergyDescriptionChange("Penicilina")
        viewModel.saveAllergyDraft()
        viewModel.register()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(true, viewModel.uiState.value.isLocked)
        assertEquals(true, viewModel.uiState.value.hasUnsavedChanges)

        repository.failingDescriptions.clear()
        viewModel.retryAllergies()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.hasUnsavedChanges)
    }
}
