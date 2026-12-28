package com.cramsan.hirsh.ui.screens.patientedit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.AllergyActions
import com.cramsan.hirsh.ui.components.FormSectionCaption
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.LockedFields
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.ReadOnlyField
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.ScreenHeader
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.components.TwoPanes
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.GuardUnsavedChanges
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.forms.leaveGuard
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissInk2
import org.koin.compose.viewmodel.koinViewModel

private val bloodTypeOptions = listOf("O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-")

@Composable
fun EditPatientScreen(
    patientId: String,
    onSaved: () -> Unit,
    onCancel: () -> Unit,
    leaveGuard: LeaveGuard = leaveGuard(),
    viewModel: EditPatientViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(patientId) {
        viewModel.load(patientId)
    }
    LaunchedEffect(uiState.saved) {
        if (uiState.saved) onSaved()
    }

    GuardUnsavedChanges(leaveGuard, uiState.hasUnsavedChanges, onBack = onCancel)

    EditPatientScreenContent(
        uiState = uiState,
        onCancel = { leaveGuard.leave(onCancel) },
        onFirstNameChange = viewModel::onFirstNameChange,
        onLastNameChange = viewModel::onLastNameChange,
        onSecondLastNameChange = viewModel::onSecondLastNameChange,
        onPhoneChange = viewModel::onPhoneChange,
        onBloodTypeChange = viewModel::onBloodTypeChange,
        onSave = viewModel::save,
        allergyActions = AllergyActions(
            onStartAdd = viewModel::onStartAddAllergy,
            onStartEdit = viewModel::onStartEditAllergy,
            onTypeChange = viewModel::onAllergyTypeChange,
            onDescriptionChange = viewModel::onAllergyDescriptionChange,
            onSeverityChange = viewModel::onAllergySeverityChange,
            onObservationsChange = viewModel::onAllergyObservationsChange,
            onCancelDraft = viewModel::onCancelAllergyDraft,
            onSaveDraft = viewModel::saveAllergyDraft,
            onRequestDelete = viewModel::onRequestDeleteAllergy,
            onConfirmDelete = viewModel::confirmDeleteAllergy,
            onCancelDelete = viewModel::onCancelDeleteAllergy,
        ),
        onRetry = viewModel::retry,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun EditPatientScreenContent(
    uiState: EditPatientUiState,
    onCancel: () -> Unit,
    onFirstNameChange: (String) -> Unit,
    onLastNameChange: (String) -> Unit,
    onSecondLastNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onBloodTypeChange: (String) -> Unit,
    onSave: () -> Unit,
    allergyActions: AllergyActions,
    onRetry: () -> Unit,
) {
    val patient = uiState.patient
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container")) {
        when {
            uiState.isLoading -> ScreenMessage("Cargando...")
            uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = onRetry)
            patient == null -> ScreenMessage("Paciente no encontrado")
            else -> LockedFields(uiState.isSaving) {
                EditPatientForm(
                    uiState = uiState,
                    patientName = patient.fullName,
                    onCancel = onCancel,
                    onFirstNameChange = onFirstNameChange,
                    onLastNameChange = onLastNameChange,
                    onSecondLastNameChange = onSecondLastNameChange,
                    onPhoneChange = onPhoneChange,
                    onBloodTypeChange = onBloodTypeChange,
                    onSave = onSave,
                    allergyActions = allergyActions,
                )
            }
        }
    }
}

@Composable
private fun EditPatientForm(
    uiState: EditPatientUiState,
    patientName: String,
    onCancel: () -> Unit,
    onFirstNameChange: (String) -> Unit,
    onLastNameChange: (String) -> Unit,
    onSecondLastNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onBloodTypeChange: (String) -> Unit,
    onSave: () -> Unit,
    allergyActions: AllergyActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        ScreenHeader(breadcrumb = "PACIENTES ›", title = "Editar paciente · $patientName")

        TwoPanes(
            first = {
                FormSectionCaption("Datos personales")
                FormTextField(
                    value = uiState.firstName,
                    onValueChange = onFirstNameChange,
                    label = { RequiredFieldLabel("Nombres") },
                    error = uiState.fieldErrors[EditField.FIRST_NAME],
                    modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, EditField.FIRST_NAME)
                        .testTag("edit_first_name_field"),
                )
                FormTextField(
                    value = uiState.lastName,
                    onValueChange = onLastNameChange,
                    label = { RequiredFieldLabel("Apellido paterno") },
                    error = uiState.fieldErrors[EditField.LAST_NAME],
                    modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, EditField.LAST_NAME)
                        .testTag("edit_last_name_field"),
                )
                FormTextField(
                    value = uiState.secondLastName,
                    onValueChange = onSecondLastNameChange,
                    label = { Text("Apellido materno", fontSize = 12.sp, color = HissInk2) },
                    error = uiState.fieldErrors[EditField.SECOND_LAST_NAME],
                    modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, EditField.SECOND_LAST_NAME)
                        .testTag("edit_second_last_name_field"),
                )
                // DNI/fecha de nacimiento/sexo are read-only: the real PATCH endpoint doesn't
                // accept identity fields at all (HISS-622, confirmed against the backend source)
                // -- an editable field here would silently fail to save.
                ReadOnlyField("DNI", uiState.documentNumber)
                ReadOnlyField("Fecha de nacimiento", uiState.birthDate)
                ReadOnlyField("Sexo", uiState.sex?.toDisplayLabel().orEmpty())
                FormTextField(
                    value = uiState.phone,
                    onValueChange = onPhoneChange,
                    label = { RequiredFieldLabel("Telefono de contacto") },
                    error = uiState.fieldErrors[EditField.PHONE],
                    modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, EditField.PHONE)
                        .testTag("edit_phone_field"),
                )
            },
            second = {
                FormSectionCaption("Datos medicos")
                SelectField(
                    label = { Text("Grupo sanguineo", fontSize = 12.sp, color = HissInk2) },
                    options = bloodTypeOptions,
                    selected = uiState.bloodType,
                    onSelect = onBloodTypeChange,
                    testTag = "edit_blood_type_field",
                )
                AllergySection(uiState = uiState, actions = allergyActions)
            },
        )

        FormErrorSummary(uiState.fieldErrors, uiState.error)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SecondaryButton(
                text = "Cancelar",
                onClick = onCancel,
                enabled = !uiState.isSaving,
                modifier = Modifier.testTag("edit_cancel_button"),
            )
            PrimaryButton(
                text = "Guardar cambios",
                onClick = onSave,
                enabled = !uiState.isSaving,
                modifier = Modifier.padding(start = 10.dp).testTag("edit_save_button"),
            )
        }
    }
}
