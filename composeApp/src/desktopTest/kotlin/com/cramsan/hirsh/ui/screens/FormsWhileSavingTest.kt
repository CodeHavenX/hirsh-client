package com.cramsan.hirsh.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.ui.components.AllergyActions
import com.cramsan.hirsh.ui.screens.admision.AdmisionScreenContent
import com.cramsan.hirsh.ui.screens.admision.AdmisionUiState
import com.cramsan.hirsh.ui.screens.discharge.DischargeScreenContent
import com.cramsan.hirsh.ui.screens.discharge.DischargeUiState
import com.cramsan.hirsh.ui.screens.evolucionnew.NuevaEvolucionScreenContent
import com.cramsan.hirsh.ui.screens.evolucionnew.NuevaEvolucionUiState
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientScreenContent
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientUiState
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.test.Test
import kotlin.time.Instant

/**
 * These forms close once saved, taking along whatever was typed after pressing save. So they take
 * no typing until the save ends.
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

    @Test
    fun `an admission takes no typing while it is saved`() = assertLockedWhileSaving("admision_motivo_field") { isSaving ->
        AdmisionScreenContent(
            uiState = AdmisionUiState(isLoading = false, patient = patient, isSaving = isSaving),
            onCancel = {}, onServicioChange = {}, onCamaChange = {}, onMedicoResponsableChange = {}, onMotivoChange = {},
            onRegister = {}, onAddServices = null, onAddBeds = null, onAddPhysicians = null,
        )
    }

    @Test
    fun `a discharge takes no typing while it is saved`() = assertLockedWhileSaving("discharge_follow_up_field") { isSaving ->
        DischargeScreenContent(
            uiState = DischargeUiState(isLoading = false, patient = patient, hospitalizacion = stay, isSaving = isSaving),
            onCancel = {}, onTypeChange = {}, onConditionChange = {}, onDiagnosisQueryChange = {}, onDiagnosisSelected = {},
            onDiagnosisCleared = {}, onNextAppointmentDateChange = {}, onFollowUpPlanChange = {}, onDischarge = {}, onRetry = {},
        )
    }

    @Test
    fun `a patient takes no typing while they are saved`() = assertLockedWhileSaving("edit_phone_field") { isSaving ->
        EditPatientScreenContent(
            uiState = EditPatientUiState(isLoading = false, patient = patient, isSaving = isSaving),
            onCancel = {}, onFirstNameChange = {}, onLastNameChange = {}, onSecondLastNameChange = {}, onPhoneChange = {},
            onBloodTypeChange = {}, onSave = {}, onRetry = {},
            allergyActions = AllergyActions(
                onStartAdd = {}, onStartEdit = {}, onTypeChange = {}, onDescriptionChange = {}, onSeverityChange = {},
                onObservationsChange = {}, onCancelDraft = {}, onSaveDraft = {}, onRequestDelete = {}, onConfirmDelete = {},
                onCancelDelete = {},
            ),
        )
    }

    @Test
    fun `a new note takes no typing while it is saved`() = assertLockedWhileSaving("evo_new_subjective_field") { isSaving ->
        NuevaEvolucionScreenContent(
            uiState = NuevaEvolucionUiState(isLoading = false, patient = patient, hospitalizacion = stay, isSaving = isSaving),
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
}
