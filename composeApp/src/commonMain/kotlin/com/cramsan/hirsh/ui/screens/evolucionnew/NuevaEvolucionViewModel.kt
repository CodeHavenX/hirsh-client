package com.cramsan.hirsh.ui.screens.evolucionnew

import androidx.lifecycle.ViewModel
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.requiredChoice
import com.cramsan.hirsh.ui.forms.requiredText
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import com.cramsan.hirsh.repository.DrugRepository
import com.cramsan.hirsh.model.allergiesMatching
import com.cramsan.hirsh.model.RouteOfAdministration
import com.cramsan.hirsh.model.Prescripcion
import com.cramsan.hirsh.model.Drug
import com.cramsan.hirsh.model.Allergy
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.DiagnosticoCie10
import com.cramsan.hirsh.model.Evolucion
import com.cramsan.hirsh.model.EvolucionResultado
import com.cramsan.hirsh.model.Examen
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.Pronostico
import com.cramsan.hirsh.model.Vitals
import com.cramsan.hirsh.model.can
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.repository.ClinicalNoteRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.util.Clock
import com.cramsan.hirsh.util.formatDate
import com.cramsan.hirsh.util.formatTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

enum class EvolucionTab { EVOLUCION, EXAMENES }

data class DxRow(val codigoCie10: String = "", val descripcion: String = "")

data class ExamRow(
    val tipo: String = "Laboratorio",
    val nombre: String = "",
    val resultado: String = "",
    val unidad: String = "",
    val referencia: String = "",
    val fecha: String = "",
) {
    /** Something was written in it, but not which exam it is about. */
    val lacksName: Boolean
        get() = nombre.isBlank() && listOf(resultado, unidad, referencia, fecha).any { it.isNotBlank() }
}

/** One prescription being written; [query] is the drug search text until a [drug] is picked. */
data class RxRow(
    val drug: Drug? = null,
    val query: String = "",
    val dose: String = "",
    val frequency: String = "",
    val route: RouteOfAdministration? = null,
    val duration: String = "",
    val instructions: String = "",
) {
    val isBlank: Boolean
        get() = drug == null && listOf(query, dose, frequency, duration, instructions).all { it.isBlank() }
}

/** The formulary matches for the prescription row being searched, answering [query]; an [error] means nobody looked. */
data class DrugSearch(val row: Int, val query: String, val results: List<Drug>, val error: LoadError? = null)

/** [attempt] sets a repeated search apart from the one that failed, or it would count as no change. */
private data class DrugQuery(val row: Int, val text: String, val attempt: Int = 0)

data class NuevaEvolucionUiState(
    val isLoading: Boolean = true,
    val patient: Patient? = null,
    val hospitalizacion: Hospitalizacion? = null,
    val selectedTab: EvolucionTab = EvolucionTab.EVOLUCION,
    val subjective: String = "",
    val objective: String = "",
    val assessment: String = "",
    val plan: String = "",
    val rx: String = "",
    val pa: String = "",
    val fc: String = "",
    val fr: String = "",
    val temp: String = "",
    val satO2: String = "",
    val fio2: String = "",
    val diagnosticos: List<DxRow> = listOf(DxRow()),
    val pronostico: String = "",
    val resultadoEvolucion: String = "",
    val examenes: List<ExamRow> = listOf(ExamRow()),
    val examenesObs: String = "",
    val prescripciones: List<RxRow> = emptyList(),
    /** The patient's allergies couldn't be read again, so one recorded since the page opened may be missing. */
    val allergiesOutdated: Boolean = false,
    val drugSearch: DrugSearch? = null,
    val openedFecha: String = "",
    val openedHora: String = "",
    val error: String? = null,
    val fieldErrors: FormErrors<EvoField> = FormErrors(),
    val isSaving: Boolean = false,
    val createdEvolucionId: String? = null,
    val loadError: LoadError? = null,
) {
    /** Per prescription row, the patient's medication allergies its drug matches. */
    val rxAllergies: List<List<Allergy>>
        get() = prescripciones.map { row -> row.drug?.let { patient?.allergiesMatching(it) }.orEmpty() }

    val hasUnsavedChanges: Boolean
        get() = createdEvolucionId == null && (
            listOf(
                subjective, objective, assessment, plan, rx, pa, fc, fr, temp, satO2, fio2,
                pronostico, resultadoEvolucion, examenesObs,
            ).any { it.isNotBlank() } ||
                diagnosticos.any { it != DxRow() } || examenes.any { it != ExamRow() } || prescripciones.any { it != RxRow() }
            )
}

enum class EvoFieldKind { SUBJECTIVE, OBJECTIVE, RX_DRUG, RX_DOSE, RX_FREQUENCY, DIAGNOSIS, PROGNOSIS, RESULT, EXAM_NAME }

/** A field of the form that can be invalid; [row] tells apart the ones repeated per prescription, diagnosis or exam. */
data class EvoField(val kind: EvoFieldKind, val row: Int = 0)

private val RX_KINDS = setOf(EvoFieldKind.RX_DRUG, EvoFieldKind.RX_DOSE, EvoFieldKind.RX_FREQUENCY)
private val DX_KINDS = setOf(EvoFieldKind.DIAGNOSIS)
private val EXAM_KINDS = setOf(EvoFieldKind.EXAM_NAME)

/** Drops the errors of the removed [row] and moves those of the rows after it up by one. */
private fun FormErrors<EvoField>.withoutRow(kinds: Set<EvoFieldKind>, row: Int): FormErrors<EvoField> = mapFields {
    when {
        it.kind !in kinds || it.row < row -> it
        it.row == row -> null
        else -> it.copy(row = it.row - 1)
    }
}

internal const val RX_DRUG_REQUIRED_ERROR = "Busca el medicamento y eligelo de la lista"
internal const val EXAM_NAME_REQUIRED_ERROR = "Escribe el nombre del examen"
internal const val DX_REQUIRED_ERROR = "Escribe la descripcion del diagnostico"

/** One-letter searches match most of the formulary; the debounce avoids a request per keystroke. */
internal const val MIN_DRUG_QUERY_LENGTH = 2
private const val DRUG_SEARCH_DEBOUNCE_MS = 300L

@OptIn(FlowPreview::class)
@Suppress("TooManyFunctions")
class NuevaEvolucionViewModel(
    private val patientRepository: PatientRepository,
    private val episodeRepository: EpisodeRepository,
    private val clinicalNoteRepository: ClinicalNoteRepository,
    private val drugRepository: DrugRepository,
    private val sessionRepository: SessionRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NuevaEvolucionUiState())
    val uiState: StateFlow<NuevaEvolucionUiState> = _uiState.asStateFlow()
    private var loadedIds: Pair<String, String>? = null
    private var allergiesRead: Job? = null

    /** The row being searched and its text; null when no search is open. */
    private val drugQuery = MutableStateFlow<DrugQuery?>(null)

    init {
        viewModelScope.launch {
            drugQuery.debounce(DRUG_SEARCH_DEBOUNCE_MS).collectLatest { request ->
                val (row, query) = request ?: return@collectLatest
                val trimmed = query.trim()
                val search = if (trimmed.length < MIN_DRUG_QUERY_LENGTH) {
                    DrugSearch(row, trimmed, emptyList())
                } else {
                    try {
                        DrugSearch(row, trimmed, drugRepository.search(trimmed))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        DrugSearch(row, trimmed, emptyList(), error = e.toLoadError())
                    }
                }
                _uiState.update { it.copy(drugSearch = search) }
            }
        }
    }

    fun load(patientId: String, hospId: String) {
        if (loadedIds == patientId to hospId) return
        loadedIds = patientId to hospId
        val (openedFecha, openedHora) = nowFechaHora()
        _uiState.value = NuevaEvolucionUiState(isLoading = true, openedFecha = openedFecha, openedHora = openedHora)
        fetch(patientId, hospId)
    }

    fun retry() {
        val (patientId, hospId) = loadedIds ?: return
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        fetch(patientId, hospId)
    }

    private fun fetch(patientId: String, hospId: String) {
        viewModelScope.launch {
            try {
                val patient = patientRepository.getPatient(patientId).first()
                val hospitalizacion = episodeRepository.getHospitalization(patientId, hospId).first()
                _uiState.update { it.copy(isLoading = false, patient = patient, hospitalizacion = hospitalizacion) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, loadError = e.toLoadError()) }
            }
        }
    }

    fun selectTab(tab: EvolucionTab) = _uiState.update { it.copy(selectedTab = tab) }

    fun onSubjectiveChange(value: String) = edit(EvoFieldKind.SUBJECTIVE) { it.copy(subjective = value) }
    fun onObjectiveChange(value: String) = edit(EvoFieldKind.OBJECTIVE) { it.copy(objective = value) }
    fun onAssessmentChange(value: String) = _uiState.update { it.copy(assessment = value) }
    fun onPlanChange(value: String) = _uiState.update { it.copy(plan = value) }
    fun onRxChange(value: String) = _uiState.update { it.copy(rx = value) }
    fun onPaChange(value: String) = _uiState.update { it.copy(pa = value) }
    fun onFcChange(value: String) = _uiState.update { it.copy(fc = value) }
    fun onFrChange(value: String) = _uiState.update { it.copy(fr = value) }
    fun onTempChange(value: String) = _uiState.update { it.copy(temp = value) }
    fun onSatO2Change(value: String) = _uiState.update { it.copy(satO2 = value) }
    fun onFio2Change(value: String) = _uiState.update { it.copy(fio2 = value) }
    fun onPronosticoChange(value: String) = edit(EvoFieldKind.PROGNOSIS) { it.copy(pronostico = value) }
    fun onResultadoEvolucionChange(value: String) = edit(EvoFieldKind.RESULT) { it.copy(resultadoEvolucion = value) }
    fun onExamenesObsChange(value: String) = _uiState.update { it.copy(examenesObs = value) }

    private fun edit(kind: EvoFieldKind, row: Int = 0, transform: (NuevaEvolucionUiState) -> NuevaEvolucionUiState) =
        _uiState.update { transform(it).copy(error = null, fieldErrors = it.fieldErrors.without(EvoField(kind, row))) }

    fun addDxRow() = _uiState.update { it.copy(diagnosticos = it.diagnosticos + DxRow()) }

    fun removeDxRow(index: Int) = _uiState.update {
        val updated = it.diagnosticos.filterIndexed { i, _ -> i != index }
        it.copy(diagnosticos = updated.ifEmpty { listOf(DxRow()) }, fieldErrors = it.fieldErrors.withoutRow(DX_KINDS, index))
    }

    fun onDxCodigoChange(index: Int, value: String) = updateDxRow(index) { it.copy(codigoCie10 = value) }
    fun onDxDescripcionChange(index: Int, value: String) = updateDxRow(index) { it.copy(descripcion = value) }

    private fun updateDxRow(index: Int, transform: (DxRow) -> DxRow) = edit(EvoFieldKind.DIAGNOSIS, index) {
        it.copy(diagnosticos = it.diagnosticos.mapIndexed { i, row -> if (i == index) transform(row) else row })
    }

    fun addExamRow() = _uiState.update { it.copy(examenes = it.examenes + ExamRow()) }

    fun removeExamRow(index: Int) = _uiState.update {
        val updated = it.examenes.filterIndexed { i, _ -> i != index }
        it.copy(examenes = updated.ifEmpty { listOf(ExamRow()) }, fieldErrors = it.fieldErrors.withoutRow(EXAM_KINDS, index))
    }

    fun onExamTipoChange(index: Int, value: String) = updateExamRow(index) { it.copy(tipo = value) }
    fun onExamNombreChange(index: Int, value: String) = updateExamRow(index) { it.copy(nombre = value) }
    fun onExamResultadoChange(index: Int, value: String) = updateExamRow(index) { it.copy(resultado = value) }
    fun onExamUnidadChange(index: Int, value: String) = updateExamRow(index) { it.copy(unidad = value) }
    fun onExamReferenciaChange(index: Int, value: String) = updateExamRow(index) { it.copy(referencia = value) }
    fun onExamFechaChange(index: Int, value: String) = updateExamRow(index) { it.copy(fecha = value) }

    private fun updateExamRow(index: Int, transform: (ExamRow) -> ExamRow) = edit(EvoFieldKind.EXAM_NAME, index) {
        it.copy(examenes = it.examenes.mapIndexed { i, row -> if (i == index) transform(row) else row })
    }

    fun addRxRow() {
        val isFirst = _uiState.value.prescripciones.isEmpty()
        _uiState.update { it.copy(prescripciones = it.prescripciones + RxRow()) }
        // Not with every row, as the server logs each read of the patient; choosing a drug reads them too.
        if (isFirst || _uiState.value.allergiesOutdated) readAllergiesAgain()
    }

    /** Someone else can have recorded one since the page opened. If this fails, the ones already read are kept. */
    private fun readAllergiesAgain() {
        val patientId = loadedIds?.first ?: return
        allergiesRead?.cancel()
        allergiesRead = viewModelScope.launch {
            try {
                val allergies = patientRepository.getPatient(patientId).first()?.allergies ?: return@launch
                _uiState.update { it.copy(patient = it.patient?.copy(allergies = allergies), allergiesOutdated = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(allergiesOutdated = true) }
            }
        }
    }

    /** Removing a row shifts the ones after it, so an open search is closed rather than left on the wrong row. */
    fun removeRxRow(index: Int) {
        _uiState.update {
            it.copy(
                prescripciones = it.prescripciones.filterIndexed { i, _ -> i != index },
                drugSearch = null,
                error = null,
                fieldErrors = it.fieldErrors.withoutRow(RX_KINDS, index),
            )
        }
        drugQuery.value = null
    }

    fun onRxQueryChange(index: Int, value: String) {
        updateRxRow(index, EvoFieldKind.RX_DRUG) { it.copy(query = value) }
        drugQuery.value = DrugQuery(index, value)
    }

    fun retryDrugSearch() {
        _uiState.update { it.copy(drugSearch = null) }
        drugQuery.update { it?.copy(attempt = it.attempt + 1) }
    }

    /** The drug's usual route fills an empty route field; a route already chosen is kept. */
    fun onRxDrugSelected(index: Int, drug: Drug) {
        updateRxRow(index, EvoFieldKind.RX_DRUG) { it.copy(drug = drug, query = "", route = it.route ?: drug.route) }
        _uiState.update { it.copy(drugSearch = null) }
        drugQuery.value = null
        readAllergiesAgain()
    }

    /**
     * The dose goes with the drug, as it may be dangerous for the one picked next, and so does the route that came
     * with it. A dose written while no drug is chosen yet is kept: it can only be meant for the one being searched.
     */
    fun onRxDrugCleared(index: Int) = updateRxRow(index) { row ->
        row.copy(drug = null, dose = "", route = row.route.takeIf { it != row.drug?.route })
    }

    fun onRxDoseChange(index: Int, value: String) = updateRxRow(index, EvoFieldKind.RX_DOSE) { it.copy(dose = value) }
    fun onRxFrequencyChange(index: Int, value: String) = updateRxRow(index, EvoFieldKind.RX_FREQUENCY) { it.copy(frequency = value) }
    fun onRxRouteChange(index: Int, value: RouteOfAdministration) = updateRxRow(index) { it.copy(route = value) }
    fun onRxDurationChange(index: Int, value: String) = updateRxRow(index) { it.copy(duration = value) }
    fun onRxInstructionsChange(index: Int, value: String) = updateRxRow(index) { it.copy(instructions = value) }

    /** [kind] is the field being edited, when it's one that can be invalid. */
    private fun updateRxRow(index: Int, kind: EvoFieldKind? = null, transform: (RxRow) -> RxRow) = _uiState.update { state ->
        val rows = state.prescripciones.mapIndexed { i, row -> if (i == index) transform(row) else row }
        // An untouched row is ignored on save, so emptying one leaves nothing to fix in it.
        val fixed = if (rows.getOrNull(index)?.isBlank == true) RX_KINDS else setOfNotNull(kind)
        state.copy(
            prescripciones = rows,
            error = null,
            fieldErrors = state.fieldErrors.without(*fixed.map { EvoField(it, index) }.toTypedArray()),
        )
    }

    fun save() {
        val state = _uiState.value
        val ids = loadedIds ?: return
        state.hospitalizacion ?: return
        if (state.isSaving) {
            return
        }
        val failed = check(state)
        if (failed.isNotEmpty()) {
            // The invalid fields can be on the other tab than the one open.
            val tab = if (failed.keys.all { it.kind in EXAM_KINDS }) EvolucionTab.EXAMENES else EvolucionTab.EVOLUCION
            _uiState.update { it.copy(selectedTab = tab, error = null, fieldErrors = it.fieldErrors.refused(failed)) }
            return
        }
        val prescriptionRows = state.prescripciones.filterNot { it.isBlank }
        val pronostico = Pronostico.entries.find { it.toDisplayLabel() == state.pronostico } ?: return
        val resultado = EvolucionResultado.entries.find { it.toDisplayLabel() == state.resultadoEvolucion } ?: return

        _uiState.update { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            try {
                val (fecha, hora) = nowFechaHora()
                val medico = sessionRepository.session.value?.displayName.orEmpty()
                val created = clinicalNoteRepository.addEvolucion(
                    ids.second,
                    Evolucion(
                        id = "",
                        fecha = fecha,
                        hora = hora,
                        medico = medico,
                        vitals = Vitals(
                            pa = state.pa,
                            fc = state.fc,
                            fr = state.fr,
                            temp = state.temp,
                            satO2 = state.satO2,
                            fio2 = state.fio2,
                        ),
                        diagnosticos = state.diagnosticos
                            .filter { it.descripcion.isNotBlank() }
                            .map { DiagnosticoCie10(it.codigoCie10, it.descripcion) },
                        subjective = state.subjective,
                        objective = state.objective,
                        assessment = state.assessment,
                        plan = state.plan,
                        rx = state.rx.ifBlank { "—" },
                        pronostico = pronostico,
                        resultado = resultado,
                        examenes = state.examenes
                            .filter { it.nombre.isNotBlank() }
                            .map { Examen(it.tipo, it.nombre, it.resultado, it.unidad, it.referencia, it.fecha) },
                        examenesObs = state.examenesObs,
                        prescripciones = prescriptionRows.map { row ->
                            val drug = checkNotNull(row.drug)
                            Prescripcion(
                                drugId = drug.id,
                                drugName = drug.displayName,
                                dose = row.dose.trim(),
                                frequency = row.frequency.trim(),
                                route = row.route,
                                duration = row.duration.trim(),
                                instructions = row.instructions.trim(),
                            )
                        },
                    ),
                )
                signIfAllowed(ids.second, created.id)
                _uiState.update { it.copy(isSaving = false, createdEvolucionId = created.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, error = "No se pudo guardar la evolucion") }
            }
        }
    }

    private fun check(state: NuevaEvolucionUiState): Map<EvoField, String> = failedChecks(
        EvoField(EvoFieldKind.SUBJECTIVE) to requiredText(state.subjective),
        EvoField(EvoFieldKind.OBJECTIVE) to requiredText(state.objective),
        *checkPrescriptions(state.prescripciones),
        *checkDiagnoses(state.diagnosticos),
        EvoField(EvoFieldKind.PROGNOSIS) to requiredChoice(state.pronostico.ifBlank { null }),
        EvoField(EvoFieldKind.RESULT) to requiredChoice(state.resultadoEvolucion.ifBlank { null }),
        *checkExams(state.examenes),
    )

    /**
     * The backend silently skips a prescription without a drug, dose or frequency when it records
     * treatments, so an incomplete row is refused here rather than lost there.
     */
    private fun checkPrescriptions(rows: List<RxRow>): Array<Pair<EvoField, String?>> = rows.flatMapIndexed { index, row ->
        if (row.isBlank) {
            emptyList()
        } else {
            listOf(
                EvoField(EvoFieldKind.RX_DRUG, index) to RX_DRUG_REQUIRED_ERROR.takeIf { row.drug == null },
                EvoField(EvoFieldKind.RX_DOSE, index) to requiredText(row.dose),
                EvoField(EvoFieldKind.RX_FREQUENCY, index) to requiredText(row.frequency),
            )
        }
    }.toTypedArray()

    /** At least one diagnosis is required, and a code without its description would be dropped on save. */
    private fun checkDiagnoses(rows: List<DxRow>): Array<Pair<EvoField, String?>> {
        val noneWritten = rows.all { it.descripcion.isBlank() && it.codigoCie10.isBlank() }
        return rows.mapIndexed { index, row ->
            val missing = row.descripcion.isBlank() && (row.codigoCie10.isNotBlank() || (noneWritten && index == 0))
            EvoField(EvoFieldKind.DIAGNOSIS, index) to DX_REQUIRED_ERROR.takeIf { missing }
        }.toTypedArray()
    }

    /** An exam without its name would be dropped on save, along with its result. */
    private fun checkExams(rows: List<ExamRow>): Array<Pair<EvoField, String?>> = rows.mapIndexed { index, row ->
        EvoField(EvoFieldKind.EXAM_NAME, index) to EXAM_NAME_REQUIRED_ERROR.takeIf { row.lacksName }
    }.toTypedArray()

    /**
     * "Guardar" finishes the note for whoever can sign it (HCEM-74's decision); anyone else leaves a
     * draft for a signer. A failed signature still keeps the saved draft: the note view shows it as
     * pending and offers to sign it again, so the user isn't stuck on this form.
     */
    private suspend fun signIfAllowed(hospId: String, evoId: String) {
        if (sessionRepository.session.value?.can(Permission.DOCUMENT_SIGN) != true) return
        try {
            clinicalNoteRepository.signEvolucion(hospId, evoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Left as a draft, as described above.
        }
    }

    private fun nowFechaHora(): Pair<String, String> {
        val now = clock.now().toLocalDateTime(TimeZone.currentSystemDefault())
        return formatDate(now.date) to formatTime(now.time)
    }
}
