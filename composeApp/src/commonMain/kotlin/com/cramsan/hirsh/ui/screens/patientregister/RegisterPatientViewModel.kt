package com.cramsan.hirsh.ui.screens.patientregister

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.cramsan.hirsh.ui.components.AllergyDraft
import com.cramsan.hirsh.ui.components.AllergyField
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.birthDate
import com.cramsan.hirsh.ui.forms.dni
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.maxLength
import com.cramsan.hirsh.ui.forms.phone
import com.cramsan.hirsh.ui.forms.requiredChoice
import com.cramsan.hirsh.ui.forms.requiredText
import com.cramsan.hirsh.ui.forms.toFieldErrors
import com.cramsan.hirsh.util.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

data class RegisterPatientUiState(
    val medicalRecordNumber: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val secondLastName: String = "",
    val documentNumber: String = "",
    val birthDate: String = "",
    val phone: String = "",
    val sex: Sex? = null,
    val bloodType: String = "",
    /**
     * Allergies entered on this form, not yet saved anywhere: each one is posted to the allergies
     * sub-resource only after the patient itself is created (HISS-625). Ids are local (`local_N`).
     */
    val allergies: List<Allergy> = emptyList(),
    val allergyDraft: AllergyDraft? = null,
    /** The allergy whose "Quitar" is awaiting its inline confirmation. */
    val confirmingDeleteId: String? = null,
    val allergyError: String? = null,
    val duplicateWarning: Patient? = null,
    val error: String? = null,
    val fieldErrors: FormErrors<RegisterField> = FormErrors(),
    val isSaving: Boolean = false,
    /**
     * Set once the patient exists but some of its allergies failed to save. Registering again
     * would create a second patient, so from here the form is locked and the only ways forward are
     * [RegisterPatientViewModel.retryAllergies] (resends just the ones still in [allergies]) or
     * [RegisterPatientViewModel.goToRecord].
     */
    val createdPatientId: String? = null,
    val registeredPatientId: String? = null,
) {
    val isLocked: Boolean get() = createdPatientId != null

    val hasUnsavedChanges: Boolean
        get() = when {
            registeredPatientId != null -> false
            // Everything else is saved by then.
            isLocked -> allergies.isNotEmpty()
            else -> sex != null || allergies.isNotEmpty() || allergyDraft?.differsFrom(null) == true ||
                listOf(medicalRecordNumber, firstName, lastName, secondLastName, documentNumber, birthDate, phone, bloodType)
                    .any { it.isNotBlank() }
        }
}

private fun RegisterPatientUiState.exactDuplicateIn(patients: List<Patient>): Patient? {
    val document = documentNumber.trim()
    val record = medicalRecordNumber.trim()
    return patients.find { document.isNotEmpty() && it.documentNumber == document }
        ?: patients.find { record.isNotEmpty() && it.medicalRecordNumber == record }
}

private fun RegisterPatientUiState.duplicateIn(patients: List<Patient>): Patient? {
    val name = typedName()
    return exactDuplicateIn(patients) ?: patients.find { name.isNotEmpty() && it.fullName.contains(name, ignoreCase = true) }
}

private fun RegisterPatientUiState.typedName() = assembleFullName(firstName.trim(), lastName.trim(), secondLastName.trim())

/**
 * The server looks for a text in each of a patient's names separately, so the whole name would find nobody. Single
 * words do, whichever field they were typed in. The last names go first, as fewer people share them.
 */
private fun RegisterPatientUiState.nameSearches(): List<String> =
    listOf(lastName, secondLastName, firstName)
        .mapNotNull { name -> name.split(" ").maxByOrNull { it.length }?.takeIf { it.isNotEmpty() } }
        .distinct()

private fun RegisterPatientUiState.hasSameIdentityAs(other: RegisterPatientUiState): Boolean =
    documentNumber == other.documentNumber && medicalRecordNumber == other.medicalRecordNumber && typedName() == other.typedName()

/** The fields of the registration form that can be invalid, in screen order. */
enum class RegisterField {
    MEDICAL_RECORD_NUMBER,
    FIRST_NAME,
    LAST_NAME,
    SECOND_LAST_NAME,
    DOCUMENT_NUMBER,
    BIRTH_DATE,
    PHONE,
    SEX,
}

/** `CreatePatientRequest`'s names for this form's fields. */
private val BACKEND_FIELDS = mapOf(
    "medicalRecordNumber" to RegisterField.MEDICAL_RECORD_NUMBER,
    "firstName" to RegisterField.FIRST_NAME,
    "lastName" to RegisterField.LAST_NAME,
    "secondLastName" to RegisterField.SECOND_LAST_NAME,
    "documentNumber" to RegisterField.DOCUMENT_NUMBER,
    "birthDate" to RegisterField.BIRTH_DATE,
    "phone" to RegisterField.PHONE,
    "sex" to RegisterField.SEX,
)

private const val REGISTER_ERROR = "No se pudo registrar el paciente"
internal const val DUPLICATE_DNI = "Ya existe un paciente con este DNI"
internal const val DUPLICATE_RECORD_NUMBER = "Ya existe un paciente con este N° de historia clinica"
private const val DUPLICATE_UNKNOWN = "Ya existe un paciente con ese DNI o N° de historia clinica"
private const val RECORD_NUMBER_MAX_LENGTH = 20
internal const val PATIENT_NAME_MAX_LENGTH = 100

class RegisterPatientViewModel(
    private val patientRepository: PatientRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterPatientUiState())
    val uiState: StateFlow<RegisterPatientUiState> = _uiState.asStateFlow()

    fun onMedicalRecordNumberChange(value: String) = edit(RegisterField.MEDICAL_RECORD_NUMBER) { it.copy(medicalRecordNumber = value) }
    fun onFirstNameChange(value: String) = edit(RegisterField.FIRST_NAME) { it.copy(firstName = value) }
    fun onLastNameChange(value: String) = edit(RegisterField.LAST_NAME) { it.copy(lastName = value) }
    fun onSecondLastNameChange(value: String) = edit(RegisterField.SECOND_LAST_NAME) { it.copy(secondLastName = value) }
    fun onNationalIdChange(value: String) = edit(RegisterField.DOCUMENT_NUMBER) { it.copy(documentNumber = value) }
    fun onDateOfBirthChange(value: String) = edit(RegisterField.BIRTH_DATE) { it.copy(birthDate = value) }
    fun onPhoneChange(value: String) = edit(RegisterField.PHONE) { it.copy(phone = value) }
    fun onSexChange(value: Sex) = edit(RegisterField.SEX) { it.copy(sex = value) }
    fun onBloodTypeChange(value: String) = _uiState.update { it.copy(bloodType = value) }

    private fun edit(field: RegisterField, transform: (RegisterPatientUiState) -> RegisterPatientUiState) =
        _uiState.update { transform(it).copy(error = null, fieldErrors = it.fieldErrors.without(field)) }

    private var nextLocalAllergyId = 1

    fun onStartAddAllergy() = _uiState.update {
        it.copy(allergyDraft = AllergyDraft(), confirmingDeleteId = null, allergyError = null)
    }

    fun onStartEditAllergy(allergy: Allergy) = _uiState.update {
        it.copy(
            allergyDraft = AllergyDraft(
                editingId = allergy.id,
                allergyType = allergy.allergyType,
                description = allergy.description,
                severity = allergy.severity,
                observations = allergy.observations,
            ),
            confirmingDeleteId = null,
            allergyError = null,
        )
    }

    // Nothing here is saved yet, so unlike EditPatientViewModel every field stays editable.
    fun onAllergyTypeChange(value: AllergyType) = updateDraft { it.copy(allergyType = value, errors = it.errors.without(AllergyField.TYPE)) }
    fun onAllergyDescriptionChange(value: String) = updateDraft { it.copy(description = value, errors = it.errors.without(AllergyField.DESCRIPTION)) }
    fun onAllergySeverityChange(value: Severity?) = updateDraft { it.copy(severity = value) }
    fun onAllergyObservationsChange(value: String) = updateDraft { it.copy(observations = value) }

    fun onCancelAllergyDraft() = _uiState.update { it.copy(allergyDraft = null, allergyError = null) }

    /** Adds/replaces the open draft in the local list -- nothing is sent until [register]. */
    fun saveAllergyDraft() {
        val state = _uiState.value
        val draft = state.allergyDraft ?: return
        draft.refusedOrNull()?.let { refused ->
            _uiState.update { it.copy(allergyDraft = refused) }
            return
        }
        val type = draft.allergyType ?: return
        val allergy = Allergy(
            id = draft.editingId ?: "local_${nextLocalAllergyId++}",
            allergyType = type,
            description = draft.description.trim(),
            severity = draft.severity,
            observations = draft.observations,
        )
        _uiState.update { current ->
            val allergies = if (draft.isNew) {
                current.allergies + allergy
            } else {
                current.allergies.map { if (it.id == allergy.id) allergy else it }
            }
            current.copy(allergies = allergies, allergyDraft = null, allergyError = null)
        }
    }

    fun onRequestDeleteAllergy(allergy: Allergy) = _uiState.update {
        it.copy(confirmingDeleteId = allergy.id, allergyDraft = null, allergyError = null)
    }

    fun onCancelDeleteAllergy() = _uiState.update { it.copy(confirmingDeleteId = null) }

    fun confirmDeleteAllergy() = _uiState.update { current ->
        current.copy(allergies = current.allergies.filterNot { it.id == current.confirmingDeleteId }, confirmingDeleteId = null)
    }

    private fun updateDraft(transform: (AllergyDraft) -> AllergyDraft) = _uiState.update { state ->
        state.allergyDraft?.let { state.copy(allergyDraft = transform(it)) } ?: state
    }

    private var duplicateJob: Job? = null

    /**
     * Warns about a patient with the same document or record number, or else with the name typed in theirs.
     * Called on blur, not on every keystroke. The loaded list answers at once, but it can miss patients
     * (see [PatientRepository.search]), so the server is asked too. Without an answer from it the form goes on
     * as usual: registering is refused anyway if the document or record number is taken.
     */
    fun checkDuplicate() {
        val asked = _uiState.value
        if (asked.isLocked || asked.registeredPatientId != null) return
        duplicateJob?.cancel()
        val listed = patientRepository.patients.value
        // Not while saving: by then the list can have the very patient being registered.
        if (!asked.isSaving) {
            // The current warning may be about someone only the server knows of.
            _uiState.update { it.copy(duplicateWarning = it.duplicateIn(listOfNotNull(it.duplicateWarning) + listed)) }
        }
        duplicateJob = viewModelScope.launch {
            val found = try {
                searchDuplicate(asked, listed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: return@launch
            _uiState.first { !it.isSaving }
            _uiState.update {
                val stillApplies = it.hasSameIdentityAs(asked) && !it.isLocked && it.registeredPatientId == null
                if (stillApplies) it.copy(duplicateWarning = found) else it
            }
        }
    }

    /** Who the server knows of that is a better match for [asked] than anyone [listed], if there is someone. */
    private suspend fun searchDuplicate(asked: RegisterPatientUiState, listed: List<Patient>): Patient? {
        if (asked.exactDuplicateIn(listed) != null) return null
        listOf(asked.documentNumber, asked.medicalRecordNumber).map { it.trim() }.filter { it.isNotEmpty() }.forEach { number ->
            asked.exactDuplicateIn(patientRepository.search(number))?.let { return it }
        }
        if (asked.duplicateIn(listed) != null) return null
        asked.nameSearches().forEach { word ->
            asked.duplicateIn(patientRepository.search(word))?.let { return it }
        }
        return null
    }

    fun register() {
        val state = _uiState.value
        val sex = state.sex
        if (state.isSaving || state.isLocked) {
            return
        }
        val failed = check(state)
        if (failed.isNotEmpty() || sex == null) {
            _uiState.update { it.copy(error = null, fieldErrors = it.fieldErrors.refused(failed)) }
            return
        }

        _uiState.update { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            try {
                // The registration form only ever collects a DNI (prototype/register.html never
                // offers a document-type picker), so DocumentType.NID is the only value this path
                // can produce until that form gains one.
                val created = patientRepository.addPatient(
                    medicalRecordNumber = state.medicalRecordNumber.trim(),
                    firstName = state.firstName.trim(),
                    lastName = state.lastName.trim(),
                    secondLastName = state.secondLastName.trim(),
                    documentType = DocumentType.NID,
                    documentNumber = state.documentNumber.trim(),
                    birthDate = state.birthDate.trim(),
                    phone = state.phone.trim(),
                    sex = sex,
                    bloodType = state.bloodType,
                )
                saveAllergies(created.id, state.allergies)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                showRejection(e.error, state)
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, error = REGISTER_ERROR) }
            }
        }
    }

    private fun check(state: RegisterPatientUiState): Map<RegisterField, String> {
        val today = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        return failedChecks(
            RegisterField.MEDICAL_RECORD_NUMBER to
                (requiredText(state.medicalRecordNumber) ?: maxLength(state.medicalRecordNumber, RECORD_NUMBER_MAX_LENGTH)),
            RegisterField.FIRST_NAME to (requiredText(state.firstName) ?: maxLength(state.firstName, PATIENT_NAME_MAX_LENGTH)),
            RegisterField.LAST_NAME to (requiredText(state.lastName) ?: maxLength(state.lastName, PATIENT_NAME_MAX_LENGTH)),
            RegisterField.SECOND_LAST_NAME to maxLength(state.secondLastName, PATIENT_NAME_MAX_LENGTH),
            RegisterField.DOCUMENT_NUMBER to (requiredText(state.documentNumber) ?: dni(state.documentNumber)),
            RegisterField.BIRTH_DATE to (requiredText(state.birthDate) ?: birthDate(state.birthDate, today)),
            RegisterField.PHONE to (requiredText(state.phone) ?: phone(state.phone)),
            RegisterField.SEX to requiredChoice(state.sex),
        )
    }

    /** Points at the fields the backend refused, falling back to a general message when it named none we have. */
    private suspend fun showRejection(error: ApiError, submitted: RegisterPatientUiState) {
        when (error) {
            is ApiError.Validation -> {
                val rejected = error.toFieldErrors(BACKEND_FIELDS)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        error = REGISTER_ERROR.takeIf { rejected.size < error.fields.size },
                        fieldErrors = it.fieldErrors.refused(rejected),
                    )
                }
            }
            is ApiError.Conflict -> showDuplicate(error.resourceId, submitted)
            else -> _uiState.update { it.copy(isSaving = false, error = REGISTER_ERROR) }
        }
    }

    /**
     * The backend's 409 names the patient that already exists but not which value clashed, so that
     * patient is compared against what was [submitted].
     */
    private suspend fun showDuplicate(existingId: String, submitted: RegisterPatientUiState) {
        val existing = try {
            if (existingId.isBlank()) null else patientRepository.getPatient(existingId).first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val clash = when {
            existing == null -> emptyMap()
            existing.documentNumber == submitted.documentNumber.trim() -> mapOf(RegisterField.DOCUMENT_NUMBER to DUPLICATE_DNI)
            existing.medicalRecordNumber == submitted.medicalRecordNumber.trim() ->
                mapOf(RegisterField.MEDICAL_RECORD_NUMBER to DUPLICATE_RECORD_NUMBER)
            else -> emptyMap()
        }
        _uiState.update {
            it.copy(
                isSaving = false,
                duplicateWarning = existing ?: it.duplicateWarning,
                error = DUPLICATE_UNKNOWN.takeIf { clash.isEmpty() },
                fieldErrors = it.fieldErrors.refused(clash),
            )
        }
    }

    /** Resends only the allergies that failed after the patient was already created. */
    fun retryAllergies() {
        val state = _uiState.value
        val patientId = state.createdPatientId ?: return
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch { saveAllergies(patientId, state.allergies) }
    }

    /** Leaves for the (already created) patient's record, abandoning any allergies that didn't save. */
    fun goToRecord() {
        val patientId = _uiState.value.createdPatientId ?: return
        _uiState.update { it.copy(registeredPatientId = patientId) }
    }

    /**
     * Posts each of [allergies] against the just-created [patientId]. Posted last-to-first: the
     * record lists allergies newest first, so this shows them in the order they were entered.
     * Keeps going past a failure so one bad entry doesn't block the rest.
     */
    private suspend fun saveAllergies(patientId: String, allergies: List<Allergy>) {
        val failedIds = mutableSetOf<String>()
        for (allergy in allergies.asReversed()) {
            try {
                patientRepository.addAllergy(patientId, allergy.allergyType, allergy.description, allergy.severity, allergy.observations)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failedIds += allergy.id
            }
        }
        if (failedIds.isEmpty()) {
            _uiState.update { it.copy(isSaving = false, registeredPatientId = patientId) }
        } else {
            val failed = allergies.filter { it.id in failedIds }
            _uiState.update {
                it.copy(
                    isSaving = false,
                    createdPatientId = patientId,
                    allergies = failed,
                    allergyDraft = null,
                    confirmingDeleteId = null,
                    error = "Paciente registrado, pero no se pudieron guardar ${failed.size} alergia(s)",
                )
            }
        }
    }
}
