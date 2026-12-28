package com.cramsan.hirsh.ui.screens.discharge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.DischargeCondition
import com.cramsan.hirsh.model.DischargeType
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.Icd10Code
import com.cramsan.hirsh.model.serviceName
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FormSectionCaption
import com.cramsan.hirsh.ui.components.FormTextArea
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.LockedFields
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.ScreenHeader
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.components.TwoPanes
import com.cramsan.hirsh.ui.components.fieldShape
import com.cramsan.hirsh.ui.components.fieldsLocked
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.GuardUnsavedChanges
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.forms.leaveGuard
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissRadiusDefault
import com.cramsan.hirsh.ui.theme.HissWarn
import com.cramsan.hirsh.ui.theme.HissWarnWash
import org.koin.compose.viewmodel.koinViewModel

private val typeOptions = DischargeType.entries
private val conditionOptions = DischargeCondition.entries

@Composable
fun DischargeScreen(
    patientId: String,
    hospId: String,
    onDischarged: () -> Unit,
    onCancel: () -> Unit,
    leaveGuard: LeaveGuard = leaveGuard(),
    viewModel: DischargeViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(patientId, hospId) {
        viewModel.load(patientId, hospId)
    }
    LaunchedEffect(uiState.discharged) {
        if (uiState.discharged) onDischarged()
    }

    GuardUnsavedChanges(leaveGuard, uiState.hasUnsavedChanges, onBack = onCancel)

    DischargeScreenContent(
        uiState = uiState,
        onCancel = { leaveGuard.leave(onCancel) },
        onTypeChange = viewModel::onTypeChange,
        onConditionChange = viewModel::onConditionChange,
        onDiagnosisQueryChange = viewModel::onDiagnosisQueryChange,
        onRetryDiagnosisSearch = viewModel::retryDiagnosisSearch,
        onDiagnosisSelected = viewModel::onDiagnosisSelected,
        onDiagnosisCleared = viewModel::onDiagnosisCleared,
        onNextAppointmentDateChange = viewModel::onNextAppointmentDateChange,
        onFollowUpPlanChange = viewModel::onFollowUpPlanChange,
        onDischarge = viewModel::discharge,
        onRetry = viewModel::retry,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun DischargeScreenContent(
    uiState: DischargeUiState,
    onCancel: () -> Unit,
    onTypeChange: (DischargeType) -> Unit,
    onConditionChange: (DischargeCondition) -> Unit,
    onDiagnosisQueryChange: (String) -> Unit,
    onRetryDiagnosisSearch: () -> Unit,
    onDiagnosisSelected: (Icd10Code) -> Unit,
    onDiagnosisCleared: () -> Unit,
    onNextAppointmentDateChange: (String) -> Unit,
    onFollowUpPlanChange: (String) -> Unit,
    onDischarge: () -> Unit,
    onRetry: () -> Unit,
) {
    val patient = uiState.patient
    val hospitalizacion = uiState.hospitalizacion
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container")) {
        when {
            uiState.isLoading -> ScreenMessage("Cargando...")
            uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = onRetry)
            patient == null -> ScreenMessage("Paciente no encontrado")
            hospitalizacion == null ->
                ScreenMessage("Hospitalizacion no encontrada")
            hospitalizacion.status != EpisodeStatus.ACTIVE ->
                ScreenMessage("Esta hospitalizacion ya no esta activa.")
            else -> LockedFields(uiState.isSaving) {
                DischargeForm(
                    uiState = uiState,
                    title = "Alta · ${hospitalizacion.serviceName} · ${patient.fullName}",
                    onCancel = onCancel,
                    onTypeChange = onTypeChange,
                    onConditionChange = onConditionChange,
                    onDiagnosisQueryChange = onDiagnosisQueryChange,
                    onRetryDiagnosisSearch = onRetryDiagnosisSearch,
                    onDiagnosisSelected = onDiagnosisSelected,
                    onDiagnosisCleared = onDiagnosisCleared,
                    onNextAppointmentDateChange = onNextAppointmentDateChange,
                    onFollowUpPlanChange = onFollowUpPlanChange,
                    onDischarge = onDischarge,
                )
            }
        }
    }
}

@Composable
private fun DischargeForm(
    uiState: DischargeUiState,
    title: String,
    onCancel: () -> Unit,
    onTypeChange: (DischargeType) -> Unit,
    onConditionChange: (DischargeCondition) -> Unit,
    onDiagnosisQueryChange: (String) -> Unit,
    onRetryDiagnosisSearch: () -> Unit,
    onDiagnosisSelected: (Icd10Code) -> Unit,
    onDiagnosisCleared: () -> Unit,
    onNextAppointmentDateChange: (String) -> Unit,
    onFollowUpPlanChange: (String) -> Unit,
    onDischarge: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        ScreenHeader(breadcrumb = "PACIENTES › HOSPITALIZACIONES ›", title = title)

        if (uiState.unsignedNotes.isNotEmpty()) {
            UnsignedNotesNotice(uiState.unsignedNotes)
        }

        TwoPanes(
            first = {
                FormSectionCaption("Datos del alta")
                SelectField(
                    label = { RequiredFieldLabel("Tipo de alta") },
                    options = typeOptions.map { it.toDisplayLabel() },
                    selected = uiState.type?.toDisplayLabel().orEmpty(),
                    onSelect = { label -> typeOptions.firstOrNull { it.toDisplayLabel() == label }?.let(onTypeChange) },
                    testTag = "discharge_type_field",
                    error = uiState.fieldErrors[DischargeField.TYPE],
                    modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, DischargeField.TYPE),
                )
                SelectField(
                    label = { RequiredFieldLabel("Condicion al alta") },
                    options = conditionOptions.map { it.toDisplayLabel() },
                    selected = uiState.condition?.toDisplayLabel().orEmpty(),
                    onSelect = { label ->
                        conditionOptions.firstOrNull { it.toDisplayLabel() == label }?.let(onConditionChange)
                    },
                    testTag = "discharge_condition_field",
                    error = uiState.fieldErrors[DischargeField.CONDITION],
                    modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, DischargeField.CONDITION),
                )
                DiagnosisPicker(
                    query = uiState.diagnosisQuery,
                    results = uiState.diagnosisResults,
                    resultsQuery = uiState.diagnosisResultsQuery,
                    searchError = uiState.diagnosisSearchError,
                    selected = uiState.diagnosis,
                    error = uiState.fieldErrors[DischargeField.DIAGNOSIS],
                    modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, DischargeField.DIAGNOSIS),
                    onQueryChange = onDiagnosisQueryChange,
                    onRetrySearch = onRetryDiagnosisSearch,
                    onSelected = onDiagnosisSelected,
                    onCleared = onDiagnosisCleared,
                )
            },
            second = {
                FormSectionCaption("Seguimiento")
                FormTextField(
                    value = uiState.nextAppointmentDate,
                    onValueChange = onNextAppointmentDateChange,
                    label = { Text("Proxima cita", fontSize = 12.sp) },
                    placeholder = "dd/mm/aaaa",
                    error = uiState.fieldErrors[DischargeField.NEXT_APPOINTMENT],
                    modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, DischargeField.NEXT_APPOINTMENT)
                        .testTag("discharge_next_appointment_field"),
                )
                FormTextArea(
                    value = uiState.followUpPlan,
                    onValueChange = onFollowUpPlanChange,
                    label = { Text("Plan de seguimiento", fontSize = 12.sp) },
                    placeholder = "Ej: Control ambulatorio en 15 dias",
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("discharge_follow_up_field"),
                )
            },
        )

        FormErrorSummary(uiState.fieldErrors, uiState.error)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SecondaryButton(
                text = "Cancelar",
                onClick = onCancel,
                enabled = !uiState.isSaving,
                modifier = Modifier.testTag("discharge_cancel_button"),
            )
            PrimaryButton(
                text = "Dar de alta",
                onClick = onDischarge,
                enabled = !uiState.isSaving && uiState.unsignedNotes.isEmpty(),
                modifier = Modifier.padding(start = 10.dp).testTag("discharge_submit_button"),
            )
        }
    }
}

@Composable
private fun UnsignedNotesNotice(notes: List<String>) {
    Surface(
        shape = RoundedCornerShape(HissRadiusDefault),
        color = HissWarnWash,
        border = BorderStroke(1.dp, HissWarn),
        modifier = Modifier.fillMaxWidth().testTag("discharge_unsigned_notes"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(UNSIGNED_NOTES_ERROR, color = HissWarn, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            notes.forEach { Text("· $it", color = HissInk, fontSize = 13.sp) }
        }
    }
}

/**
 * Typeahead over the ICD-10 catalog: results render inline below the field rather than in a popup,
 * so each one is a plain tagged row an e2e test can click (`discharge_diagnosis_option_<index>`).
 * Once a code is picked it replaces the field until cleared, so only catalogued codes are sent.
 */
@Composable
private fun DiagnosisPicker(
    query: String,
    results: List<Icd10Code>,
    resultsQuery: String?,
    searchError: LoadError?,
    selected: Icd10Code?,
    error: String?,
    modifier: Modifier,
    onQueryChange: (String) -> Unit,
    onRetrySearch: () -> Unit,
    onSelected: (Icd10Code) -> Unit,
    onCleared: () -> Unit,
) {
    if (selected != null) {
        Surface(
            shape = fieldShape,
            border = BorderStroke(1.dp, HissFaint),
            modifier = Modifier.fillMaxWidth().testTag("discharge_diagnosis_selected"),
        ) {
            // Stacked rather than side by side: a long CIE-10 description beside the button
            // leaves the text a few characters wide at phone width.
            Column(modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp)) {
                RequiredFieldLabel("Diagnostico de alta (CIE-10)")
                Text(
                    "${selected.code} · ${selected.description}",
                    fontSize = FieldFontSize,
                    modifier = Modifier.padding(end = 10.dp),
                )
                TextButton(
                    onClick = onCleared,
                    enabled = !fieldsLocked,
                    modifier = Modifier.align(Alignment.End).testTag("discharge_diagnosis_clear_button"),
                ) {
                    Text("Cambiar", fontSize = FieldFontSize)
                }
            }
        }
        return
    }
    Column(modifier = modifier) {
        FormTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { RequiredFieldLabel("Diagnostico de alta (CIE-10)") },
            placeholder = "Buscar por codigo o descripcion",
            error = error,
            modifier = Modifier.fillMaxWidth().testTag("discharge_diagnosis_field"),
        )
        if (results.isNotEmpty()) {
            Surface(
                shape = fieldShape,
                border = BorderStroke(1.dp, HissFaint),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Column {
                    results.forEachIndexed { index, code ->
                        if (index > 0) HorizontalDivider(color = HissFaint)
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !fieldsLocked) { onSelected(code) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("discharge_diagnosis_option_$index"),
                        ) {
                            Text(
                                code.code,
                                fontFamily = FontFamily.Monospace,
                                fontSize = FieldFontSize,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            Text(code.description, fontSize = FieldFontSize)
                        }
                    }
                }
            }
        } else if (searchError != null && resultsQuery == query.trim()) {
            LoadErrorMessage(searchError, onRetrySearch, Modifier.padding(top = 4.dp))
        } else if (query.trim().length >= MIN_QUERY_LENGTH && resultsQuery == query.trim()) {
            Text(
                "Sin resultados en el catalogo CIE-10",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = HissInk2,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
