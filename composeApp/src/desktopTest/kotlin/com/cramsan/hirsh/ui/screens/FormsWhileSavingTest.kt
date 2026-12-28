package com.cramsan.hirsh.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Drug
import com.cramsan.hirsh.model.Evolucion
import com.cramsan.hirsh.model.EvolucionResultado
import com.cramsan.hirsh.model.HcSectionKey
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.Icd10Code
import com.cramsan.hirsh.model.Pronostico
import com.cramsan.hirsh.model.ScaleDefinition
import com.cramsan.hirsh.model.ScaleOption
import com.cramsan.hirsh.model.ScaleQuestion
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.model.Vitals
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.ui.components.AllergyActions
import com.cramsan.hirsh.ui.screens.admision.AdmisionScreenContent
import com.cramsan.hirsh.ui.screens.admision.AdmisionUiState
import com.cramsan.hirsh.ui.screens.discharge.DischargeScreenContent
import com.cramsan.hirsh.ui.screens.discharge.DischargeUiState
import com.cramsan.hirsh.ui.screens.evolucionnew.NuevaEvolucionScreenContent
import com.cramsan.hirsh.ui.screens.evolucionnew.NuevaEvolucionUiState
import com.cramsan.hirsh.ui.screens.historiaclinica.HistoriaClinicaScreenContent
import com.cramsan.hirsh.ui.screens.historiaclinica.HistoriaClinicaUiState
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientScreenContent
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientUiState
import com.cramsan.hirsh.ui.screens.evolucionnew.RxRow
import com.cramsan.hirsh.ui.screens.patientregister.RegisterPatientScreenContent
import com.cramsan.hirsh.ui.screens.patientregister.RegisterPatientUiState
import com.cramsan.hirsh.ui.screens.scaleapply.ApplyScaleScreenContent
import com.cramsan.hirsh.ui.screens.scaleapply.ApplyScaleUiState
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.test.Test
import kotlin.time.Instant

/**
 * These forms close once saved, taking along whatever was typed or changed after pressing save. So
 * they take no changes until the save ends.
 */
@OptIn(ExperimentalTestApi::class)
class FormsWhileSavingTest {

    private val patient = InMemoryPatientRepository().patients.value.first()
    private val stay = Hospitalizacion(
        id = "h1",
        patientId = patient.id,
        currentService = ServiceRef("svc", "Psiquiatria"),
        currentBed = null,
        attendingPhysician = UserRef("usr", "Anita Patel"),
        startDate = Instant.parse("2026-03-01T09:00:00Z"),
        endDate = null,
        admissionReason = null,
        status = EpisodeStatus.ACTIVE,
    )

    /** Checks both ways, or a field that never takes typing would pass. */
    private fun assertLockedWhileSaving(field: String, form: @Composable (isSaving: Boolean) -> Unit) {
        listOf(
            false to SemanticsMatcher.keyIsDefined(SemanticsActions.SetText),
            true to SemanticsMatcher.keyNotDefined(SemanticsActions.SetText),
        ).forEach { (isSaving, expected) ->
            runDesktopComposeUiTest(width = 1280, height = 800) {
                setContent { HirshTheme { form(isSaving) } }
                onNodeWithTag(field).assert(expected)
            }
        }
    }

    /** As [assertLockedWhileSaving], for buttons that change the form. */
    private fun assertDisabledWhileSaving(vararg buttons: String, form: @Composable (isSaving: Boolean) -> Unit) {
        listOf(false, true).forEach { isSaving ->
            runDesktopComposeUiTest(width = 1280, height = 800) {
                setContent { HirshTheme { form(isSaving) } }
                buttons.forEach { if (isSaving) onNodeWithTag(it).assertIsNotEnabled() else onNodeWithTag(it).assertIsEnabled() }
            }
        }
    }

    private val allergyActions = AllergyActions(
        onStartAdd = {}, onStartEdit = {}, onTypeChange = {}, onDescriptionChange = {}, onSeverityChange = {},
        onObservationsChange = {}, onCancelDraft = {}, onSaveDraft = {}, onRequestDelete = {}, onConfirmDelete = {},
        onCancelDelete = {},
    )

    @Test
    fun `an admission takes no typing while it is saved`() = assertLockedWhileSaving("admision_motivo_field") { isSaving ->
        AdmisionScreenContent(
            uiState = AdmisionUiState(isLoading = false, patient = patient, isSaving = isSaving),
            onCancel = {}, onServicioChange = {}, onCamaChange = {}, onMedicoResponsableChange = {}, onMotivoChange = {},
            onRegister = {}, onAddServices = null, onAddBeds = null, onAddPhysicians = null,
        )
    }

    @Test
    fun `a discharge takes no typing while it is saved`() = assertLockedWhileSaving("discharge_follow_up_field") { DischargeForm(it) }

    @Test
    fun `a discharge keeps its diagnosis while it is saved`() = assertDisabledWhileSaving("discharge_diagnosis_clear_button") { DischargeForm(it) }

    @Composable
    private fun DischargeForm(isSaving: Boolean) {
        DischargeScreenContent(
            uiState = DischargeUiState(
                isLoading = false, patient = patient, hospitalizacion = stay, isSaving = isSaving,
                diagnosis = Icd10Code("F32", "Episodio depresivo"),
            ),
            onCancel = {}, onTypeChange = {}, onConditionChange = {}, onDiagnosisQueryChange = {}, onRetryDiagnosisSearch = {},
            onDiagnosisSelected = {}, onDiagnosisCleared = {}, onNextAppointmentDateChange = {}, onFollowUpPlanChange = {}, onDischarge = {}, onRetry = {},
        )
    }

    @Test
    fun `a patient takes no typing while they are saved`() = assertLockedWhileSaving("edit_phone_field") { isSaving ->
        EditPatientScreenContent(
            uiState = EditPatientUiState(isLoading = false, patient = patient, isSaving = isSaving),
            onCancel = {}, onFirstNameChange = {}, onLastNameChange = {}, onSecondLastNameChange = {}, onPhoneChange = {},
            onBloodTypeChange = {}, onSave = {}, onRetry = {},
            allergyActions = allergyActions,
        )
    }

    @Test
    fun `a new note takes no typing while it is saved`() = assertLockedWhileSaving("evo_new_subjective_field") { NoteForm(it) }

    @Test
    fun `a new note keeps its rows and drugs while it is saved`() = assertDisabledWhileSaving(
        "evo_new_dx_add_button", "evo_new_dx_remove_0", "evo_new_rx_remove_0", "evo_new_rx_drug_clear_0",
    ) { NoteForm(it) }

    @Composable
    private fun NoteForm(isSaving: Boolean) {
        val drug = Drug("d1", "Sertralina", "50 mg", "Tableta", route = null, therapeuticGroup = null, isPsychotropic = true)
        NuevaEvolucionScreenContent(
            uiState = NuevaEvolucionUiState(
                isLoading = false, patient = patient, hospitalizacion = stay, isSaving = isSaving,
                prescripciones = listOf(RxRow(drug = drug)),
            ),
            sessionDisplayName = "Dr. A. Patel", showDiscardDialog = false,
            onClose = {}, onRequestDiscard = {}, onDismissDiscardDialog = {}, onConfirmDiscard = {}, onSave = {}, onSelectTab = {},
            onSubjectiveChange = {}, onObjectiveChange = {}, onAssessmentChange = {}, onPlanChange = {}, onRxChange = {},
            onPaChange = {}, onFcChange = {}, onFrChange = {}, onTempChange = {}, onSatO2Change = {}, onFio2Change = {},
            onPronosticoChange = {}, onResultadoEvolucionChange = {}, onDxCodigoChange = { _, _ -> },
            onDxDescripcionChange = { _, _ -> }, onRemoveDxRow = {}, onAddDxRow = {}, onExamTipoChange = { _, _ -> },
            onExamNombreChange = { _, _ -> }, onExamResultadoChange = { _, _ -> }, onExamUnidadChange = { _, _ -> },
            onExamReferenciaChange = { _, _ -> }, onExamFechaChange = { _, _ -> }, onRemoveExamRow = {}, onAddExamRow = {},
            onExamenesObsChange = {}, onRetry = {},
        )
    }

    @Test
    fun `a new patient takes no typing while they are saved`() = assertLockedWhileSaving("register_phone_field") { isSaving ->
        RegisterPatientScreenContent(
            uiState = RegisterPatientUiState(isSaving = isSaving),
            onCancel = {}, onViewExistingPatient = {}, onMedicalRecordNumberChange = {}, onFirstNameChange = {},
            onLastNameChange = {}, onSecondLastNameChange = {}, onNationalIdChange = {}, onDateOfBirthChange = {},
            onPhoneChange = {}, onSexChange = {}, onCheckDuplicate = {}, onBloodTypeChange = {},
            allergyActions = allergyActions, onRegister = {}, onRetryAllergies = {}, onGoToRecord = {},
        )
    }

    /** Signing closes the Historia Clinica for good, so what is typed meanwhile could never be saved. */
    @Test
    fun `a historia clinica takes no typing while it is signed`() = assertLockedWhileSaving("hc_field_edad") { HistoriaClinicaForm(it) }

    @Test
    fun `a historia clinica can't be saved while it is signed`() = assertDisabledWhileSaving("hc_save_section_button") { HistoriaClinicaForm(it) }

    @Test
    fun `the reasons of a historia clinica can't be ticked while it is signed`() =
        assertDisabledWhileSaving("hc_motivo_option_psicosis") { HistoriaClinicaForm(it, HcSectionKey.MOTIVO_INGRESO) }

    @Composable
    private fun HistoriaClinicaForm(isSigning: Boolean, section: HcSectionKey = HcSectionKey.FILIACION) {
        HistoriaClinicaScreenContent(
            uiState = HistoriaClinicaUiState(
                isLoading = false, patient = patient, hospitalizacion = stay, isSigning = isSigning, activeSection = section,
            ),
            onClose = {}, onOpenPrintPreview = {}, onClosePrintPreview = {}, onSelectSection = {},
            onMotivoOptionChange = { _, _ -> }, onMotivoOtrosDetalleChange = {}, onFieldChange = { _, _ -> },
            onSave = {}, onSign = {}, onRetry = {},
        )
    }

    @Test
    fun `a scale takes no typing while it is saved`() = assertLockedWhileSaving("scale_observations_field") { ScaleForm(it) }

    @Test
    fun `a scale keeps its answers while it is saved`() = assertDisabledWhileSaving("scale_option_q1_1") { ScaleForm(it) }

    @Composable
    private fun ScaleForm(isSaving: Boolean) {
        ApplyScaleScreenContent(
            uiState = ApplyScaleUiState(
                isLoading = false, patient = patient, hospitalizacion = stay, isSaving = isSaving,
                evolucion = Evolucion(
                    id = "e1", fecha = "", hora = "", medico = "", vitals = Vitals("", "", "", "", "", ""), diagnosticos = emptyList(),
                    subjective = "", objective = "", assessment = "", plan = "", rx = "", pronostico = Pronostico.FAVORABLE,
                    resultado = EvolucionResultado.FAVORABLE, examenes = emptyList(), examenesObs = "",
                ),
                scale = ScaleDefinition(
                    id = "s", code = "S", name = "S", stem = null, instructions = null,
                    questions = listOf(ScaleQuestion("q1", "Pregunta", listOf(ScaleOption(1, "Si")))),
                ),
            ),
            onClose = {}, onRetry = {}, onSelectScale = {}, onChangeScale = {}, onAnswer = { _, _ -> }, onObservationsChange = {},
            onSave = {}, onConfirmSave = {}, onDismissAlertConfirmation = {},
        )
    }
}
