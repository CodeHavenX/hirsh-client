package com.cramsan.hirsh.ui.screens.discharge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.DischargeCondition
import com.cramsan.hirsh.model.DischargeDetails
import com.cramsan.hirsh.model.DischargeType
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.Icd10Code
import com.cramsan.hirsh.model.NoteStatus
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.ClinicalNoteRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.Icd10Repository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.date
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.requiredChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DischargeUiState(
    val isLoading: Boolean = true,
    val patient: Patient? = null,
    val hospitalizacion: Hospitalizacion? = null,
    val type: DischargeType? = null,
    val condition: DischargeCondition? = null,
    /** Text typed into the diagnosis search; cleared once a [diagnosis] is picked. */
    val diagnosisQuery: String = "",
    val diagnosisResults: List<Icd10Code> = emptyList(),
    /**
     * The query [diagnosisResults] answer, or null before any search has finished. Empty results
     * only mean "no match" when this equals the trimmed [diagnosisQuery]; otherwise a search is
     * still pending (debounce or request).
     */
    val diagnosisResultsQuery: String? = null,
    /** Why [diagnosisResultsQuery] couldn't be searched; its results are empty then because nobody looked. */
    val diagnosisSearchError: LoadError? = null,
    val diagnosis: Icd10Code? = null,
    val nextAppointmentDate: String = "",
    val followUpPlan: String = "",
    val error: String? = null,
    val fieldErrors: FormErrors<DischargeField> = FormErrors(),
    val isSaving: Boolean = false,
    val discharged: Boolean = false,
    val loadError: LoadError? = null,
    /** The stay's clinical notes still awaiting a signature; discharge is blocked until it's empty. */
    val unsignedNotes: List<String> = emptyList(),
) {
    val hasUnsavedChanges: Boolean
        get() = !discharged && (
            type != null || condition != null || diagnosis != null ||
                listOf(diagnosisQuery, nextAppointmentDate, followUpPlan).any { it.isNotBlank() }
            )
}

/** The fields of the discharge form that can be invalid, in screen order. */
enum class DischargeField { TYPE, CONDITION, DIAGNOSIS, NEXT_APPOINTMENT }

internal const val DIAGNOSIS_REQUIRED_ERROR = "Busca el diagnostico y eligelo de la lista"

/** One-letter searches match most of the catalog; the debounce avoids a request per keystroke. */
internal const val MIN_QUERY_LENGTH = 2
private const val SEARCH_DEBOUNCE_MS = 300L

private const val CONFLICT_ERROR =
    "No se pudo dar de alta: la hospitalizacion fue modificada por otro usuario, o tiene interconsultas " +
        "pendientes o una nota de ingreso sin firmar. Recarga la pagina e intenta de nuevo."
private const val GENERIC_ERROR = "No se pudo dar de alta al paciente"
internal const val UNSIGNED_NOTES_ERROR = "Firma la historia clinica y las evoluciones pendientes antes de dar de alta"

/** [attempt] sets a repeated search apart from the one that failed, or it would count as no change. */
private data class DiagnosisQuery(val text: String = "", val attempt: Int = 0)

/**
 * The real discharge form (HISS-633): `DischargeEpisodeRequest` needs a discharge type, the
 * patient's condition and a catalogued ICD-10 diagnosis, which the old one-tap button never
 * collected. The end date isn't asked for -- like admission's start date, the server stamps it.
 */
@OptIn(FlowPreview::class)
class DischargeViewModel(
    private val patientRepository: PatientRepository,
    private val episodeRepository: EpisodeRepository,
    private val clinicalNoteRepository: ClinicalNoteRepository,
    private val icd10Repository: Icd10Repository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DischargeUiState())
    val uiState: StateFlow<DischargeUiState> = _uiState.asStateFlow()

    private val diagnosisQuery = MutableStateFlow(DiagnosisQuery())

    private var patientId: String? = null
    private var hospId: String? = null

    init {
        viewModelScope.launch {
            diagnosisQuery.debounce(SEARCH_DEBOUNCE_MS).collectLatest { query ->
                val trimmed = query.text.trim()
                var error: LoadError? = null
                val results = if (trimmed.length < MIN_QUERY_LENGTH) {
                    emptyList()
                } else {
                    try {
                        icd10Repository.search(trimmed)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.toLoadError()
                        emptyList()
                    }
                }
                _uiState.update {
                    it.copy(diagnosisResults = results, diagnosisResultsQuery = trimmed, diagnosisSearchError = error)
                }
            }
        }
    }

    fun load(patientId: String, hospId: String) {
        if (this.patientId == patientId && this.hospId == hospId) return
        this.patientId = patientId
        this.hospId = hospId
        _uiState.value = DischargeUiState(isLoading = true)
        fetch(patientId, hospId)
    }

    fun retry() {
        val patientId = patientId ?: return
        val hospId = hospId ?: return
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        fetch(patientId, hospId)
    }

    private fun fetch(patientId: String, hospId: String) {
        viewModelScope.launch {
            try {
                val patient = patientRepository.getPatient(patientId).first()
                val hospitalizacion = episodeRepository.getHospitalization(patientId, hospId).first()
                val unsignedNotes = if (hospitalizacion?.status == EpisodeStatus.ACTIVE) unsignedNotes(hospId) else emptyList()
                _uiState.update {
                    it.copy(isLoading = false, patient = patient, hospitalizacion = hospitalizacion, unsignedNotes = unsignedNotes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, loadError = e.toLoadError()) }
            }
        }
    }

    /**
     * The backend refuses to discharge over an unsigned Historia Clinica (a bare 409), and HCEM-74
     * settled that pending evoluciones must be signed first too; checking here names exactly what is
     * missing instead of failing at the end of the form.
     */
    private suspend fun unsignedNotes(hospId: String): List<String> {
        val historia = clinicalNoteRepository.getHistoriaClinica(hospId).first()
        val evoluciones = clinicalNoteRepository.getEvoluciones(hospId).first()
        return listOfNotNull("Historia clinica".takeIf { historia.status == NoteStatus.DRAFT }) +
            evoluciones.filter { it.status == NoteStatus.DRAFT }.map { "Evolucion del ${it.fecha} · ${it.hora}" }
    }

    fun onTypeChange(value: DischargeType) = edit(DischargeField.TYPE) { it.copy(type = value) }
    fun onConditionChange(value: DischargeCondition) = edit(DischargeField.CONDITION) { it.copy(condition = value) }
    fun onNextAppointmentDateChange(value: String) = edit(DischargeField.NEXT_APPOINTMENT) { it.copy(nextAppointmentDate = value) }
    fun onFollowUpPlanChange(value: String) = _uiState.update { it.copy(followUpPlan = value, error = null) }

    private fun edit(field: DischargeField, transform: (DischargeUiState) -> DischargeUiState) =
        _uiState.update { transform(it).copy(error = null, fieldErrors = it.fieldErrors.without(field)) }

    fun onDiagnosisQueryChange(value: String) {
        edit(DischargeField.DIAGNOSIS) { it.copy(diagnosisQuery = value) }
        diagnosisQuery.value = DiagnosisQuery(value)
    }

    fun retryDiagnosisSearch() {
        _uiState.update { it.copy(diagnosisResultsQuery = null, diagnosisSearchError = null) }
        diagnosisQuery.update { it.copy(attempt = it.attempt + 1) }
    }

    fun onDiagnosisSelected(code: Icd10Code) {
        edit(DischargeField.DIAGNOSIS) {
            it.copy(diagnosis = code, diagnosisQuery = "", diagnosisResults = emptyList(), diagnosisResultsQuery = null)
        }
        diagnosisQuery.value = DiagnosisQuery()
    }

    fun onDiagnosisCleared() = _uiState.update { it.copy(diagnosis = null) }

    /**
     * Type, condition and diagnosis are required, as on `DischargeEpisodeRequest`; the follow-up
     * plan and next appointment are optional, but a next appointment must be a real `dd/MM/yyyy`
     * date. The version sent is read fresh, so a stale screen can't discharge over a newer edit.
     */
    fun discharge() {
        val state = _uiState.value
        val patientId = patientId ?: return
        val hospId = hospId ?: return
        if (state.isSaving || state.hospitalizacion?.status != EpisodeStatus.ACTIVE) return
        if (state.unsignedNotes.isNotEmpty()) {
            _uiState.update { it.copy(error = UNSIGNED_NOTES_ERROR) }
            return
        }
        val type = state.type
        val condition = state.condition
        val diagnosis = state.diagnosis
        val failed = failedChecks(
            DischargeField.TYPE to requiredChoice(type),
            DischargeField.CONDITION to requiredChoice(condition),
            DischargeField.DIAGNOSIS to DIAGNOSIS_REQUIRED_ERROR.takeIf { diagnosis == null },
            DischargeField.NEXT_APPOINTMENT to date(state.nextAppointmentDate),
        )
        if (failed.isNotEmpty() || type == null || condition == null || diagnosis == null) {
            _uiState.update { it.copy(error = null, fieldErrors = it.fieldErrors.refused(failed)) }
            return
        }
        val nextAppointment = state.nextAppointmentDate.trim().ifEmpty { null }

        _uiState.update { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            try {
                val jpaVersion = episodeRepository.getHospitalization(patientId, hospId).first()?.jpaVersion
                    ?: throw ApiException(ApiError.NotFound(hospId))
                episodeRepository.discharge(
                    hospId = hospId,
                    details = DischargeDetails(
                        type = type,
                        condition = condition,
                        diagnosisIcd10 = diagnosis.code,
                        followUpPlan = state.followUpPlan.trim().ifEmpty { null },
                        nextAppointmentDate = nextAppointment,
                    ),
                    jpaVersion = jpaVersion,
                )
                _uiState.update { it.copy(isSaving = false, discharged = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val message = when (e.error) {
                    is ApiError.Conflict -> CONFLICT_ERROR
                    is ApiError.NotFound -> "No se encontro la hospitalizacion o el diagnostico CIE-10 elegido"
                    else -> GENERIC_ERROR
                }
                _uiState.update { it.copy(isSaving = false, error = message) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, error = GENERIC_ERROR) }
            }
        }
    }
}
