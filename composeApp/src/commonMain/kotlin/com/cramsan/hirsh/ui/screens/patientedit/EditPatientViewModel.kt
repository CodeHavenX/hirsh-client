package com.cramsan.hirsh.ui.screens.patientedit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Allergy
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.Severity
import com.cramsan.hirsh.model.Sex
import com.cramsan.hirsh.repository.assembleFullName
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.ui.components.AllergyDraft
import com.cramsan.hirsh.ui.components.AllergyField
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.maxLength
import com.cramsan.hirsh.ui.forms.phone
import com.cramsan.hirsh.ui.forms.requiredText
import com.cramsan.hirsh.ui.forms.toFieldErrors
import com.cramsan.hirsh.ui.screens.patientregister.PATIENT_NAME_MAX_LENGTH
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditPatientUiState(
    val isLoading: Boolean = true,
    val patient: Patient? = null,
    val firstName: String = "",
    val lastName: String = "",
    val secondLastName: String = "",
    val documentNumber: String = "",
    val birthDate: String = "",
    val phone: String = "",
    val sex: Sex? = null,
    val bloodType: String = "",
    val allergies: List<Allergy> = emptyList(),
    val allergyDraft: AllergyDraft? = null,
    /** The allergy whose "Quitar" is awaiting its inline confirmation. */
    val confirmingDeleteId: String? = null,
    val allergyError: String? = null,
    val isAllergyBusy: Boolean = false,
    val error: String? = null,
    val fieldErrors: FormErrors<EditField> = FormErrors(),
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val loadError: LoadError? = null,
) {
    /** Allergies already in the list are saved. */
    val hasUnsavedChanges: Boolean
        get() = patient != null && !saved && (
            firstName != patient.firstName || lastName != patient.lastName || secondLastName != patient.secondLastName ||
                phone != patient.phone || bloodType != patient.bloodType ||
                allergyDraft?.let { draft -> draft.differsFrom(allergies.find { it.id == draft.editingId }) } == true
            )
}

/** The fields of the edit form that can be invalid, in screen order. */
enum class EditField { FIRST_NAME, LAST_NAME, SECOND_LAST_NAME, PHONE }

/** `PatchPatientRequest`'s names for this form's fields. */
private val BACKEND_FIELDS = mapOf(
    "firstName" to EditField.FIRST_NAME,
    "lastName" to EditField.LAST_NAME,
    "secondLastName" to EditField.SECOND_LAST_NAME,
    "phone" to EditField.PHONE,
)

/**
 * Pre-fills the form from a one-shot [PatientRepository.getPatient] fetch, not a
 * continuously-collected [kotlinx.coroutines.flow.Flow] like [com.cramsan.hirsh.ui.screens.patientrecord.PatientRecordViewModel] --
 * a background change to the same patient while the user is mid-edit shouldn't
 * silently overwrite their in-progress input.
 */
class EditPatientViewModel(
    private val patientRepository: PatientRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditPatientUiState())

    /** The id [load] was last called with; set before its fetch finishes, so [retry] knows what to re-read. */
    private var requestedId: String? = null
    val uiState: StateFlow<EditPatientUiState> = _uiState.asStateFlow()

    fun load(patientId: String) {
        if (requestedId == patientId) return
        requestedId = patientId
        _uiState.value = EditPatientUiState(isLoading = true)
        fetch(patientId)
    }

    fun retry() {
        val patientId = requestedId ?: return
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        fetch(patientId)
    }

    private fun fetch(patientId: String) {
        viewModelScope.launch {
            try {
                loadPatient(patientId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, loadError = e.toLoadError()) }
            }
        }
    }

    private suspend fun loadPatient(patientId: String) {
        val patient = patientRepository.getPatient(patientId).first()
        if (patient == null) {
            _uiState.update { it.copy(isLoading = false, error = "Paciente no encontrado") }
            return
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                patient = patient,
                firstName = patient.firstName,
                lastName = patient.lastName,
                secondLastName = patient.secondLastName,
                documentNumber = patient.documentNumber,
                birthDate = patient.birthDate,
                phone = patient.phone,
                sex = patient.sex,
                bloodType = patient.bloodType,
                allergies = patient.allergies,
            )
        }
    }

    fun onFirstNameChange(value: String) = edit(EditField.FIRST_NAME) { it.copy(firstName = value) }
    fun onLastNameChange(value: String) = edit(EditField.LAST_NAME) { it.copy(lastName = value) }
    fun onSecondLastNameChange(value: String) = edit(EditField.SECOND_LAST_NAME) { it.copy(secondLastName = value) }
    fun onPhoneChange(value: String) = edit(EditField.PHONE) { it.copy(phone = value) }
    fun onBloodTypeChange(value: String) = _uiState.update { it.copy(bloodType = value) }

    private fun edit(field: EditField, transform: (EditPatientUiState) -> EditPatientUiState) =
        _uiState.update { transform(it).copy(error = null, fieldErrors = it.fieldErrors.without(field)) }

    /**
     * [documentNumber]/[birthDate]/[sex] have no setters -- the real `PatchPatientRequest` doesn't
     * accept the identity fields at all (HISS-622, confirmed against the backend source: they're
     * immutable post-registration), so `EditPatientScreen` renders them read-only rather than
     * showing an editable field that silently wouldn't save. Allergies aren't part of this save
     * either: each add/edit/remove below is its own immediate call against the allergies
     * sub-resource (HISS-623), so "Guardar cambios" only ever covers demographics.
     */
    fun save() {
        val state = _uiState.value
        val original = state.patient ?: return
        if (state.isSaving) {
            return
        }
        val failed = check(state, original)
        if (failed.isNotEmpty()) {
            _uiState.update { it.copy(error = null, fieldErrors = it.fieldErrors.refused(failed)) }
            return
        }

        _uiState.update { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            try {
                val newValues = original.copy(
                    firstName = state.firstName.trim(),
                    lastName = state.lastName.trim(),
                    secondLastName = state.secondLastName.trim(),
                    fullName = assembleFullName(state.firstName, state.lastName, state.secondLastName),
                    phone = state.phone.trim(),
                    bloodType = state.bloodType,
                    // [original] was loaded before any immediate allergy change on this screen;
                    // an implementation that stores the whole Patient would otherwise revert them.
                    allergies = state.allergies,
                )
                patientRepository.updatePatient(original.id, original, newValues)
                _uiState.update { it.copy(isSaving = false, saved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val error = e.error
                val rejected = (error as? ApiError.Validation)?.toFieldErrors(BACKEND_FIELDS).orEmpty()
                val message = when {
                    error is ApiError.Conflict ->
                        "Otro usuario actualizo este paciente mientras editabas. Recarga la pagina para ver los cambios recientes."
                    error is ApiError.Validation && rejected.size == error.fields.size -> null
                    else -> "No se pudo guardar los cambios"
                }
                _uiState.update { it.copy(isSaving = false, error = message, fieldErrors = it.fieldErrors.refused(rejected)) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, error = "No se pudo guardar los cambios") }
            }
        }
    }

    /** A phone already on record is only checked once it's changed, so an old one can't block other edits. */
    private fun check(state: EditPatientUiState, original: Patient): Map<EditField, String> = failedChecks(
        EditField.FIRST_NAME to (requiredText(state.firstName) ?: maxLength(state.firstName, PATIENT_NAME_MAX_LENGTH)),
        EditField.LAST_NAME to (requiredText(state.lastName) ?: maxLength(state.lastName, PATIENT_NAME_MAX_LENGTH)),
        EditField.SECOND_LAST_NAME to maxLength(state.secondLastName, PATIENT_NAME_MAX_LENGTH),
        EditField.PHONE to (requiredText(state.phone) ?: phone(state.phone).takeIf { state.phone != original.phone }),
    )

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
                originalSeverity = allergy.severity,
                originalObservations = allergy.observations,
            ),
            confirmingDeleteId = null,
            allergyError = null,
        )
    }

    fun onAllergyTypeChange(value: AllergyType) = updateDraft {
        if (it.isNew) it.copy(allergyType = value, errors = it.errors.without(AllergyField.TYPE)) else it
    }
    fun onAllergyDescriptionChange(value: String) = updateDraft {
        if (it.isNew) it.copy(description = value, errors = it.errors.without(AllergyField.DESCRIPTION)) else it
    }
    fun onAllergySeverityChange(value: Severity?) = updateDraft { it.copy(severity = value) }
    fun onAllergyObservationsChange(value: String) = updateDraft { it.copy(observations = value) }

    fun onCancelAllergyDraft() = _uiState.update { it.copy(allergyDraft = null, allergyError = null) }

    /** Saves the open [AllergyDraft] immediately -- independent of [save]. */
    fun saveAllergyDraft() {
        val state = _uiState.value
        val patientId = state.patient?.id ?: return
        val draft = state.allergyDraft ?: return
        if (state.isAllergyBusy) return
        draft.refusedOrNull()?.let { refused ->
            _uiState.update { it.copy(allergyDraft = refused) }
            return
        }
        val type = draft.allergyType ?: return

        runAllergyCall(failureMessage = "No se pudo guardar la alergia") {
            if (draft.isNew) {
                val added = patientRepository.addAllergy(patientId, type, draft.description, draft.severity, draft.observations)
                _uiState.update { it.copy(allergies = listOf(added) + it.allergies, allergyDraft = null) }
            } else {
                val editingId = draft.editingId ?: return@runAllergyCall
                val severity = draft.severity.takeIf { it != draft.originalSeverity }
                val observations = draft.observations.takeIf { it != draft.originalObservations }
                if (severity == null && observations == null) {
                    _uiState.update { it.copy(allergyDraft = null) }
                    return@runAllergyCall
                }
                val updated = patientRepository.updateAllergy(patientId, editingId, severity, observations)
                _uiState.update { current ->
                    current.copy(allergies = current.allergies.map { if (it.id == updated.id) updated else it }, allergyDraft = null)
                }
            }
        }
    }

    fun onRequestDeleteAllergy(allergy: Allergy) = _uiState.update {
        it.copy(confirmingDeleteId = allergy.id, allergyDraft = null, allergyError = null)
    }

    fun onCancelDeleteAllergy() = _uiState.update { it.copy(confirmingDeleteId = null) }

    fun confirmDeleteAllergy() {
        val state = _uiState.value
        val patientId = state.patient?.id ?: return
        val allergyId = state.confirmingDeleteId ?: return
        if (state.isAllergyBusy) return

        runAllergyCall(failureMessage = "No se pudo quitar la alergia") {
            patientRepository.deleteAllergy(patientId, allergyId)
            _uiState.update { current ->
                current.copy(allergies = current.allergies.filterNot { it.id == allergyId }, confirmingDeleteId = null)
            }
        }
    }

    private fun updateDraft(transform: (AllergyDraft) -> AllergyDraft) = _uiState.update { state ->
        state.allergyDraft?.let { state.copy(allergyDraft = transform(it)) } ?: state
    }

    /**
     * Shared busy/error handling for the allergy calls. On failure the draft (or pending delete)
     * stays open so nothing typed is lost; a 404 means someone else already removed it.
     */
    private fun runAllergyCall(failureMessage: String, call: suspend () -> Unit) {
        _uiState.update { it.copy(isAllergyBusy = true, allergyError = null) }
        viewModelScope.launch {
            try {
                call()
                _uiState.update { it.copy(isAllergyBusy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val message = if (e.error is ApiError.NotFound) {
                    "Esta alergia ya no existe. Recarga la pagina para ver la lista actual."
                } else {
                    failureMessage
                }
                _uiState.update { it.copy(isAllergyBusy = false, allergyError = message) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isAllergyBusy = false, allergyError = failureMessage) }
            }
        }
    }
}
