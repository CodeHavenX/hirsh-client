package com.cramsan.hirsh.ui.screens.admision

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.BedRef
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AdmissionCatalogRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.requiredChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdmisionUiState(
    val isLoading: Boolean = true,
    val patient: Patient? = null,
    val services: List<ServiceRef> = emptyList(),
    val physicians: List<UserRef> = emptyList(),
    /** [service]'s available beds; empty until a service is picked. */
    val beds: List<BedRef> = emptyList(),
    /** How many beds [service] has, taken or not; null until they're loaded. */
    val registeredBeds: Int? = null,
    val isLoadingBeds: Boolean = false,
    val service: ServiceRef? = null,
    val bed: BedRef? = null,
    val attendingPhysician: UserRef? = null,
    val motivo: String = "",
    val error: String? = null,
    val fieldErrors: FormErrors<AdmisionField> = FormErrors(),
    val isSaving: Boolean = false,
    val createdHospitalizationId: String? = null,
    /**
     * Whether the patient already has an [EpisodeStatus.ACTIVE] stay -- the backend allows only
     * one open inpatient episode and answers a second admission with `409` (HISS-632).
     */
    val hasActiveHospitalization: Boolean = false,
) {
    /** Without these nobody can be admitted, whatever the user does on this form. */
    val hasNoServices: Boolean get() = isLoaded && services.isEmpty()
    val hasNoPhysicians: Boolean get() = isLoaded && physicians.isEmpty()

    val hasUnsavedChanges: Boolean
        get() = createdHospitalizationId == null &&
            (service != null || bed != null || attendingPhysician != null || motivo.isNotBlank())

    private val isLoaded get() = !isLoading && patient != null
}

/** The fields of the admission form that can be invalid, in screen order. */
enum class AdmisionField { SERVICE, BED, PHYSICIAN }

internal const val NO_BEDS_ERROR = "No hay camas para elegir en este servicio. Elige otro servicio"
private const val ACTIVE_HOSPITALIZATION_ERROR = "El paciente ya tiene una hospitalizacion activa"
private const val BED_UNAVAILABLE_ERROR = "La cama elegida ya no esta disponible"

/**
 * fechaIngreso/horaIngreso are never part of this state -- unlike the
 * prototype's editable date/time inputs, [EpisodeRepository.addHospitalization]
 * stamps them from its own Clock, so there's nothing for this form to collect
 * or submit for them (see HISS-301's plan notes).
 */
class AdmisionViewModel(
    private val patientRepository: PatientRepository,
    private val episodeRepository: EpisodeRepository,
    private val catalogRepository: AdmissionCatalogRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdmisionUiState())
    val uiState: StateFlow<AdmisionUiState> = _uiState.asStateFlow()

    private var patientId: String? = null
    private var bedsJob: Job? = null

    fun load(patientId: String) {
        val current = _uiState.value
        // Coming back from registering what was missing, this form must offer it.
        val wasMissingOptions = current.hasNoServices || current.hasNoPhysicians || current.registeredBeds == 0
        if (this.patientId == patientId && !wasMissingOptions) return
        bedsJob?.cancel()
        _uiState.value = if (this.patientId == patientId) {
            current.copy(isLoading = true, isLoadingBeds = false, error = null, fieldErrors = FormErrors())
        } else {
            AdmisionUiState(isLoading = true)
        }
        this.patientId = patientId
        viewModelScope.launch {
            try {
                // coroutineScope, so a failed picker load surfaces in the catch below instead of
                // escaping through the launch as an uncaught async failure.
                coroutineScope {
                    val services = async { catalogRepository.services() }
                    val physicians = async { catalogRepository.attendingPhysicians() }
                    val patient = patientRepository.getPatient(patientId).first()
                    val hasActiveHospitalization = patient != null &&
                        episodeRepository.getHospitalizations(patientId).first().any { it.status == EpisodeStatus.ACTIVE }
                    val loadedServices = services.await()
                    val loadedPhysicians = physicians.await()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            patient = patient,
                            hasActiveHospitalization = hasActiveHospitalization,
                            services = loadedServices,
                            physicians = loadedPhysicians,
                        ).keepingValidChoices()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "No se pudo cargar el formulario de admision") }
            }
            _uiState.value.service?.let { loadBeds(it) }
        }
    }

    /** The bed is checked by [loadBeds], once the service's beds are known. */
    private fun AdmisionUiState.keepingValidChoices(): AdmisionUiState {
        val keptService = services.find { it.id == service?.id }
        return copy(
            service = keptService,
            bed = bed.takeIf { keptService != null },
            beds = emptyList(),
            registeredBeds = null,
            attendingPhysician = physicians.find { it.id == attendingPhysician?.id },
        )
    }

    /** Picking a service clears the bed: beds belong to one service, and the backend refuses a mismatch. */
    fun onServicioChange(value: ServiceRef) {
        if (value == _uiState.value.service) return
        _uiState.update {
            it.copy(
                service = value,
                bed = null,
                beds = emptyList(),
                registeredBeds = null,
                error = null,
                fieldErrors = it.fieldErrors.without(AdmisionField.SERVICE, AdmisionField.BED),
            )
        }
        loadBeds(value)
    }

    fun onCamaChange(value: BedRef) = _uiState.update {
        it.copy(bed = value, error = null, fieldErrors = it.fieldErrors.without(AdmisionField.BED))
    }

    fun onMedicoResponsableChange(value: UserRef) = _uiState.update {
        it.copy(attendingPhysician = value, error = null, fieldErrors = it.fieldErrors.without(AdmisionField.PHYSICIAN))
    }

    fun onMotivoChange(value: String) = _uiState.update { it.copy(motivo = value, error = null) }

    /**
     * Mirrors the prototype's registerHospitalization(): service, cama, and
     * attending physician block submit; motivo does not -- a blank motivo is
     * saved as no admission reason (the backend's `admissionReason` is optional).
     *
     * A patient with an active stay is refused here rather than left to the backend's `409`,
     * which is still mapped to the same message in case the stay was opened after [load].
     */
    fun register() {
        val state = _uiState.value
        val id = patientId
        state.patient ?: return
        if (state.isSaving) {
            return
        }
        if (state.hasActiveHospitalization) {
            _uiState.update { it.copy(error = ACTIVE_HOSPITALIZATION_ERROR) }
            return
        }
        val service = state.service
        val bed = state.bed
        val physician = state.attendingPhysician
        if (service == null || bed == null || physician == null || id == null) {
            _uiState.update { it.copy(error = null, fieldErrors = it.fieldErrors.refused(check(it))) }
            return
        }

        _uiState.update { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            try {
                val created = episodeRepository.addHospitalization(
                    patientId = id,
                    service = service,
                    bed = bed,
                    attendingPhysician = physician,
                    admissionReason = state.motivo.ifBlank { null },
                )
                _uiState.update { it.copy(isSaving = false, createdHospitalizationId = created.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // Only the one-open-stay 409 names a conflicting resource (the open episode); the
                // backend's other 409s on admission are about the bed (occupied, or another service's).
                val error = e.error
                when {
                    error is ApiError.Conflict && error.resourceId.isNotBlank() -> _uiState.update {
                        it.copy(isSaving = false, error = ACTIVE_HOSPITALIZATION_ERROR, hasActiveHospitalization = true)
                    }
                    // Someone else took the bed since the list was loaded: offer the current list instead.
                    error is ApiError.Conflict -> {
                        _uiState.update { it.copy(isSaving = false, error = BED_UNAVAILABLE_ERROR, bed = null) }
                        loadBeds(service)
                    }
                    else -> _uiState.update { it.copy(isSaving = false, error = "No se pudo registrar la hospitalizacion") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, error = "No se pudo registrar la hospitalizacion") }
            }
        }
    }

    /** The bed picker is disabled until it has beds to offer, so until then the service is what needs fixing. */
    private fun check(state: AdmisionUiState): Map<AdmisionField, String> {
        val noBeds = state.service != null && state.beds.isEmpty() && !state.isLoadingBeds
        return failedChecks(
            AdmisionField.SERVICE to (requiredChoice(state.service) ?: NO_BEDS_ERROR.takeIf { noBeds }),
            AdmisionField.BED to requiredChoice(state.bed).takeIf { state.service != null && !noBeds },
            AdmisionField.PHYSICIAN to requiredChoice(state.attendingPhysician),
        )
    }

    /** Drops the chosen bed if it can no longer be chosen. */
    private fun loadBeds(service: ServiceRef) {
        bedsJob?.cancel()
        _uiState.update { it.copy(isLoadingBeds = true) }
        bedsJob = viewModelScope.launch {
            try {
                val beds = catalogRepository.beds(service.id)
                _uiState.update { state ->
                    state.copy(
                        beds = beds.available,
                        bed = beds.available.find { it.id == state.bed?.id },
                        registeredBeds = beds.total,
                        isLoadingBeds = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingBeds = false, error = it.error ?: "No se pudieron cargar las camas") }
            }
        }
    }
}
