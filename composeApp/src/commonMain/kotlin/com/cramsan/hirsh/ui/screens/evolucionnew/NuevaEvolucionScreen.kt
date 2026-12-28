package com.cramsan.hirsh.ui.screens.evolucionnew

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.EpisodeStatus
import com.cramsan.hirsh.model.EvolucionResultado
import com.cramsan.hirsh.model.Pronostico
import com.cramsan.hirsh.model.serviceName
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.model.VitalSign
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.components.BadgeTone
import com.cramsan.hirsh.ui.components.Chip
import com.cramsan.hirsh.ui.components.EncounterTopBar
import com.cramsan.hirsh.ui.components.EvoTab
import com.cramsan.hirsh.ui.components.FieldLabel
import com.cramsan.hirsh.ui.components.FormSectionCaption
import com.cramsan.hirsh.ui.components.FormTextArea
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.LockedFields
import com.cramsan.hirsh.ui.components.NARROW_LAYOUT_WIDTH
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.components.StatusBadge
import com.cramsan.hirsh.ui.components.TwoPanes
import com.cramsan.hirsh.ui.components.fieldShape
import com.cramsan.hirsh.ui.components.fieldsLocked
import com.cramsan.hirsh.ui.components.instantDialogProperties
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.GuardUnsavedChanges
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.forms.leaveGuard
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissWarn
import hirsh_client.composeapp.generated.resources.Res
import hirsh_client.composeapp.generated.resources.close
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private val examTipoOptions = listOf("Laboratorio", "Imagenologia", "Otro")

@Composable
fun NuevaEvolucionScreen(
    patientId: String,
    hospId: String,
    onClose: () -> Unit,
    onDiscarded: () -> Unit,
    onSaved: (evoId: String) -> Unit,
    leaveGuard: LeaveGuard = leaveGuard(),
    viewModel: NuevaEvolucionViewModel = koinViewModel(),
    sessionRepository: SessionRepository = koinInject(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val session by sessionRepository.session.collectAsState()
    var showDiscardDialog by remember { mutableStateOf(false) }

    LaunchedEffect(patientId, hospId) {
        viewModel.load(patientId, hospId)
    }
    LaunchedEffect(uiState.createdEvolucionId) {
        uiState.createdEvolucionId?.let(onSaved)
    }

    GuardUnsavedChanges(leaveGuard, uiState.hasUnsavedChanges, onBack = onClose)

    NuevaEvolucionScreenContent(
        uiState = uiState,
        sessionDisplayName = session?.displayName.orEmpty(),
        showDiscardDialog = showDiscardDialog,
        onClose = { leaveGuard.leave(onClose) },
        onRequestDiscard = { showDiscardDialog = true },
        onDismissDiscardDialog = { showDiscardDialog = false },
        onConfirmDiscard = {
            showDiscardDialog = false
            onDiscarded()
        },
        onSave = viewModel::save,
        onSelectTab = viewModel::selectTab,
        onSubjectiveChange = viewModel::onSubjectiveChange,
        onObjectiveChange = viewModel::onObjectiveChange,
        onAssessmentChange = viewModel::onAssessmentChange,
        onPlanChange = viewModel::onPlanChange,
        onRxChange = viewModel::onRxChange,
        onPaChange = viewModel::onPaChange,
        onFcChange = viewModel::onFcChange,
        onFrChange = viewModel::onFrChange,
        onTempChange = viewModel::onTempChange,
        onSatO2Change = viewModel::onSatO2Change,
        onFio2Change = viewModel::onFio2Change,
        onPronosticoChange = viewModel::onPronosticoChange,
        onResultadoEvolucionChange = viewModel::onResultadoEvolucionChange,
        onDxCodigoChange = viewModel::onDxCodigoChange,
        onDxDescripcionChange = viewModel::onDxDescripcionChange,
        onRemoveDxRow = viewModel::removeDxRow,
        onAddDxRow = viewModel::addDxRow,
        onExamTipoChange = viewModel::onExamTipoChange,
        onExamNombreChange = viewModel::onExamNombreChange,
        onExamResultadoChange = viewModel::onExamResultadoChange,
        onExamUnidadChange = viewModel::onExamUnidadChange,
        onExamReferenciaChange = viewModel::onExamReferenciaChange,
        onExamFechaChange = viewModel::onExamFechaChange,
        onRemoveExamRow = viewModel::removeExamRow,
        onAddExamRow = viewModel::addExamRow,
        onExamenesObsChange = viewModel::onExamenesObsChange,
        onRetry = viewModel::retry,
        prescriptionCallbacks = PrescriptionCallbacks(
            onAdd = viewModel::addRxRow,
            onRemove = viewModel::removeRxRow,
            onQueryChange = viewModel::onRxQueryChange,
            onRetrySearch = viewModel::retryDrugSearch,
            onDrugSelected = viewModel::onRxDrugSelected,
            onDrugCleared = viewModel::onRxDrugCleared,
            onDoseChange = viewModel::onRxDoseChange,
            onFrequencyChange = viewModel::onRxFrequencyChange,
            onRouteChange = viewModel::onRxRouteChange,
            onDurationChange = viewModel::onRxDurationChange,
            onInstructionsChange = viewModel::onRxInstructionsChange,
        ),
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
@Suppress("LongParameterList")
internal fun NuevaEvolucionScreenContent(
    uiState: NuevaEvolucionUiState,
    sessionDisplayName: String,
    showDiscardDialog: Boolean,
    onClose: () -> Unit,
    onRequestDiscard: () -> Unit,
    onDismissDiscardDialog: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onSave: () -> Unit,
    onSelectTab: (EvolucionTab) -> Unit,
    onSubjectiveChange: (String) -> Unit,
    onObjectiveChange: (String) -> Unit,
    onAssessmentChange: (String) -> Unit,
    onPlanChange: (String) -> Unit,
    onRxChange: (String) -> Unit,
    onPaChange: (String) -> Unit,
    onFcChange: (String) -> Unit,
    onFrChange: (String) -> Unit,
    onTempChange: (String) -> Unit,
    onSatO2Change: (String) -> Unit,
    onFio2Change: (String) -> Unit,
    onPronosticoChange: (String) -> Unit,
    onResultadoEvolucionChange: (String) -> Unit,
    onDxCodigoChange: (Int, String) -> Unit,
    onDxDescripcionChange: (Int, String) -> Unit,
    onRemoveDxRow: (Int) -> Unit,
    onAddDxRow: () -> Unit,
    onExamTipoChange: (Int, String) -> Unit,
    onExamNombreChange: (Int, String) -> Unit,
    onExamResultadoChange: (Int, String) -> Unit,
    onExamUnidadChange: (Int, String) -> Unit,
    onExamReferenciaChange: (Int, String) -> Unit,
    onExamFechaChange: (Int, String) -> Unit,
    onRemoveExamRow: (Int) -> Unit,
    onAddExamRow: () -> Unit,
    onExamenesObsChange: (String) -> Unit,
    onRetry: () -> Unit,
    prescriptionCallbacks: PrescriptionCallbacks = PrescriptionCallbacks(),
) {
    val patient = uiState.patient
    val hospitalizacion = uiState.hospitalizacion
    val title = "Nueva evolucion · ${patient?.fullName.orEmpty()} ${patient?.medicalRecordNumber.orEmpty()}"

    Column(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> ScreenMessage("Cargando...", modifier = Modifier.padding(24.dp))
            uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = onRetry, modifier = Modifier.padding(24.dp))
            patient == null -> ScreenMessage("Paciente no encontrado", modifier = Modifier.padding(24.dp))
            hospitalizacion == null -> ScreenMessage("Hospitalizacion no encontrada", modifier = Modifier.padding(24.dp))
            // Discharged by someone else since the stay was opened.
            hospitalizacion.status != EpisodeStatus.ACTIVE -> {
                EncounterTopBar(title = title, onClose = onClose)
                ScreenMessage("Esta hospitalizacion ya no esta activa.", modifier = Modifier.padding(24.dp))
            }
            else -> {
                EncounterTopBar(
                    title = title,
                    onClose = onClose,
                    meta = {
                        Chip("${uiState.openedFecha} · ${uiState.openedHora}")
                        Chip(hospitalizacion.serviceName)
                        Chip(sessionDisplayName)
                        StatusBadge(text = "En progreso", tone = BadgeTone.Progress)
                    },
                    actions = {
                        SecondaryButton(
                            text = "Descartar",
                            onClick = onRequestDiscard,
                            enabled = !uiState.isSaving,
                            modifier = Modifier.testTag("evo_new_discard_button"),
                            color = HissWarn,
                        )
                        PrimaryButton(
                            text = "Guardar evolucion",
                            onClick = onSave,
                            enabled = !uiState.isSaving,
                            modifier = Modifier.testTag("evo_new_save_button"),
                        )
                    },
                )
                EvoTabBar(
                    selectedTab = uiState.selectedTab,
                    examCount = uiState.examenes.count { it.nombre.isNotBlank() },
                    onSelectTab = onSelectTab,
                )
                FormErrorSummary(
                    uiState.fieldErrors,
                    uiState.error,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container")) {
                    LockedFields(uiState.isSaving) {
                        when (uiState.selectedTab) {
                            EvolucionTab.EVOLUCION -> EvolucionPanel(
                                uiState = uiState,
                                onSubjectiveChange = onSubjectiveChange,
                                onObjectiveChange = onObjectiveChange,
                                onAssessmentChange = onAssessmentChange,
                                onPlanChange = onPlanChange,
                                onRxChange = onRxChange,
                                onPaChange = onPaChange,
                                onFcChange = onFcChange,
                                onFrChange = onFrChange,
                                onTempChange = onTempChange,
                                onSatO2Change = onSatO2Change,
                                onFio2Change = onFio2Change,
                                onDxCodigoChange = onDxCodigoChange,
                                onDxDescripcionChange = onDxDescripcionChange,
                                onRemoveDxRow = onRemoveDxRow,
                                onAddDxRow = onAddDxRow,
                                onPronosticoChange = onPronosticoChange,
                                onResultadoEvolucionChange = onResultadoEvolucionChange,
                                prescriptionCallbacks = prescriptionCallbacks,
                            )
                            EvolucionTab.EXAMENES -> ExamenesPanel(
                                uiState = uiState,
                                onExamTipoChange = onExamTipoChange,
                                onExamNombreChange = onExamNombreChange,
                                onExamResultadoChange = onExamResultadoChange,
                                onExamUnidadChange = onExamUnidadChange,
                                onExamReferenciaChange = onExamReferenciaChange,
                                onExamFechaChange = onExamFechaChange,
                                onRemoveExamRow = onRemoveExamRow,
                                onAddExamRow = onAddExamRow,
                                onExamenesObsChange = onExamenesObsChange,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = onDismissDiscardDialog,
            properties = instantDialogProperties(),
            title = { Text("Descartar evolucion") },
            text = { Text("¿Descartar esta evolucion? Se perderan todos los datos ingresados.") },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDiscard,
                    modifier = Modifier.testTag("evo_new_discard_confirm_button"),
                ) {
                    Text("Descartar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDiscardDialog,
                    modifier = Modifier.testTag("evo_new_discard_cancel_button"),
                ) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun EvoTabBar(
    selectedTab: EvolucionTab,
    examCount: Int,
    onSelectTab: (EvolucionTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EvoTab(
            "Evolucion",
            active = selectedTab == EvolucionTab.EVOLUCION,
            testTag = "evo_new_tab_evolucion",
        ) { onSelectTab(EvolucionTab.EVOLUCION) }
        EvoTab(
            "Examenes",
            active = selectedTab == EvolucionTab.EXAMENES,
            badgeCount = examCount.takeIf { it > 0 },
            testTag = "evo_new_tab_examenes",
        ) { onSelectTab(EvolucionTab.EXAMENES) }
    }
}

@Composable
@Suppress("LongParameterList")
private fun EvolucionPanel(
    uiState: NuevaEvolucionUiState,
    onSubjectiveChange: (String) -> Unit,
    onObjectiveChange: (String) -> Unit,
    onAssessmentChange: (String) -> Unit,
    onPlanChange: (String) -> Unit,
    onRxChange: (String) -> Unit,
    onPaChange: (String) -> Unit,
    onFcChange: (String) -> Unit,
    onFrChange: (String) -> Unit,
    onTempChange: (String) -> Unit,
    onSatO2Change: (String) -> Unit,
    onFio2Change: (String) -> Unit,
    onDxCodigoChange: (Int, String) -> Unit,
    onDxDescripcionChange: (Int, String) -> Unit,
    onRemoveDxRow: (Int) -> Unit,
    onAddDxRow: () -> Unit,
    onPronosticoChange: (String) -> Unit,
    onResultadoEvolucionChange: (String) -> Unit,
    prescriptionCallbacks: PrescriptionCallbacks,
) {
    TwoPanes(
        firstWeight = 1.3f,
        gap = 24.dp,
        divided = true,
        first = {
            FormSectionCaption("Notas SOAP")
            SoapField(
                "Subjetivo",
                required = true,
                value = uiState.subjective,
                onValueChange = onSubjectiveChange,
                minLines = 4,
                testTag = "evo_new_subjective_field",
                error = uiState.fieldErrors[EvoField(EvoFieldKind.SUBJECTIVE)],
                modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, EvoField(EvoFieldKind.SUBJECTIVE)),
            )
            SoapField(
                "Objetivo",
                required = true,
                value = uiState.objective,
                onValueChange = onObjectiveChange,
                minLines = 4,
                testTag = "evo_new_objective_field",
                error = uiState.fieldErrors[EvoField(EvoFieldKind.OBJECTIVE)],
                modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, EvoField(EvoFieldKind.OBJECTIVE)),
            )
            SoapField(
                "Analisis",
                required = false,
                value = uiState.assessment,
                onValueChange = onAssessmentChange,
                minLines = 3,
                testTag = "evo_new_assessment_field",
            )
            SoapField(
                "Plan",
                required = false,
                value = uiState.plan,
                onValueChange = onPlanChange,
                minLines = 3,
                testTag = "evo_new_plan_field",
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel("Prescripciones")
                PrescriptionRows(
                    rows = uiState.prescripciones,
                    allergies = uiState.rxAllergies,
                    recorded = RecordedAllergies(uiState.patient?.allergies.orEmpty(), uiState.allergiesOutdated),
                    search = uiState.drugSearch,
                    errors = uiState.fieldErrors,
                    callbacks = prescriptionCallbacks,
                )
            }
            SoapField(
                "Otras indicaciones",
                required = false,
                value = uiState.rx,
                onValueChange = onRxChange,
                minLines = 3,
                testTag = "evo_new_rx_field",
            )
            Text(
                "Lo que no se prescribe del formulario: dieta, medidas generales, otros",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = HissInk2,
            )
        },
        second = {
            FormSectionCaption("Resultado")
            FormSectionCaption("Signos Vitales")
            VitalsGrid(
                uiState = uiState,
                onPaChange = onPaChange,
                onFcChange = onFcChange,
                onFrChange = onFrChange,
                onTempChange = onTempChange,
                onSatO2Change = onSatO2Change,
                onFio2Change = onFio2Change,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RequiredFieldLabel("Diagnosticos")
                DiagnosisRows(
                    rows = uiState.diagnosticos,
                    errors = uiState.fieldErrors,
                    onCodigoChange = onDxCodigoChange,
                    onDescripcionChange = onDxDescripcionChange,
                    onRemoveRow = onRemoveDxRow,
                    onAddRow = onAddDxRow,
                )
            }
            SelectField(
                label = { RequiredFieldLabel("Pronostico") },
                options = Pronostico.entries.map { it.toDisplayLabel() },
                selected = uiState.pronostico,
                onSelect = onPronosticoChange,
                testTag = "evo_new_pronostico_field",
                error = uiState.fieldErrors[EvoField(EvoFieldKind.PROGNOSIS)],
                modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, EvoField(EvoFieldKind.PROGNOSIS)),
            )
            SelectField(
                label = { RequiredFieldLabel("Evolucion") },
                options = EvolucionResultado.entries.map { it.toDisplayLabel() },
                selected = uiState.resultadoEvolucion,
                onSelect = onResultadoEvolucionChange,
                testTag = "evo_new_resultado_field",
                error = uiState.fieldErrors[EvoField(EvoFieldKind.RESULT)],
                modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, EvoField(EvoFieldKind.RESULT)),
            )
        },
    )
}

@Composable
private fun SoapField(
    label: String,
    required: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
    minLines: Int,
    testTag: String,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    FormTextArea(
        value = value,
        onValueChange = onValueChange,
        label = { if (required) RequiredFieldLabel(label) else FieldLabel(label) },
        minLines = minLines,
        error = error,
        modifier = modifier.fillMaxWidth().testTag(testTag),
    )
}

@Composable
@Suppress("LongParameterList")
private fun VitalsGrid(
    uiState: NuevaEvolucionUiState,
    onPaChange: (String) -> Unit,
    onFcChange: (String) -> Unit,
    onFrChange: (String) -> Unit,
    onTempChange: (String) -> Unit,
    onSatO2Change: (String) -> Unit,
    onFio2Change: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VitalField(VitalSign.PA.fieldLabel, uiState.pa, onPaChange, Modifier.weight(1f).testTag("evo_new_vital_pa_field"))
            VitalField(VitalSign.FC.fieldLabel, uiState.fc, onFcChange, Modifier.weight(1f).testTag("evo_new_vital_fc_field"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VitalField(VitalSign.FR.fieldLabel, uiState.fr, onFrChange, Modifier.weight(1f).testTag("evo_new_vital_fr_field"))
            VitalField(VitalSign.TEMP.fieldLabel, uiState.temp, onTempChange, Modifier.weight(1f).testTag("evo_new_vital_temp_field"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VitalField(VitalSign.SAT_O2.fieldLabel, uiState.satO2, onSatO2Change, Modifier.weight(1f).testTag("evo_new_vital_sato2_field"))
            VitalField(VitalSign.FIO2.fieldLabel, uiState.fio2, onFio2Change, Modifier.weight(1f).testTag("evo_new_vital_fio2_field"))
        }
    }
}

@Composable
private fun VitalField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier) {
    FormTextField(
        value = value,
        onValueChange = onValueChange,
        label = { FieldLabel(label) },
        modifier = modifier,
    )
}

@Composable
private fun DiagnosisRows(
    rows: List<DxRow>,
    errors: FormErrors<EvoField>,
    onCodigoChange: (Int, String) -> Unit,
    onDescripcionChange: (Int, String) -> Unit,
    onRemoveRow: (Int) -> Unit,
    onAddRow: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEachIndexed { index, row ->
            val field = EvoField(EvoFieldKind.DIAGNOSIS, index)
            // Top, not centered: an error message under one field would push the others out of line.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                FormTextField(
                    value = row.codigoCie10,
                    onValueChange = { onCodigoChange(index, it) },
                    placeholder = "CIE-10",
                    modifier = Modifier.width(96.dp).testTag("evo_new_dx_codigo_$index"),
                )
                FormTextField(
                    value = row.descripcion,
                    onValueChange = { onDescripcionChange(index, it) },
                    placeholder = "Descripcion del diagnostico",
                    error = errors[field],
                    modifier = Modifier.weight(1f).revealWhenInvalid(errors, field).testTag("evo_new_dx_descripcion_$index"),
                )
                RemoveRowButton(onClick = { onRemoveRow(index) }, testTag = "evo_new_dx_remove_$index")
            }
        }
        GhostSmallButton("+ Agregar diagnostico", onClick = onAddRow, testTag = "evo_new_dx_add_button")
    }
}

@Composable
@Suppress("LongParameterList")
private fun ExamenesPanel(
    uiState: NuevaEvolucionUiState,
    onExamTipoChange: (Int, String) -> Unit,
    onExamNombreChange: (Int, String) -> Unit,
    onExamResultadoChange: (Int, String) -> Unit,
    onExamUnidadChange: (Int, String) -> Unit,
    onExamReferenciaChange: (Int, String) -> Unit,
    onExamFechaChange: (Int, String) -> Unit,
    onRemoveExamRow: (Int) -> Unit,
    onAddExamRow: () -> Unit,
    onExamenesObsChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        FormSectionCaption("Examenes y resultados")
        ExamRows(
            rows = uiState.examenes,
            errors = uiState.fieldErrors,
            onTipoChange = onExamTipoChange,
            onNombreChange = onExamNombreChange,
            onResultadoChange = onExamResultadoChange,
            onUnidadChange = onExamUnidadChange,
            onReferenciaChange = onExamReferenciaChange,
            onFechaChange = onExamFechaChange,
            onRemoveRow = onRemoveExamRow,
            onAddRow = onAddExamRow,
        )
        FormTextArea(
            value = uiState.examenesObs,
            onValueChange = onExamenesObsChange,
            label = { FieldLabel("Observaciones / informe") },
            minLines = 8,
            modifier = Modifier.fillMaxWidth().testTag("evo_new_examenes_obs_field"),
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun ExamRows(
    rows: List<ExamRow>,
    errors: FormErrors<EvoField>,
    onTipoChange: (Int, String) -> Unit,
    onNombreChange: (Int, String) -> Unit,
    onResultadoChange: (Int, String) -> Unit,
    onUnidadChange: (Int, String) -> Unit,
    onReferenciaChange: (Int, String) -> Unit,
    onFechaChange: (Int, String) -> Unit,
    onRemoveRow: (Int) -> Unit,
    onAddRow: () -> Unit,
) {
    val tipo: @Composable (Int, Modifier, String?) -> Unit = { index, modifier, label ->
        SelectField(
            label = { label?.let { FieldLabel(it) } },
            options = examTipoOptions,
            selected = rows[index].tipo,
            onSelect = { onTipoChange(index, it) },
            modifier = modifier,
            testTag = "evo_new_exam_tipo_$index",
        )
    }
    val fields = listOf(
        ExamField("Examen", "nombre", "Ej: Hemoglobina", { it.nombre }, onNombreChange),
        ExamField("Resultado", "resultado", "Ej: 11.2", { it.resultado }, onResultadoChange),
        ExamField("Unidad", "unidad", "g/dL", { it.unidad }, onUnidadChange),
        ExamField("Valor referencial", "referencia", "12.0 - 15.5", { it.referencia }, onReferenciaChange),
        ExamField("Fecha", "fecha", "DD/MM/AAAA", { it.fecha }, onFechaChange),
    )
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val narrow = maxWidth < NARROW_LAYOUT_WIDTH
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!narrow) ExamColumnLabels(listOf("Tipo") + fields.map { it.label })
            rows.forEachIndexed { index, row ->
                if (narrow) {
                    ExamCard(index, row, tipo, fields, errors, onRemove = { onRemoveRow(index) })
                } else {
                    // A message under the name would push the other fields out of line with it.
                    val isInvalid = errors[EvoField(EvoFieldKind.EXAM_NAME, index)] != null
                    val alignment = if (isInvalid) Alignment.Top else Alignment.CenterVertically
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = alignment) {
                        tipo(index, Modifier.weight(1f), null)
                        fields.forEach { field -> ExamTextField(field, index, row, errors, Modifier.weight(1f)) }
                        RemoveRowButton(
                            onClick = { onRemoveRow(index) },
                            modifier = Modifier.width(36.dp),
                            testTag = "evo_new_exam_remove_$index",
                        )
                    }
                }
            }
            GhostSmallButton("+ Agregar examen", onClick = onAddRow, testTag = "evo_new_exam_add_button")
        }
    }
}

/** One of the texts of an [ExamRow]; [key] names it in its test tag. */
private class ExamField(
    val label: String,
    val key: String,
    val placeholder: String,
    val value: (ExamRow) -> String,
    val onChange: (Int, String) -> Unit,
)

@Composable
private fun ExamColumnLabels(labels: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { label ->
            Text(
                label.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 0.4.sp,
                color = HissInk2,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.width(36.dp))
    }
}

/** An exam on a phone, where its fields don't fit in one line and each needs its own label. */
@Composable
private fun ExamCard(
    index: Int,
    row: ExamRow,
    tipo: @Composable (Int, Modifier, String?) -> Unit,
    fields: List<ExamField>,
    errors: FormErrors<EvoField>,
    onRemove: () -> Unit,
) {
    Surface(
        shape = fieldShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, HissFaint),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                tipo(index, Modifier.weight(1f), "Tipo")
                RemoveRowButton(onClick = onRemove, testTag = "evo_new_exam_remove_$index")
            }
            ExamTextField(fields.first(), index, row, errors, Modifier.fillMaxWidth(), labelled = true)
            fields.drop(1).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { field -> ExamTextField(field, index, row, errors, Modifier.weight(1f), labelled = true) }
                }
            }
        }
    }
}

@Composable
private fun ExamTextField(
    field: ExamField,
    index: Int,
    row: ExamRow,
    errors: FormErrors<EvoField>,
    modifier: Modifier,
    labelled: Boolean = false,
) {
    val name = EvoField(EvoFieldKind.EXAM_NAME, index).takeIf { field.key == "nombre" }
    FormTextField(
        value = field.value(row),
        onValueChange = { field.onChange(index, it) },
        label = if (labelled) ({ FieldLabel(field.label) }) else null,
        placeholder = field.placeholder,
        error = name?.let { errors[it] },
        modifier = modifier.then(if (name != null) Modifier.revealWhenInvalid(errors, name) else Modifier)
            .testTag("evo_new_exam_${field.key}_$index"),
    )
}

/** Mirrors `.btn.btn-ghost.btn-sm` (`border-color: var(--ink)`, dashed -- see the app-wide solid-vs-dashed note this ticket's fidelity pass left unfixed). */
@Composable
internal fun GhostSmallButton(text: String, onClick: () -> Unit, testTag: String) {
    OutlinedButton(
        onClick = onClick,
        enabled = !fieldsLocked,
        shape = fieldShape,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = Modifier.testTag(testTag),
    ) {
        Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun RemoveRowButton(onClick: () -> Unit, modifier: Modifier = Modifier, testTag: String) {
    OutlinedButton(
        onClick = onClick,
        enabled = !fieldsLocked,
        shape = fieldShape,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = modifier.testTag(testTag),
    ) {
        Icon(painterResource(Res.drawable.close), contentDescription = "Quitar", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(14.dp))
    }
}
