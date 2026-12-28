package com.cramsan.hirsh.ui.screens.evolucionnew

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.model.Allergy
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.DocumentType
import com.cramsan.hirsh.model.Drug
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.RouteOfAdministration
import com.cramsan.hirsh.model.Severity
import com.cramsan.hirsh.model.Sex
import com.cramsan.hirsh.repository.PlaceholderCatalog
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.REQUIRED_CHOICE
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme
import com.cramsan.hirsh.util.formatDate
import com.cramsan.hirsh.util.formatTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private val previewPatient = Patient(
    id = "1e0697d0-f3e4-4755-85ad-d888d2b15f9d",
    medicalRecordNumber = "HC-00135",
    documentType = DocumentType.NID,
    documentNumber = "70567572",
    fullName = "Jesus Alberto Mendoza Aguilar",
    birthDate = "10/08/1990",
    phone = "955-123-456",
    bloodType = "B+",
    allergies = emptyList(),
    sex = Sex.MALE,
)

private val previewHospitalizacion = Hospitalizacion(
    id = "h_mendoza_1",
    patientId = previewPatient.id,
    currentService = PlaceholderCatalog.service("Emergencia - Topico de Medicina"),
    currentBed = PlaceholderCatalog.bed("0"),
    attendingPhysician = PlaceholderCatalog.physician("Dr. Hirsh"),
    startDate = Instant.parse("2026-06-15T12:50:00Z"),
    endDate = null,
    admissionReason = "Sintomas respiratorios",
    status = EpisodeStatus.ACTIVE,
)

private val previewOpenedNow = Instant.parse("2026-06-18T22:30:00Z").toLocalDateTime(TimeZone.currentSystemDefault())

private fun previewUiState(
    selectedTab: EvolucionTab = EvolucionTab.EVOLUCION,
) = NuevaEvolucionUiState(
    isLoading = false,
    patient = previewPatient,
    hospitalizacion = previewHospitalizacion,
    selectedTab = selectedTab,
    openedFecha = formatDate(previewOpenedNow.date),
    openedHora = formatTime(previewOpenedNow.time),
)

@PreviewResponsive
@Composable
private fun NuevaEvolucionScreenPreview() {
    HirshTheme {
        NuevaEvolucionScreenContent(
            uiState = previewUiState(),
            sessionDisplayName = "Dr. A. Patel",
            showDiscardDialog = false,
            onClose = {},
            onRequestDiscard = {},
            onDismissDiscardDialog = {},
            onConfirmDiscard = {},
            onSave = {},
            onSelectTab = {},
            onSubjectiveChange = {},
            onObjectiveChange = {},
            onAssessmentChange = {},
            onPlanChange = {},
            onRxChange = {},
            onPaChange = {},
            onFcChange = {},
            onFrChange = {},
            onTempChange = {},
            onSatO2Change = {},
            onFio2Change = {},
            onPronosticoChange = {},
            onResultadoEvolucionChange = {},
            onDxCodigoChange = { _, _ -> },
            onDxDescripcionChange = { _, _ -> },
            onRemoveDxRow = {},
            onAddDxRow = {},
            onExamTipoChange = { _, _ -> },
            onExamNombreChange = { _, _ -> },
            onExamResultadoChange = { _, _ -> },
            onExamUnidadChange = { _, _ -> },
            onExamReferenciaChange = { _, _ -> },
            onExamFechaChange = { _, _ -> },
            onRemoveExamRow = {},
            onAddExamRow = {},
            onExamenesObsChange = {},
            onRetry = {},
        )
    }
}

/** The stay was discharged while its page was open. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionDischargedPreview() {
    HirshTheme {
        NuevaEvolucionScreenContent(
            uiState = previewUiState().copy(hospitalizacion = previewHospitalizacion.copy(status = EpisodeStatus.CLOSED)),
            sessionDisplayName = "Dr. A. Patel",
            showDiscardDialog = false,
            onClose = {},
            onRequestDiscard = {},
            onDismissDiscardDialog = {},
            onConfirmDiscard = {},
            onSave = {},
            onSelectTab = {},
            onSubjectiveChange = {},
            onObjectiveChange = {},
            onAssessmentChange = {},
            onPlanChange = {},
            onRxChange = {},
            onPaChange = {},
            onFcChange = {},
            onFrChange = {},
            onTempChange = {},
            onSatO2Change = {},
            onFio2Change = {},
            onPronosticoChange = {},
            onResultadoEvolucionChange = {},
            onDxCodigoChange = { _, _ -> },
            onDxDescripcionChange = { _, _ -> },
            onRemoveDxRow = {},
            onAddDxRow = {},
            onExamTipoChange = { _, _ -> },
            onExamNombreChange = { _, _ -> },
            onExamResultadoChange = { _, _ -> },
            onExamUnidadChange = { _, _ -> },
            onExamReferenciaChange = { _, _ -> },
            onExamFechaChange = { _, _ -> },
            onRemoveExamRow = {},
            onAddExamRow = {},
            onExamenesObsChange = {},
            onRetry = {},
        )
    }
}

/** Two diagnosis rows and one filled exam row -- exercises the Examenes tab's count badge. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionScreenFilledPreview() {
    val uiState = previewUiState().copy(
        subjective = "Paciente refiere notable mejoria de disnea.",
        objective = "PA 115/72, FC 80, FR 20, SatO2 95% con FiO2 24%.",
        diagnosticos = listOf(
            DxRow(descripcion = "Neumonia por Pneumocystis"),
            DxRow(descripcion = "VIH Estadio SIDA"),
        ),
        pronostico = "Favorable",
        resultadoEvolucion = "Favorable",
        examenes = listOf(ExamRow(nombre = "Gasometria arterial - pO2")),
    )
    HirshTheme {
        NuevaEvolucionScreenContent(
            uiState = uiState,
            sessionDisplayName = "Dr. A. Patel",
            showDiscardDialog = false,
            onClose = {},
            onRequestDiscard = {},
            onDismissDiscardDialog = {},
            onConfirmDiscard = {},
            onSave = {},
            onSelectTab = {},
            onSubjectiveChange = {},
            onObjectiveChange = {},
            onAssessmentChange = {},
            onPlanChange = {},
            onRxChange = {},
            onPaChange = {},
            onFcChange = {},
            onFrChange = {},
            onTempChange = {},
            onSatO2Change = {},
            onFio2Change = {},
            onPronosticoChange = {},
            onResultadoEvolucionChange = {},
            onDxCodigoChange = { _, _ -> },
            onDxDescripcionChange = { _, _ -> },
            onRemoveDxRow = {},
            onAddDxRow = {},
            onExamTipoChange = { _, _ -> },
            onExamNombreChange = { _, _ -> },
            onExamResultadoChange = { _, _ -> },
            onExamUnidadChange = { _, _ -> },
            onExamReferenciaChange = { _, _ -> },
            onExamFechaChange = { _, _ -> },
            onRemoveExamRow = {},
            onAddExamRow = {},
            onExamenesObsChange = {},
            onRetry = {},
        )
    }
}

/** Examenes tab selected. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionScreenExamenesTabPreview() {
    val uiState = previewUiState(selectedTab = EvolucionTab.EXAMENES).copy(
        examenes = listOf(ExamRow(nombre = "Hemoglobina")),
    )
    HirshTheme {
        NuevaEvolucionScreenContent(
            uiState = uiState,
            sessionDisplayName = "Dr. A. Patel",
            showDiscardDialog = false,
            onClose = {},
            onRequestDiscard = {},
            onDismissDiscardDialog = {},
            onConfirmDiscard = {},
            onSave = {},
            onSelectTab = {},
            onSubjectiveChange = {},
            onObjectiveChange = {},
            onAssessmentChange = {},
            onPlanChange = {},
            onRxChange = {},
            onPaChange = {},
            onFcChange = {},
            onFrChange = {},
            onTempChange = {},
            onSatO2Change = {},
            onFio2Change = {},
            onPronosticoChange = {},
            onResultadoEvolucionChange = {},
            onDxCodigoChange = { _, _ -> },
            onDxDescripcionChange = { _, _ -> },
            onRemoveDxRow = {},
            onAddDxRow = {},
            onExamTipoChange = { _, _ -> },
            onExamNombreChange = { _, _ -> },
            onExamResultadoChange = { _, _ -> },
            onExamUnidadChange = { _, _ -> },
            onExamReferenciaChange = { _, _ -> },
            onExamFechaChange = { _, _ -> },
            onRemoveExamRow = {},
            onAddExamRow = {},
            onExamenesObsChange = {},
            onRetry = {},
        )
    }
}

/** A refused save: an exam has a result but no name. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionScreenExamenesInvalidPreview() {
    val uiState = previewUiState(selectedTab = EvolucionTab.EXAMENES).copy(
        examenes = listOf(ExamRow(resultado = "11.2", unidad = "g/dL")),
        fieldErrors = FormErrors(mapOf(EvoField(EvoFieldKind.EXAM_NAME) to EXAM_NAME_REQUIRED_ERROR)),
    )
    HirshTheme {
        NuevaEvolucionScreenContent(
            uiState = uiState,
            sessionDisplayName = "Dr. A. Patel",
            showDiscardDialog = false,
            onClose = {},
            onRequestDiscard = {},
            onDismissDiscardDialog = {},
            onConfirmDiscard = {},
            onSave = {},
            onSelectTab = {},
            onSubjectiveChange = {},
            onObjectiveChange = {},
            onAssessmentChange = {},
            onPlanChange = {},
            onRxChange = {},
            onPaChange = {},
            onFcChange = {},
            onFrChange = {},
            onTempChange = {},
            onSatO2Change = {},
            onFio2Change = {},
            onPronosticoChange = {},
            onResultadoEvolucionChange = {},
            onDxCodigoChange = { _, _ -> },
            onDxDescripcionChange = { _, _ -> },
            onRemoveDxRow = {},
            onAddDxRow = {},
            onExamTipoChange = { _, _ -> },
            onExamNombreChange = { _, _ -> },
            onExamResultadoChange = { _, _ -> },
            onExamUnidadChange = { _, _ -> },
            onExamReferenciaChange = { _, _ -> },
            onExamFechaChange = { _, _ -> },
            onRemoveExamRow = {},
            onAddExamRow = {},
            onExamenesObsChange = {},
            onRetry = {},
        )
    }
}

private fun previewDrug(id: String, name: String, concentration: String, form: String, group: String) =
    Drug(id, name, concentration, form, RouteOfAdministration.PO, group, isPsychotropic = true)

private val previewSertralina = previewDrug("d1", "Sertralina", "50 mg", "Tableta", "Antidepresivos ISRS")
private val previewValproico = previewDrug("d2", "Ácido valproico", "500 mg", "Tableta", "Estabilizadores del ánimo")

/**
 * The prescriptions alone, since they sit below the fold of the full form: one still searching the
 * formulary, a complete one, and one whose drug matches a recorded medication allergy.
 */
@PreviewResponsive
@Composable
private fun NuevaEvolucionPrescriptionsPreview() {
    val rows = listOf(
        RxRow(query = "quet"),
        RxRow(drug = previewSertralina, dose = "50 mg", frequency = "Cada 24 h", route = RouteOfAdministration.PO, duration = "30 dias"),
        RxRow(drug = previewValproico, dose = "500 mg", frequency = "Cada 12 h", route = RouteOfAdministration.PO),
    )
    val allergic = previewPatient.copy(
        allergies = listOf(
            Allergy("a2", AllergyType.FOOD, "Mariscos", severity = null),
            Allergy("a1", AllergyType.MEDICATION, "Acido valproico", Severity.SEVERE),
        ),
    )
    val uiState = previewUiState().copy(
        patient = allergic,
        prescripciones = rows,
        drugSearch = DrugSearch(
            row = 0,
            query = "quet",
            results = listOf(previewDrug("d3", "Quetiapina", "100 mg", "Tableta", "Antipsicóticos atípicos")),
        ),
    )
    HirshTheme {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(24.dp)) {
                PrescriptionRows(
                    rows = uiState.prescripciones,
                    allergies = uiState.rxAllergies,
                    recorded = RecordedAllergies(allergic.allergies),
                    search = uiState.drugSearch,
                    callbacks = PrescriptionCallbacks(),
                )
            }
        }
    }
}

/** Allergies that couldn't be read again, over a drug that matches none of them by name and another being searched. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionPrescriptionsAllergiesPreview() {
    val recorded = listOf(
        Allergy("a1", AllergyType.ENVIRONMENTAL, "Polen", Severity.MILD),
        Allergy("a2", AllergyType.FOOD, "Mariscos", severity = null),
        Allergy("a3", AllergyType.MEDICATION, "Penicilina", Severity.SEVERE, "Urticaria generalizada tras la primera dosis, 2019."),
    )
    HirshTheme {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(24.dp)) {
                PrescriptionRows(
                    rows = listOf(RxRow(drug = previewSertralina, route = RouteOfAdministration.PO), RxRow(query = "quet")),
                    allergies = emptyList(),
                    recorded = RecordedAllergies(recorded, outdated = true),
                    search = null,
                    callbacks = PrescriptionCallbacks(),
                )
            }
        }
    }
}

/** The formulary couldn't be searched. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionDrugSearchFailedPreview() {
    HirshTheme {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(24.dp)) {
                PrescriptionRows(
                    rows = listOf(RxRow(query = "quet")),
                    allergies = emptyList(),
                    recorded = RecordedAllergies(emptyList()),
                    search = DrugSearch(row = 0, query = "quet", results = emptyList(), error = LoadError.UNREACHABLE),
                    callbacks = PrescriptionCallbacks(),
                )
            }
        }
    }
}

/** A refused save: each invalid field says how to fix it. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionScreenInvalidPreview() {
    HirshTheme {
        NuevaEvolucionScreenContent(
            uiState = previewUiState().copy(
                fieldErrors = FormErrors(
                    mapOf(
                        EvoField(EvoFieldKind.SUBJECTIVE) to REQUIRED_TEXT,
                        EvoField(EvoFieldKind.OBJECTIVE) to REQUIRED_TEXT,
                        EvoField(EvoFieldKind.DIAGNOSIS) to DX_REQUIRED_ERROR,
                        EvoField(EvoFieldKind.PROGNOSIS) to REQUIRED_CHOICE,
                        EvoField(EvoFieldKind.RESULT) to REQUIRED_CHOICE,
                    ),
                ),
            ),
            sessionDisplayName = "Dr. A. Patel",
            showDiscardDialog = false,
            onClose = {},
            onRequestDiscard = {},
            onDismissDiscardDialog = {},
            onConfirmDiscard = {},
            onSave = {},
            onSelectTab = {},
            onSubjectiveChange = {},
            onObjectiveChange = {},
            onAssessmentChange = {},
            onPlanChange = {},
            onRxChange = {},
            onPaChange = {},
            onFcChange = {},
            onFrChange = {},
            onTempChange = {},
            onSatO2Change = {},
            onFio2Change = {},
            onPronosticoChange = {},
            onResultadoEvolucionChange = {},
            onDxCodigoChange = { _, _ -> },
            onDxDescripcionChange = { _, _ -> },
            onRemoveDxRow = {},
            onAddDxRow = {},
            onExamTipoChange = { _, _ -> },
            onExamNombreChange = { _, _ -> },
            onExamResultadoChange = { _, _ -> },
            onExamUnidadChange = { _, _ -> },
            onExamReferenciaChange = { _, _ -> },
            onExamFechaChange = { _, _ -> },
            onRemoveExamRow = {},
            onAddExamRow = {},
            onExamenesObsChange = {},
            onRetry = {},
        )
    }
}

/** An unfinished prescription after a refused save; the complete ones stay unmarked. */
@PreviewResponsive
@Composable
private fun NuevaEvolucionPrescriptionsInvalidPreview() {
    val rows = listOf(
        RxRow(query = "quet"),
        RxRow(drug = previewSertralina, dose = "50 mg", frequency = "Cada 24 h", route = RouteOfAdministration.PO, duration = "30 dias"),
        RxRow(drug = previewValproico, dose = "500 mg", frequency = "Cada 12 h", route = RouteOfAdministration.PO),
    )
    val allergic = previewPatient.copy(
        allergies = listOf(
            Allergy("a2", AllergyType.FOOD, "Mariscos", severity = null),
            Allergy("a1", AllergyType.MEDICATION, "Acido valproico", Severity.SEVERE),
        ),
    )
    val uiState = previewUiState().copy(
        patient = allergic,
        prescripciones = rows,
        drugSearch = DrugSearch(
            row = 0,
            query = "quet",
            results = listOf(previewDrug("d3", "Quetiapina", "100 mg", "Tableta", "Antipsicóticos atípicos")),
        ),
    )
    HirshTheme {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(24.dp)) {
                PrescriptionRows(
                    rows = uiState.prescripciones,
                    allergies = uiState.rxAllergies,
                    recorded = RecordedAllergies(allergic.allergies),
                    search = uiState.drugSearch,
                    callbacks = PrescriptionCallbacks(),
                    errors = FormErrors(
                        mapOf(
                            EvoField(EvoFieldKind.RX_DRUG, 0) to RX_DRUG_REQUIRED_ERROR,
                            EvoField(EvoFieldKind.RX_DOSE, 0) to REQUIRED_TEXT,
                            EvoField(EvoFieldKind.RX_FREQUENCY, 0) to REQUIRED_TEXT,
                        ),
                    ),
                )
            }
        }
    }
}
