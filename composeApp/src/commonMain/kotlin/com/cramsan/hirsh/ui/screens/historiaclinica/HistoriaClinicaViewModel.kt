package com.cramsan.hirsh.ui.screens.historiaclinica

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Diagnostico
import com.cramsan.hirsh.model.EnfermedadActual
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.ExamenFisico
import com.cramsan.hirsh.model.ExamenRegional
import com.cramsan.hirsh.model.Filiacion
import com.cramsan.hirsh.model.HcSectionKey
import com.cramsan.hirsh.model.HistoriaClinica
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.MotivoIngreso
import com.cramsan.hirsh.model.NoteStatus
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.Plan
import com.cramsan.hirsh.model.can
import com.cramsan.hirsh.model.canSign
import com.cramsan.hirsh.model.needsLicenseToSign
import com.cramsan.hirsh.model.isReadyToSign
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.ClinicalNoteRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.PdfExportRepository
import com.cramsan.hirsh.repository.PdfExportTarget
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.repository.refreshMissingLicense
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.PdfDownload
import com.cramsan.hirsh.ui.components.PdfDownloader
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.util.FileSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoriaClinicaUiState(
    val isLoading: Boolean = true,
    val patient: Patient? = null,
    val hospitalizacion: Hospitalizacion? = null,
    val historiaClinica: HistoriaClinica = HistoriaClinica(),
    val activeSection: HcSectionKey = HcSectionKey.FILIACION,
    val fieldValues: Map<String, String> = emptyMap(),
    val motivoIngresoDraft: MotivoIngreso = MotivoIngreso(),
    val isSaving: Boolean = false,
    val showPrintPreview: Boolean = false,
    val loadError: LoadError? = null,
    /** Signed, voided, or the stay is closed: sections are shown but can't be saved (HCEM-79). */
    val isReadOnly: Boolean = false,
    /** The signed-in user may sign this draft. Whether every section is filled in is [HistoriaClinica.isReadyToSign]. */
    val canSign: Boolean = false,
    /** The draft waits for a signature this user could give if their account had a CMP number. */
    val needsLicenseToSign: Boolean = false,
    val isSigning: Boolean = false,
    val error: String? = null,
    /** A signed Historia Clinica, for users with PDF_EXPORT on a platform that can save files (HCEM-14). */
    val canDownloadPdf: Boolean = false,
    /**
     * The fields of the open section that the user and someone else both changed, and differently, with what the
     * other wrote. The user's own text stays in [fieldValues], and nothing can be saved until they choose.
     */
    val conflicts: Map<String, String> = emptyMap(),
    /** Counts the refused saves while there are [conflicts], to bring the first one into view. */
    val conflictAttempt: Int = 0,
    /**
     * What the user had typed or ticked in the open section when it could no longer be saved, as someone else had
     * signed it. It is kept apart, as [fieldValues] then only has what is saved.
     */
    val unsavedText: Map<String, String> = emptyMap(),
    /** Why the section on the page can't be saved any more, if the user was changing it. */
    val closedMeanwhile: String? = null,
    /** The open section differs from what is saved of it, or there is [unsavedText]. */
    val hasUnsavedChanges: Boolean = false,
    val pdfDownload: PdfDownload = PdfDownload.Idle,
) {
    /** Everything is ready to be signed, except that the open section would be signed without what was typed. */
    val mustSaveBeforeSigning: Boolean get() = canSign && hasUnsavedChanges && historiaClinica.isReadyToSign()

    /** [conflicts], for `revealWhenInvalid`. */
    val conflictErrors: FormErrors<String>
        get() = FormErrors(conflicts.mapValues { SAVE_CONFLICT_ERROR }, conflicts.keys.firstOrNull(), conflictAttempt)
}

internal const val SAVE_CONFLICT_ERROR = "Otro usuario modifico la historia; revisa y guarda de nuevo"
internal const val CONFLICTS_LEFT_ERROR = "Elige que conservar en cada campo que ambos cambiaron antes de guardar"
internal const val SIGN_CONFLICT_ERROR = "La historia fue modificada por otro usuario; revisala antes de firmar"
internal const val SIGNED_MEANWHILE = "La historia clinica se firmo mientras escribias y ya no se puede cambiar"
internal const val CLOSED_MEANWHILE = "La historia clinica se cerro mientras escribias y ya no se puede cambiar"
internal const val SIGN_FORBIDDEN_ERROR = "Tu cuenta no puede firmar: necesita el permiso de firma y un numero de colegiatura (CMP)"
internal const val SAVE_ERROR = "No se pudo guardar la seccion"
internal const val SIGN_ERROR = "No se pudo firmar la historia clinica"
internal const val SIGN_UNSAVED_ERROR = "Guarda la seccion abierta antes de firmar: tiene cambios sin guardar"
internal const val SIGN_INCOMPLETE_ERROR = "Completa todas las secciones antes de firmar"

private data class RequestedIds(val patientId: String, val hospId: String)

/** What the user made of a field, and the [base] they started from: what was saved of it when they changed it or last chose. */
private data class FieldEdit(val value: String, val base: String)

/**
 * [edits] holds only what the user has changed since selecting [activeSection]; any other field shows
 * what is saved of it. This lets the effective field values be computed fresh on every [uiState]
 * emission (persisted-value-or-edit), so there's no separate seeding step that could race the async
 * hospitalizacion fetch on initial load, and what someone else saves meanwhile just shows.
 */
private data class FormState(
    val activeSection: HcSectionKey = HcSectionKey.FILIACION,
    val edits: Map<String, FieldEdit> = emptyMap(),
    val isSaving: Boolean = false,
    val isSigning: Boolean = false,
    val showPrintPreview: Boolean = false,
    val error: String? = null,
    val conflictAttempt: Int = 0,
) {
    /**
     * What is saved in the fields that someone else changed too, since [FieldEdit.base] and to something else.
     * During a save, what changes underneath is that save. The reasons for admission can't be among them: a box
     * only has two states, so two people who both changed it agree.
     */
    fun conflictsWith(saved: Map<String, String>): Map<String, String> = if (isSaving) {
        emptyMap()
    } else {
        saved.filter { (key, theirs) -> edits[key]?.let { it.base != theirs && it.value != theirs } == true }
    }

    fun withEdit(key: String, value: String, saved: String): FormState {
        if (value == saved && !isSaving) return copy(edits = edits - key)
        // Once the field shows what is saved, whoever wrote it, that is what the user goes on from.
        val base = edits[key]?.takeIf { it.value != saved }?.base ?: saved
        return copy(edits = edits + (key to FieldEdit(value, base)))
    }

    /** After a save of [saved]: keeps what was typed, or the section opened, meanwhile. */
    fun withoutSaved(saved: HistoriaClinicaUiState): FormState = if (activeSection != saved.activeSection) {
        this
    } else {
        copy(
            edits = edits.filter { (key, edit) -> edit.value != saved.fieldValues[key] }
                .mapValues { (key, edit) -> edit.copy(base = saved.fieldValues[key].orEmpty()) },
        )
    }

    /** Drops what was put back as it was during a save that failed: only then is it still here. */
    fun withoutUndone(): FormState = copy(edits = edits.filterValues { it.value != it.base })
}

/** What is saved of [section], by the key of each of its fields. A reason for admission is "true" or "false". */
private fun savedValues(section: HcSectionKey, historiaClinica: HistoriaClinica): Map<String, String> =
    if (section == HcSectionKey.MOTIVO_INGRESO) {
        val motivo = historiaClinica.motivoIngreso.data ?: MotivoIngreso()
        MOTIVO_INGRESO_OPTIONS.associate { it.key to motivo.isChecked(it.key).toString() } + (OTROS_DETALLE to motivo.otrosDetalle)
    } else {
        val saved = fieldMapFor(section, historiaClinica).orEmpty()
        HC_SECTION_FIELDS[section].orEmpty().associate { it.key to saved[it.key].orEmpty() }
    }

private fun motivoIngresoOf(values: Map<String, String>): MotivoIngreso =
    MOTIVO_INGRESO_OPTIONS.fold(MotivoIngreso(otrosDetalle = values[OTROS_DETALLE].orEmpty())) { motivo, option ->
        motivo.withOption(option.key, values[option.key].toBoolean())
    }

@OptIn(ExperimentalCoroutinesApi::class)
class HistoriaClinicaViewModel(
    private val patientRepository: PatientRepository,
    private val episodeRepository: EpisodeRepository,
    private val clinicalNoteRepository: ClinicalNoteRepository,
    private val sessionRepository: SessionRepository,
    pdfExportRepository: PdfExportRepository,
    fileSaver: FileSaver,
) : ViewModel() {

    private val pdfDownloader = PdfDownloader(pdfExportRepository, fileSaver, viewModelScope)

    private val requestedIds = MutableStateFlow<RequestedIds?>(null)
    private val formState = MutableStateFlow(FormState())

    /** Bumped by [retry] to re-run the reads for the same stay. */
    private val attempt = MutableStateFlow(0)

    val uiState: StateFlow<HistoriaClinicaUiState> = combine(requestedIds, attempt) { ids, _ -> ids }
        .flatMapLatest { ids ->
            if (ids == null) {
                flowOf(HistoriaClinicaUiState(isLoading = true))
            } else {
                combine(
                    patientRepository.getPatient(ids.patientId),
                    episodeRepository.getHospitalization(ids.patientId, ids.hospId),
                    clinicalNoteRepository.getHistoriaClinica(ids.hospId),
                    formState,
                    sessionRepository.session,
                ) { patient, hospitalizacion, historiaClinica, form, session ->
                    val saved = savedValues(form.activeSection, historiaClinica)
                    val isReadOnly = hospitalizacion?.status != EpisodeStatus.ACTIVE ||
                        historiaClinica.status == NoteStatus.SIGNED || historiaClinica.status == NoteStatus.VOIDED
                    val typed = saved.mapValues { (key, value) -> form.edits[key]?.value ?: value }
                    val unsaved = typed.filter { (key, value) -> value != saved[key] }
                    val fieldValues = if (isReadOnly) saved else typed
                    val conflicts = if (isReadOnly) emptyMap() else form.conflictsWith(saved)
                    val wasRefused = form.error == SAVE_CONFLICT_ERROR || form.error == SIGN_CONFLICT_ERROR
                    val awaitsSignature = hospitalizacion?.status == EpisodeStatus.ACTIVE && historiaClinica.status == NoteStatus.DRAFT
                    HistoriaClinicaUiState(
                        isLoading = false,
                        patient = patient,
                        hospitalizacion = hospitalizacion,
                        historiaClinica = historiaClinica,
                        activeSection = form.activeSection,
                        fieldValues = fieldValues,
                        motivoIngresoDraft = if (form.activeSection == HcSectionKey.MOTIVO_INGRESO) {
                            motivoIngresoOf(fieldValues)
                        } else {
                            historiaClinica.motivoIngreso.data ?: MotivoIngreso()
                        },
                        isSaving = form.isSaving,
                        showPrintPreview = form.showPrintPreview,
                        isReadOnly = isReadOnly,
                        // Not counted until there is something to see: a refusal can get here before what caused it.
                        conflictAttempt = if (conflicts.isEmpty()) 0 else form.conflictAttempt,
                        conflicts = conflicts,
                        unsavedText = if (isReadOnly) unsaved else emptyMap(),
                        closedMeanwhile = when {
                            !isReadOnly || (unsaved.isEmpty() && !wasRefused) -> null
                            historiaClinica.status == NoteStatus.SIGNED -> SIGNED_MEANWHILE
                            else -> CLOSED_MEANWHILE
                        },
                        hasUnsavedChanges = unsaved.isNotEmpty(),
                        canSign = session?.canSign == true && awaitsSignature,
                        needsLicenseToSign = session?.needsLicenseToSign == true && awaitsSignature,
                        isSigning = form.isSigning,
                        // They all say what to do before saving or signing, which is no longer possible.
                        error = form.error.takeUnless { isReadOnly },
                        canDownloadPdf = pdfDownloader.isAvailable && session?.can(Permission.PDF_EXPORT) == true &&
                            historiaClinica.status == NoteStatus.SIGNED,
                    )
                }
                    .onStart { emit(HistoriaClinicaUiState(isLoading = true)) }
                    .catch { emit(HistoriaClinicaUiState(isLoading = false, loadError = it.toLoadError())) }
            }
        }
        // Eagerly, not WhileSubscribed like this screen family's other ViewModels -- save() below
        // reads uiState.value synchronously to build the section payload, which needs this flow
        // actively collecting regardless of whether the Screen currently has a collectAsState()
        // subscriber, not just whenever one happens to be attached.
        .combine(pdfDownloader.state) { state, download -> state.copy(pdfDownload = download) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, HistoriaClinicaUiState())

    fun downloadPdf() {
        val ids = requestedIds.value ?: return
        if (!uiState.value.canDownloadPdf) return
        pdfDownloader.download(PdfExportTarget.HistoriaClinica(ids.hospId))
    }

    fun load(patientId: String, hospId: String) {
        if (requestedIds.value == RequestedIds(patientId, hospId)) return
        requestedIds.value = RequestedIds(patientId, hospId)
        formState.value = FormState()
        viewModelScope.launch { sessionRepository.refreshMissingLicense() }
    }

    fun retry() {
        attempt.update { it + 1 }
    }

    fun selectSection(key: HcSectionKey) = formState.update {
        it.copy(activeSection = key, edits = emptyMap(), error = null)
    }

    fun onFieldChange(key: String, value: String) = formState.update {
        it.withEdit(key, value, saved = savedValues(it.activeSection, uiState.value.historiaClinica)[key].orEmpty())
    }

    fun onMotivoOptionChange(optionKey: String, checked: Boolean) = onFieldChange(optionKey, checked.toString())

    fun onMotivoOtrosDetalleChange(value: String) = onFieldChange(OTROS_DETALLE, value)

    /** Settles the conflict in [key] for what the field holds, as the user typed it or made it out of both texts. */
    fun keepMine(key: String) {
        val theirs = uiState.value.conflicts[key] ?: return
        formState.update { form ->
            val edit = form.edits[key] ?: return@update form
            form.copy(edits = form.edits + (key to edit.copy(base = theirs)))
        }
    }

    /** Settles the conflict in [key] for what the other user wrote. */
    fun takeTheirs(key: String) = formState.update { it.copy(edits = it.edits - key) }

    fun openPrintPreview() = formState.update { it.copy(showPrintPreview = true) }

    fun closePrintPreview() = formState.update { it.copy(showPrintPreview = false) }

    fun save() {
        val ids = requestedIds.value ?: return
        val state = uiState.value
        if (formState.value.isSaving || formState.value.isSigning || state.hospitalizacion == null || state.isReadOnly) {
            return
        }
        if (state.conflicts.isNotEmpty()) {
            formState.update { it.copy(error = CONFLICTS_LEFT_ERROR, conflictAttempt = it.conflictAttempt + 1) }
            return
        }
        val data: Any = when (state.activeSection) {
            HcSectionKey.FILIACION -> Filiacion(
                edad = state.fieldValues["edad"].orEmpty(),
                fechaNacimiento = state.fieldValues["fechaNacimiento"].orEmpty(),
                estadoCivil = state.fieldValues["estadoCivil"].orEmpty(),
                sexo = state.fieldValues["sexo"].orEmpty(),
                dni = state.fieldValues["dni"].orEmpty(),
                gradoInstruccion = state.fieldValues["gradoInstruccion"].orEmpty(),
                ocupacion = state.fieldValues["ocupacion"].orEmpty(),
                lugarNacimiento = state.fieldValues["lugarNacimiento"].orEmpty(),
                lugarProcedencia = state.fieldValues["lugarProcedencia"].orEmpty(),
                familiarResponsable = state.fieldValues["familiarResponsable"].orEmpty(),
                direccion = state.fieldValues["direccion"].orEmpty(),
                servicioIngreso = state.fieldValues["servicioIngreso"].orEmpty(),
            )
            HcSectionKey.MOTIVO_INGRESO -> state.motivoIngresoDraft
            HcSectionKey.ENFERMEDAD_ACTUAL -> EnfermedadActual(
                tiempoEnfermedad = state.fieldValues["tiempoEnfermedad"].orEmpty(),
                formaInicio = state.fieldValues["formaInicio"].orEmpty(),
                curso = state.fieldValues["curso"].orEmpty(),
                duracionEpisodio = state.fieldValues["duracionEpisodio"].orEmpty(),
                relato = state.fieldValues["relato"].orEmpty(),
            )
            HcSectionKey.EXAMEN_FISICO -> ExamenFisico(
                pa = state.fieldValues["pa"].orEmpty(),
                fc = state.fieldValues["fc"].orEmpty(),
                fr = state.fieldValues["fr"].orEmpty(),
                temp = state.fieldValues["temp"].orEmpty(),
                peso = state.fieldValues["peso"].orEmpty(),
                talla = state.fieldValues["talla"].orEmpty(),
                imc = state.fieldValues["imc"].orEmpty(),
                estadoGeneral = state.fieldValues["estadoGeneral"].orEmpty(),
                examenRegional = ExamenRegional(
                    cabezaCuello = state.fieldValues["examenRegional.cabezaCuello"].orEmpty(),
                    toraxPulmones = state.fieldValues["examenRegional.toraxPulmones"].orEmpty(),
                    corazon = state.fieldValues["examenRegional.corazon"].orEmpty(),
                    abdomen = state.fieldValues["examenRegional.abdomen"].orEmpty(),
                    neurologico = state.fieldValues["examenRegional.neurologico"].orEmpty(),
                ),
            )
            HcSectionKey.DIAGNOSTICO -> Diagnostico(
                ejeI = state.fieldValues["ejeI"].orEmpty(),
                ejeII = state.fieldValues["ejeII"].orEmpty(),
                ejeIII = state.fieldValues["ejeIII"].orEmpty(),
                ejeIV = state.fieldValues["ejeIV"].orEmpty(),
                ejeV = state.fieldValues["ejeV"].orEmpty(),
            )
            HcSectionKey.PLAN -> Plan(
                lugarHospitalizacion = state.fieldValues["lugarHospitalizacion"].orEmpty(),
                examenesSolicitados = state.fieldValues["examenesSolicitados"].orEmpty(),
                psicofarmacos = state.fieldValues["psicofarmacos"].orEmpty(),
                evaluacionesSolicitadas = state.fieldValues["evaluacionesSolicitadas"].orEmpty(),
            )
            else -> return
        }

        formState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                clinicalNoteRepository.saveHistoriaClinicaSection(ids.hospId, state.activeSection, data)
                formState.update { it.withoutSaved(state).copy(isSaving = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The typed values stay in the form either way, so nothing is lost: on a conflict the
                // repository has already reloaded the other user's version underneath them.
                val message = if ((e as? ApiException)?.error is ApiError.Conflict) SAVE_CONFLICT_ERROR else SAVE_ERROR
                formState.update {
                    it.withoutUndone().copy(isSaving = false, error = message, conflictAttempt = it.conflictAttempt + 1)
                }
            }
        }
    }

    /** Signs the draft once every section with a form is complete (HCEM-74's decision). */
    fun sign() {
        val ids = requestedIds.value ?: return
        val state = uiState.value
        if (!state.canSign || state.isSigning) return
        if (!state.historiaClinica.isReadyToSign()) {
            formState.update { it.copy(error = SIGN_INCOMPLETE_ERROR) }
            return
        }
        if (state.mustSaveBeforeSigning) {
            formState.update { it.copy(error = SIGN_UNSAVED_ERROR) }
            return
        }
        formState.update { it.copy(isSigning = true, error = null) }
        viewModelScope.launch {
            try {
                clinicalNoteRepository.signHistoriaClinica(ids.hospId)
                formState.update { it.copy(isSigning = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = when ((e as? ApiException)?.error) {
                    is ApiError.Conflict -> SIGN_CONFLICT_ERROR
                    ApiError.Forbidden -> SIGN_FORBIDDEN_ERROR
                    else -> SIGN_ERROR
                }
                formState.update { it.copy(isSigning = false, error = message) }
            }
        }
    }
}

private fun MotivoIngreso.withOption(key: String, checked: Boolean): MotivoIngreso = when (key) {
    "riesgoSuicida" -> copy(riesgoSuicida = checked)
    "riesgoHomicida" -> copy(riesgoHomicida = checked)
    "heteroagresividad" -> copy(heteroagresividad = checked)
    "agitacionPsicomotriz" -> copy(agitacionPsicomotriz = checked)
    "psicosis" -> copy(psicosis = checked)
    "adicciones" -> copy(adicciones = checked)
    "trastornoAfecto" -> copy(trastornoAfecto = checked)
    "tca" -> copy(tca = checked)
    "precisionDiagnostica" -> copy(precisionDiagnostica = checked)
    "precisionTerapeutica" -> copy(precisionTerapeutica = checked)
    "otros" -> copy(otros = checked)
    else -> this
}
