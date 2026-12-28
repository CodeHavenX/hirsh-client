package com.cramsan.hirsh.ui.screens.hospitalization

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.ActiveTreatment
import com.cramsan.hirsh.model.AppliedScale
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Evolucion
import com.cramsan.hirsh.model.HistoriaClinica
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.can
import com.cramsan.hirsh.repository.ClinicalNoteRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.PdfExportRepository
import com.cramsan.hirsh.repository.PdfExportTarget
import com.cramsan.hirsh.repository.ScaleRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.repository.TreatmentRepository
import com.cramsan.hirsh.ui.components.ActiveTreatmentsSection
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.PdfDownload
import com.cramsan.hirsh.ui.components.PdfDownloader
import com.cramsan.hirsh.ui.components.TreatmentSuspender
import com.cramsan.hirsh.ui.components.TreatmentSuspension
import com.cramsan.hirsh.ui.components.activeTreatmentsSection
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.util.Clock
import com.cramsan.hirsh.util.FileSaver
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class HospitalizationUiState(
    val isLoading: Boolean = true,
    val patient: Patient? = null,
    val hospitalizacion: Hospitalizacion? = null,
    val historiaClinica: HistoriaClinica = HistoriaClinica(),
    val evoluciones: List<Evolucion> = emptyList(),
    val loadError: LoadError? = null,
    val scales: AppliedScalesSection = AppliedScalesSection.Hidden,
    val treatments: ActiveTreatmentsSection = ActiveTreatmentsSection.Loading,
    val canDischarge: Boolean = false,
    val canWriteNotes: Boolean = false,
    val canSuspendTreatments: Boolean = false,
    val suspension: TreatmentSuspension? = null,
    /** The whole stay as one PDF, for users with PDF_EXPORT on a platform that can save files (HCEM-14). */
    val canDownloadPdf: Boolean = false,
    val pdfDownload: PdfDownload = PdfDownload.Idle,
)

/** The stay's applied scales (HCEM-80), kept apart so a failure there never takes down the rest of the stay. */
sealed interface AppliedScalesSection {
    /** The user can't see test results. */
    data object Hidden : AppliedScalesSection

    data class Loaded(val scales: List<AppliedScale>) : AppliedScalesSection

    data object Failed : AppliedScalesSection
}

private data class RequestedIds(val patientId: String, val hospId: String)

@OptIn(ExperimentalCoroutinesApi::class)
class HospitalizationViewModel(
    private val patientRepository: PatientRepository,
    private val episodeRepository: EpisodeRepository,
    private val clinicalNoteRepository: ClinicalNoteRepository,
    private val scaleRepository: ScaleRepository,
    private val sessionRepository: SessionRepository,
    private val treatmentRepository: TreatmentRepository,
    clock: Clock,
    pdfExportRepository: PdfExportRepository,
    fileSaver: FileSaver,
) : ViewModel() {

    private val pdfDownloader = PdfDownloader(pdfExportRepository, fileSaver, viewModelScope)

    private val suspender = TreatmentSuspender(treatmentRepository, clock, viewModelScope)

    private val requestedIds = MutableStateFlow<RequestedIds?>(null)

    /** Bumped by [retry] to re-run the reads for the same stay. */
    private val attempt = MutableStateFlow(0)

    val uiState: StateFlow<HospitalizationUiState> = combine(requestedIds, attempt) { ids, _ -> ids }
        .flatMapLatest { ids ->
            if (ids == null) {
                flowOf(HospitalizationUiState(isLoading = true))
            } else {
                combine(
                    patientRepository.getPatient(ids.patientId),
                    episodeRepository.getHospitalization(ids.patientId, ids.hospId),
                    clinicalNoteRepository.getHistoriaClinica(ids.hospId),
                    clinicalNoteRepository.getEvoluciones(ids.hospId),
                    appliedScales(ids.hospId),
                ) { patient, hospitalizacion, historiaClinica, evoluciones, scales ->
                    HospitalizationUiState(
                        isLoading = false,
                        patient = patient,
                        hospitalizacion = hospitalizacion,
                        historiaClinica = historiaClinica,
                        evoluciones = evoluciones,
                        scales = scales.takeIf { hospitalizacion != null } ?: AppliedScalesSection.Hidden,
                    )
                }
                    .combine(treatmentRepository.activeTreatmentsSection(ids.patientId)) { state, treatments ->
                        val session = sessionRepository.session.value
                        val isActive = state.hospitalizacion?.status == EpisodeStatus.ACTIVE
                        state.copy(
                            treatments = treatments,
                            canDischarge = isActive && session?.can(Permission.EPISODE_DISCHARGE) == true,
                            canWriteNotes = isActive && session?.can(Permission.DOCUMENT_CREATE) == true,
                            canSuspendTreatments = session?.can(Permission.TREATMENT_SUSPEND) == true,
                            canDownloadPdf = state.hospitalizacion != null && pdfDownloader.isAvailable &&
                                session?.can(Permission.PDF_EXPORT) == true,
                        )
                    }
                    .onStart { emit(HospitalizationUiState(isLoading = true)) }
                    .catch { emit(HospitalizationUiState(isLoading = false, loadError = it.toLoadError())) }
            }
        }
        .combine(suspender.state) { state, suspension -> state.copy(suspension = suspension) }
        .combine(pdfDownloader.state) { state, download -> state.copy(pdfDownload = download) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HospitalizationUiState())

    private fun appliedScales(hospId: String): Flow<AppliedScalesSection> =
        if (sessionRepository.session.value?.can(Permission.TEST_READ) == true) {
            scaleRepository.getAppliedScales(hospId)
                .map<List<AppliedScale>, AppliedScalesSection> { AppliedScalesSection.Loaded(it) }
                .catch { emit(AppliedScalesSection.Failed) }
        } else {
            flowOf(AppliedScalesSection.Hidden)
        }

    fun load(patientId: String, hospId: String) {
        requestedIds.value = RequestedIds(patientId, hospId)
    }

    fun retry() {
        attempt.update { it + 1 }
    }

    fun downloadPdf() {
        val ids = requestedIds.value ?: return
        if (!uiState.value.canDownloadPdf) return
        pdfDownloader.download(PdfExportTarget.FullRecord(ids.hospId))
    }

    fun openSuspension(treatment: ActiveTreatment) = suspender.open(treatment)

    fun onSuspensionReasonChange(reason: String) = suspender.onReasonChange(reason)

    fun confirmSuspension() = suspender.confirm()

    fun dismissSuspension() = suspender.dismiss()
}
